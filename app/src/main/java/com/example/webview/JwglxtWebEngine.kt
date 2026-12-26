package com.example.webview

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.local.LogLevel
import com.example.data.local.NetworkRoute
import com.example.data.local.PingjiaoCourseItem
import com.example.data.local.PingjiaoFormDetail
import com.example.data.selection.SelectionTabItem
import com.example.data.selection.SelectionTeachingClass
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

class JwglxtWebEngine(
    context: Context,
    private val onPortalStageChanged: (stage: PortalStage, url: String, info: String) -> Unit,
    private val onJwglxtReady: (baseUrl: String) -> Unit,
    private val onScheduleFetched: (jsonStr: String, year: Int, term: Int) -> Unit,
    private val onScheduleError: (reason: String) -> Unit,
    private val onGradesFetched: (jsonStr: String) -> Unit,
    private val onGradesError: (reason: String) -> Unit,
    private val onGrabberEvent: (msg: String, level: LogLevel, code: String?) -> Unit,
    private val onGrabSuccess: (code: String, detail: String) -> Unit,
    private val onSelectionSnapshotFetched: (jsonStr: String) -> Unit = {},
    private val onSelectionCourseDetailsFetched: (kchId: String, jsonStr: String) -> Unit = { _, _ -> },
    private val onSelectionActionFeedback: (action: String, kchId: String, jxbId: String, success: Boolean, msg: String, updatedCount: Int) -> Unit = { _, _, _, _, _, _ -> },
    private val onPingjiaoListFetched: (jsonStr: String) -> Unit,
    private val onPingjiaoFeedback: (statusMsg: String, filledCount: Int) -> Unit,
    private val onPingjiaoFormFetched: (jsonStr: String) -> Unit = {},
    private val onPingjiaoActionResult: (jsonStr: String) -> Unit = {},
    private val onAcademicProgressFetched: (jsonStr: String) -> Unit,
    private val onAcademicProgressError: (reason: String) -> Unit,
    private val onTranscriptPdfReady: (filePath: String, fileName: String, isA3: Boolean) -> Unit,
    private val onTranscriptPdfError: (reason: String) -> Unit,
    private val onEmptyRoomMetaFetched: (jsonStr: String) -> Unit,
    private val onEmptyRoomBuildingsUpdated: (jsonStr: String) -> Unit,
    private val onEmptyClassroomsFetched: (jsonStr: String) -> Unit,
    private val onEmptyClassroomsError: (reason: String) -> Unit,
    private val onPageUrlChanged: (url: String, title: String) -> Unit,
    private val onLoginPageReady: (url: String) -> Unit = {},
    private val onLoginInjectResult: (status: String, detail: String, isBackgroundAuto: Boolean) -> Unit = { _, _, _ -> }
) {
    enum class PortalStage {
        IDLE,
        LOGIN_PAGE,
        ATRUST_CENTER,
        EHALL_READY,
        JWGLXT_READY
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    // Dynamic origins & IDs discovered from real sessions (supports both campus & aTrust rewritten domains)
    @Volatile var detectedAtrustOrigin: String? = null
        private set
    @Volatile var detectedEhallOrigin: String? = null
        private set
    @Volatile var detectedJwglxtBase: String? = null
        private set
    @Volatile var currentLoadedUrl: String = ""
        private set

    private var dynamicJwAppId: String = APP_ID_JWGLXT
    private var dynamicScheduleAppId: String = APP_ID_SCHEDULE
    private var dynamicGradesAppId: String = APP_ID_GRADES
    private var dynamicGrabberAppId: String = APP_ID_GRABBER

    private var autoJumpedFromEhall = false
    private var autoJumpedFromAtrust = false
    @Volatile private var didCompleteAtrustCasLogin = false
    @Volatile private var http401RetryCount = 0
    @Volatile private var isHandlingHttp401SelfHeal = false
    private var pendingSpaLoginConfirmRunnable: Runnable? = null

    data class LoginDiagnosticEntry(
        val timestampMillis: Long,
        val stage: String,
        val hostAndPath: String,
        val statusCode: Int? = null
    )

    private val diagnosticTraceLock = Any()
    private val diagnosticTraceRing = ArrayDeque<LoginDiagnosticEntry>(60)

    private fun recordDiagnosticTrace(stage: String, url: String, statusCode: Int? = null) {
        val safePath = LoginUrlHelper.sanitizeHostAndPath(url)
        synchronized(diagnosticTraceLock) {
            if (diagnosticTraceRing.size >= 60) {
                diagnosticTraceRing.removeFirst()
            }
            diagnosticTraceRing.addLast(
                LoginDiagnosticEntry(
                    timestampMillis = System.currentTimeMillis(),
                    stage = stage,
                    hostAndPath = safePath,
                    statusCode = statusCode
                )
            )
        }
    }

    fun getSanitizedDiagnosticTrace(): List<LoginDiagnosticEntry> =
        synchronized(diagnosticTraceLock) { diagnosticTraceRing.toList() }

    private fun cancelPendingSpaLoginConfirm() {
        pendingSpaLoginConfirmRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSpaLoginConfirmRunnable = null
    }

    private var pendingScheduleRequest: Pair<Int, Int>? = null
    private var pendingGradesRequest: Boolean = false
    private var gradesDomFallbackTriggered: Boolean = false
    private data class PendingEmptyRoomQuery(
        val xnm: String,
        val xqm: String,
        val campusId: String,
        val buildingId: String,
        val categoryId: String,
        val week: Int,
        val dayOfWeek: Int,
        val sections: List<Int>,
        val keyword: String
    )

    private data class PendingSelectionSnapshotQuery(
        val keyword: String = "",
        val onlyAvailableServerSide: Boolean = false,
        val clearGradeFilter: Boolean = false,
        val startPage: Int = 1,
        val pageSize: Int = 20,
        val isAppendPage: Boolean = false
    )

    @Volatile private var pendingSelectionQuery: PendingSelectionSnapshotQuery? = null
    @Volatile private var pendingAcademicProgress: Boolean = false
    @Volatile private var pendingTranscriptRequest: Pair<Boolean, String>? = null
    @Volatile private var isTranscriptCapturing: Boolean = false
    @Volatile private var pendingEmptyRoomMeta: Boolean = false
    @Volatile private var pendingEmptyRoomQuery: PendingEmptyRoomQuery? = null
    @Volatile private var pendingCampusChange: String? = null
    @Volatile private var activeTranscriptDownloadA3: Boolean = false
    @Volatile private var activeTranscriptFormatLabel: String = "中文成绩单"

    private var _webView: WebView? = null
    val isInitialized: Boolean
        get() = _webView != null

    companion object {
        const val APP_ID_JWGLXT = "5840761167730313"
        const val APP_ID_SCHEDULE = "6074317296809839"
        const val APP_ID_GRADES = "6074322068703061"
        const val APP_ID_GRABBER = "6074317972613881"

        private fun ensureWebViewCacheDirs(context: Context) {
            try {
                val dirs = listOf(
                    "WebView/Default/HTTP Cache/Code Cache/js",
                    "WebView/Default/HTTP Cache/Code Cache/wasm"
                )
                for (rel in dirs) {
                    val dir = File(context.cacheDir, rel)
                    if (!dir.exists()) dir.mkdirs()
                }
            } catch (_: Exception) {
                // Ignore if filesystem restricts creation
            }
        }
    }

    fun restoreSavedJwglxtBase(saved: String?) {
        if (!saved.isNullOrBlank() && detectedJwglxtBase == null) {
            detectedJwglxtBase = saved.trimEnd('/')
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(): WebView {
        _webView?.let { return it }
        ensureWebViewCacheDirs(appContext)
        val wv = WebView(appContext).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                loadsImagesAutomatically = true
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(true)
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = settings.userAgentString
                    .replace("; wv", "")
                    .plus(" EcutToolkitAndroid/4.9.1")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
            }

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            addJavascriptInterface(EcutJsBridge(), "EcutAndroidBridge")

            setDownloadListener { downloadUrl, userAgent, _, mimeType, _ ->
                val lowerUrl = downloadUrl.lowercase()
                if (mimeType.contains("pdf", ignoreCase = true) ||
                    lowerUrl.contains(".pdf") ||
                    lowerUrl.contains("templete/scoreprint") ||
                    lowerUrl.contains("webreport") ||
                    lowerUrl.contains("xscjzbdy") ||
                    isTranscriptCapturing ||
                    pendingTranscriptRequest != null
                ) {
                    val isA3 = pendingTranscriptRequest?.first ?: activeTranscriptDownloadA3
                    pendingTranscriptRequest = null
                    isTranscriptCapturing = false
                    downloadPdfWithCookies(downloadUrl, isA3, userAgent)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?
                ): Boolean {
                    val parentWebView = view ?: return false
                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                    val tempPopup = WebView(appContext).apply {
                        settings.javaScriptEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                popupView: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val target = request?.url?.toString()
                                if (!target.isNullOrBlank() &&
                                    (target.startsWith("http://") || target.startsWith("https://"))
                                ) {
                                    mainHandler.post { parentWebView.loadUrl(target) }
                                }
                                popupView?.destroy()
                                return true
                            }

                            override fun onPageStarted(
                                popupView: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?
                            ) {
                                if (!url.isNullOrBlank() &&
                                    (url.startsWith("http://") || url.startsWith("https://"))
                                ) {
                                    mainHandler.post { parentWebView.loadUrl(url) }
                                    popupView?.stopLoading()
                                    popupView?.destroy()
                                }
                            }
                        }
                    }
                    transport.webView = tempPopup
                    resultMsg.sendToTarget()
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val u = request?.url?.toString() ?: return false
                    val lowerU = u.lowercase()
                    val isPdfTarget = lowerU.contains(".pdf") ||
                        lowerU.contains("templete/scoreprint") ||
                        lowerU.contains("webreport") ||
                        lowerU.contains("format=pdf")
                    if (isPdfTarget && (isTranscriptCapturing || pendingTranscriptRequest != null || lowerU.contains("templete/scoreprint") || lowerU.contains("/jwglxt/"))) {
                        val isA3 = pendingTranscriptRequest?.first ?: activeTranscriptDownloadA3
                        pendingTranscriptRequest = null
                        isTranscriptCapturing = false
                        downloadPdfWithCookies(u, isA3, view?.settings?.userAgentString ?: "")
                        return true
                    }
                    // Keep http/https inside WebView, ignore external app schemes
                    return !(u.startsWith("http://") || u.startsWith("https://"))
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (request?.isForMainFrame != true) return
                    val failedUrl = request.url?.toString().orEmpty()
                    val statusCode = errorResponse?.statusCode ?: return
                    recordDiagnosticTrace("HTTP_ERR", failedUrl, statusCode)

                    val isAtrustFastPathMiss = statusCode == 404 &&
                        failedUrl.lowercase().contains("172-20-130-13.atrust.ecut.edu.cn/sso/jziotlogin")
                    if ((statusCode == 401 || isAtrustFastPathMiss) &&
                        LoginUrlHelper.isEcutAuthOrJwHost(failedUrl) &&
                        !isHandlingHttp401SelfHeal &&
                        http401RetryCount < 2
                    ) {
                        val target = LoginUrlHelper.buildHttp401SelfHealUrl(
                            failedUrl = failedUrl,
                            fallbackAppId = dynamicJwAppId,
                            atrustEhallOrigin = NetworkRoute.ATRUST_WEBVPN.ehallOrigin
                        ) ?: return
                        isHandlingHttp401SelfHeal = true
                        http401RetryCount++
                        recordDiagnosticTrace("SELF_HEAL_${statusCode}", target, statusCode)
                        mainHandler.postDelayed({
                            try {
                                view?.loadUrl(target)
                            } finally {
                                isHandlingHttp401SelfHeal = false
                            }
                        }, 50L)
                    }
                }

                override fun doUpdateVisitedHistory(
                    view: WebView?,
                    url: String?,
                    isReload: Boolean
                ) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    if (!url.isNullOrBlank()) {
                        handleUrlTransition(view, url, isPageFinished = false)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                    val currentUrl = url ?: return
                    handleUrlTransition(view, currentUrl, isPageFinished = true)
                }
            }
        }
        _webView = wv
        return wv
    }

    fun destroy() {
        _webView?.let { wv ->
            try {
                wv.stopLoading()
                wv.removeJavascriptInterface("EcutAndroidBridge")
                wv.destroy()
            } catch (_: Exception) {
            }
        }
        _webView = null
    }

    private fun handleUrlTransition(view: WebView?, currentUrl: String, isPageFinished: Boolean) {
        currentLoadedUrl = currentUrl
        val title = view?.title ?: ""
        mainHandler.post {
            onPageUrlChanged(currentUrl, title)
        }

        val lower = currentUrl.lowercase()

        // Track aTrust CAS completion on intermediate auth callback so app_center can take fast-path
        if (LoginUrlHelper.isAtrustCasCallback(currentUrl)) {
            didCompleteAtrustCasLogin = true
            cancelPendingSpaLoginConfirm()
            recordDiagnosticTrace("ATRUST_CAS_CALLBACK", currentUrl)
            return
        }

        // Ignore non-form aTrust auth/verify intermediate endpoints
        if (LoginUrlHelper.isNonFormAtrustAuthEndpoint(currentUrl)) {
            cancelPendingSpaLoginConfirm()
            recordDiagnosticTrace("ATRUST_AUTH_STEP", currentUrl)
            return
        }

        val isLoginPage = LoginUrlHelper.isLoginPageUrl(currentUrl)

        // Intercept window.open so aTrust / ehall app cards open in the same WebView
        if (isPageFinished) {
            injectWindowOpenPatch(view)
        }

        if (isLoginPage) {
            autoJumpedFromEhall = false
            autoJumpedFromAtrust = false
            if (isPageFinished) {
                injectAutofillUnblocker(view)
            }
            val isSpaHashLogin = LoginUrlHelper.isSpaHashLogin(currentUrl)
            if (isSpaHashLogin) {
                // Dwell ~850ms on SPA #/login before confirming login sheet / autofill to avoid transient flash
                cancelPendingSpaLoginConfirm()
                val confirmTask = Runnable {
                    if (LoginUrlHelper.isSpaHashLogin(currentLoadedUrl)) {
                        http401RetryCount = 0
                        recordDiagnosticTrace("LOGIN_SPA_CONFIRMED", currentLoadedUrl)
                        onPortalStageChanged(PortalStage.LOGIN_PAGE, currentLoadedUrl, "请完成统一身份认证登录")
                        onLoginPageReady(currentLoadedUrl)
                    }
                }
                pendingSpaLoginConfirmRunnable = confirmTask
                mainHandler.postDelayed(confirmTask, 850L)
            } else {
                cancelPendingSpaLoginConfirm()
                http401RetryCount = 0
                recordDiagnosticTrace("LOGIN_PAGE", currentUrl)
                mainHandler.post {
                    onPortalStageChanged(PortalStage.LOGIN_PAGE, currentUrl, "请完成统一身份认证登录")
                    if (isPageFinished) {
                        onLoginPageReady(currentUrl)
                    }
                }
            }
            return
        }

        cancelPendingSpaLoginConfirm()

        // 1. Detect 正方教务系统 (/jwglxt/)
        val jwIdx = lower.indexOf("/jwglxt")
        if (jwIdx >= 0 && !lower.contains("login_slogin") && !lower.contains("/sso/")) {
            val base = extractJwglxtBase(currentUrl)
            if (base != null) {
                detectedJwglxtBase = base
                http401RetryCount = 0
                recordDiagnosticTrace("JWGLXT_READY", currentUrl)
                mainHandler.post {
                    onPortalStageChanged(PortalStage.JWGLXT_READY, currentUrl, "已进入正方教务")
                }

                if (isPageFinished) {
                    // Wait briefly for any inline redirects / JSESSIONID cookies to settle before AJAX
                    mainHandler.postDelayed({
                        val latestLower = currentLoadedUrl.lowercase()
                        if (latestLower.contains("/jwglxt") && !latestLower.contains("login_slogin")) {
                            onJwglxtReady(base)

                            pendingScheduleRequest?.let { (yr, tm) ->
                                pendingScheduleRequest = null
                                executeSameOriginScheduleFetch(yr, tm, base, allowAutoDetect = true)
                            }
                            if (pendingGradesRequest) {
                                pendingGradesRequest = false
                                executeSameOriginGradesFetch(base)
                            }

                            if (latestLower.contains("/cjcx/")) {
                                injectDomGradesAutoTriggerAndScan()
                            } else if (latestLower.contains("/xspj")) {
                                fetchPingjiaoListAjax(base)
                            } else if (latestLower.contains("/xsxk/")) {
                                val q = pendingSelectionQuery ?: PendingSelectionSnapshotQuery()
                                pendingSelectionQuery = null
                                evaluateSelectionSnapshotJs(q)
                            } else if (latestLower.contains("/xsxy/xsxyqk") && pendingAcademicProgress) {
                                pendingAcademicProgress = false
                                injectAcademicProgressScraper()
                            } else if (latestLower.contains("/bysxxcx/xscjzbdy") && pendingTranscriptRequest != null) {
                                val (a3, fmt) = pendingTranscriptRequest ?: (false to "中文成绩单")
                                pendingTranscriptRequest = null
                                activeTranscriptDownloadA3 = a3
                                activeTranscriptFormatLabel = fmt
                                isTranscriptCapturing = true
                                injectTranscriptPdfTrigger(a3, fmt)
                            } else if (latestLower.contains("/cdjy/cdjy_cxkxcdlb")) {
                                if (pendingEmptyRoomMeta) {
                                    pendingEmptyRoomMeta = false
                                    injectEmptyRoomMetaExtractor()
                                } else if (pendingCampusChange != null) {
                                    val cId = pendingCampusChange ?: ""
                                    pendingCampusChange = null
                                    executeCampusChangeOnPage(cId)
                                } else if (pendingEmptyRoomQuery != null) {
                                    val q = pendingEmptyRoomQuery
                                    pendingEmptyRoomQuery = null
                                    if (q != null) executeEmptyRoomQueryOnPage(q)
                                }
                            }
                        }
                    }, 350L)
                }
            }
            return
        }

        // 2. Detect ehall 网上办事大厅 (ignore intermediate /login?ticket= redirects!)
        val isEhallIntermediateLogin = lower.contains("/login?") || lower.endsWith("/login") || lower.contains("ticket=")
        if (lower.contains("ehall") && !isEhallIntermediateLogin &&
            (lower.contains("/new/index.html") || lower.contains("/index.html") || lower.contains("/amp-index"))
        ) {
            val origin = extractOrigin(currentUrl)
            if (origin != null) {
                detectedEhallOrigin = origin
            }
            http401RetryCount = 0
            recordDiagnosticTrace("EHALL_READY", currentUrl)
            mainHandler.post {
                onPortalStageChanged(PortalStage.EHALL_READY, currentUrl, "已登录网上办事大厅，正在获取教务入口…")
            }
            if (isPageFinished) {
                mainHandler.postDelayed({
                    val cur = currentLoadedUrl.lowercase()
                    if (cur.contains("ehall") && !cur.contains("/login?") && !cur.contains("ticket=")) {
                        inspectEhallAppsAndAutoEnterJw(view)
                    }
                }, 350L)
            }
            return
        }

        // 3. Detect aTrust WebVPN 应用中心
        if (lower.contains("atrust") && (lower.contains("app_center") || lower.contains("/portal/"))) {
            val origin = extractOrigin(currentUrl)
            if (origin != null) {
                detectedAtrustOrigin = origin
            }
            http401RetryCount = 0
            val shouldJump = !autoJumpedFromAtrust
            val useFastPath = didCompleteAtrustCasLogin
            recordDiagnosticTrace(if (useFastPath) "ATRUST_CENTER_FASTPATH" else "ATRUST_CENTER", currentUrl)
            mainHandler.post {
                onPortalStageChanged(
                    PortalStage.ATRUST_CENTER,
                    currentUrl,
                    if (shouldJump) {
                        if (useFastPath) "已通过 aTrust 认证，正在直连正方教务…" else "已登录 aTrust，正在自动跳转正方教务…"
                    } else {
                        "已登录 aTrust，请点击页面中的「教务管理系统」或「办事大厅」"
                    }
                )
            }
            if (shouldJump) {
                autoJumpedFromAtrust = true
                val jumpDelayMs = if (useFastPath) 250L else 600L
                mainHandler.postDelayed({
                    val cur = currentLoadedUrl.lowercase()
                    if (cur.contains("atrust") && (cur.contains("app_center") || cur.contains("/portal/")) && !cur.contains("login")) {
                        val targetUrl = if (useFastPath) {
                            LoginUrlHelper.ATRUST_FAST_SSO_URL
                        } else {
                            LoginUrlHelper.buildCleanEhallServiceLoginUrl(
                                NetworkRoute.ATRUST_WEBVPN.ehallOrigin,
                                dynamicJwAppId
                            )
                        }
                        recordDiagnosticTrace(if (useFastPath) "ATRUST_FAST_SSO" else "ATRUST_EHALL_SSO", targetUrl)
                        onPortalStageChanged(
                            PortalStage.ATRUST_CENTER,
                            targetUrl,
                            if (useFastPath) "正在通过 aTrust 极速通道直连正方教务…" else "已登录 aTrust，正在自动进入统一教务通道…"
                        )
                        getOrCreateWebView().loadUrl(targetUrl)
                    }
                }, jumpDelayMs)
            }
        }
    }

    private fun extractOrigin(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port != -1) ":${uri.port}" else ""
            "$scheme://$host$port"
        } catch (_: Exception) {
            null
        }
    }

    private fun extractJwglxtBase(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme ?: return null
            val host = uri.host ?: return null
            val port = if (uri.port != -1) ":${uri.port}" else ""
            val path = uri.path ?: return null
            val idx = path.lowercase().indexOf("/jwglxt")
            if (idx < 0) return null
            val jwRoot = path.substring(0, idx + "/jwglxt".length)
            "$scheme://$host$port$jwRoot"
        } catch (_: Exception) {
            null
        }
    }

    private fun injectWindowOpenPatch(view: WebView?) {
        val js = """
            (function() {
                try {
                    if (window.__ecutOpenPatched) return;
                    window.__ecutOpenPatched = true;
                    window.open = function(u) {
                        if (u && typeof u === 'string' && u.trim() !== '' && u !== 'about:blank' && u.indexOf('javascript:') !== 0) {
                            window.location.href = u;
                            return window;
                        }
                        var locProxy = {
                            assign: function(url) { if (url) window.location.href = url; },
                            replace: function(url) { if (url) window.location.replace(url); }
                        };
                        try {
                            Object.defineProperty(locProxy, 'href', {
                                get: function() { return window.location.href; },
                                set: function(url) { if (url) window.location.href = url; }
                            });
                        } catch (e) {}
                        var winProxy = {
                            closed: false,
                            focus: function() {},
                            close: function() {},
                            opener: window,
                            document: { write: function() {}, close: function() {} }
                        };
                        try {
                            Object.defineProperty(winProxy, 'location', {
                                get: function() { return locProxy; },
                                set: function(url) { if (url) window.location.href = String(url); }
                            });
                        } catch (e) {
                            winProxy.location = locProxy;
                        }
                        return winProxy;
                    };
                    document.addEventListener('click', function(e) {
                        var a = e.target && e.target.closest ? e.target.closest('a[target="_blank"]') : null;
                        if (a && a.href && a.href.indexOf('http') === 0) {
                            a.removeAttribute('target');
                        }
                    }, true);
                } catch (err) {}
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }

    /**
     * Reads ehall's `sessionStorage.allCanUseApps` (just like the UserScript) to discover real appIds,
     * and automatically triggers the SSO jump into 正方教务 once per login so cookies are created.
     */
    private fun inspectEhallAppsAndAutoEnterJw(view: WebView?) {
        val shouldAutoJump = !autoJumpedFromEhall
        val js = """
            (function() {
                try {
                    var raw = sessionStorage.getItem('allCanUseApps') || '';
                    var jwId = '$APP_ID_JWGLXT';
                    var kbId = '$APP_ID_SCHEDULE';
                    var cjId = '$APP_ID_GRADES';
                    var xkId = '$APP_ID_GRABBER';
                    if (raw) {
                        var apps = JSON.parse(raw);
                        if (Array.isArray(apps)) {
                            for (var i = 0; i < apps.length; i++) {
                                var a = apps[i] || {};
                                var nm = String(a.appName || a.name || '');
                                var id = String(a.appId || a.wid || '');
                                if (!id) continue;
                                if (nm.indexOf('教务管理系统') >= 0 || nm === '教务系统') jwId = id;
                                else if (nm.indexOf('课表') >= 0 && nm.indexOf('学生') >= 0) kbId = id;
                                else if (nm.indexOf('成绩') >= 0 && nm.indexOf('学生') >= 0) cjId = id;
                                else if (nm.indexOf('选课') >= 0) xkId = id;
                            }
                        }
                    }
                    window.EcutAndroidBridge.onEhallAppsDiscovered(jwId, kbId, cjId, xkId, $shouldAutoJump);
                } catch (e) {
                    window.EcutAndroidBridge.onEhallAppsDiscovered('$APP_ID_JWGLXT', '$APP_ID_SCHEDULE', '$APP_ID_GRADES', '$APP_ID_GRABBER', $shouldAutoJump);
                }
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }

    inner class EcutJsBridge {
        @JavascriptInterface
        fun onEhallAppsDiscovered(jwId: String, kbId: String, cjId: String, xkId: String, shouldAutoJump: Boolean) {
            if (jwId.isNotBlank()) dynamicJwAppId = jwId
            if (kbId.isNotBlank()) dynamicScheduleAppId = kbId
            if (cjId.isNotBlank()) dynamicGradesAppId = cjId
            if (xkId.isNotBlank()) dynamicGrabberAppId = xkId

            if (shouldAutoJump && !autoJumpedFromEhall) {
                autoJumpedFromEhall = true
                val origin = detectedEhallOrigin
                if (!origin.isNullOrBlank()) {
                    mainHandler.post {
                        onPortalStageChanged(
                            PortalStage.EHALL_READY,
                            "$origin/appShow?appId=$dynamicJwAppId",
                            "正在单点跳转进入正方教务系统…"
                        )
                        getOrCreateWebView().loadUrl("$origin/appShow?appId=$dynamicJwAppId")
                    }
                }
            }
        }

        @JavascriptInterface
        fun onScheduleJson(jsonStr: String, year: Int, term: Int) {
            mainHandler.post {
                onScheduleFetched(jsonStr, year, term)
            }
        }

        @JavascriptInterface
        fun onScheduleFetchError(reason: String) {
            mainHandler.post {
                onScheduleError(reason)
            }
        }

        @JavascriptInterface
        fun onGradesJson(jsonStr: String) {
            gradesDomFallbackTriggered = false
            mainHandler.post {
                onGradesFetched(jsonStr)
            }
        }

        @JavascriptInterface
        fun onGradesNeedDomFallback(reason: String) {
            mainHandler.post {
                val base = detectedJwglxtBase
                if (!gradesDomFallbackTriggered && !base.isNullOrBlank()) {
                    gradesDomFallbackTriggered = true
                    val url = "$base/cjcx/cjcx_cxDgXscj.html?gnmkdm=N305005&layout=default"
                    onGrabberEvent("成绩接口直连受限($reason)，正在切换成绩页提取全部记录…", LogLevel.INFO, null)
                    getOrCreateWebView().loadUrl(url)
                } else {
                    onGradesError(reason)
                }
            }
        }

        @JavascriptInterface
        fun onGradesFetchError(reason: String) {
            mainHandler.post {
                onGradesError(reason)
            }
        }

        @JavascriptInterface
        fun onBridgeLog(msg: String, levelStr: String, code: String?) {
            val level = when (levelStr.lowercase()) {
                "success", "ok" -> LogLevel.SUCCESS
                "warn", "warning" -> LogLevel.WARNING
                "err", "error" -> LogLevel.ERROR
                else -> LogLevel.INFO
            }
            mainHandler.post {
                onGrabberEvent(msg, level, code?.takeIf { it.isNotBlank() })
            }
        }

        @JavascriptInterface
        fun onGrabSuccessJs(code: String, detail: String) {
            mainHandler.post {
                onGrabSuccess(code, detail)
            }
        }

        @JavascriptInterface
        fun onSelectionSnapshotJson(jsonStr: String) {
            mainHandler.post {
                onSelectionSnapshotFetched(jsonStr)
            }
        }

        @JavascriptInterface
        fun onSelectionCourseDetailsJson(kchId: String, jsonStr: String) {
            mainHandler.post {
                onSelectionCourseDetailsFetched(kchId, jsonStr)
            }
        }

        @JavascriptInterface
        fun onSelectionActionResult(
            action: String,
            kchId: String,
            jxbId: String,
            success: Boolean,
            msg: String,
            updatedCount: Int
        ) {
            mainHandler.post {
                onSelectionActionFeedback(action, kchId, jxbId, success, msg, updatedCount)
            }
        }

        @JavascriptInterface
        fun onPingjiaoListJson(jsonStr: String) {
            mainHandler.post {
                onPingjiaoListFetched(jsonStr)
            }
        }

        @JavascriptInterface
        fun onPingjiaoResult(statusMsg: String, filledCount: Int) {
            mainHandler.post {
                onPingjiaoFeedback(statusMsg, filledCount)
            }
        }

        @JavascriptInterface
        fun onPingjiaoFormJson(jsonStr: String) {
            mainHandler.post {
                onPingjiaoFormFetched(jsonStr)
            }
        }

        @JavascriptInterface
        fun onPingjiaoActionJson(jsonStr: String) {
            mainHandler.post {
                onPingjiaoActionResult(jsonStr)
            }
        }

        @JavascriptInterface
        fun onAcademicProgressJson(jsonStr: String) {
            mainHandler.post {
                onAcademicProgressFetched(jsonStr)
            }
        }

        @JavascriptInterface
        fun onAcademicProgressFail(reason: String) {
            mainHandler.post {
                onAcademicProgressError(reason)
            }
        }

        @JavascriptInterface
        fun onTranscriptPdfUrl(url: String, isA3: Boolean) {
            pendingTranscriptRequest = null
            isTranscriptCapturing = false
            mainHandler.post {
                val ua = _webView?.settings?.userAgentString ?: ""
                downloadPdfWithCookies(url, isA3, ua)
            }
        }

        @JavascriptInterface
        fun onTranscriptPdfBase64(base64Data: String, isA3: Boolean) {
            pendingTranscriptRequest = null
            isTranscriptCapturing = false
            Thread {
                try {
                    val pure = base64Data.substringAfter("base64,", base64Data).trim()
                    val bytes = Base64.decode(pure, Base64.DEFAULT)
                    saveAndNotifyPdfBytes(bytes, isA3)
                } catch (e: Exception) {
                    mainHandler.post {
                        onTranscriptPdfError("成绩单 PDF 解码失败: ${e.message}")
                    }
                }
            }.start()
        }

        @JavascriptInterface
        fun onTranscriptPdfFail(reason: String) {
            pendingTranscriptRequest = null
            isTranscriptCapturing = false
            mainHandler.post {
                onTranscriptPdfError(reason)
            }
        }

        @JavascriptInterface
        fun onEmptyRoomMetaJson(jsonStr: String) {
            mainHandler.post {
                onEmptyRoomMetaFetched(jsonStr)
            }
        }

        @JavascriptInterface
        fun onEmptyRoomBuildingsJson(jsonStr: String) {
            mainHandler.post {
                onEmptyRoomBuildingsUpdated(jsonStr)
            }
        }

        @JavascriptInterface
        fun onEmptyClassroomsJson(jsonStr: String) {
            mainHandler.post {
                onEmptyClassroomsFetched(jsonStr)
            }
        }

        @JavascriptInterface
        fun onEmptyClassroomsFail(reason: String) {
            mainHandler.post {
                onEmptyClassroomsError(reason)
            }
        }

        @JavascriptInterface
        fun onLoginInjectStatus(status: String, detail: String, isBackgroundAuto: Boolean) {
            mainHandler.post {
                onLoginInjectResult(status, detail, isBackgroundAuto)
            }
        }
    }

    fun loadUrl(url: String) {
        getOrCreateWebView().loadUrl(url)
    }

    fun loadPortal(route: NetworkRoute) {
        autoJumpedFromEhall = false
        autoJumpedFromAtrust = false
        didCompleteAtrustCasLogin = false
        http401RetryCount = 0
        isHandlingHttp401SelfHeal = false
        cancelPendingSpaLoginConfirm()
        val entryUrl = if (route == NetworkRoute.CAMPUS_EHALL) {
            LoginUrlHelper.buildCleanEhallServiceLoginUrl(route.ehallOrigin, dynamicJwAppId)
        } else {
            route.portalUrl
        }
        recordDiagnosticTrace("LOAD_PORTAL", entryUrl)
        getOrCreateWebView().loadUrl(entryUrl)
    }

    /**
     * Clears WebView cookies, WebStorage, cache, history, and runtime session markers
     * so manual logout completely ends the active CAS / aTrust / Zhengfang session.
     */
    fun logoutAndClearSession(onDone: () -> Unit = {}) {
        detectedAtrustOrigin = null
        detectedEhallOrigin = null
        detectedJwglxtBase = null
        currentLoadedUrl = ""
        autoJumpedFromEhall = false
        autoJumpedFromAtrust = false
        didCompleteAtrustCasLogin = false
        http401RetryCount = 0
        isHandlingHttp401SelfHeal = false
        cancelPendingSpaLoginConfirm()
        pendingScheduleRequest = null
        pendingGradesRequest = false
        gradesDomFallbackTriggered = false
        pendingAcademicProgress = false
        pendingTranscriptRequest = null
        isTranscriptCapturing = false
        pendingEmptyRoomMeta = false
        pendingEmptyRoomQuery = null
        pendingCampusChange = null

        mainHandler.post {
            try {
                _webView?.apply {
                    stopLoading()
                    clearCache(true)
                    clearHistory()
                    clearFormData()
                    loadUrl("about:blank")
                }
            } catch (_: Exception) {
            }
            try {
                WebStorage.getInstance().deleteAllData()
            } catch (_: Exception) {
            }
            try {
                val cm = CookieManager.getInstance()
                cm.removeAllCookies {
                    try {
                        cm.flush()
                    } catch (_: Exception) {
                    }
                    onDone()
                }
            } catch (_: Exception) {
                onDone()
            }
        }
    }

    fun enterJwglxtViaSso(route: NetworkRoute) {
        val base = detectedJwglxtBase
        val ehall = detectedEhallOrigin ?: route.ehallOrigin
        when {
            !detectedEhallOrigin.isNullOrBlank() -> {
                loadUrl("$ehall/appShow?appId=$dynamicJwAppId")
            }
            !base.isNullOrBlank() -> {
                loadUrl("$base/xtgl/index_initMenu.html")
            }
            route == NetworkRoute.ATRUST_WEBVPN -> {
                val target = if (didCompleteAtrustCasLogin) {
                    LoginUrlHelper.ATRUST_FAST_SSO_URL
                } else {
                    LoginUrlHelper.buildCleanEhallServiceLoginUrl(route.ehallOrigin, dynamicJwAppId)
                }
                loadUrl(target)
            }
            else -> {
                loadUrl(LoginUrlHelper.buildCleanEhallServiceLoginUrl(ehall, dynamicJwAppId))
            }
        }
    }

    fun loadSsoApp(route: NetworkRoute, appId: String, hashSuffix: String = "") {
        val resolvedId = when (appId) {
            APP_ID_JWGLXT -> dynamicJwAppId
            APP_ID_SCHEDULE -> dynamicScheduleAppId
            APP_ID_GRADES -> dynamicGradesAppId
            APP_ID_GRABBER -> dynamicGrabberAppId
            else -> appId
        }
        val base = detectedJwglxtBase
        if (!base.isNullOrBlank()) {
            when {
                hashSuffix.contains("pingjiao") -> {
                    loadUrl("$base/xspjgl/xspj_cxXspjIndex.html?doType=details&gnmkdm=N401605&layout=default")
                    return
                }
                appId == APP_ID_SCHEDULE -> {
                    loadUrl("$base/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N253508&layout=default")
                    return
                }
                appId == APP_ID_GRADES -> {
                    loadUrl("$base/cjcx/cjcx_cxDgXscj.html?gnmkdm=N305005&layout=default")
                    return
                }
                appId == APP_ID_GRABBER -> {
                    loadUrl("$base/xsxk/zzxkyzb_cxZzxkYzbIndex.html?gnmkdm=N253512&layout=default")
                    return
                }
                appId == APP_ID_JWGLXT -> {
                    loadUrl("$base/xtgl/index_initMenu.html")
                    return
                }
            }
        }
        val origin = detectedEhallOrigin ?: route.ehallOrigin
        if (hashSuffix.isEmpty() && detectedEhallOrigin.isNullOrBlank()) {
            loadUrl(LoginUrlHelper.buildCleanEhallServiceLoginUrl(origin, resolvedId))
        } else {
            loadUrl("$origin/appShow?appId=$resolvedId$hashSuffix")
        }
    }

    fun openGrabberPage(route: NetworkRoute): Boolean {
        val base = detectedJwglxtBase
        if (!base.isNullOrBlank()) {
            loadUrl("$base/xsxk/zzxkyzb_cxZzxkYzbIndex.html?gnmkdm=N253512&layout=default")
            return true
        }
        loadSsoApp(route, APP_ID_GRABBER)
        return false
    }

    fun openPingjiaoPage(route: NetworkRoute): Boolean {
        val base = detectedJwglxtBase
        if (!base.isNullOrBlank()) {
            loadUrl("$base/xspjgl/xspj_cxXspjIndex.html?doType=details&gnmkdm=N401605&layout=default")
            return true
        }
        loadSsoApp(route, APP_ID_JWGLXT, "#ecut_target=pingjiao")
        return false
    }

    /**
     * Fetches schedule JSON for [year] & [term] from the real authenticated `jwglxt` origin.
     * If WebView is currently on another host (e.g. ehall), navigates to jwglxt first and runs automatically.
     */
    fun fetchScheduleFromJwglxt(year: Int, term: Int, allowAutoDetect: Boolean = false): Boolean {
        val base = detectedJwglxtBase ?: return false
        val wv = getOrCreateWebView()
        val curOrigin = extractOrigin(currentLoadedUrl)
        val targetOrigin = extractOrigin(base)

        if (curOrigin == null || curOrigin != targetOrigin) {
            pendingScheduleRequest = year to term
            wv.loadUrl("$base/xtgl/index_initMenu.html")
            return true
        }
        executeSameOriginScheduleFetch(year, term, base, allowAutoDetect)
        return true
    }

    private fun executeSameOriginScheduleFetch(year: Int, term: Int, base: String, allowAutoDetect: Boolean) {
        val xqm = if (term == 1) "3" else "12"
        val apiUrl = "$base/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N253508"
        val indexUrl = "$base/kbcx/xskbcx_cxXskbcxIndex.html?gnmkdm=N253508&layout=default"
        val js = """
            (function() {
                function postKb(yr, xqmVal) {
                    return fetch('$apiUrl', {
                        method: 'POST',
                        credentials: 'include',
                        headers: {
                            'accept': 'application/json, text/javascript, */*; q=0.01',
                            'content-type': 'application/x-www-form-urlencoded;charset=UTF-8',
                            'x-requested-with': 'XMLHttpRequest'
                        },
                        body: 'xnm=' + yr + '&xqm=' + xqmVal + '&kzlx=ck&xsdm='
                    }).then(function(res) {
                        if (res.status === 901 || res.status === 401 || res.status === 403) {
                            throw new Error('登录状态已失效 (HTTP ' + res.status + ')，请重新登录');
                        }
                        return res.text();
                    });
                }

                try {
                    postKb($year, '$xqm').then(function(txt) {
                        var trimmed = (txt || '').trim();
                        if (!trimmed || trimmed.charAt(0) !== '{') {
                            window.EcutAndroidBridge.onScheduleFetchError('教务会话未就绪或已过期，请点击「登录」重新进入教务系统');
                            return;
                        }
                        var obj = null;
                        try { obj = JSON.parse(trimmed); } catch (e) {}
                        var hasKb = obj && Array.isArray(obj.kbList) && obj.kbList.length > 0;
                        if (hasKb || !$allowAutoDetect) {
                            window.EcutAndroidBridge.onScheduleJson(trimmed, $year, $term);
                            return;
                        }
                        // Fallback: ask Zhengfang schedule page for its default active semester
                        fetch('$indexUrl', { credentials: 'include' }).then(function(r) {
                            return r.text();
                        }).then(function(html) {
                            var doc = new DOMParser().parseFromString(html, 'text/html');
                            var xnmSel = doc.querySelector('#xnm');
                            var xqmSel = doc.querySelector('#xqm');
                            var realY = xnmSel ? parseInt(xnmSel.value, 10) : NaN;
                            var realXqm = xqmSel ? String(xqmSel.value || '') : '';
                            var realTerm = realXqm === '12' ? 2 : 1;
                            if (!isNaN(realY) && (realXqm === '3' || realXqm === '12') && (realY !== $year || realXqm !== '$xqm')) {
                                return postKb(realY, realXqm).then(function(txt2) {
                                    var t2 = (txt2 || '').trim();
                                    if (t2 && t2.charAt(0) === '{') {
                                        window.EcutAndroidBridge.onScheduleJson(t2, realY, realTerm);
                                    } else {
                                        window.EcutAndroidBridge.onScheduleJson(trimmed, $year, $term);
                                    }
                                });
                            }
                            window.EcutAndroidBridge.onScheduleJson(trimmed, $year, $term);
                        }).catch(function() {
                            window.EcutAndroidBridge.onScheduleJson(trimmed, $year, $term);
                        });
                    }).catch(function(err) {
                        window.EcutAndroidBridge.onScheduleFetchError('拉取课表失败: ' + (err && err.message ? err.message : '网络异常'));
                    });
                } catch (e) {
                    window.EcutAndroidBridge.onScheduleFetchError('拉取课表异常: ' + e.message);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Fetches ALL semesters' grades via direct AJAX POST (trying both Zhengfang grade endpoints),
     * falling back automatically to loading the grade query page and reading `#tabGrid` DOM rows.
     */
    fun fetchAllGradesFromJwglxt(): Boolean {
        val base = detectedJwglxtBase ?: return false
        gradesDomFallbackTriggered = false
        val wv = getOrCreateWebView()
        val curOrigin = extractOrigin(currentLoadedUrl)
        val targetOrigin = extractOrigin(base)

        if (curOrigin == null || curOrigin != targetOrigin) {
            pendingGradesRequest = true
            wv.loadUrl("$base/xtgl/index_initMenu.html")
            return true
        }
        executeSameOriginGradesFetch(base)
        return true
    }

    private fun executeSameOriginGradesFetch(base: String) {
        val url1 = "$base/cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005"
        val url2 = "$base/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005"
        val js = """
            (function() {
                var bodyStr = 'xnm=&xqm=&_search=false&nd=' + Date.now() + '&queryModel.showCount=5000&queryModel.currentPage=1&queryModel.sortName=&queryModel.sortOrder=asc&time=0';
                function postGrade(u) {
                    return fetch(u, {
                        method: 'POST',
                        credentials: 'include',
                        headers: {
                            'accept': 'application/json, text/javascript, */*; q=0.01',
                            'content-type': 'application/x-www-form-urlencoded;charset=UTF-8',
                            'x-requested-with': 'XMLHttpRequest'
                        },
                        body: bodyStr
                    }).then(function(res) {
                        if (!res.ok) return null;
                        return res.text();
                    }).then(function(txt) {
                        var t = (txt || '').trim();
                        if (!t || t.charAt(0) !== '{') return null;
                        try {
                            var obj = JSON.parse(t);
                            var arr = obj.items || obj.rows || obj.datas || [];
                            if (Array.isArray(arr) && arr.length > 0) return t;
                        } catch (e) {}
                        return null;
                    }).catch(function() { return null; });
                }
                postGrade('$url1').then(function(r1) {
                    if (r1) {
                        window.EcutAndroidBridge.onGradesJson(r1);
                        return;
                    }
                    return postGrade('$url2').then(function(r2) {
                        if (r2) {
                            window.EcutAndroidBridge.onGradesJson(r2);
                        } else {
                            window.EcutAndroidBridge.onGradesNeedDomFallback('接口无数据');
                        }
                    });
                });
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * When on `/cjcx/` page, clears `#xnm` and `#xqm` to query ALL semesters, sets jqGrid `rowNum=5000`,
     * clicks `#search_go`, and extracts every row from `#tabGrid`.
     */
    private fun injectDomGradesAutoTriggerAndScan() {
        val js = """
            (function() {
                try {
                    var xnm = document.getElementById('xnm');
                    var xqm = document.getElementById('xqm');
                    if (xnm) { xnm.value = ''; xnm.dispatchEvent(new Event('change', { bubbles: true })); }
                    if (xqm) { xqm.value = ''; xqm.dispatchEvent(new Event('change', { bubbles: true })); }
                    if (window.jQuery && window.jQuery('#tabGrid').length) {
                        try { window.jQuery('#tabGrid').jqGrid('setGridParam', { rowNum: 5000 }); } catch(e) {}
                    }
                    var btn = document.getElementById('search_go');
                    if (btn) btn.click();

                    var tries = 0;
                    function scanGrid() {
                        tries++;
                        var rows = document.querySelectorAll('#tabGrid tr.jqgrow, #tabGrid tr[id]');
                        if (rows && rows.length > 0) {
                            var getCell = function(row, f) {
                                var c = row.querySelector('td[aria-describedby="tabGrid_' + f + '"]');
                                return c ? c.textContent.trim() : '';
                            };
                            var items = [];
                            for (var i = 0; i < rows.length; i++) {
                                var r = rows[i];
                                var kcmc = getCell(r, 'kcmc');
                                if (!kcmc) continue;
                                items.push({
                                    kcmc: kcmc,
                                    cjsfzf: getCell(r, 'cjsfzf'),
                                    xnm: getCell(r, 'xnm'),
                                    xqm: getCell(r, 'xqm'),
                                    xnmmc: getCell(r, 'xnmmc'),
                                    xqmmc: getCell(r, 'xqmmc'),
                                    xf: getCell(r, 'xf'),
                                    jd: getCell(r, 'jd'),
                                    xfjd: getCell(r, 'xfjd'),
                                    bfzcj: getCell(r, 'bfzcj'),
                                    cj: getCell(r, 'cj'),
                                    kcxzmc: getCell(r, 'kcxzmc'),
                                    kch: getCell(r, 'kch'),
                                    khfsmc: getCell(r, 'khfsmc'),
                                    xm: getCell(r, 'xm')
                                });
                            }
                            if (items.length > 0) {
                                window.EcutAndroidBridge.onGradesJson(JSON.stringify({ items: items }));
                                return;
                            }
                        }
                        if (tries < 15) {
                            setTimeout(scanGrid, 500);
                        } else {
                            window.EcutAndroidBridge.onGradesFetchError('成绩页未检测到成绩记录');
                        }
                    }
                    setTimeout(scanGrid, 700);
                } catch (e) {
                    window.EcutAndroidBridge.onGradesFetchError('成绩页解析异常: ' + e.message);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Real Zhengfang V-9.0 AJAX Course Grabber polling step (runs ONLY when on `/xsxk/`).
     * Resolves `do_jxb_id` via `PartDisplay` + `cxJxbWithKchZzxkYzb` and submits directly via `xkBcZyZzxkYzb`.
     */
    fun executeApiGrabStep(targetsJson: String, clearGradeFilter: Boolean) {
        val js = CourseSelectionJsScripts.buildApiGrabStepJs(
            targetsJson = targetsJson,
            clearGradeFilter = clearGradeFilter
        )
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Fetches evaluation list (`xspj_cxXspjIndex.html?doType=query&gnmkdm=N401605`) and stats
     * (`xspj_cxXspjqk.html?gnmkdm=N401605`) directly via same-origin AJAX with `gnmkdm=N401605`
     * in both URL query and POST body.
     */
    fun fetchPingjiaoListAjax(baseOverride: String? = null): Boolean {
        val base = (baseOverride ?: detectedJwglxtBase)?.trimEnd('/') ?: return false
        val js = PingjiaoJsScripts.buildFetchListAndStatsJs(base)
        getOrCreateWebView().evaluateJavascript(js, null)
        return true
    }

    /**
     * Loads the real questionnaire form (`xspj_cxXspjDisplay.html?gnmkdm=N401605`) via AJAX.
     */
    fun fetchPingjiaoFormAjax(item: PingjiaoCourseItem): Boolean {
        val base = detectedJwglxtBase?.trimEnd('/') ?: return false
        val js = PingjiaoJsScripts.buildFetchFormDisplayJs(base, item)
        getOrCreateWebView().evaluateJavascript(js, null)
        return true
    }

    /**
     * Saves (`tjzt=0`) or submits (`tjzt=1`) an evaluation form via `xspj_bcXspj.html` / `xspj_tjXspj.html`
     * carrying `gnmkdm=N401605` in both URL query and POST body.
     */
    fun submitPingjiaoFormAjax(
        item: PingjiaoCourseItem,
        form: PingjiaoFormDetail,
        isFinalSubmit: Boolean
    ): Boolean {
        val base = detectedJwglxtBase?.trimEnd('/') ?: return false
        val js = PingjiaoJsScripts.buildSubmitOrSaveJs(base, item, form, isFinalSubmit)
        getOrCreateWebView().evaluateJavascript(js, null)
        return true
    }

    /**
     * Extracts real evaluation courses from `#tempGrid` on Zhengfang's `/xspjgl/` page (DOM fallback).
     */
    fun injectPingjiaoListExtractor() {
        val js = """
            (function() {
                try {
                    if (window.jQuery && window.jQuery('#tempGrid').length) {
                        try {
                            var curRowNum = window.jQuery('#tempGrid').jqGrid('getGridParam', 'rowNum');
                            if (curRowNum && curRowNum < 500) {
                                window.jQuery('#tempGrid').jqGrid('setGridParam', { rowNum: 500 }).trigger('reloadGrid');
                            }
                        } catch (e) {}
                    }
                    var tries = 0;
                    function readGrid() {
                        tries++;
                        var rows = document.querySelectorAll('#tempGrid tr.jqgrow, #tempGrid tr[id]');
                        if (rows && rows.length > 0) {
                            var list = [];
                            for (var i = 0; i < rows.length; i++) {
                                var r = rows[i];
                                var id = r.getAttribute('id') || ('row_' + i);
                                var getC = function(name) {
                                    var td = r.querySelector('td[aria-describedby="tempGrid_' + name + '"]');
                                    return td ? td.textContent.trim() : '';
                                };
                                var kcmc = getC('kcmc') || getC('kch');
                                if (!kcmc) {
                                    var tds = r.querySelectorAll('td');
                                    if (tds.length >= 4) {
                                        kcmc = (tds[2].textContent || '').trim();
                                    }
                                }
                                if (!kcmc) continue;
                                var teacher = getC('jzgmc') || getC('xm') || getC('jsxm') || '';
                                var status = getC('tjztmc') || getC('pjzt') || '';
                                if (!status) {
                                    var txt = r.textContent || '';
                                    if (txt.indexOf('已提交') >= 0) status = '已提交';
                                    else if (txt.indexOf('已评') >= 0) status = '已评';
                                    else if (txt.indexOf('保存') >= 0) status = '未提交';
                                    else status = '未评';
                                }
                                var category = getC('pjlxmc') || getC('kcxzmc') || '学生教学评价';
                                list.push({
                                    id: id,
                                    courseName: kcmc,
                                    teacherName: teacher || '授课教师',
                                    category: category,
                                    status: status,
                                    questionCount: 0
                                });
                            }
                            if (list.length > 0) {
                                window.EcutAndroidBridge.onPingjiaoListJson(JSON.stringify(list));
                                return;
                            }
                        }
                        if (tries < 12) {
                            setTimeout(readGrid, 500);
                        } else {
                            window.EcutAndroidBridge.onPingjiaoResult('当前教务评教列表为空，可能尚未到评教时间', 0);
                        }
                    }
                    setTimeout(readGrid, 600);
                } catch (e) {
                    window.EcutAndroidBridge.onPingjiaoResult('读取评教列表异常: ' + e.message, 0);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    fun selectPingjiaoRowInWeb(rowId: String) {
        val safeId = JSONObject.quote(rowId)
        val js = """
            (function() {
                try {
                    var row = document.getElementById($safeId);
                    if (row) {
                        row.click();
                        window.EcutAndroidBridge.onPingjiaoResult('已选中教务评教项，正在加载评价问卷…', -1);
                    }
                } catch (e) {}
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    fun executeDomPingjiaoFill(mixMode: Boolean, onlyText: Boolean, praiseText: String) {
        val escapedPraise = JSONObject.quote(praiseText)
        val js = """
            (function() {
                try {
                    var filledRadios = 0;
                    if (!$onlyText) {
                        var radios = document.querySelectorAll('input.radio-pjf, input[type="radio"]');
                        var groups = {};
                        var order = [];
                        for (var i = 0; i < radios.length; i++) {
                            var n = radios[i].name || ('g_' + i);
                            if (!groups[n]) { groups[n] = []; order.push(n); }
                            groups[n].push(radios[i]);
                        }
                        var pick = $mixMode && order.length > 0 ? Math.floor(Math.random() * order.length) : -1;
                        for (var g = 0; g < order.length; g++) {
                            var opts = groups[order[g]];
                            var idx = ($mixMode && g === pick) ? 1 : 0;
                            var el = opts[Math.min(idx, opts.length - 1)];
                            if (el && !el.checked) el.click();
                            filledRadios++;
                        }
                    }
                    var tas = document.querySelectorAll('textarea');
                    var filledTas = 0;
                    for (var t = 0; t < tas.length; t++) {
                        var ta = tas[t];
                        if (ta.disabled || ta.readOnly) continue;
                        ta.value = $escapedPraise;
                        ta.dispatchEvent(new Event('input', { bubbles: true }));
                        ta.dispatchEvent(new Event('change', { bubbles: true }));
                        filledTas++;
                    }
                    if (filledRadios > 0 || filledTas > 0) {
                        window.scrollTo({ top: document.body.scrollHeight, behavior: 'smooth' });
                        window.EcutAndroidBridge.onPingjiaoResult('已真实填入 ' + filledRadios + ' 道评价题 · ' + filledTas + ' 处评语，可点击保存或打开页面提交', filledRadios + filledTas);
                    } else {
                        window.EcutAndroidBridge.onPingjiaoResult('当前页未检测到可填写的评教题目，请先拉取列表并点选一门课程', 0);
                    }
                } catch (e) {
                    window.EcutAndroidBridge.onPingjiaoResult('评教填充异常: ' + e.message, 0);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    fun clickPingjiaoSaveOrSubmit(isFinalSubmit: Boolean) {
        val selector = if (isFinalSubmit) "#btn_xspj_tj" else "#btn_xspj_bc"
        val label = if (isFinalSubmit) "提交" else "保存"
        val js = """
            (function() {
                try {
                    var btn = document.querySelector('$selector');
                    if (btn) {
                        btn.click();
                        setTimeout(function() {
                            var ok = document.querySelector('#btn_ok, button[data-bb-handler="ok"]');
                            if (ok) ok.click();
                        }, 450);
                        window.EcutAndroidBridge.onPingjiaoResult('已点击教务评教「$label」按钮', 1);
                    } else {
                        window.EcutAndroidBridge.onPingjiaoResult('未找到「$label」按钮，请先打开评教页面并选中课程', 0);
                    }
                } catch (e) {
                    window.EcutAndroidBridge.onPingjiaoResult('操作异常: ' + e.message, 0);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Enables Android Autofill / Password Manager hints on CAS / aTrust / Zhengfang login pages
     * by replacing restrictive `autocomplete="off"` attributes with standard username/password hints.
     */
    private fun injectAutofillUnblocker(view: WebView?) {
        val js = """
            (function() {
                try {
                    var forms = document.querySelectorAll('form');
                    for (var f = 0; f < forms.length; f++) {
                        forms[f].setAttribute('autocomplete', 'on');
                    }
                    var inputs = document.querySelectorAll('input');
                    for (var i = 0; i < inputs.length; i++) {
                        var el = inputs[i];
                        var t = (el.type || '').toLowerCase();
                        var n = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '')).toLowerCase();
                        if (t === 'password') {
                            el.setAttribute('autocomplete', 'current-password');
                        } else if ((t === 'text' || t === 'email' || t === 'tel') &&
                            (n.indexOf('user') >= 0 || n.indexOf('account') >= 0 || n.indexOf('yhm') >= 0 ||
                             n.indexOf('学号') >= 0 || n.indexOf('账号') >= 0 || n.indexOf('工号') >= 0)) {
                            el.setAttribute('autocomplete', 'username');
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }

    /**
     * Safely fills credentials from the encrypted local vault / native Autofill bar into
     * ECUT CAS (`#casLoginForm`), Sangfor aTrust SPA, or Zhengfang login forms.
     *
     * Fixes ECUT CAS submit issues:
     * 1. Activates `div[tabid="01"]` (`#accountLogin`) so `#casLoginForm` is visible.
     * 2. Scopes queries strictly to `#casLoginForm` (avoiding duplicate `#username` in `#casDynamicLoginForm`).
     * 3. Uses real ancestor visibility checks so hidden `#hidenCaptchaDiv #captchaResponse` and
     *    `tabid="02"` `#dynamicCodeCaptchaResponse` are NEVER misdetected as active captchas.
     * 4. Clicks `#casLoginForm button[type="submit"].auth_login_btn` so `login-wisedu_v1.0.js` runs
     *    AES encryption (`#password` -> `#passwordEncrypt`), with safe fallback if handler didn't fire.
     */
    fun injectCredentialsToLoginPage(
        username: String,
        password: String,
        autoSubmit: Boolean = false,
        isBackgroundAuto: Boolean = false
    ) {
        val qUser = JSONObject.quote(username)
        val qPass = JSONObject.quote(password)
        val js = """
            (function() {
                var AUTO_SUBMIT = $autoSubmit;
                var IS_BG_AUTO = $isBackgroundAuto;
                var USER_VAL = $qUser;
                var PASS_VAL = $qPass;
                var reported = false;

                function report(status, detail) {
                    if (reported) return;
                    reported = true;
                    try {
                        window.EcutAndroidBridge.onLoginInjectStatus(status, detail || '', IS_BG_AUTO);
                    } catch (e) {}
                }

                function isReallyVisible(el) {
                    if (!el) return false;
                    if (el.type && el.type.toLowerCase() === 'hidden') return false;
                    // Check computed style on el and every ancestor so hidden containers (#hidenCaptchaDiv, tabid="02")
                    // return false while still working reliably inside an INVISIBLE background WebView.
                    var cur = el;
                    while (cur && cur.nodeType === 1) {
                        var st = window.getComputedStyle(cur);
                        if (!st || st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity) === 0) {
                            return false;
                        }
                        cur = cur.parentElement;
                    }
                    return true;
                }

                function setVal(el, val) {
                    if (!el) return false;
                    try { el.focus(); } catch (e) {}
                    try {
                        var desc = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                        if (desc && desc.set) desc.set.call(el, val);
                        else el.value = val;
                    } catch (e) {
                        el.value = val;
                    }
                    if (window.jQuery) {
                        try { window.jQuery(el).val(val); } catch (e) {}
                    }
                    try { el.dispatchEvent(new Event('input', { bubbles: true })); } catch (e) {}
                    try { el.dispatchEvent(new Event('change', { bubbles: true })); } catch (e) {}
                    try { el.dispatchEvent(new Event('blur', { bubbles: true })); } catch (e) {}
                    return true;
                }

                function findVisibleServerError(root) {
                    var selectors = '#msg, .auth_error, .el-message--error, .el-form-item__error, .login-error, .error-msg, #tips';
                    var nodes = (root || document).querySelectorAll(selectors);
                    for (var i = 0; i < nodes.length; i++) {
                        var n = nodes[i];
                        if (!isReallyVisible(n)) continue;
                        var txt = (n.textContent || '').replace(/\s+/g, ' ').trim();
                        if (!txt) continue;
                        if (txt.indexOf('误') >= 0 || txt.indexOf('错') >= 0 || txt.indexOf('锁') >= 0 ||
                            txt.indexOf('冻') >= 0 || txt.indexOf('验证') >= 0 || txt.indexOf('失败') >= 0 ||
                            txt.indexOf('失效') >= 0 || txt.indexOf('不存在') >= 0) {
                            return txt;
                        }
                    }
                    return '';
                }

                function handleEcutCasForm(casForm) {
                    // 1. Ensure tabid="01" (账号登录) is active & visible
                    var tab01 = (casForm.closest && casForm.closest('.auth_tab_content_item')) || document.querySelector('div[tabid="01"]');
                    var accLi = document.getElementById('accountLogin');
                    if (tab01 && !isReallyVisible(tab01)) {
                        try {
                            if (typeof window.selectLi === 'function' && window.jQuery && accLi) {
                                window.selectLi(window.jQuery(accLi));
                            } else if (accLi) {
                                accLi.click();
                            }
                        } catch (e) {}
                        var allTabs = document.querySelectorAll('.auth_tab_content_item');
                        for (var t = 0; t < allTabs.length; t++) {
                            allTabs[t].style.display = (allTabs[t] === tab01) ? 'block' : 'none';
                        }
                    }

                    // 2. If running silent background auto-login, abort immediately if CAS already shows an auth error
                    if (IS_BG_AUTO) {
                        var preErr = findVisibleServerError(casForm) || findVisibleServerError(document);
                        if (preErr) {
                            report('error', '统一认证提示：' + preErr);
                            return;
                        }
                    }

                    // 3. Strictly scope inputs to #casLoginForm (avoids duplicate #username in tab 02)
                    var uEl = casForm.querySelector('#username, input[name="username"]');
                    var pEl = casForm.querySelector('#password, input[type="password"]');
                    var okU = setVal(uEl, USER_VAL);
                    var okP = setVal(pEl, PASS_VAL);

                    // 4. Enable "一周内免登录" (#rememberMe) for smoother persistence
                    var rem = casForm.querySelector('#rememberMe');
                    if (rem && !rem.checked) {
                        try {
                            if (window.jQuery && typeof window.jQuery(rem).iCheck === 'function') {
                                window.jQuery(rem).iCheck('check');
                            } else {
                                rem.checked = true;
                                rem.dispatchEvent(new Event('change', { bubbles: true }));
                            }
                        } catch (e) {
                            rem.checked = true;
                        }
                    }

                    if (!AUTO_SUBMIT) {
                        report('filled', okU && okP ? '已填入账号与密码，请点击登录' : '未能完整填入账号密码');
                        return;
                    }
                    if (!okU || !okP) {
                        report('no_form', '未定位到账号密码输入框');
                        return;
                    }

                    // 5. Wait briefly after username blur so CAS checkNeedCaptcha AJAX can populate #cpatchaDiv if needed
                    setTimeout(function() {
                        var capInputs = casForm.querySelectorAll('#cpatchaDiv input[type="text"], #cpatchaDiv input[name="captchaResponse"], input[name="captchaResponse"]');
                        for (var c = 0; c < capInputs.length; c++) {
                            var ci = capInputs[c];
                            if (isReallyVisible(ci) && !(ci.value || '').trim()) {
                                try { ci.focus(); } catch (e) {}
                                report('captcha', '统一身份认证需要输入图形验证码，请手动输入后登录');
                                return;
                            }
                        }

                        window.__ecutNavLeaving = false;
                        window.addEventListener('beforeunload', function() {
                            window.__ecutNavLeaving = true;
                        });

                        // Track whether submitBtn.click() actually fired form submission so we NEVER double-POST
                        // single-use CAS lt/execution tickets on slow campus Wi-Fi / aTrust connections.
                        var formSubmitFired = false;
                        var onSubmitProbe = function(ev) {
                            if (!ev.defaultPrevented) {
                                formSubmitFired = true;
                            }
                        };
                        casForm.addEventListener('submit', onSubmitProbe);

                        var submitBtn = casForm.querySelector('button[type="submit"].auth_login_btn') ||
                            casForm.querySelector('button[type="submit"], input[type="submit"], .auth_login_btn');

                        if (submitBtn) {
                            submitBtn.click();
                        } else if (window.jQuery) {
                            window.jQuery(casForm).trigger('submit');
                        } else {
                            casForm.submit();
                        }

                        // 6. Only run fallback if click was genuinely blocked / no-op (never double-submit!)
                        setTimeout(function() {
                            casForm.removeEventListener('submit', onSubmitProbe);
                            var encEl = casForm.querySelector('#passwordEncrypt');
                            if (window.__ecutNavLeaving || formSubmitFired || (encEl && encEl.value && encEl.value.length > 0)) {
                                report('submitted', '已提交统一身份认证登录…');
                                return;
                            }
                            var postCap = casForm.querySelectorAll('#cpatchaDiv input[type="text"], input[name="captchaResponse"]');
                            for (var k = 0; k < postCap.length; k++) {
                                if (isReallyVisible(postCap[k]) && !(postCap[k].value || '').trim()) {
                                    try { postCap[k].focus(); } catch (e) {}
                                    report('captcha', '需要输入图形验证码，请手动输入后登录');
                                    return;
                                }
                            }
                            var postErr = findVisibleServerError(casForm);
                            if (postErr) {
                                report('error', '登录校验提示：' + postErr);
                                return;
                            }
                            // Fallback: populate #passwordEncrypt via page's encryptAES() and submit form once
                            try {
                                var saltEl = casForm.querySelector('#pwdDefaultEncryptSalt') || document.getElementById('pwdDefaultEncryptSalt');
                                var salt = (saltEl && saltEl.value) || window.pwdDefaultEncryptSalt || '';
                                if (encEl && !encEl.value) {
                                    if (typeof window.encryptAES === 'function' && salt) {
                                        encEl.value = window.encryptAES(PASS_VAL, salt);
                                    } else {
                                        encEl.value = PASS_VAL;
                                    }
                                }
                                casForm.submit();
                            } catch (e) {}
                            report('submitted', '已填入账号密码并提交登录…');
                        }, 500);
                    }, 340);
                }

                function handleGenericOrAtrustLogin(attempt) {
                    var casForm = document.getElementById('casLoginForm');
                    if (casForm) {
                        handleEcutCasForm(casForm);
                        return;
                    }

                    var allInputs = Array.prototype.slice.call(document.querySelectorAll('input')).filter(function(el) {
                        return isReallyVisible(el) && !el.disabled && !el.readOnly;
                    });
                    var passEl = allInputs.find(function(el) {
                        return (el.type || '').toLowerCase() === 'password';
                    });

                    // SPA (e.g. Sangfor aTrust Vue/React) may still be mounting after onPageFinished
                    if (!passEl) {
                        if (attempt < 8) {
                            setTimeout(function() { handleGenericOrAtrustLogin(attempt + 1); }, 350);
                        } else {
                            report('no_form', '当前页面未检测到账号密码输入框');
                        }
                        return;
                    }

                    if (IS_BG_AUTO) {
                        var preErr = findVisibleServerError(document);
                        if (preErr) {
                            report('error', '登录页面提示：' + preErr);
                            return;
                        }
                    }

                    var userEl = allInputs.find(function(el) {
                        var t = (el.type || '').toLowerCase();
                        if (t !== 'text' && t !== 'tel' && t !== 'email' && t !== '') return false;
                        var h = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '')).toLowerCase();
                        return h.indexOf('user') >= 0 || h.indexOf('yhm') >= 0 || h.indexOf('account') >= 0 ||
                               h.indexOf('login') >= 0 || h.indexOf('学号') >= 0 || h.indexOf('账号') >= 0 || h.indexOf('工号') >= 0;
                    }) || allInputs.find(function(el) {
                        var t = (el.type || '').toLowerCase();
                        return (t === 'text' || t === 'tel' || t === 'email') && el !== passEl;
                    });

                    var okU = setVal(userEl, USER_VAL);
                    var okP = setVal(passEl, PASS_VAL);

                    // Auto-check agreement checkbox if present on aTrust login page
                    var checkboxes = document.querySelectorAll('input[type="checkbox"]');
                    for (var cb = 0; cb < checkboxes.length; cb++) {
                        var box = checkboxes[cb];
                        if (box.checked) continue;
                        var lblTxt = ((box.parentElement && box.parentElement.textContent) || '').trim();
                        if (lblTxt.indexOf('同意') >= 0 || lblTxt.indexOf('协议') >= 0 || lblTxt.indexOf('记住') >= 0) {
                            try { box.click(); } catch (e) { box.checked = true; }
                        }
                    }

                    if (!AUTO_SUBMIT) {
                        report('filled', okU && okP ? '已填入账号与密码' : '请检查输入框');
                        return;
                    }
                    if (!okU || !okP) {
                        report('no_form', '未能完整填入账号密码');
                        return;
                    }

                    // Only treat REALLY visible empty captcha inputs as blocking
                    var capEl = allInputs.find(function(el) {
                        if (el === userEl || el === passEl) return false;
                        var h = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '')).toLowerCase();
                        return (h.indexOf('captcha') >= 0 || h.indexOf('verify') >= 0 || h.indexOf('yzm') >= 0 ||
                                h.indexOf('验证') >= 0 || h.indexOf('图形') >= 0) && !(el.value || '').trim();
                    });
                    if (capEl) {
                        try { capEl.focus(); } catch (e) {}
                        report('captcha', '检测到图形验证码，请手动输入后登录');
                        return;
                    }

                    setTimeout(function() {
                        var candidates = Array.prototype.slice.call(
                            document.querySelectorAll('#login_submit, #dl, button[type="submit"], input[type="submit"], .auth_login_btn, button.login-btn, .el-button--primary, .ant-btn-primary, button, a.btn, input[type="button"]')
                        ).filter(function(el) {
                            return isReallyVisible(el) && !el.disabled;
                        });
                        var btn = candidates.find(function(el) {
                            var tag = (el.tagName || '').toLowerCase();
                            var t = ((el.textContent || el.value || '').replace(/\s+/g, '')).trim();
                            return t === '登录' || t === '立即登录' || t === '账号登录' || t === 'Login' ||
                                   (tag === 'button' && el.type === 'submit') || el.id === 'dl' || el.id === 'login_submit';
                        }) || candidates[0];

                        if (btn) {
                            btn.click();
                            report('submitted', '已填入账号密码并点击登录…');
                        } else {
                            report('no_form', '已填入账号密码，但未找到可点击的登录按钮');
                        }
                    }, 220);
                }

                try {
                    handleGenericOrAtrustLogin(0);
                } catch (e) {
                    report('error', '自动填充异常: ' + (e && e.message ? e.message : '未知错误'));
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Fetches Zhengfang V-9.0 (`/xsxk/`) round metadata, category tabs, chosen courses, and
     * paged selectable course skeletons via native `fetch` POST calls.
     * Automatically navigates to `/xsxk/` first if the WebView is currently on another page.
     */
    fun fetchCourseSelectionSnapshot(
        route: NetworkRoute,
        keyword: String = "",
        onlyAvailableServerSide: Boolean = false,
        clearGradeFilter: Boolean = false,
        startPage: Int = 1,
        pageSize: Int = 20,
        isAppendPage: Boolean = false,
        forceReloadIndex: Boolean = false
    ) {
        val query = PendingSelectionSnapshotQuery(
            keyword = keyword,
            onlyAvailableServerSide = onlyAvailableServerSide,
            clearGradeFilter = clearGradeFilter,
            startPage = startPage,
            pageSize = pageSize,
            isAppendPage = isAppendPage
        )
        if (forceReloadIndex || !currentLoadedUrl.lowercase().contains("/xsxk/")) {
            pendingSelectionQuery = query
            openGrabberPage(route)
            return
        }
        evaluateSelectionSnapshotJs(query)
    }

    private fun evaluateSelectionSnapshotJs(q: PendingSelectionSnapshotQuery) {
        val js = CourseSelectionJsScripts.buildFetchSnapshotJs(
            keyword = q.keyword,
            onlyAvailableServerSide = q.onlyAvailableServerSide,
            clearGradeFilter = q.clearGradeFilter,
            startPage = q.startPage,
            pageSize = q.pageSize,
            isAppendPage = q.isAppendPage
        )
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Switches the active Zhengfang V-9.0 course category tab by POSTing `zzxkyzb_cxZzxkYzbDisplay.html`
     * and refreshing `#displayBox` hidden control fields before fetching the new tab's courses.
     */
    fun switchSelectionCategoryTab(tab: SelectionTabItem) {
        val js = CourseSelectionJsScripts.buildSwitchTabJs(
            tabIndex = tab.index,
            tabName = tab.name,
            kklxdm = tab.kklxdm,
            xkkzId = tab.xkkzId,
            njdmId = tab.njdmId,
            zyhId = tab.zyhId,
            xkkzXh = tab.xkkzXh
        )
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Lazily loads full teaching class details (`do_jxb_id`, teacher, time, location, capacity, remark)
     * for an expanded course group via `zzxkyzbjk_cxJxbWithKchZzxkYzb.html`.
     */
    fun fetchSelectionCourseDetails(kchId: String, cxbj: String, fxbj: String) {
        val js = CourseSelectionJsScripts.buildFetchCourseDetailsJs(
            kchId = kchId,
            cxbj = cxbj,
            fxbj = fxbj
        )
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Submits a direct course selection request via `zzxkyzb_cxCtKcZyZzxkYzb.html` (conflict check)
     * followed by `zzxkyzbjk_xkBcZyZzxkYzb.html`.
     */
    fun submitDirectCourseSelection(cls: SelectionTeachingClass, skipConflictCheck: Boolean) {
        val kcmcLabel = buildString {
            if (cls.kch.isNotBlank()) append("(").append(cls.kch).append(")")
            append(cls.courseName)
            if (cls.credit.isNotBlank()) append(" - ").append(cls.credit).append(" 学分")
        }
        val js = CourseSelectionJsScripts.buildDirectSelectJs(
            kchId = cls.kchId,
            jxbId = cls.jxbId,
            doJxbId = cls.doJxbId,
            kcmcLabel = kcmcLabel,
            cxbj = cls.cxbj,
            xxkbj = cls.xxkbj,
            kklxdm = cls.kklxdm,
            skipConflictCheck = skipConflictCheck
        )
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    /**
     * Submits a direct course drop via `zzxkyzb_tuikBcZzxkYzb.html` (automatically resolving child
     * `do_jxb_id`s via `zzxkyzb_cxZkcZzxkYzb.html` when `jxbzls > 1`).
     */
    fun submitDirectCourseDrop(
        kchId: String,
        jxbId: String,
        doJxbId: String,
        jxbzls: Int,
        xkkzId: String,
        kklxdm: String
    ) {
        val js = CourseSelectionJsScripts.buildDirectDropJs(
            kchId = kchId,
            jxbId = jxbId,
            doJxbId = doJxbId,
            jxbzls = jxbzls,
            xkkzId = xkkzId,
            kklxdm = kklxdm
        )
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    fun buildTargetsJson(targets: List<com.example.data.local.GrabTargetEntity>): String {
        val arr = JSONArray()
        for (t in targets) {
            val obj = JSONObject()
            obj.put("code", t.code)
            obj.put("priority", t.priority)
            obj.put("replaceCode", t.replaceCode)
            obj.put("timeFilters", JSONArray(t.timeFilters))
            obj.put("teacherFilters", JSONArray(t.teacherFilters))
            arr.put(obj)
        }
        return arr.toString()
    }

    // =========================================================================
    // 1. Academic Progress (正方学业情况查询 N105515)
    // =========================================================================

    fun fetchAcademicProgress(): Boolean {
        val base = detectedJwglxtBase ?: return false
        pendingAcademicProgress = true
        val url = "$base/xsxy/xsxyqk_cxXsxyqkIndex.html?gnmkdm=N105515&layout=default"
        if (currentLoadedUrl.lowercase().contains("/xsxy/xsxyqk")) {
            pendingAcademicProgress = false
            injectAcademicProgressScraper()
        } else {
            loadUrl(url)
        }
        return true
    }

    private fun injectAcademicProgressScraper() {
        val js = """
            (function() {
                try {
                    var tries = 0;
                    var lastRowCount = -1;
                    var stableTicks = 0;
                    var clickedMore = false;
                    var triggeredLoadKc = false;

                    function parseIntFrom(str, regex) {
                        var m = str.match(regex);
                        return m ? parseInt(m[1], 10) : -1;
                    }

                    function getNodeId(p, idx) {
                        var titleDiv = p.closest ? p.closest('.title, [xfyqjd_id]') : p.parentElement;
                        var id = (titleDiv && titleDiv.getAttribute('xfyqjd_id')) || p.getAttribute('xfyqjd_id') || '';
                        if (!id && p.id && p.id.charAt(0) === 'p' && p.id.length > 2) {
                            id = p.id.substring(1);
                        }
                        return id || ('node_' + idx);
                    }

                    function getParentId(p) {
                        var li = p.closest ? p.closest('li') : null;
                        return (li && li.getAttribute('fxfyqjd_id')) || p.getAttribute('fxfyqjd_id') || '';
                    }

                    function countLoadedCourseRows() {
                        var tbodies = document.querySelectorAll('tbody[id^="tbody"]');
                        var total = 0;
                        for (var i = 0; i < tbodies.length; i++) {
                            total += tbodies[i].querySelectorAll('tr').length;
                        }
                        return total;
                    }

                    function parseStatusFromRow(tr, statusTd, scoreStr, cjxnStr) {
                        var iconHtml = (statusTd ? (statusTd.innerHTML || '') : '') + ' ' + (tr.className || '');
                        var iconTitle = '';
                        if (statusTd) {
                            var titled = statusTd.querySelector('[title]');
                            if (titled) iconTitle = titled.getAttribute('title') || '';
                            iconTitle += ' ' + (statusTd.getAttribute('title') || '') + ' ' + (statusTd.textContent || '');
                        }
                        var combined = (iconHtml + ' ' + iconTitle).trim();
                        if (combined.indexOf('tjxk4') >= 0 || combined.indexOf('已修') >= 0 || combined.indexOf('修读通过') >= 0 || (combined.indexOf('通过') >= 0 && combined.indexOf('未通过') < 0)) {
                            return 'PASSED';
                        }
                        if (combined.indexOf('tjxk1') >= 0 || combined.indexOf('在修') >= 0 || combined.indexOf('在读') >= 0 || combined.indexOf('已选') >= 0) {
                            return 'IN_PROGRESS';
                        }
                        if (combined.indexOf('tjxk2') >= 0 || combined.indexOf('未过') >= 0 || combined.indexOf('未通过') >= 0 || combined.indexOf('不及格') >= 0) {
                            return 'FAILED';
                        }
                        if (combined.indexOf('tjxk5') >= 0 || combined.indexOf('替代') >= 0 || combined.indexOf('替换') >= 0) {
                            return 'REPLACED';
                        }
                        if (combined.indexOf('tjxk3') >= 0 || combined.indexOf('未修') >= 0) {
                            return 'UNTAKEN';
                        }
                        // Fallback inference from real grade/year columns
                        var sc = (scoreStr || '').trim();
                        if (sc) {
                            var num = parseFloat(sc);
                            if (!isNaN(num)) return num >= 60 ? 'PASSED' : 'FAILED';
                            if (sc.indexOf('不及格') >= 0 || sc.indexOf('不合格') >= 0 || sc.indexOf('不通过') >= 0) return 'FAILED';
                            if (sc.indexOf('优') >= 0 || sc.indexOf('良') >= 0 || sc.indexOf('中') >= 0 || sc.indexOf('及格') >= 0 || sc.indexOf('合格') >= 0 || sc.indexOf('通过') >= 0) return 'PASSED';
                        }
                        if (cjxnStr && cjxnStr.trim().length >= 4) {
                            return 'IN_PROGRESS';
                        }
                        return 'UNTAKEN';
                    }

                    function mapTableColumns(table) {
                        // Default exact ECUT (xxdm=10405) xsxyqk column indices:
                        // [0]修读状态 [1]成绩学年 [2]学期 [3]课程 [4]blank [5]课程名称 [6]学时 [7]课程性质 [8]学分 [9]课程类别 [10]最大成绩 [11]绩点 [12]成绩 [13]补考 [14]重修 [15]建议修读学年 [16]学期
                        var map = {
                            status: 0, cjxn: 1, xq: 2, kch: 3, kcmc: 5,
                            kcxz: 7, xf: 8, zdcj: 10, jd: 11, cj: 12, jyxdxn: 15, jyxdxq: 16
                        };
                        if (!table) return map;
                        var headRows = table.querySelectorAll('thead tr');
                        if (!headRows || headRows.length === 0) return map;
                        var ths = headRows[headRows.length - 1].querySelectorAll('th');
                        if (!ths || ths.length < 4) return map;

                        var foundKcmc = -1;
                        var xqCount = 0;
                        for (var i = 0; i < ths.length; i++) {
                            var h = (ths[i].textContent || '').replace(/\s+/g, '').trim();
                            if (!h) continue;
                            if (h.indexOf('修读状态') >= 0 || h === '状态') map.status = i;
                            else if (h.indexOf('成绩学年') >= 0) map.cjxn = i;
                            else if (h.indexOf('建议修读学年') >= 0) map.jyxdxn = i;
                            else if (h === '学期') {
                                if (xqCount === 0) map.xq = i;
                                else map.jyxdxq = i;
                                xqCount++;
                            }
                            else if (h === '课程' || h.indexOf('课程号') >= 0 || h.indexOf('课程代码') >= 0) map.kch = i;
                            else if (h.indexOf('课程名称') >= 0 || h === '课程名') { map.kcmc = i; foundKcmc = i; }
                            else if (h.indexOf('课程性质') >= 0) map.kcxz = i;
                            else if (h === '学分') map.xf = i;
                            else if (h.indexOf('最大成绩') >= 0) map.zdcj = i;
                            else if (h === '绩点') map.jd = i;
                            else if (h === '成绩') map.cj = i;
                        }
                        if (foundKcmc < 0 && ths.length <= 6) {
                            // Special small tables (e.g. 创新创业 / 资格证书)
                            map.kcmc = 0;
                        }
                        return map;
                    }

                    function scrape() {
                        tries++;
                        var alertEl = document.querySelector('#alertBox, .alert-info, #xsxyqk_alert');
                        var summaryText = alertEl ? (alertEl.innerText || alertEl.textContent || '').replace(/\s+/g, ' ').trim() : '';
                        var titles = document.querySelectorAll('ul.treeview p.title1, .treeview p.title1, p.title1');
                        if ((!titles || titles.length === 0) && tries < 16) {
                            setTimeout(scrape, 450);
                            return;
                        }
                        if (!titles || titles.length === 0) {
                            window.EcutAndroidBridge.onAcademicProgressFail('未检测到学业情况页面内容，请确认已正常登录教务');
                            return;
                        }

                        var rowCount = countLoadedCourseRows();
                        if (rowCount === 0 && tries === 3 && !triggeredLoadKc && typeof window.loadKc === 'function') {
                            triggeredLoadKc = true;
                            try { window.loadKc(); } catch (e) {}
                        }
                        if (rowCount === 0 && tries === 5 && !clickedMore) {
                            clickedMore = true;
                            var mores = document.querySelectorAll('ul.treeview a.more, .treeview a.more');
                            for (var m = 0; m < mores.length; m++) {
                                try { mores[m].click(); } catch (e) {}
                            }
                        }

                        // Wait until async loadKc() finishes populating tbody rows and stabilizes
                        if (rowCount === 0 && tries < 18) {
                            setTimeout(scrape, 450);
                            return;
                        }
                        if (rowCount > 0) {
                            if (rowCount === lastRowCount) {
                                stableTicks++;
                            } else {
                                lastRowCount = rowCount;
                                stableTicks = 0;
                            }
                            if (stableTicks < 1 && tries < 20) {
                                setTimeout(scrape, 400);
                                return;
                            }
                        }

                        var gpaMatch = summaryText.match(/(?:平均学分绩点|绩点)[^0-9]*([0-9]+(?:\.[0-9]+)?)/);
                        var officialGpa = gpaMatch ? gpaMatch[1] : '';

                        var rootUl = document.querySelector('ul.treeview');
                        var nodes = [];
                        for (var i = 0; i < titles.length; i++) {
                            var p = titles[i];
                            var nid = getNodeId(p, i);
                            var pid = getParentId(p);
                            var titleDiv = p.closest ? p.closest('.title, [xfyqjd_id]') : p.parentElement;
                            var req = parseFloat(p.getAttribute('yqzdxf') || '0') || 0;
                            var earned = parseFloat(p.getAttribute('yxxf') || '0') || 0;
                            var sftg = (p.getAttribute('sftg') || '').trim();

                            // Clean module title (remove credit stats & "共（X）门 通过（Y）门")
                            var rawTitle = (p.innerText || p.textContent || '').replace(/\s+/g, ' ').trim();
                            var cleanTitle = rawTitle
                                .replace(/要求学分[\s\S]*$/, '')
                                .replace(/要求门次[\s\S]*$/, '')
                                .replace(/共[（(]\s*\d+\s*[)）]门[\s\S]*$/, '')
                                .replace(/[（(]?尚无数据信息[)）]?/g, '')
                                .replace(/\(.*?(?:要求|最低|已获).*?\)/g, '')
                                .trim() || rawTitle;

                            // Calculate nesting depth relative to root treeview UL
                            var depth = 0;
                            var cur = p.parentElement;
                            while (cur && cur !== rootUl && cur !== document.body) {
                                if (cur.tagName === 'UL') depth++;
                                cur = cur.parentElement;
                            }

                            var courses = [];
                            var tb = document.getElementById('tbody' + nid);
                            if (!tb) {
                                var kcxx = document.getElementById('kcxx' + nid);
                                if (kcxx) tb = kcxx.querySelector('tbody');
                            }
                            if (tb) {
                                var table = tb.closest ? tb.closest('table') : tb.parentElement;
                                var col = mapTableColumns(table);
                                var trs = tb.querySelectorAll('tr');
                                for (var r = 0; r < trs.length; r++) {
                                    var tr = trs[r];
                                    var tds = tr.querySelectorAll('td');
                                    if (!tds || tds.length < 3) continue;

                                    var txtAt = function(idx) {
                                        if (idx < 0 || idx >= tds.length) return '';
                                        return (tds[idx].innerText || tds[idx].textContent || '').replace(/\s+/g, ' ').trim();
                                    };

                                    var cName = txtAt(col.kcmc);
                                    if (!cName && tds.length > 5) cName = txtAt(5);
                                    if (!cName || cName === '课程名称' || cName === '课程名' || cName === '项目类别' || cName === '证书名称') continue;

                                    var cCode = txtAt(col.kch);
                                    var cNature = txtAt(col.kcxz);
                                    var cCredit = txtAt(col.xf);
                                    var cMaxScore = txtAt(col.zdcj);
                                    var cScore = cMaxScore || txtAt(col.cj);
                                    var cGp = txtAt(col.jd);
                                    var cjxn = txtAt(col.cjxn);
                                    var xq = txtAt(col.xq);
                                    var jyxdxn = txtAt(col.jyxdxn);
                                    var jyxdxq = txtAt(col.jyxdxq);
                                    var cTerm = '';
                                    if (cjxn) cTerm = xq ? (cjxn + ' 第' + xq + '学期') : cjxn;
                                    else if (jyxdxn) cTerm = jyxdxq ? ('建议 ' + jyxdxn + '-' + jyxdxq) : ('建议 ' + jyxdxn);

                                    var status = parseStatusFromRow(tr, tds[col.status] || tds[0], cScore, cjxn);

                                    courses.push({
                                        courseCode: cCode,
                                        courseName: cName,
                                        credit: cCredit,
                                        nature: cNature,
                                        status: status,
                                        score: cScore,
                                        gradePoint: cGp,
                                        termLabel: cTerm
                                    });
                                }
                            }

                            // Also detect "学分已满 / 学分超出" icon if sftg wasn't 1
                            var xfztEl = document.getElementById('xfzt' + nid);
                            var xfztCls = xfztEl ? (xfztEl.className || '') : '';
                            var isNodePassed = (sftg === '1' || sftg === '是' || xfztCls.indexOf('zt33') >= 0 || xfztCls.indexOf('zt32') >= 0 || (req > 0 && earned >= req));

                            nodes.push({
                                id: nid,
                                parentId: pid,
                                title: cleanTitle,
                                requiredCredits: req,
                                earnedCredits: earned,
                                passed: isNodePassed,
                                depth: depth,
                                courses: courses
                            });
                        }

                        var payload = {
                            officialGpa: officialGpa,
                            summaryText: summaryText,
                            plannedTotal: parseIntFrom(summaryText, /计划总课程\s*(\d+)/),
                            plannedPassed: parseIntFrom(summaryText, /(?:计划内|门)?\s*通过\s*(\d+)/),
                            plannedFailed: parseIntFrom(summaryText, /未通过\s*(\d+)/),
                            plannedUntaken: parseIntFrom(summaryText, /未修\s*(\d+)/),
                            plannedInProgress: parseIntFrom(summaryText, /在读\s*(\d+)/),
                            extraPassed: Math.max(0, parseIntFrom(summaryText, /计划外.*?通过\s*(\d+)/)),
                            extraInProgress: Math.max(0, parseIntFrom(summaryText, /计划外.*?在读\s*(\d+)/)),
                            updatedAtMillis: Date.now(),
                            nodes: nodes
                        };
                        window.EcutAndroidBridge.onAcademicProgressJson(JSON.stringify(payload));
                    }
                    setTimeout(scrape, 650);
                } catch (e) {
                    window.EcutAndroidBridge.onAcademicProgressFail('解析学业情况异常: ' + e.message);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    // =========================================================================
    // 2. Official Transcript PDF (正方成绩总表打印 N558020 A4 / A3)
    // =========================================================================

    fun fetchOfficialTranscriptPdf(isA3: Boolean, formatLabel: String = "中文成绩单"): Boolean {
        val base = detectedJwglxtBase ?: return false
        val cleanFormat = formatLabel.trim().ifBlank { "中文成绩单" }
        pendingTranscriptRequest = isA3 to cleanFormat
        activeTranscriptDownloadA3 = isA3
        activeTranscriptFormatLabel = cleanFormat
        isTranscriptCapturing = true
        val url = "$base/bysxxcx/xscjzbdy_cxXscjzbdyIndex.html?gnmkdm=N558020&layout=default"
        if (currentLoadedUrl.lowercase().contains("/bysxxcx/xscjzbdy")) {
            pendingTranscriptRequest = null
            injectTranscriptPdfTrigger(isA3, cleanFormat)
        } else {
            loadUrl(url)
        }
        return true
    }

    private fun resolveEcutGsdygxCode(formatLabel: String): String {
        val norm = formatLabel.replace(" ", "").replace("（", "(").replace("）", ")")
        return when {
            norm.contains("毕业成绩单(中文归档)") -> "10405-zw-gdmrgsBy"
            norm.contains("毕业成绩单(中文)") -> "10405-zw-mrgsBy"
            norm.contains("中文成绩单(归档)") -> "10405-zw-gdmrgs"
            norm.contains("英文成绩表(归档新)") -> "10405-yw-gdnmrgs"
            norm.contains("英文成绩表(新)") -> "10405-yw-nmrgs"
            norm.contains("英文成绩单(归档)") -> "10405-yw-gdmrgs"
            norm.contains("英文成绩单") -> "10405-yw-mrgs"
            else -> "10405-zw-mrgs"
        }
    }

    private fun injectTranscriptPdfTrigger(isA3: Boolean, formatLabel: String) {
        val btnSelector = if (isA3) "#btn_a3dy" else "#btn_dy"
        val label = if (isA3) "A3" else "A4"
        val gsdygxCode = resolveEcutGsdygxCode(formatLabel)
        val qFormat = JSONObject.quote(formatLabel)
        val qGsdygx = JSONObject.quote(gsdygxCode)
        val js = """
            (function() {
                try {
                    var reported = false;
                    var isA3Flag = $isA3;
                    var wantFormat = $qFormat;
                    var wantGsdygx = $qGsdygx;
                    var modalPrintClicked = false;
                    var modalSelectApplied = false;
                    var modalFoundAt = 0;

                    function getJwBaseUrl() {
                        var p = (window._path || '/jwglxt').replace(/\/+$/, '');
                        return window.location.origin + p;
                    }

                    function normalizePdfUrl(rawUrl) {
                        var u = String(rawUrl || '').trim();
                        if (!u) return '';
                        // Strip surrounding quotes if returned as JSON string
                        if ((u.charAt(0) === '"' && u.charAt(u.length - 1) === '"') ||
                            (u.charAt(0) === "'" && u.charAt(u.length - 1) === "'")) {
                            u = u.slice(1, -1).trim();
                        }
                        if (!u || u.indexOf('javascript:') === 0 || u === 'about:blank') return '';
                        // Strip Zhengfang '#' prefix or 'status#path'
                        if (u.indexOf('#') >= 0 && u.toLowerCase().indexOf('.pdf') >= 0) {
                            var hParts = u.split('#');
                            for (var hi = 0; hi < hParts.length; hi++) {
                                if (hParts[hi].toLowerCase().indexOf('.pdf') >= 0) {
                                    u = hParts[hi].trim();
                                    break;
                                }
                            }
                        }
                        // Unescape JSON slashes if any
                        u = u.replace(/\\\//g, '/');

                        var absUrl = u;
                        var lowerU = u.toLowerCase();
                        var jwBase = getJwBaseUrl();
                        if (/^https?:\/\//i.test(u)) {
                            absUrl = u;
                        } else if (u.charAt(0) === '/') {
                            // If path starts with /templete/ (missing /jwglxt prefix), prepend _path
                            if (lowerU.indexOf('/templete/') === 0 || lowerU.indexOf('/scoreprint/') === 0) {
                                absUrl = jwBase + u;
                            } else {
                                absUrl = window.location.origin + u;
                            }
                        } else if (lowerU.indexOf('templete/') === 0 || lowerU.indexOf('scoreprint/') === 0 || lowerU.indexOf('kscj/') === 0) {
                            // Bare relative Zhengfang path (e.g. "templete/scorePrint/1score_xxx.pdf")
                            absUrl = jwBase + '/' + u;
                        } else {
                            try { absUrl = new URL(u, window.location.href).href; } catch (e) {}
                        }

                        // If on aTrust WebVPN and Zhengfang returns raw campus IP 172.20.130.13, rewrite to current aTrust origin
                        try {
                            var parsed = new URL(absUrl);
                            if (window.location.hostname.indexOf('atrust') >= 0 && parsed.hostname === '172.20.130.13') {
                                absUrl = window.location.origin + parsed.pathname + parsed.search;
                                parsed = new URL(absUrl);
                            }
                            if (parsed.pathname.toLowerCase().indexOf('viewer.html') >= 0 && parsed.searchParams.get('file')) {
                                var innerFile = decodeURIComponent(parsed.searchParams.get('file'));
                                absUrl = normalizePdfUrl(innerFile);
                            } else if (parsed.pathname.toLowerCase().indexOf('reportserver') >= 0 && !parsed.searchParams.get('format')) {
                                parsed.searchParams.set('format', 'pdf');
                                absUrl = parsed.href;
                            }
                        } catch (e) {}
                        return absUrl;
                    }

                    function inspectResponseTextForPdfUrl(txt) {
                        if (!txt || typeof txt !== 'string') return '';
                        var t = txt.trim().replace(/\\\//g, '/');
                        if (!t) return '';
                        // 1. Direct match for any .pdf path (absolute, root-relative, or bare relative like templete/scorePrint/1score_xxx.pdf)
                        var mPdf = t.match(/((?:https?:\/\/|\/)?[^\s"'<>#\\]+\.pdf(?:\?[^\s"'<>#\\]*)?)/i);
                        if (mPdf && mPdf[1]) return mPdf[1];
                        // 2. Hash-delimited Zhengfang response
                        if (t.indexOf('#') >= 0) {
                            var parts = t.split('#');
                            for (var p = 0; p < parts.length; p++) {
                                var pl = parts[p].toLowerCase();
                                if (pl.indexOf('.pdf') >= 0 || pl.indexOf('templete/') >= 0 || pl.indexOf('webreport') >= 0) {
                                    return parts[p].trim();
                                }
                            }
                        }
                        // 3. ReportServer / templete fallback
                        var m2 = t.match(/["']?((?:https?:\/\/|\/)?[^\s"'<>#\\]*(?:WebReport\/ReportServer|templete\/scorePrint\/)[^\s"'<>#\\]*)["']?/i);
                        if (m2 && m2[1]) return m2[1];
                        return '';
                    }

                    function sendBlobIfPdf(blob, fallbackUrl) {
                        if (!blob || blob.size < 256) {
                            if (fallbackUrl) window.EcutAndroidBridge.onTranscriptPdfUrl(fallbackUrl, isA3Flag);
                            return;
                        }
                        var headSlice = blob.slice(0, 16);
                        var checkReader = new FileReader();
                        checkReader.onloadend = function() {
                            var headStr = String(checkReader.result || '');
                            if (headStr.indexOf('%PDF') >= 0) {
                                var fullReader = new FileReader();
                                fullReader.onloadend = function() {
                                    window.EcutAndroidBridge.onTranscriptPdfBase64(String(fullReader.result || ''), isA3Flag);
                                };
                                fullReader.readAsDataURL(blob);
                            } else {
                                var txtReader = new FileReader();
                                txtReader.onloadend = function() {
                                    var embedded = inspectResponseTextForPdfUrl(String(txtReader.result || ''));
                                    if (embedded) {
                                        var nextAbs = normalizePdfUrl(embedded);
                                        if (nextAbs && nextAbs !== fallbackUrl) {
                                            window.EcutAndroidBridge.onTranscriptPdfUrl(nextAbs, isA3Flag);
                                            return;
                                        }
                                    }
                                    if (fallbackUrl) {
                                        window.EcutAndroidBridge.onTranscriptPdfUrl(fallbackUrl, isA3Flag);
                                    } else {
                                        window.EcutAndroidBridge.onTranscriptPdfFail('教务系统返回非 PDF 页面，请点击「打开网页原页」后使用右上角打印按钮');
                                    }
                                };
                                txtReader.readAsText(blob);
                            }
                        };
                        checkReader.readAsText(headSlice);
                    }

                    function reportUrl(rawUrl) {
                        if (reported || !rawUrl) return;
                        var absUrl = normalizePdfUrl(rawUrl);
                        if (!absUrl) return;
                        var low = absUrl.toLowerCase();
                        // Ignore non-PDF dialog endpoints (e.g. xscjzbdy_cxDySz.html modal HTML!)
                        if (low.indexOf('.pdf') < 0 && low.indexOf('templete/scoreprint') < 0 && low.indexOf('reportserver') < 0 && low.indexOf('webreport') < 0 && low.indexOf('viewer.html') < 0) {
                            return;
                        }
                        reported = true;
                        window.__ecutPdfCaptureActive = false;

                        try {
                            var targetOrigin = new URL(absUrl).origin;
                            if (targetOrigin === window.location.origin) {
                                fetch(absUrl, { credentials: 'include' }).then(function(resp) {
                                    if (!resp.ok) throw new Error('HTTP ' + resp.status);
                                    return resp.blob();
                                }).then(function(blob) {
                                    sendBlobIfPdf(blob, absUrl);
                                }).catch(function() {
                                    window.EcutAndroidBridge.onTranscriptPdfUrl(absUrl, isA3Flag);
                                });
                                return;
                            }
                        } catch (e) {}
                        window.EcutAndroidBridge.onTranscriptPdfUrl(absUrl, isA3Flag);
                    }

                    window.__ecutPdfCaptureActive = true;
                    window.__ecutPdfReportFn = reportUrl;
                    window.__ecutPdfInspectFn = inspectResponseTextForPdfUrl;

                    // 1. Hook window.open
                    window.open = function(u) {
                        if (u && typeof u === 'string' && window.__ecutPdfCaptureActive) {
                            reportUrl(u);
                            return window;
                        }
                        return window;
                    };

                    // 2. Hook HTMLAnchorElement.prototype.click ONCE (captures programmatic <a href="...pdf" target="_blank">.click())
                    if (!window.__ecutOrigAnchorClick) {
                        window.__ecutOrigAnchorClick = HTMLAnchorElement.prototype.click;
                        HTMLAnchorElement.prototype.click = function() {
                            try {
                                var href = this.getAttribute('href') || this.href || '';
                                if (window.__ecutPdfCaptureActive && href) {
                                    var hl = href.toLowerCase();
                                    if (hl.indexOf('.pdf') >= 0 || hl.indexOf('templete/scoreprint') >= 0 || hl.indexOf('reportserver') >= 0) {
                                        if (window.__ecutPdfReportFn) window.__ecutPdfReportFn(href);
                                        return;
                                    }
                                }
                            } catch (e) {}
                            return window.__ecutOrigAnchorClick.apply(this, arguments);
                        };
                    }

                    // 3. Hook XMLHttpRequest ONCE (captures ANY XHR response returning templete/scorePrint/...pdf)
                    if (!window.__ecutOrigXhrOpen) {
                        window.__ecutOrigXhrOpen = XMLHttpRequest.prototype.open;
                        window.__ecutOrigXhrSend = XMLHttpRequest.prototype.send;
                        XMLHttpRequest.prototype.open = function(method, url) {
                            this.__ecutUrl = String(url || '');
                            return window.__ecutOrigXhrOpen.apply(this, arguments);
                        };
                        XMLHttpRequest.prototype.send = function(body) {
                            var self = this;
                            var reqUrl = (self.__ecutUrl || '').toLowerCase();
                            // 3a. Transcript PDF capture
                            if (window.__ecutPdfCaptureActive && (reqUrl.indexOf('xscjzbdy') >= 0 || reqUrl.indexOf('scoreprint') >= 0 || reqUrl.indexOf('dy') >= 0)) {
                                self.addEventListener('load', function() {
                                    try {
                                        if (!window.__ecutPdfCaptureActive) return;
                                        var txt = typeof self.responseText === 'string' ? self.responseText : '';
                                        var found = window.__ecutPdfInspectFn ? window.__ecutPdfInspectFn(txt) : '';
                                        if (found && window.__ecutPdfReportFn) {
                                            window.__ecutPdfReportFn(found);
                                        }
                                    } catch (e) {}
                                });
                            }
                            // 3b. Empty Classroom query capture & showCount=500 rewrite
                            if (window.__ecutEmptyRoomHook && (reqUrl.indexOf('cdjy_cxkxcdlb') >= 0 && reqUrl.indexOf('dotype=query') >= 0)) {
                                var hookInfo = window.__ecutEmptyRoomHook;
                                if (typeof body === 'string') {
                                    body = body.replace(/queryModel\.showCount=\d+/i, 'queryModel.showCount=500');
                                }
                                self.addEventListener('load', function() {
                                    try {
                                        var txt = typeof self.responseText === 'string' ? self.responseText.trim() : '';
                                        if (txt && txt.charAt(0) === '{' && hookInfo && typeof hookInfo.onJson === 'function') {
                                            hookInfo.onJson(txt);
                                        }
                                    } catch (e) {}
                                });
                            }
                            return window.__ecutOrigXhrSend.call(this, body);
                        };
                    }

                    // 4. Hook HTMLFormElement.prototype.submit ONCE
                    if (!window.__ecutOrigFormSubmit) {
                        window.__ecutOrigFormSubmit = HTMLFormElement.prototype.submit;
                    }
                    HTMLFormElement.prototype.submit = function() {
                        try {
                            var act = this.getAttribute('action') || '';
                            var lowerAct = act.toLowerCase();
                            if (window.__ecutPdfCaptureActive && act && (lowerAct.indexOf('pdf') >= 0 || lowerAct.indexOf('webreport') >= 0 || lowerAct.indexOf('reportserver') >= 0 || lowerAct.indexOf('xscjzbdy_dy') >= 0)) {
                                var method = (this.getAttribute('method') || 'POST').toUpperCase();
                                var absAct = normalizePdfUrl(act);
                                var params = new URLSearchParams();
                                var els = this.elements || [];
                                for (var i = 0; i < els.length; i++) {
                                    if (els[i].name && !els[i].disabled) {
                                        var tp = (els[i].type || '').toLowerCase();
                                        if ((tp === 'checkbox' || tp === 'radio') && !els[i].checked) continue;
                                        params.append(els[i].name, els[i].value || '');
                                    }
                                }
                                if (method === 'GET') {
                                    var fullGet = absAct + (absAct.indexOf('?') >= 0 ? '&' : '?') + params.toString();
                                    reportUrl(fullGet);
                                    return;
                                } else {
                                    var formOrigin = '';
                                    try { formOrigin = new URL(absAct).origin; } catch (e) {}
                                    if (formOrigin === window.location.origin) {
                                        reported = true;
                                        window.__ecutPdfCaptureActive = false;
                                        fetch(absAct, {
                                            method: 'POST',
                                            credentials: 'include',
                                            headers: { 'content-type': 'application/x-www-form-urlencoded;charset=UTF-8' },
                                            body: params.toString()
                                        }).then(function(resp) {
                                            if (!resp.ok) throw new Error('HTTP ' + resp.status);
                                            return resp.blob();
                                        }).then(function(blob) {
                                            sendBlobIfPdf(blob, absAct);
                                        }).catch(function() {
                                            var fallback = absAct + (absAct.indexOf('?') >= 0 ? '&' : '?') + params.toString();
                                            window.EcutAndroidBridge.onTranscriptPdfUrl(fallback, isA3Flag);
                                        });
                                        return;
                                    }
                                }
                            }
                        } catch (e) {}
                        return window.__ecutOrigFormSubmit.apply(this, arguments);
                    };

                    // 5. Hook jQuery ajaxSuccess as backup
                    if (window.jQuery) {
                        window.jQuery(document).off('ajaxSuccess.ecutPdf').on('ajaxSuccess.ecutPdf', function(evt, xhr, settings) {
                            if (reported || !window.__ecutPdfCaptureActive) return;
                            var respTxt = xhr ? String(xhr.responseText || '') : '';
                            var found = inspectResponseTextForPdfUrl(respTxt);
                            if (found) {
                                reportUrl(found);
                            }
                        });
                    }

                    function normFmt(s) {
                        return String(s || '').replace(/\s+/g, '').replace(/（/g, '(').replace(/）/g, ')');
                    }

                    function findVisibleModal() {
                        var modals = document.querySelectorAll('.modal, .bootbox');
                        for (var m = modals.length - 1; m >= 0; m--) {
                            var md = modals[m];
                            var st = window.getComputedStyle(md);
                            if (st && st.display !== 'none' && st.visibility !== 'hidden' && md.offsetParent !== null) {
                                return md;
                            }
                        }
                        return null;
                    }

                    function closeAnyStaleModal() {
                        var existing = findVisibleModal();
                        if (!existing) return;
                        var closeBtn = existing.querySelector('button.close, .bootbox-close-button, button[data-dismiss="modal"]');
                        if (closeBtn) closeBtn.click();
                    }

                    // 6. Find & click print button (#btn_a3dy or #btn_dy)
                    var findTries = 0;
                    function triggerButton() {
                        if (reported) return;
                        findTries++;
                        closeAnyStaleModal();

                        var btn = document.querySelector('$btnSelector');
                        if (!btn) {
                            var allBtns = document.querySelectorAll('button, a.btn, input[type="button"]');
                            for (var b = 0; b < allBtns.length; b++) {
                                var bt = (allBtns[b].textContent || allBtns[b].value || '').replace(/\s+/g, '');
                                if (isA3Flag && bt.indexOf('A3') >= 0 && bt.indexOf('打印') >= 0) { btn = allBtns[b]; break; }
                                if (!isA3Flag && bt.indexOf('打印') >= 0 && bt.indexOf('A3') < 0) { btn = allBtns[b]; break; }
                            }
                        }
                        if (!btn) btn = document.querySelector('#btn_dy');
                        if (!btn) {
                            if (findTries < 10) {
                                setTimeout(triggerButton, 450);
                                return;
                            }
                            window.__ecutPdfCaptureActive = false;
                            window.EcutAndroidBridge.onTranscriptPdfFail('未找到官方成绩单「$label 打印」按钮，请确认已登录正方教务');
                            return;
                        }
                        btn.click();

                        // Watch for the "打印设置" modal -> select chosen format -> click "打印" ONCE -> capture PDF!
                        var polls = 0;
                        function watchPdf() {
                            if (reported) return;
                            polls++;

                            var activeModal = findVisibleModal();
                            if (activeModal && !modalPrintClicked) {
                                // Select the requested transcript format in modal's <select id="gsdygx">
                                if (!modalSelectApplied) {
                                    var sel = activeModal.querySelector('#gsdygx, select[name="gsdygx"], select');
                                    if (sel && sel.options && sel.options.length > 0) {
                                        var targetNorm = normFmt(wantFormat);
                                        var chosenVal = '';
                                        // 1. Prefer exact real ECUT gsdygx code
                                        for (var oc = 0; oc < sel.options.length; oc++) {
                                            if (sel.options[oc].value === wantGsdygx) {
                                                chosenVal = sel.options[oc].value;
                                                break;
                                            }
                                        }
                                        // 2. Fallback to exact label match
                                        if (!chosenVal) {
                                            for (var oi = 0; oi < sel.options.length; oi++) {
                                                var optText = normFmt(sel.options[oi].textContent || '');
                                                if (optText === targetNorm) {
                                                    chosenVal = sel.options[oi].value;
                                                    break;
                                                }
                                            }
                                        }
                                        // 3. Fallback to substring label match
                                        if (!chosenVal) {
                                            for (var oj = 0; oj < sel.options.length; oj++) {
                                                var optText2 = normFmt(sel.options[oj].textContent || '');
                                                if (optText2.indexOf(targetNorm) >= 0 || targetNorm.indexOf(optText2) >= 0) {
                                                    chosenVal = sel.options[oj].value;
                                                    break;
                                                }
                                            }
                                        }
                                        if (chosenVal) {
                                            sel.value = chosenVal;
                                            sel.dispatchEvent(new Event('change', { bubbles: true }));
                                            if (window.jQuery) {
                                                try {
                                                    window.jQuery(sel).val(chosenVal).trigger('change').trigger('chosen:updated');
                                                } catch (e) {}
                                            }
                                        }
                                        modalSelectApplied = true;
                                        modalFoundAt = polls;
                                    }
                                }

                                // Wait 1 tick after applying select so Chosen/handlers settle, then click [打印] ONCE
                                var readyToClick = !modalSelectApplied || (polls > modalFoundAt);
                                if (readyToClick) {
                                    var modalBtns = activeModal.querySelectorAll('.modal-footer button, button, input[type="button"]');
                                    var printBtn = null;
                                    for (var k = 0; k < modalBtns.length; k++) {
                                        var mb = modalBtns[k];
                                        if (mb.offsetParent === null) continue;
                                        var mt = (mb.textContent || mb.value || '').replace(/\s+/g, '');
                                        if (mt === '关闭' || mt === '取消' || mt === '×') continue;
                                        if (mt === '打印' || mt === '确定' || mt === '确认' || mt.indexOf('打印') >= 0 || mb.id === 'btn_ok' || mb.getAttribute('data-bb-handler') === 'ok') {
                                            printBtn = mb;
                                            break;
                                        }
                                    }
                                    if (printBtn) {
                                        modalPrintClicked = true;
                                        printBtn.click();
                                    }
                                }
                            } else if (activeModal && modalPrintClicked) {
                                // Check if an alert modal popped up asking to select a row or showing an error
                                var bodyEl = activeModal.querySelector('.bootbox-body, .modal-body');
                                var bodyTxt = bodyEl ? (bodyEl.textContent || '').replace(/\s+/g, ' ').trim() : '';
                                if (bodyTxt && (bodyTxt.indexOf('请选择') >= 0 || bodyTxt.indexOf('请先选') >= 0)) {
                                    var okAlert = activeModal.querySelector('button[data-bb-handler="ok"], .btn-primary');
                                    if (okAlert) okAlert.click();
                                    // Select first student row in #tabGrid and retry once
                                    if (window.jQuery && window.jQuery('#tabGrid').length) {
                                        try {
                                            var ids = window.jQuery('#tabGrid').jqGrid('getDataIDs');
                                            if (ids && ids.length > 0) {
                                                window.jQuery('#tabGrid').jqGrid('setSelection', ids[0], true);
                                            }
                                        } catch (e) {}
                                    }
                                    modalPrintClicked = false;
                                    modalSelectApplied = false;
                                    setTimeout(function() { if (!reported && btn) btn.click(); }, 350);
                                }
                            }

                            // Scan DOM for PDF iframes, embeds, or generated links
                            var embeds = document.querySelectorAll('iframe, embed, object, a[href*=".pdf"], a[href*="scorePrint"]');
                            for (var f = 0; f < embeds.length; f++) {
                                var src = embeds[f].getAttribute('src') || embeds[f].getAttribute('data') || embeds[f].getAttribute('href') || '';
                                var ls = src.toLowerCase();
                                if (src && (ls.indexOf('.pdf') >= 0 || ls.indexOf('templete/scoreprint') >= 0 || ls.indexOf('webreport') >= 0 || ls.indexOf('reportserver') >= 0 || ls.indexOf('viewer.html') >= 0)) {
                                    reportUrl(src);
                                    return;
                                }
                            }

                            if (polls < 36) {
                                setTimeout(watchPdf, 500);
                            } else if (!reported) {
                                window.__ecutPdfCaptureActive = false;
                                window.EcutAndroidBridge.onTranscriptPdfFail('成绩单 PDF 自动生成超时，请点击下方「打开网页原页」并在打印设置中点击打印（应用会自动拦截预览）');
                            }
                        }
                        setTimeout(watchPdf, 450);
                    }

                    // Primary fast path for A4: call ECUT's real xscjzbdy_dyList.html endpoint directly (zero modal clicking!)
                    function tryDirectDyListApi() {
                        if (isA3Flag) {
                            setTimeout(triggerButton, 250);
                            return;
                        }
                        var dyUrl = getJwBaseUrl() + '/bysxxcx/xscjzbdy_dyList.html?gnmkdm=N558020&sf_request_type=ajax';
                        var body = 'gsdygx=' + encodeURIComponent(wantGsdygx)
                            + '&ids=&bdykcxzDms=&cytjkcxzDms=&cytjkclbDms=&cytjkcgsDms='
                            + '&bjgbdykcxzDms=&bjgbdyxxkcxzDms=&djksxmDms=&cjbzmcDms='
                            + '&zdyfsxmDms=&bdymaxcjbzmcDms=&cjdySzxs=&wjlx=pdf';
                        fetch(dyUrl, {
                            method: 'POST',
                            credentials: 'include',
                            headers: {
                                'accept': 'application/json, text/javascript, */*; q=0.01',
                                'content-type': 'application/x-www-form-urlencoded;charset=UTF-8',
                                'x-requested-with': 'XMLHttpRequest'
                            },
                            body: body
                        }).then(function(resp) {
                            if (!resp.ok) throw new Error('HTTP ' + resp.status);
                            var ct = (resp.headers.get('content-type') || '').toLowerCase();
                            if (ct.indexOf('application/pdf') >= 0) {
                                return resp.blob().then(function(blob) {
                                    reported = true;
                                    window.__ecutPdfCaptureActive = false;
                                    sendBlobIfPdf(blob, dyUrl);
                                    return null;
                                });
                            }
                            return resp.text();
                        }).then(function(txt) {
                            if (txt === null || reported) return;
                            var found = inspectResponseTextForPdfUrl(txt || '');
                            if (found) {
                                reportUrl(found);
                            } else {
                                // Fallback to ECUT modal click flow if direct API didn't yield a PDF path
                                triggerButton();
                            }
                        }).catch(function() {
                            if (!reported) triggerButton();
                        });
                    }

                    setTimeout(tryDirectDyListApi, 200);
                } catch (e) {
                    window.__ecutPdfCaptureActive = false;
                    window.EcutAndroidBridge.onTranscriptPdfFail('获取成绩单异常: ' + e.message);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    private fun downloadPdfWithCookies(rawUrl: String, isA3: Boolean, userAgent: String, depth: Int = 0) {
        Thread {
            try {
                var targetUrl = rawUrl.trim()
                // Unwrap pdf.js viewer.html?file=...
                try {
                    val parsed = Uri.parse(targetUrl)
                    val pathLower = (parsed.path ?: "").lowercase()
                    if (pathLower.contains("viewer.html")) {
                        val fileParam = parsed.getQueryParameter("file")
                        if (!fileParam.isNullOrBlank()) {
                            targetUrl = URL(URL(targetUrl), fileParam).toString()
                        }
                    } else if (pathLower.contains("reportserver") && parsed.getQueryParameter("format").isNullOrBlank()) {
                        targetUrl = if (targetUrl.contains("?")) "$targetUrl&format=pdf" else "$targetUrl?format=pdf"
                    }
                } catch (_: Exception) {
                }

                // If on aTrust WebVPN and Zhengfang returns raw campus IP 172.20.130.13 or 172.20.130.4:8080, rewrite via aTrust
                val baseHost = detectedJwglxtBase?.let { Uri.parse(it).host } ?: ""
                if (baseHost.contains("atrust")) {
                    if (targetUrl.contains("172.20.130.13")) {
                        val pathAndQuery = targetUrl.substringAfter("172.20.130.13", "")
                        targetUrl = "https://$baseHost$pathAndQuery"
                    } else if (targetUrl.contains("172.20.130.4:8080")) {
                        val atrustSuffix = baseHost.substringAfter(".", "atrust.ecut.edu.cn")
                        val pathAndQuery = targetUrl.substringAfter("172.20.130.4:8080", "/WebReport")
                        targetUrl = "https://172-20-130-4-8080.$atrustSuffix$pathAndQuery"
                    }
                }

                val urlObj = URL(targetUrl)
                val conn = (urlObj.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 14_000
                    readTimeout = 25_000
                    instanceFollowRedirects = true
                    val cookies = CookieManager.getInstance().getCookie(targetUrl)
                        ?: detectedJwglxtBase?.let { CookieManager.getInstance().getCookie(it) }
                    if (!cookies.isNullOrBlank()) {
                        setRequestProperty("Cookie", cookies)
                    }
                    if (userAgent.isNotBlank()) {
                        setRequestProperty("User-Agent", userAgent)
                    }
                    if (currentLoadedUrl.isNotBlank()) {
                        setRequestProperty("Referer", currentLoadedUrl)
                    }
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    mainHandler.post {
                        onTranscriptPdfError("成绩单下载失败 (HTTP $code)，请确认处于校内网或已登录 aTrust，也可点「打开网页原页」直接打印")
                    }
                    return@Thread
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()

                val header = String(bytes.copyOfRange(0, minOf(16, bytes.size)), Charsets.US_ASCII)
                if (!header.contains("%PDF") && depth < 2) {
                    // Check if HTML contains an embedded PDF URL we can follow
                    val bodyText = String(bytes.copyOfRange(0, minOf(bytes.size, 32_768)), Charsets.UTF_8)
                    val pdfMatch = Regex("""["']((?:https?://|/)[^"'\s<>]+\.pdf(?:\?[^"'\s<>]*)?)["']""", RegexOption.IGNORE_CASE)
                        .find(bodyText)
                        ?: Regex("""["']((?:https?://|/)[^"'\s<>]*ReportServer[^"'\s<>]*)["']""", RegexOption.IGNORE_CASE)
                            .find(bodyText)
                    val embedded = pdfMatch?.groupValues?.getOrNull(1)
                    if (!embedded.isNullOrBlank()) {
                        val resolved = URL(urlObj, embedded).toString()
                        if (resolved != targetUrl) {
                            downloadPdfWithCookies(resolved, isA3, userAgent, depth + 1)
                            return@Thread
                        }
                    }
                }
                saveAndNotifyPdfBytes(bytes, isA3)
            } catch (e: Exception) {
                mainHandler.post {
                    onTranscriptPdfError("成绩单拉取失败 (${e.message ?: "网络不可达"})，请点击「打开网页原页」并使用右上角打印按钮")
                }
            }
        }.start()
    }

    private fun saveAndNotifyPdfBytes(bytes: ByteArray, isA3: Boolean) {
        if (bytes.size < 512) {
            mainHandler.post {
                onTranscriptPdfError("返回的成绩单文件为空，请重新登录教务后再试")
            }
            return
        }
        val header = String(bytes.copyOfRange(0, minOf(16, bytes.size)), Charsets.US_ASCII)
        if (!header.contains("%PDF")) {
            mainHandler.post {
                onTranscriptPdfError("教务报表服务返回网页视图而非直出 PDF，请点「打开网页原页」并使用右上角打印按钮")
            }
            return
        }
        val exportDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
        val formatTag = if (isA3) "A3" else "A4"
        val outFile = File(exportDir, "东华理工官方成绩单_$formatTag.pdf")
        FileOutputStream(outFile).use { it.write(bytes) }
        mainHandler.post {
            onTranscriptPdfReady(outFile.absolutePath, outFile.name, isA3)
        }
    }

    // =========================================================================
    // 3. Empty Classroom Finder (正方空闲教室查询 N2155)
    // =========================================================================

    fun loadEmptyClassroomMeta(): Boolean {
        val base = detectedJwglxtBase ?: return false
        pendingEmptyRoomMeta = true
        val url = "$base/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default"
        if (currentLoadedUrl.lowercase().contains("/cdjy/cdjy_cxkxcdlb")) {
            pendingEmptyRoomMeta = false
            injectEmptyRoomMetaExtractor()
        } else {
            loadUrl(url)
        }
        return true
    }

    private fun injectEmptyRoomMetaExtractor() {
        val js = """
            (function() {
                try {
                    var tries = 0;
                    function extract() {
                        tries++;
                        var xqhEl = document.querySelector('#xqh_id');
                        if (!xqhEl && tries < 12) {
                            setTimeout(extract, 350);
                            return;
                        }
                        function readSelect(sel) {
                            var el = document.querySelector(sel);
                            if (!el) return [];
                            var out = [];
                            var opts = el.querySelectorAll('option');
                            for (var i = 0; i < opts.length; i++) {
                                var v = (opts[i].value || '').trim();
                                var l = (opts[i].textContent || '').replace(/\s+/g, ' ').trim();
                                if (!l || l.indexOf('请选择') >= 0) continue;
                                out.push({ value: v, label: l });
                            }
                            return out;
                        }
                        var dmEl = document.querySelector('#dm_cx');
                        var dmVal = dmEl ? (dmEl.value || '') : '';
                        var dmLabel = (dmEl && dmEl.selectedIndex >= 0 && dmEl.options[dmEl.selectedIndex])
                            ? (dmEl.options[dmEl.selectedIndex].textContent || '').trim() : '';
                        var parts = dmVal.split('-');
                        var xnm = parts[0] || (document.querySelector('#xnm') ? document.querySelector('#xnm').value : '');
                        var xqm = parts[1] || (document.querySelector('#xqm') ? document.querySelector('#xqm').value : '');

                        var defaultCampus = xqhEl ? (xqhEl.value || '').trim() : '';

                        var payload = {
                            xnm: xnm,
                            xqm: xqm,
                            semesterLabel: dmLabel,
                            defaultCampusId: defaultCampus,
                            campuses: readSelect('#xqh_id'),
                            buildings: readSelect('#lh'),
                            categories: readSelect('#cdlb_id')
                        };
                        window.EcutAndroidBridge.onEmptyRoomMetaJson(JSON.stringify(payload));
                    }
                    setTimeout(extract, 250);
                } catch (e) {
                    window.EcutAndroidBridge.onEmptyClassroomsFail('读取空教室筛选参数失败: ' + e.message);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    fun changeEmptyClassroomCampus(campusId: String) {
        val base = detectedJwglxtBase
        if (!currentLoadedUrl.lowercase().contains("/cdjy/cdjy_cxkxcdlb") && !base.isNullOrBlank()) {
            pendingCampusChange = campusId
            loadUrl("$base/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default")
            return
        }
        executeCampusChangeOnPage(campusId)
    }

    private fun executeCampusChangeOnPage(campusId: String) {
        val qCampus = JSONObject.quote(campusId)
        val js = """
            (function() {
                try {
                    function readLhList() {
                        var lh = document.querySelector('#lh');
                        var out = [];
                        if (lh) {
                            var opts = lh.querySelectorAll('option');
                            for (var i = 0; i < opts.length; i++) {
                                var v = (opts[i].value || '').trim();
                                var l = (opts[i].textContent || '').replace(/\s+/g, ' ').trim();
                                if (!l || l.indexOf('请选择') >= 0 || l === '全部') continue;
                                out.push({ value: v, label: l });
                            }
                        }
                        return out;
                    }
                    var beforeSig = JSON.stringify(readLhList());
                    var el = document.querySelector('#xqh_id');
                    if (el) {
                        el.value = $qCampus;
                        el.dispatchEvent(new Event('change', { bubbles: true }));
                        if (window.jQuery) {
                            try {
                                window.jQuery('#xqh_id').val($qCampus).trigger('change').trigger('chosen:updated');
                            } catch (e) {}
                        }
                    }
                    var polls = 0;
                    function waitBuildings() {
                        polls++;
                        var cur = readLhList();
                        var curSig = JSON.stringify(cur);
                        if ((curSig !== beforeSig && cur.length > 0) || polls >= 10) {
                            window.EcutAndroidBridge.onEmptyRoomBuildingsJson(curSig);
                        } else {
                            setTimeout(waitBuildings, 220);
                        }
                    }
                    setTimeout(waitBuildings, 350);
                } catch (e) {
                    window.EcutAndroidBridge.onEmptyRoomBuildingsJson('[]');
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }

    fun queryEmptyClassrooms(
        xnm: String,
        xqm: String,
        campusId: String,
        buildingId: String,
        categoryId: String,
        week: Int,
        dayOfWeek: Int,
        sections: List<Int>,
        keyword: String
    ): Boolean {
        val base = detectedJwglxtBase ?: return false
        val query = PendingEmptyRoomQuery(
            xnm = xnm,
            xqm = xqm,
            campusId = campusId,
            buildingId = buildingId,
            categoryId = categoryId,
            week = week,
            dayOfWeek = dayOfWeek,
            sections = sections,
            keyword = keyword
        )
        val curOrigin = try { Uri.parse(currentLoadedUrl).host?.lowercase() } catch (_: Exception) { null }
        val baseOrigin = try { Uri.parse(base).host?.lowercase() } catch (_: Exception) { null }
        if (curOrigin.isNullOrBlank() || curOrigin != baseOrigin) {
            pendingEmptyRoomQuery = query
            loadUrl("$base/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default")
            return true
        }
        executeEmptyRoomQueryOnPage(query)
        return true
    }

    /**
     * Calls ECUT's real `/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155&sf_request_type=ajax`
     * endpoint directly inside WebView with exact verified parameters (`sfbhkc`, bitmask `zcd`/`jcd`,
     * `queryModel.showCount=1000`), returning all free classrooms in ~200-300ms with zero DOM clicking.
     */
    private fun executeEmptyRoomQueryOnPage(q: PendingEmptyRoomQuery) {
        val base = detectedJwglxtBase ?: return
        val qXnm = JSONObject.quote(q.xnm)
        val qXqm = JSONObject.quote(q.xqm)
        val qCampus = JSONObject.quote(q.campusId)
        val qBuilding = JSONObject.quote(q.buildingId)
        val qCat = JSONObject.quote(q.categoryId)
        val qKeyword = JSONObject.quote(q.keyword)
        val queryUrl = JSONObject.quote("$base/cdjy/cdjy_cxKxcdlb.html?doType=query&gnmkdm=N2155&sf_request_type=ajax")
        val clampedWeek = q.week.coerceIn(1, 30)
        val clampedDay = q.dayOfWeek.coerceIn(1, 7)
        val zcdMask = 1 shl (clampedWeek - 1)
        val jcdMask = q.sections.filter { it in 1..12 }.fold(0) { acc, s -> acc or (1 shl (s - 1)) }.let {
            if (it == 0) 3 else it
        }

        val js = """
            (function() {
                try {
                    window.__ecutEmptyQuerySeq = (window.__ecutEmptyQuerySeq || 0) + 1;
                    var mySeq = window.__ecutEmptyQuerySeq;
                    var params = new URLSearchParams();
                    params.append('xqh_id', $qCampus);
                    params.append('xnm', $qXnm);
                    params.append('xqm', $qXqm);
                    params.append('cdlb_id', $qCat);
                    params.append('cdejlb_id', '');
                    params.append('qszws', '');
                    params.append('jszws', '');
                    params.append('cdmc', $qKeyword);
                    params.append('lh', $qBuilding);
                    params.append('jyfs', '0');
                    params.append('cdjylx', '');
                    params.append('sfbhkc', '');
                    params.append('zcd', String($zcdMask));
                    params.append('xqj', String($clampedDay));
                    params.append('jcd', String($jcdMask));
                    params.append('_search', 'false');
                    params.append('nd', String(Date.now()));
                    params.append('queryModel.showCount', '1000');
                    params.append('queryModel.currentPage', '1');
                    params.append('queryModel.sortName', 'cdbh ');
                    params.append('queryModel.sortOrder', 'asc');
                    params.append('time', '0');

                    fetch($queryUrl, {
                        method: 'POST',
                        credentials: 'include',
                        headers: {
                            'accept': 'application/json, text/javascript, */*; q=0.01',
                            'content-type': 'application/x-www-form-urlencoded;charset=UTF-8',
                            'x-requested-with': 'XMLHttpRequest'
                        },
                        body: params.toString()
                    }).then(function(res) {
                        if (window.__ecutEmptyQuerySeq !== mySeq) return null;
                        if (res.status === 901 || res.status === 401 || res.status === 403) {
                            throw new Error('登录状态已过期，请重新登录教务');
                        }
                        if (!res.ok) {
                            throw new Error('教务响应异常 (HTTP ' + res.status + ')');
                        }
                        return res.text();
                    }).then(function(txt) {
                        if (txt === null || window.__ecutEmptyQuerySeq !== mySeq) return;
                        var t = String(txt || '').trim();
                        if (t && t.charAt(0) === '{') {
                            window.EcutAndroidBridge.onEmptyClassroomsJson(t);
                        } else {
                            window.EcutAndroidBridge.onEmptyClassroomsFail('教务会话可能已过期，请重新进入教务后再查');
                        }
                    }).catch(function(err) {
                        if (window.__ecutEmptyQuerySeq !== mySeq) return;
                        window.EcutAndroidBridge.onEmptyClassroomsFail('查询空闲教室失败: ' + (err && err.message ? err.message : '网络异常'));
                    });
                } catch (e) {
                    window.EcutAndroidBridge.onEmptyClassroomsFail('查询空闲教室异常: ' + e.message);
                }
            })();
        """.trimIndent()
        getOrCreateWebView().evaluateJavascript(js, null)
    }
}

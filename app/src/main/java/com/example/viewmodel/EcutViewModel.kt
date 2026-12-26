package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AcademicProgressSnapshot
import com.example.data.local.CourseEntity
import com.example.data.local.CourseReminderEntity
import com.example.data.local.EcutDatabase
import com.example.data.local.EcutRepository
import com.example.data.local.EmptyClassroomItem
import com.example.data.local.EmptyRoomMeta
import com.example.data.local.EmptyRoomOption
import com.example.data.local.GrabTargetEntity
import com.example.data.local.GradeEntity
import com.example.data.local.GradeNatureCategory
import com.example.data.local.GradeSortKey
import com.example.data.local.GradeStats
import com.example.data.local.LogLevel
import com.example.data.local.NetworkDetectMode
import com.example.data.local.NetworkRoute
import com.example.data.local.PendingScheduleImport
import com.example.data.local.PingjiaoCourseItem
import com.example.data.local.PingjiaoFillPreset
import com.example.data.local.PingjiaoFormDetail
import com.example.data.local.PingjiaoProtocolParser
import com.example.data.local.PingjiaoStats
import com.example.data.local.SemesterConfig
import com.example.data.selection.ChosenCourseItem
import com.example.data.selection.CourseSelectionJsonParser
import com.example.data.selection.CourseSelectionParser
import com.example.data.selection.PendingSelectionConfirm
import com.example.data.selection.SelectionCourseGroup
import com.example.data.selection.SelectionRoundMeta
import com.example.data.selection.SelectionTabItem
import com.example.data.selection.SelectionTeachingClass
import org.json.JSONObject
import com.example.data.local.SemesterOption
import com.example.data.local.SessionState
import com.example.data.local.TerminalLog
import com.example.data.local.TranscriptPdfState
import com.example.data.sync.CloudSyncCoordinator
import com.example.data.sync.CloudSyncStore
import com.example.data.sync.CloudSyncUiState
import com.example.data.sync.SyncCrypto
import com.example.data.sync.SyncScope
import com.example.ui.theme.canonicalCourseKey
import com.example.util.NetworkAutoDetector
import com.example.util.NotificationScheduler
import com.example.util.ScheduleAndExportUtils
import com.example.util.SecureCredentialStore
import com.example.webview.JwglxtWebEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class EcutViewModel(application: Application) : AndroidViewModel(application) {

    private val database = EcutDatabase.getInstance(application)
    val repository = EcutRepository(database.ecutDao(), application)
    private val networkDetector = NetworkAutoDetector(application)
    private val credentialStore = SecureCredentialStore(application)
    private val cloudSyncStore = CloudSyncStore(application)
    private val cloudSyncCoordinator = CloudSyncCoordinator(repository, cloudSyncStore)
    private var cloudSyncDebounceJob: Job? = null

    // 1. Network Route, 172 Auto-Probe, Secure Credentials & Live Session State
    private val _networkDetectMode = MutableStateFlow(repository.getNetworkDetectMode())
    val networkDetectMode: StateFlow<NetworkDetectMode> = _networkDetectMode.asStateFlow()

    private val _networkRoute = MutableStateFlow(repository.getSavedNetworkRoute())
    val networkRoute: StateFlow<NetworkRoute> = _networkRoute.asStateFlow()

    private val _networkProbeDetail = MutableStateFlow("正在探测 172.20.130.13 校园内网…")
    val networkProbeDetail: StateFlow<String> = _networkProbeDetail.asStateFlow()

    private val _isProbingNetwork = MutableStateFlow(false)
    val isProbingNetwork: StateFlow<Boolean> = _isProbingNetwork.asStateFlow()
    private var networkProbeJob: Job? = null

    private val _savedCredentials = MutableStateFlow(credentialStore.load())
    val savedCredentials: StateFlow<SecureCredentialStore.SavedCredentials> = _savedCredentials.asStateFlow()

    private val _autoLoginEnabled = MutableStateFlow(repository.isAutoLoginEnabled())
    val autoLoginEnabled: StateFlow<Boolean> = _autoLoginEnabled.asStateFlow()

    private val _isAutoLoggingIn = MutableStateFlow(false)
    val isAutoLoggingIn: StateFlow<Boolean> = _isAutoLoggingIn.asStateFlow()

    private val _studentName = MutableStateFlow(repository.getStudentName())
    val studentName: StateFlow<String> = _studentName.asStateFlow()

    private val _globalToast = MutableStateFlow<Pair<String, String>?>(null)
    val globalToast: StateFlow<Pair<String, String>?> = _globalToast.asStateFlow()
    private var globalToastJob: Job? = null

    private val _isOnLoginPage = MutableStateFlow(true)
    val isOnLoginPage: StateFlow<Boolean> = _isOnLoginPage.asStateFlow()

    private val _sessionState = MutableStateFlow(SessionState.NOT_LOGGED_IN)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    private val _isWebViewAttached = MutableStateFlow(false)
    val isWebViewAttached: StateFlow<Boolean> = _isWebViewAttached.asStateFlow()

    private val _showAuthSheet = MutableStateFlow(false)
    val showAuthSheet: StateFlow<Boolean> = _showAuthSheet.asStateFlow()

    private val _currentWebUrl = MutableStateFlow(_networkRoute.value.portalUrl)
    val currentWebUrl: StateFlow<String> = _currentWebUrl.asStateFlow()

    private val _currentWebTitle = MutableStateFlow("东华理工统一身份认证")
    val currentWebTitle: StateFlow<String> = _currentWebTitle.asStateFlow()

    private val _authBannerText = MutableStateFlow("登录后将自动进入正方教务并同步课表与成绩")
    val authBannerText: StateFlow<String> = _authBannerText.asStateFlow()

    private val _syncSummaryText = MutableStateFlow("")
    val syncSummaryText: StateFlow<String> = _syncSummaryText.asStateFlow()

    private val _showConfetti = MutableStateFlow(false)
    val showConfetti: StateFlow<Boolean> = _showConfetti.asStateFlow()

    private var hasAutoSyncedCurrentLogin = false
    private var syncedCourseCount = 0
    private var syncedGradeCount = 0
    private var suppressAutoLoginThisSession = false
    private var pendingStartupAutoLogin = false
    private val autoLoginAttemptedKeys = mutableSetOf<String>()
    private var autoLoginTimeoutJob: Job? = null
    private var autoLoginStepJob: Job? = null
    private var authSheetOpenedForManualBrowse = false
    private var autoDismissAuthSheetJob: Job? = null

    // 2. Schedule Module State
    private val initialSem = ScheduleAndExportUtils.getCurrentAcademicSemester()
    private val _selectedYear = MutableStateFlow(initialSem.first)
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _selectedTerm = MutableStateFlow(initialSem.second)
    val selectedTerm: StateFlow<Int> = _selectedTerm.asStateFlow()

    private val _semesterConfig = MutableStateFlow(
        repository.getSemesterConfig(initialSem.first, initialSem.second)
    )
    val semesterConfig: StateFlow<SemesterConfig> = _semesterConfig.asStateFlow()

    private val _previewWeek = MutableStateFlow(
        ScheduleAndExportUtils.getWeekStatus(
            _semesterConfig.value.firstMonday,
            _semesterConfig.value.totalWeeks
        ).week
    )
    val previewWeek: StateFlow<Int> = _previewWeek.asStateFlow()

    private val _scheduleViewMode = MutableStateFlow("week")
    val scheduleViewMode: StateFlow<String> = _scheduleViewMode.asStateFlow()

    private val _selectedDayIndex = MutableStateFlow(todayDayIndex())
    val selectedDayIndex: StateFlow<Int> = _selectedDayIndex.asStateFlow()

    private val _scheduleFontScale = MutableStateFlow(repository.getScheduleFontScale())
    val scheduleFontScale: StateFlow<Float> = _scheduleFontScale.asStateFlow()

    private val _scheduleToast = MutableStateFlow<Pair<String, String>?>(null)
    val scheduleToast: StateFlow<Pair<String, String>?> = _scheduleToast.asStateFlow()
    private var scheduleToastJob: Job? = null

    private val _preClassNotifyEnabled = MutableStateFlow(repository.isPreClassNotifyEnabled())
    val preClassNotifyEnabled: StateFlow<Boolean> = _preClassNotifyEnabled.asStateFlow()

    private val _preClassLeadMinutes = MutableStateFlow(repository.getPreClassLeadMinutes())
    val preClassLeadMinutes: StateFlow<Int> = _preClassLeadMinutes.asStateFlow()

    private val _courseColorOverrides = MutableStateFlow(repository.getCourseColorOverrides())
    val courseColorOverrides: StateFlow<Map<String, Int>> = _courseColorOverrides.asStateFlow()

    private val _showWeekend = MutableStateFlow(repository.isShowWeekend())
    val showWeekend: StateFlow<Boolean> = _showWeekend.asStateFlow()

    private val _cloudSyncState = MutableStateFlow(buildCloudSyncUiState())
    val cloudSyncState: StateFlow<CloudSyncUiState> = _cloudSyncState.asStateFlow()

    private val _pendingScheduleImport = MutableStateFlow<PendingScheduleImport?>(null)
    val pendingScheduleImport: StateFlow<PendingScheduleImport?> = _pendingScheduleImport.asStateFlow()

    val currentSemesterCourses: StateFlow<List<CourseEntity>> =
        combine(_selectedYear, _selectedTerm) { y, t -> y to t }
            .flatMapLatest { (y, t) -> repository.getCoursesForSemester(y, t) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allReminders: StateFlow<List<CourseReminderEntity>> = repository.allReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // 3. Grade & GPA Analysis State (4 independent nature filters: 必 / 限 / 任 / 公)
    val allGrades: StateFlow<List<GradeEntity>> = repository.allGrades
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedSemKeys = MutableStateFlow<Set<String>>(emptySet())
    val selectedSemKeys: StateFlow<Set<String>> = _selectedSemKeys.asStateFlow()

    private val _semTouched = MutableStateFlow(false)
    private val _semExpanded = MutableStateFlow(false)
    val semExpanded: StateFlow<Boolean> = _semExpanded.asStateFlow()

    private val _selectedGradeNatures = MutableStateFlow(GradeNatureCategory.entries.toSet())
    val selectedGradeNatures: StateFlow<Set<GradeNatureCategory>> = _selectedGradeNatures.asStateFlow()

    private val _excludeFail = MutableStateFlow(false)
    val excludeFail: StateFlow<Boolean> = _excludeFail.asStateFlow()

    private val _gradeSearchQuery = MutableStateFlow("")
    val gradeSearchQuery: StateFlow<String> = _gradeSearchQuery.asStateFlow()

    private val _gradeSortKey = MutableStateFlow<GradeSortKey?>(null)
    val gradeSortKey: StateFlow<GradeSortKey?> = _gradeSortKey.asStateFlow()

    private val _gradeSortAsc = MutableStateFlow(true)
    val gradeSortAsc: StateFlow<Boolean> = _gradeSortAsc.asStateFlow()

    private val _expandedGradeId = MutableStateFlow<Long?>(null)
    val expandedGradeId: StateFlow<Long?> = _expandedGradeId.asStateFlow()

    private val _gradeToast = MutableStateFlow<Pair<String, String>?>(null)
    val gradeToast: StateFlow<Pair<String, String>?> = _gradeToast.asStateFlow()
    private var gradeToastJob: Job? = null

    // 4. Course Selection (Zhengfang V-9.0 N253512) & API Monitoring State (ZERO mock data)
    private val _selectionMeta = MutableStateFlow<SelectionRoundMeta?>(null)
    val selectionMeta: StateFlow<SelectionRoundMeta?> = _selectionMeta.asStateFlow()

    private val _selectionTabs = MutableStateFlow<List<SelectionTabItem>>(emptyList())
    val selectionTabs: StateFlow<List<SelectionTabItem>> = _selectionTabs.asStateFlow()

    private val _selectionCourses = MutableStateFlow<List<SelectionCourseGroup>>(emptyList())
    val selectionCourses: StateFlow<List<SelectionCourseGroup>> = _selectionCourses.asStateFlow()

    private val _chosenCourses = MutableStateFlow<List<ChosenCourseItem>>(emptyList())
    val chosenCourses: StateFlow<List<ChosenCourseItem>> = _chosenCourses.asStateFlow()

    private val _selectionNotice = MutableStateFlow("点击「拉取课程」从正方教务加载本轮选课与已选列表")
    val selectionNotice: StateFlow<String> = _selectionNotice.asStateFlow()

    private val _isLoadingSelection = MutableStateFlow(false)
    val isLoadingSelection: StateFlow<Boolean> = _isLoadingSelection.asStateFlow()

    private val _isLoadingMoreSelection = MutableStateFlow(false)
    val isLoadingMoreSelection: StateFlow<Boolean> = _isLoadingMoreSelection.asStateFlow()

    private val _selectableSearchQuery = MutableStateFlow("")
    val selectableSearchQuery: StateFlow<String> = _selectableSearchQuery.asStateFlow()

    private val _onlyAvailableFilter = MutableStateFlow(false)
    val onlyAvailableFilter: StateFlow<Boolean> = _onlyAvailableFilter.asStateFlow()

    private val _selectionClearGradeFilter = MutableStateFlow(false)
    val selectionClearGradeFilter: StateFlow<Boolean> = _selectionClearGradeFilter.asStateFlow()

    private val _hideConflictFilter = MutableStateFlow(false)
    val hideConflictFilter: StateFlow<Boolean> = _hideConflictFilter.asStateFlow()

    private val _expandedCourseKchIds = MutableStateFlow<Set<String>>(emptySet())
    val expandedCourseKchIds: StateFlow<Set<String>> = _expandedCourseKchIds.asStateFlow()

    private val _selectionActionBusyJxbId = MutableStateFlow<String?>(null)
    val selectionActionBusyJxbId: StateFlow<String?> = _selectionActionBusyJxbId.asStateFlow()

    private val _pendingSelectionConfirm = MutableStateFlow<PendingSelectionConfirm?>(null)
    val pendingSelectionConfirm: StateFlow<PendingSelectionConfirm?> = _pendingSelectionConfirm.asStateFlow()

    private var lastSelectionTabSwitchMillis: Long = 0L
    private var selectionSessionReloadCount: Int = 0
    private var activeSelectionPageEnd: Int = 0

    private val _grabberToast = MutableStateFlow<Pair<String, String>?>(null)
    val grabberToast: StateFlow<Pair<String, String>?> = _grabberToast.asStateFlow()
    private var grabberToastJob: Job? = null

    val grabTargets: StateFlow<List<GrabTargetEntity>> = repository.allGrabTargets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isGrabberRunning = MutableStateFlow(false)
    val isGrabberRunning: StateFlow<Boolean> = _isGrabberRunning.asStateFlow()

    private val _grabAttempts = MutableStateFlow(0)
    val grabAttempts: StateFlow<Int> = _grabAttempts.asStateFlow()

    private val _autoRefresh = MutableStateFlow(true)
    val autoRefresh: StateFlow<Boolean> = _autoRefresh.asStateFlow()

    private val _refreshIntervalSec = MutableStateFlow(5)
    val refreshIntervalSec: StateFlow<Int> = _refreshIntervalSec.asStateFlow()

    private val _countdownRemainingSec = MutableStateFlow(0)
    val countdownRemainingSec: StateFlow<Int> = _countdownRemainingSec.asStateFlow()

    private val _countdownTotalSec = MutableStateFlow(0)
    val countdownTotalSec: StateFlow<Int> = _countdownTotalSec.asStateFlow()

    private val _terminalLogs = MutableStateFlow<List<TerminalLog>>(emptyList())
    val terminalLogs: StateFlow<List<TerminalLog>> = _terminalLogs.asStateFlow()

    private var grabberJob: Job? = null
    private var countdownJob: Job? = null

    // 5. Pingjiao Teaching Evaluation State (Native Zhengfang N401605 AJAX, ZERO mock data)
    private val _pingjiaoCourses = MutableStateFlow<List<PingjiaoCourseItem>>(emptyList())
    val pingjiaoCourses: StateFlow<List<PingjiaoCourseItem>> = _pingjiaoCourses.asStateFlow()

    private val _pingjiaoStats = MutableStateFlow(PingjiaoStats())
    val pingjiaoStats: StateFlow<PingjiaoStats> = _pingjiaoStats.asStateFlow()

    private val _currentPingjiaoIndex = MutableStateFlow(0)
    val currentPingjiaoIndex: StateFlow<Int> = _currentPingjiaoIndex.asStateFlow()

    private val _activePingjiaoForm = MutableStateFlow<PingjiaoFormDetail?>(null)
    val activePingjiaoForm: StateFlow<PingjiaoFormDetail?> = _activePingjiaoForm.asStateFlow()

    private val _isLoadingPingjiaoList = MutableStateFlow(false)
    val isLoadingPingjiaoList: StateFlow<Boolean> = _isLoadingPingjiaoList.asStateFlow()

    private val _isLoadingPingjiaoForm = MutableStateFlow(false)
    val isLoadingPingjiaoForm: StateFlow<Boolean> = _isLoadingPingjiaoForm.asStateFlow()

    private val _isSubmittingPingjiao = MutableStateFlow(false)
    val isSubmittingPingjiao: StateFlow<Boolean> = _isSubmittingPingjiao.asStateFlow()

    private var pingjiaoAdvanceAfterSubmit: Boolean = false

    private val _pingjiaoStatusMsg = MutableStateFlow("进入后将自动拉取正方教务评教列表")
    val pingjiaoStatusMsg: StateFlow<String> = _pingjiaoStatusMsg.asStateFlow()

    // 6. Academic Progress (N105515), Official Transcript PDF (N558020), Empty Classrooms (N2155)
    private val _academicProgress = MutableStateFlow<AcademicProgressSnapshot?>(repository.loadCachedAcademicProgress())
    val academicProgress: StateFlow<AcademicProgressSnapshot?> = _academicProgress.asStateFlow()

    private val _isLoadingAcademicProgress = MutableStateFlow(false)
    val isLoadingAcademicProgress: StateFlow<Boolean> = _isLoadingAcademicProgress.asStateFlow()

    private val _academicProgressError = MutableStateFlow<String?>(null)
    val academicProgressError: StateFlow<String?> = _academicProgressError.asStateFlow()

    private val _transcriptPdfState = MutableStateFlow<TranscriptPdfState>(TranscriptPdfState.Idle)
    val transcriptPdfState: StateFlow<TranscriptPdfState> = _transcriptPdfState.asStateFlow()

    private val _emptyRoomMeta = MutableStateFlow<EmptyRoomMeta?>(null)
    val emptyRoomMeta: StateFlow<EmptyRoomMeta?> = _emptyRoomMeta.asStateFlow()

    private val _emptyRoomBuildings = MutableStateFlow<List<EmptyRoomOption>>(emptyList())
    val emptyRoomBuildings: StateFlow<List<EmptyRoomOption>> = _emptyRoomBuildings.asStateFlow()

    private val _emptyClassrooms = MutableStateFlow<List<EmptyClassroomItem>>(emptyList())
    val emptyClassrooms: StateFlow<List<EmptyClassroomItem>> = _emptyClassrooms.asStateFlow()

    private val _isLoadingEmptyRooms = MutableStateFlow(false)
    val isLoadingEmptyRooms: StateFlow<Boolean> = _isLoadingEmptyRooms.asStateFlow()

    private val _emptyRoomError = MutableStateFlow<String?>(null)
    val emptyRoomError: StateFlow<String?> = _emptyRoomError.asStateFlow()

    private val _emptyRoomCampusId = MutableStateFlow(repository.getLastEmptyRoomCampus())
    val emptyRoomCampusId: StateFlow<String> = _emptyRoomCampusId.asStateFlow()

    private val _emptyRoomBuildingId = MutableStateFlow("")
    val emptyRoomBuildingId: StateFlow<String> = _emptyRoomBuildingId.asStateFlow()

    private val _emptyRoomCategoryId = MutableStateFlow("1") // Default 多媒体教室 (ECUT main teaching rooms)
    val emptyRoomCategoryId: StateFlow<String> = _emptyRoomCategoryId.asStateFlow()

    private val _emptyRoomPreset = MutableStateFlow("now") // now, morning, afternoon, evening, tomorrow, custom
    val emptyRoomPreset: StateFlow<String> = _emptyRoomPreset.asStateFlow()

    private val _emptyRoomWeek = MutableStateFlow(_previewWeek.value)
    val emptyRoomWeek: StateFlow<Int> = _emptyRoomWeek.asStateFlow()

    private val _emptyRoomDay = MutableStateFlow(todayDayIndex() + 1)
    val emptyRoomDay: StateFlow<Int> = _emptyRoomDay.asStateFlow()

    private val _emptyRoomSections = MutableStateFlow(computeCurrentNowSections())
    val emptyRoomSections: StateFlow<List<Int>> = _emptyRoomSections.asStateFlow()

    private val _emptyRoomMinSeats = MutableStateFlow(0)
    val emptyRoomMinSeats: StateFlow<Int> = _emptyRoomMinSeats.asStateFlow()

    private val _emptyRoomKeyword = MutableStateFlow("")
    val emptyRoomKeyword: StateFlow<String> = _emptyRoomKeyword.asStateFlow()

    // Lazy Background WebView Engine
    val webEngine: JwglxtWebEngine = JwglxtWebEngine(
        context = application,
        onPortalStageChanged = { stage, _, info ->
            _authBannerText.value = info
            when (stage) {
                JwglxtWebEngine.PortalStage.LOGIN_PAGE -> {
                    hasAutoSyncedCurrentLogin = false
                    _isOnLoginPage.value = true
                    _sessionState.value = SessionState.NOT_LOGGED_IN
                }
                JwglxtWebEngine.PortalStage.ATRUST_CENTER,
                JwglxtWebEngine.PortalStage.EHALL_READY -> {
                    _isOnLoginPage.value = false
                    if (_sessionState.value != SessionState.LIVE_JWGLXT) {
                        _sessionState.value = SessionState.PORTAL_LOGGED_IN
                    }
                }
                JwglxtWebEngine.PortalStage.JWGLXT_READY -> {
                    _isOnLoginPage.value = false
                    _sessionState.value = SessionState.LIVE_JWGLXT
                }
                JwglxtWebEngine.PortalStage.IDLE -> Unit
            }
        },
        onJwglxtReady = { baseUrl ->
            val wasAutoLoggingIn = _isAutoLoggingIn.value
            stopAutoLoginState()
            repository.saveLastJwglxtBaseUrl(baseUrl)
            _sessionState.value = SessionState.LIVE_JWGLXT
            if (wasAutoLoggingIn) {
                showGlobalToast("ok", "已自动选网（${_networkRoute.value.shortLabel}）并登录正方教务")
            }
            if (!hasAutoSyncedCurrentLogin) {
                hasAutoSyncedCurrentLogin = true
                _authBannerText.value = "✅ 已进入正方教务，正在自动拉取课表与全部成绩…"
                appendLog("已连接正方教务 ($baseUrl)，开始自动同步", LogLevel.SUCCESS)
                triggerRealSyncAll()
            }
            if (_showAuthSheet.value && !authSheetOpenedForManualBrowse) {
                autoDismissAuthSheetJob?.cancel()
                autoDismissAuthSheetJob = viewModelScope.launch {
                    delay(1000L)
                    if (_showAuthSheet.value && !authSheetOpenedForManualBrowse && _sessionState.value != SessionState.NOT_LOGGED_IN) {
                        _showAuthSheet.value = false
                    }
                }
            }
        },
        onScheduleFetched = { jsonStr, year, term ->
            viewModelScope.launch {
                try {
                    val parsed = repository.parseJwglxtScheduleJson(jsonStr, year, term)
                    val latestName = repository.getStudentName()
                    if (latestName.isNotBlank()) _studentName.value = latestName
                    val changed = repository.replaceSemesterCourses(year, term, parsed)
                    if (changed) {
                        repository.touchEduSnapshotUpdated()
                        markCloudScopeDirty(SyncScope.EDU_SNAPSHOT)
                    }
                    if (parsed.isNotEmpty() && (_selectedYear.value != year || _selectedTerm.value != term)) {
                        _selectedYear.value = year
                        _selectedTerm.value = term
                        val cfg = repository.getSemesterConfig(year, term)
                        _semesterConfig.value = cfg
                        _previewWeek.value = ScheduleAndExportUtils.getWeekStatus(cfg.firstMonday, cfg.totalWeeks).week
                    }
                    syncedCourseCount = parsed.size
                    _sessionState.value = SessionState.LIVE_JWGLXT
                    updateSyncBanner()
                    if (parsed.isNotEmpty()) {
                        showScheduleToast("ok", "已同步 ${year}-${year + 1} ${if (term == 1) "上" else "下"}学期 ${parsed.size} 门课")
                    } else {
                        showScheduleToast("warn", "该学期教务返回 0 门课程，可在设置中切换学期")
                    }
                } catch (e: Exception) {
                    showScheduleToast("err", "课表解析失败: ${e.message}")
                }
            }
        },
        onScheduleError = { reason ->
            _sessionState.value = if (webEngine.detectedJwglxtBase != null) SessionState.PORTAL_LOGGED_IN else SessionState.NOT_LOGGED_IN
            showScheduleToast("err", reason)
            _authBannerText.value = reason
        },
        onGradesFetched = { jsonStr ->
            viewModelScope.launch {
                try {
                    val parsed = repository.parseJwglxtGradesJson(jsonStr)
                    val latestName = repository.getStudentName()
                    if (latestName.isNotBlank()) _studentName.value = latestName
                    if (parsed.isNotEmpty()) {
                        val changed = repository.replaceAllGrades(parsed)
                        if (changed) {
                            repository.touchEduSnapshotUpdated()
                            markCloudScopeDirty(SyncScope.EDU_SNAPSHOT)
                        }
                        syncedGradeCount = parsed.size
                        _sessionState.value = SessionState.LIVE_JWGLXT
                        updateSyncBanner()
                        showGradeToast("ok", "已同步全部历史成绩，共 ${parsed.size} 条")
                        appendLog("已同步 ${parsed.size} 条成绩记录", LogLevel.SUCCESS)
                    } else {
                        showGradeToast("warn", "教务系统暂未返回成绩记录")
                    }
                } catch (e: Exception) {
                    showGradeToast("err", "成绩解析失败: ${e.message}")
                }
            }
        },
        onGradesError = { reason ->
            showGradeToast("warn", reason)
            appendLog("成绩同步提示: $reason", LogLevel.WARNING)
        },
        onGrabberEvent = { msg, level, code ->
            appendLog(msg, level, code)
        },
        onGrabSuccess = { code, detail ->
            viewModelScope.launch {
                repository.updateGrabTargetStatusByCode(code, "SELECTED", grabTargets.value)
                appendLog("🎉 $detail", LogLevel.SUCCESS, code)
                showGrabberToast("ok", "选课成功：$code")
                triggerConfetti()
            }
        },
        onSelectionSnapshotFetched = { jsonStr ->
            _isLoadingSelection.value = false
            _isLoadingMoreSelection.value = false
            try {
                val snapshot = CourseSelectionJsonParser.parseSnapshot(jsonStr)
                if (snapshot.sessionExpired) {
                    if (selectionSessionReloadCount < 1) {
                        selectionSessionReloadCount++
                        _isLoadingSelection.value = true
                        _selectionNotice.value = "教务选课会话超时，正在自动重载选课页…"
                        appendLog("选课会话超时，自动重载选课页", LogLevel.WARNING)
                        webEngine.fetchCourseSelectionSnapshot(
                            route = _networkRoute.value,
                            keyword = _selectableSearchQuery.value.trim(),
                            onlyAvailableServerSide = _onlyAvailableFilter.value,
                            clearGradeFilter = _selectionClearGradeFilter.value,
                            startPage = 1,
                            pageSize = 20,
                            isAppendPage = false,
                            forceReloadIndex = true
                        )
                    } else {
                        _selectionNotice.value = snapshot.notice.ifBlank { "教务选课会话已失效，请重新登录教务系统" }
                        showGrabberToast("warn", _selectionNotice.value, 3200L)
                    }
                } else {
                    selectionSessionReloadCount = 0
                    val prevChosen = _chosenCourses.value
                    val resolvedChosen = if (snapshot.isAppendPage && snapshot.chosen.isEmpty()) prevChosen else snapshot.chosen
                    if (!snapshot.isAppendPage) {
                        _chosenCourses.value = resolvedChosen
                    }
                    val mergedMeta = snapshot.meta.copy(
                        selectedCount = if (resolvedChosen.isNotEmpty()) {
                            resolvedChosen.map { it.kchId }.distinct().size
                        } else {
                            snapshot.meta.selectedCount
                        }
                    )
                    _selectionMeta.value = mergedMeta
                    if (snapshot.tabs.isNotEmpty()) {
                        _selectionTabs.value = snapshot.tabs
                    }
                    if (!snapshot.isAppendPage) {
                        _selectionCourses.value = snapshot.courses
                        _expandedCourseKchIds.value = emptySet()
                        activeSelectionPageEnd = snapshot.meta.loadedPageEnd
                        if (snapshot.courses.size == 1) {
                            toggleCourseGroupExpanded(snapshot.courses.first())
                        }
                    } else {
                        val existingIds = _selectionCourses.value.map { it.kchId }.toSet()
                        val appended = snapshot.courses.filter { it.kchId !in existingIds }
                        _selectionCourses.value = _selectionCourses.value + appended
                        activeSelectionPageEnd = snapshot.meta.loadedPageEnd
                    }
                    _selectionNotice.value = when {
                        snapshot.notice.isNotBlank() -> snapshot.notice
                        _selectionCourses.value.isNotEmpty() ->
                            "已加载 ${_selectionCourses.value.size} 门可选课程 · 已选 ${resolvedChosen.size} 门"
                        else -> "当前分类下暂无可选课程"
                    }
                }
            } catch (e: Exception) {
                _selectionNotice.value = "选课数据解析失败: ${e.message}"
            }
        },
        onSelectionCourseDetailsFetched = { kchId, jsonStr ->
            try {
                val group = _selectionCourses.value.firstOrNull { it.kchId == kchId }
                if (group != null) {
                    val chosenMap = _chosenCourses.value.associateBy { it.jxbId }
                    val meta = _selectionMeta.value
                    val (classes, expired) = CourseSelectionJsonParser.parseCourseDetails(
                        jsonStr = jsonStr,
                        group = group,
                        chosenMap = chosenMap,
                        studentCampusId = meta?.studentCampusId.orEmpty(),
                        crossCampusPromptEnabled = meta?.crossCampusPromptEnabled ?: false
                    )
                    if (expired) {
                        _selectionCourses.value = _selectionCourses.value.map {
                            if (it.kchId == kchId) it.copy(isLoadingDetails = false) else it
                        }
                        showGrabberToast("warn", "选课会话超时(JS-1)，正在刷新选课页…")
                        if (selectionSessionReloadCount < 1) {
                            selectionSessionReloadCount++
                            webEngine.fetchCourseSelectionSnapshot(
                                route = _networkRoute.value,
                                keyword = _selectableSearchQuery.value.trim(),
                                onlyAvailableServerSide = _onlyAvailableFilter.value,
                                clearGradeFilter = _selectionClearGradeFilter.value,
                                forceReloadIndex = true
                            )
                        }
                    } else {
                        _selectionCourses.value = _selectionCourses.value.map {
                            if (it.kchId == kchId) {
                                it.copy(
                                    detailsLoaded = true,
                                    isLoadingDetails = false,
                                    classes = classes
                                )
                            } else {
                                it
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                _selectionCourses.value = _selectionCourses.value.map {
                    if (it.kchId == kchId) it.copy(isLoadingDetails = false) else it
                }
                showGrabberToast("warn", "教学班详情解析失败: ${e.message}")
            }
        },
        onSelectionActionFeedback = { action, kchId, jxbId, success, msg, _ ->
            when (action) {
                "tab_switched" -> {
                    if (success) {
                        fetchCourseSelectionNow(isAppend = false)
                    } else {
                        _isLoadingSelection.value = false
                        showGrabberToast("warn", msg.ifBlank { "切换课程分类失败" }, 3000L)
                    }
                }
                "conflict_confirm" -> {
                    _selectionActionBusyJxbId.value = null
                    val targetCls = _selectionCourses.value
                        .asSequence()
                        .flatMap { it.classes.asSequence() }
                        .firstOrNull { it.jxbId == jxbId || (it.kchId == kchId && jxbId.isBlank()) }
                    if (targetCls != null) {
                        _pendingSelectionConfirm.value = PendingSelectionConfirm(
                            teachingClass = targetCls,
                            title = "教务选课确认",
                            message = msg,
                            skipConflictCheck = true
                        )
                    } else {
                        showGrabberToast("warn", msg, 3500L)
                    }
                }
                "select" -> {
                    _selectionActionBusyJxbId.value = null
                    val parsedJson = try { JSONObject(msg) } catch (_: Exception) { null }
                    val flag = parsedJson?.optString("flag") ?: if (success) "1" else "0"
                    val innerMsg = parsedJson?.optString("msg") ?: msg
                    val outcome = CourseSelectionParser.parseSelectResponse(flag, innerMsg)
                    if (outcome.isSuccess) {
                        showGrabberToast("ok", outcome.message, 3200L)
                        appendLog("选课成功：${outcome.message}", LogLevel.SUCCESS)
                        triggerConfetti()
                        fetchCourseSelectionNow(isAppend = false)
                    } else {
                        if (outcome.isFull && outcome.updatedSelectedCount != null) {
                            val newCount = outcome.updatedSelectedCount
                            _selectionCourses.value = _selectionCourses.value.map { grp ->
                                if (grp.kchId != kchId) grp else grp.copy(
                                    classes = grp.classes.map { c ->
                                        if (c.jxbId == jxbId) c.copy(selectedCount = newCount) else c
                                    }
                                )
                            }
                        }
                        showGrabberToast("warn", outcome.message, 3600L)
                        appendLog(outcome.message, LogLevel.WARNING)
                    }
                }
                "drop" -> {
                    _selectionActionBusyJxbId.value = null
                    val (ok, text) = CourseSelectionParser.parseDropResponse(msg)
                    if (ok) {
                        showGrabberToast("ok", text, 2800L)
                        appendLog("退选成功：$jxbId", LogLevel.SUCCESS)
                        fetchCourseSelectionNow(isAppend = false)
                    } else {
                        showGrabberToast("warn", text, 3500L)
                        appendLog("退选失败：$text", LogLevel.WARNING)
                    }
                }
                "session_expired" -> {
                    _selectionActionBusyJxbId.value = null
                    if (selectionSessionReloadCount < 1) {
                        selectionSessionReloadCount++
                        appendLog("选课会话已超时($msg)，正在自动重载选课页…", LogLevel.WARNING)
                        webEngine.openGrabberPage(_networkRoute.value)
                    }
                }
                else -> {
                    _selectionActionBusyJxbId.value = null
                }
            }
        },
        onPingjiaoListFetched = { jsonStr ->
            _isLoadingPingjiaoList.value = false
            try {
                val (parsed, stats) = PingjiaoProtocolParser.parseListAndStats(jsonStr)
                _pingjiaoCourses.value = parsed
                _pingjiaoStats.value = stats
                _currentPingjiaoIndex.value = parsed.indexOfFirst { it.isPending }.coerceAtLeast(0)
                val pending = parsed.count { it.isPending }
                _pingjiaoStatusMsg.value = if (parsed.isEmpty()) {
                    "当前暂无待评教课程"
                } else {
                    "已加载 ${parsed.size} 门评教课程（待评 $pending · 已提交 ${stats.submitted}）"
                }
            } catch (e: Exception) {
                _pingjiaoStatusMsg.value = "评教列表解析失败: ${e.message}"
            }
        },
        onPingjiaoFeedback = { statusMsg, filledCount ->
            _isLoadingPingjiaoList.value = false
            _pingjiaoStatusMsg.value = statusMsg
            if (filledCount > 0) {
                val list = _pingjiaoCourses.value.toMutableList()
                val idx = _currentPingjiaoIndex.value
                if (idx in list.indices) {
                    list[idx] = list[idx].copy(status = "已保存")
                    _pingjiaoCourses.value = list
                }
            }
        },
        onPingjiaoFormFetched = { jsonStr ->
            _isLoadingPingjiaoForm.value = false
            try {
                val curItem = _pingjiaoCourses.value.getOrNull(_currentPingjiaoIndex.value)
                val detail = PingjiaoProtocolParser.parseFormDetail(jsonStr, curItem)
                _activePingjiaoForm.value = detail
                if (detail.warningMessage.isNotBlank()) {
                    _pingjiaoStatusMsg.value = detail.warningMessage
                } else {
                    _pingjiaoStatusMsg.value = "已加载【${detail.courseName}】评价问卷（共 ${detail.questions.size} 题）"
                }
            } catch (e: Exception) {
                _pingjiaoStatusMsg.value = "评教问卷解析失败: ${e.message}"
            }
        },
        onPingjiaoActionResult = { jsonStr ->
            _isSubmittingPingjiao.value = false
            try {
                val obj = JSONObject(jsonStr)
                val courseId = obj.optString("courseId")
                val isFinal = obj.optBoolean("isFinalSubmit", false)
                val success = obj.optBoolean("success", false)
                val message = obj.optString("message").ifBlank { if (success) "操作成功" else "操作未通过" }
                _pingjiaoStatusMsg.value = message
                if (success) {
                    val updatedList = _pingjiaoCourses.value.map { c ->
                        if (c.id == courseId) {
                            c.copy(
                                status = if (isFinal) "已提交" else "已保存",
                                tjzt = if (isFinal) "1" else "0"
                            )
                        } else c
                    }
                    _pingjiaoCourses.value = updatedList
                    _pingjiaoStats.value = PingjiaoStats(
                        unrated = updatedList.count { !it.isSubmitted && !it.isSaved },
                        saved = updatedList.count { it.isSaved },
                        submitted = updatedList.count { it.isSubmitted }
                    )
                    if (isFinal) {
                        _activePingjiaoForm.value = _activePingjiaoForm.value?.copy(isSubmitted = true)
                    }
                    showGlobalToast("ok", if (isFinal) "已提交评价：$message" else "已保存评价草稿")
                    if (pingjiaoAdvanceAfterSubmit) {
                        pingjiaoAdvanceAfterSubmit = false
                        val curIdx = _currentPingjiaoIndex.value
                        val nextIdx = (curIdx + 1 until updatedList.size).firstOrNull { updatedList[it].isPending }
                            ?: updatedList.indices.firstOrNull { updatedList[it].isPending }
                        if (nextIdx != null) {
                            openPingjiaoDetail(nextIdx)
                        } else {
                            _activePingjiaoForm.value = null
                            showGlobalToast("ok", "全部待评课程已完成")
                        }
                    }
                } else {
                    pingjiaoAdvanceAfterSubmit = false
                    showGlobalToast("warn", message, 3600L)
                }
            } catch (e: Exception) {
                pingjiaoAdvanceAfterSubmit = false
                _pingjiaoStatusMsg.value = "评教提交结果解析失败: ${e.message}"
            }
        },
        onAcademicProgressFetched = { jsonStr ->
            _isLoadingAcademicProgress.value = false
            _academicProgressError.value = null
            try {
                val snapshot = repository.saveAcademicProgressCache(jsonStr)
                _academicProgress.value = snapshot
                showGradeToast("ok", "已同步最新学业进度（${snapshot.nodes.size} 个模块）")
            } catch (e: Exception) {
                _academicProgressError.value = "学业进度解析失败: ${e.message}"
                showGradeToast("err", "学业进度解析失败")
            }
        },
        onAcademicProgressError = { reason ->
            _isLoadingAcademicProgress.value = false
            _academicProgressError.value = reason
            showGradeToast("warn", reason)
        },
        onTranscriptPdfReady = { filePath, fileName, isA3 ->
            _transcriptPdfState.value = TranscriptPdfState.Ready(filePath, fileName, isA3)
        },
        onTranscriptPdfError = { reason ->
            _transcriptPdfState.value = TranscriptPdfState.Error(reason)
        },
        onEmptyRoomMetaFetched = { jsonStr ->
            try {
                val meta = repository.parseEmptyRoomMetaJson(jsonStr)
                _emptyRoomMeta.value = meta
                _emptyRoomBuildings.value = meta.buildings
                val savedCampus = _emptyRoomCampusId.value
                val validSaved = savedCampus.isNotBlank() && meta.campuses.any { it.value == savedCampus }
                val targetCampus = if (validSaved) {
                    savedCampus
                } else {
                    // Default to 广兰校园 ("04") per ECUT main campus preference
                    meta.campuses.firstOrNull { it.value == "04" || it.label.contains("广兰") }?.value
                        ?: meta.defaultCampusId.ifBlank { meta.campuses.firstOrNull()?.value ?: "" }
                }
                _emptyRoomCampusId.value = targetCampus
                if (targetCampus.isNotBlank() && targetCampus != meta.defaultCampusId) {
                    // Sync #xqh_id and building list for target campus before querying
                    webEngine.changeEmptyClassroomCampus(targetCampus)
                } else {
                    queryEmptyClassroomsNow()
                }
            } catch (e: Exception) {
                _isLoadingEmptyRooms.value = false
                _emptyRoomError.value = "空教室参数解析失败: ${e.message}"
            }
        },
        onEmptyRoomBuildingsUpdated = { jsonStr ->
            try {
                val list = repository.parseEmptyRoomBuildingsJson(jsonStr)
                _emptyRoomBuildings.value = list
                _emptyRoomBuildingId.value = ""
                queryEmptyClassroomsNow()
            } catch (_: Exception) {
                _emptyRoomBuildings.value = emptyList()
            }
        },
        onEmptyClassroomsFetched = { jsonStr ->
            _isLoadingEmptyRooms.value = false
            _emptyRoomError.value = null
            try {
                val selectedBldLabel = _emptyRoomBuildings.value
                    .firstOrNull { it.value == _emptyRoomBuildingId.value }?.label ?: ""
                val list = repository.parseEmptyClassroomsJson(jsonStr, selectedBldLabel)
                _emptyClassrooms.value = list
            } catch (e: Exception) {
                _emptyRoomError.value = "空教室数据解析失败: ${e.message}"
            }
        },
        onEmptyClassroomsError = { reason ->
            _isLoadingEmptyRooms.value = false
            _emptyRoomError.value = reason
        },
        onPageUrlChanged = { url, title ->
            _currentWebUrl.value = url
            if (title.isNotBlank()) _currentWebTitle.value = title
        },
        onLoginPageReady = { url ->
            handleLoginPageReadyForAutoLogin(url)
        },
        onLoginInjectResult = { status, detail, isBackgroundAuto ->
            handleLoginInjectResult(status, detail, isBackgroundAuto)
        }
    )

    init {
        NotificationScheduler.ensureChannels(application)
        webEngine.restoreSavedJwglxtBase(repository.getLastJwglxtBaseUrl())
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dedupeResult = repository.runStartupCourseDedupe()
                if (dedupeResult.manualDirty) {
                    cloudSyncStore.setScopeDirty(SyncScope.MANUAL_COURSES, true)
                }
                if (dedupeResult.eduDirty) {
                    repository.touchEduSnapshotUpdated()
                    cloudSyncStore.setScopeDirty(SyncScope.EDU_SNAPSHOT, true)
                }
                repository.purgeExpiredTombstones(60)
            } catch (_: Exception) {
            }
            if (cloudSyncStore.isEnabled && cloudSyncStore.loadSecret().isNotBlank()) {
                delay(1200L)
                triggerCloudSyncNow(force = false, silent = true)
            }
        }

        // Cold-start AUTO probe runs ONCE per launch (no mid-session listener overriding session switches)
        if (_autoLoginEnabled.value && hasSavedCredentials()) {
            pendingStartupAutoLogin = true
        }
        if (_networkDetectMode.value == NetworkDetectMode.AUTO) {
            reprobeNetworkNow(silent = true)
        } else {
            val forced = if (_networkDetectMode.value == NetworkDetectMode.MANUAL_CAMPUS) {
                NetworkRoute.CAMPUS_EHALL
            } else {
                NetworkRoute.ATRUST_WEBVPN
            }
            _networkRoute.value = forced
            _networkProbeDetail.value = "手动锁定：${forced.label}"
            if (pendingStartupAutoLogin) {
                pendingStartupAutoLogin = false
                maybeStartAutoLoginOnLaunch()
            }
        }

        // Keep pre-class alarms in sync whenever current semester courses change
        viewModelScope.launch {
            currentSemesterCourses.collect { list ->
                if (_preClassNotifyEnabled.value && list.isNotEmpty()) {
                    NotificationScheduler.reschedulePreClassReminders(
                        context = getApplication(),
                        courses = list,
                        config = _semesterConfig.value,
                        enabled = true,
                        leadMinutes = _preClassLeadMinutes.value
                    )
                }
            }
        }

        // Keep custom homework/task alarms in sync whenever reminders change
        viewModelScope.launch {
            allReminders.collect { list ->
                NotificationScheduler.rescheduleCustomReminders(getApplication(), list)
            }
        }

        viewModelScope.launch {
            allGrades.collect { list ->
                if (!_semTouched.value && list.isNotEmpty()) {
                    val (curY, curT) = ScheduleAndExportUtils.getCurrentAcademicSemester()
                    val curXqm = if (curT == 1) "3" else "12"
                    val currentSemKey = "$curY|$curXqm"
                    val preferredKey = list.firstOrNull { it.semKey == currentSemKey }?.semKey
                        ?: list.maxByOrNull { it.semSort }?.semKey
                    if (preferredKey != null) {
                        _selectedSemKeys.value = setOf(preferredKey)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        networkDetector.unregisterNetworkListener()
        networkProbeJob?.cancel()
        autoLoginTimeoutJob?.cancel()
        autoLoginStepJob?.cancel()
        autoDismissAuthSheetJob?.cancel()
        grabberJob?.cancel()
        countdownJob?.cancel()
        cloudSyncDebounceJob?.cancel()
        webEngine.destroy()
    }

    private fun updateSyncBanner() {
        val parts = mutableListOf<String>()
        if (syncedCourseCount > 0) parts.add("课表 $syncedCourseCount 门")
        if (syncedGradeCount > 0) parts.add("成绩 $syncedGradeCount 条")
        if (parts.isNotEmpty()) {
            val summary = "已同步 ${parts.joinToString(" · ")}"
            _syncSummaryText.value = summary
            _authBannerText.value = "✅ $summary，可点「完成返回」查看"
        }
    }

    private fun todayDayIndex(): Int {
        val cal = Calendar.getInstance()
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return if (dow == Calendar.SUNDAY) 6 else dow - 2
    }

    fun triggerConfetti() {
        viewModelScope.launch {
            _showConfetti.value = true
            delay(3000)
            _showConfetti.value = false
        }
    }

    // --- Network 172 Auto-Detection, Encrypted Credentials & Auth Handlers ---
    fun setNetworkDetectMode(mode: NetworkDetectMode) {
        _networkDetectMode.value = mode
        repository.saveNetworkDetectMode(mode)
        when (mode) {
            NetworkDetectMode.AUTO -> reprobeNetworkNow(silent = false)
            NetworkDetectMode.MANUAL_CAMPUS -> {
                _networkRoute.value = NetworkRoute.CAMPUS_EHALL
                repository.saveNetworkRoute(NetworkRoute.CAMPUS_EHALL)
                _networkProbeDetail.value = "手动锁定：校内直连 (172.20.130.13 / ehall)"
                _currentWebUrl.value = NetworkRoute.CAMPUS_EHALL.portalUrl
            }
            NetworkDetectMode.MANUAL_VPN -> {
                _networkRoute.value = NetworkRoute.ATRUST_WEBVPN
                repository.saveNetworkRoute(NetworkRoute.ATRUST_WEBVPN)
                _networkProbeDetail.value = "手动锁定：校外 aTrust WebVPN"
                _currentWebUrl.value = NetworkRoute.ATRUST_WEBVPN.portalUrl
            }
        }
    }

    fun reprobeNetworkNow(silent: Boolean = false) {
        networkProbeJob?.cancel()
        networkProbeJob = viewModelScope.launch {
            _isProbingNetwork.value = true
            if (!silent) {
                _networkProbeDetail.value = "正在探测 172.20.130.13 校园内网…"
            }
            // Small debounce when triggered by ConnectivityManager transitions
            if (silent) delay(300)
            val result = networkDetector.probeNetworkRoute()
            _isProbingNetwork.value = false
            _networkProbeDetail.value = result.detail
            if (_networkDetectMode.value == NetworkDetectMode.AUTO) {
                _networkRoute.value = result.route
                repository.saveNetworkRoute(result.route)
                if (!silent) {
                    showGlobalToast("ok", result.detail)
                }
            }
            if (pendingStartupAutoLogin) {
                pendingStartupAutoLogin = false
                maybeStartAutoLoginOnLaunch()
            }
        }
    }

    /**
     * Session-only quick route switch (e.g. from AuthWebViewSheet strip).
     * Does NOT overwrite persisted [NetworkDetectMode.AUTO] preference;
     * persistent mode changes happen strictly via [setNetworkDetectMode] in Settings/Account Hub.
     */
    fun switchNetworkRoute(route: NetworkRoute) {
        _networkRoute.value = route
        _networkProbeDetail.value = "本次会话已切换：${route.label}"
        _currentWebUrl.value = route.portalUrl
    }

    fun hasSavedCredentials(): Boolean {
        val c = _savedCredentials.value
        return c.rememberEnabled && c.username.isNotBlank() && c.password.isNotBlank()
    }

    fun setAutoLoginEnabled(enabled: Boolean, silentIfNoCreds: Boolean = false) {
        _autoLoginEnabled.value = enabled
        repository.saveAutoLoginEnabled(enabled)
        if (enabled) {
            suppressAutoLoginThisSession = false
            if (!hasSavedCredentials()) {
                if (!silentIfNoCreds) {
                    showGlobalToast("warn", "已开启启动自动登录，请先在登录页勾选「记住密码」")
                }
            } else {
                showGlobalToast("ok", "已开启启动自动选网并登录")
            }
        } else {
            pendingStartupAutoLogin = false
            stopAutoLoginState()
            showGlobalToast("ok", "已关闭启动自动登录")
        }
    }

    private fun maybeStartAutoLoginOnLaunch() {
        if (_autoLoginEnabled.value &&
            !suppressAutoLoginThisSession &&
            hasSavedCredentials() &&
            _sessionState.value == SessionState.NOT_LOGGED_IN &&
            !_isAutoLoggingIn.value
        ) {
            startAutoNetworkAndLogin(alreadyProbed = true)
        }
    }

    /**
     * Full automatic network selection + silent background login into ECUT CAS/aTrust -> jwglxt.
     * Can run automatically on startup (when enabled) or on-demand via "一键自动登录".
     */
    fun startAutoNetworkAndLogin(alreadyProbed: Boolean = false) {
        pendingStartupAutoLogin = false
        if (!hasSavedCredentials()) {
            showGlobalToast("warn", "请先输入学号密码并勾选「记住密码」")
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        suppressAutoLoginThisSession = false
        autoLoginAttemptedKeys.clear()
        autoLoginStepJob?.cancel()
        autoLoginTimeoutJob?.cancel()
        _isAutoLoggingIn.value = true
        _authBannerText.value = "正在自动选网并静默登录东华理工教务…"

        viewModelScope.launch {
            if (!alreadyProbed && _networkDetectMode.value == NetworkDetectMode.AUTO) {
                _isProbingNetwork.value = true
                val result = networkDetector.probeNetworkRoute()
                _isProbingNetwork.value = false
                _networkProbeDetail.value = result.detail
                if (_networkDetectMode.value == NetworkDetectMode.AUTO) {
                    _networkRoute.value = result.route
                    repository.saveNetworkRoute(result.route)
                }
            }

            if (!_isAutoLoggingIn.value) return@launch
            val route = _networkRoute.value
            _authBannerText.value = "已选定${route.shortLabel}通道，正在自动登录…"
            _isWebViewAttached.value = true
            // Wait briefly so Compose mounts the persistent WebView before starting navigation
            delay(180L)
            if (!_isAutoLoggingIn.value) return@launch
            webEngine.loadPortal(route)

            autoLoginTimeoutJob = viewModelScope.launch {
                delay(28_000L)
                if (_isAutoLoggingIn.value && _sessionState.value != SessionState.LIVE_JWGLXT) {
                    stopAutoLoginState()
                    _authBannerText.value = "自动登录超时，请在下方网页完成登录"
                    showGlobalToast("warn", "自动登录超时，请点顶部状态栏手动完成登录")
                }
            }
        }
    }

    private fun handleLoginPageReadyForAutoLogin(url: String) {
        if (!_isAutoLoggingIn.value || suppressAutoLoginThisSession) return
        val creds = _savedCredentials.value
        if (!creds.rememberEnabled || creds.username.isBlank() || creds.password.isBlank()) {
            stopAutoLoginState()
            return
        }

        val originKey = try {
            val uri = Uri.parse(url)
            "${uri.host ?: ""}${uri.path ?: ""}".lowercase()
        } catch (_: Exception) {
            url.substringBefore("?").lowercase()
        }

        // Prevent infinite loops / CAS account lockouts: attempt at most once per unique login page host/path
        if (originKey in autoLoginAttemptedKeys || autoLoginAttemptedKeys.size >= 2) {
            stopAutoLoginState()
            _showAuthSheet.value = true
            _authBannerText.value = "自动登录未通过，请确认账号密码或验证码后手动登录"
            showGlobalToast("warn", "自动登录未通过，已打开登录页供手动确认", 3600L)
            return
        }

        autoLoginAttemptedKeys.add(originKey)
        autoLoginStepJob?.cancel()
        autoLoginStepJob = viewModelScope.launch {
            delay(280L)
            if (_isAutoLoggingIn.value && !suppressAutoLoginThisSession) {
                webEngine.injectCredentialsToLoginPage(
                    username = creds.username,
                    password = creds.password,
                    autoSubmit = true,
                    isBackgroundAuto = true
                )
            }
        }
    }

    private fun handleLoginInjectResult(status: String, detail: String, isBackgroundAuto: Boolean) {
        if (detail.isNotBlank()) {
            _authBannerText.value = detail
        }
        when (status) {
            "captcha" -> {
                if (isBackgroundAuto || _isAutoLoggingIn.value) {
                    stopAutoLoginState()
                    _showAuthSheet.value = true
                }
                showGlobalToast("warn", detail.ifBlank { "需要输入图形验证码，请手动完成登录" }, 3800L)
            }
            "error" -> {
                if (isBackgroundAuto || _isAutoLoggingIn.value) {
                    stopAutoLoginState()
                    _showAuthSheet.value = true
                }
                showGlobalToast("err", detail.ifBlank { "登录校验未通过，请核对学号密码" }, 4000L)
            }
            "no_form" -> {
                if (isBackgroundAuto || _isAutoLoggingIn.value) {
                    stopAutoLoginState()
                    _showAuthSheet.value = true
                }
                if (!isBackgroundAuto) {
                    showGlobalToast("warn", detail.ifBlank { "当前页未检测到登录表单" })
                }
            }
            "submitted" -> {
                if (!isBackgroundAuto) {
                    _authBannerText.value = detail.ifBlank { "已填入并提交登录，等待教务跳转…" }
                }
            }
            "filled" -> {
                if (!isBackgroundAuto) {
                    _authBannerText.value = detail.ifBlank { "已填入账号与密码" }
                }
            }
        }
    }

    private fun stopAutoLoginState() {
        _isAutoLoggingIn.value = false
        autoLoginStepJob?.cancel()
        autoLoginStepJob = null
        autoLoginTimeoutJob?.cancel()
        autoLoginTimeoutJob = null
    }

    /**
     * Manual logout: cancels auto-login for current session, clears WebView cookies/storage/cache,
     * resets live session states, and optionally wipes locally remembered credentials.
     */
    fun logoutManual(clearSavedCreds: Boolean = false) {
        pendingStartupAutoLogin = false
        suppressAutoLoginThisSession = true
        stopAutoLoginState()
        if (_isGrabberRunning.value) {
            stopGrabber()
        }
        if (clearSavedCreds) {
            credentialStore.clear()
            _savedCredentials.value = credentialStore.load()
            _autoLoginEnabled.value = false
            repository.saveAutoLoginEnabled(false)
        }
        hasAutoSyncedCurrentLogin = false
        syncedCourseCount = 0
        syncedGradeCount = 0
        repository.clearLastJwglxtBaseUrl()

        _sessionState.value = SessionState.NOT_LOGGED_IN
        _isOnLoginPage.value = true
        _showAuthSheet.value = false
        _currentWebUrl.value = _networkRoute.value.portalUrl
        _currentWebTitle.value = "东华理工统一身份认证"
        _authBannerText.value = "已退出教务登录，随时可重新登录"
        _syncSummaryText.value = ""

        // Clear live session-bound lists while retaining Room offline schedule & grades
        _selectionMeta.value = null
        _selectionTabs.value = emptyList()
        _selectionCourses.value = emptyList()
        _chosenCourses.value = emptyList()
        _expandedCourseKchIds.value = emptySet()
        _pendingSelectionConfirm.value = null
        _selectionActionBusyJxbId.value = null
        _selectionNotice.value = "已退出登录，重新登录后可拉取本轮选课与已选列表"
        _pingjiaoCourses.value = emptyList()
        _pingjiaoStatusMsg.value = "已退出登录，请重新登录后拉取评教列表"
        _emptyRoomMeta.value = null
        _emptyRoomBuildings.value = emptyList()
        _emptyClassrooms.value = emptyList()
        _emptyRoomError.value = null
        _transcriptPdfState.value = TranscriptPdfState.Idle

        webEngine.logoutAndClearSession {
            showGlobalToast(
                "ok",
                if (clearSavedCreds) "已退出登录并清除记住的密码" else "已退出教务登录（本地课表与成绩已保留）"
            )
        }
    }

    fun saveAndInjectCredentials(
        username: String,
        password: String,
        remember: Boolean,
        autoSubmit: Boolean = false
    ) {
        suppressAutoLoginThisSession = false
        if (remember) {
            credentialStore.save(username, password, true)
        } else {
            credentialStore.clear()
            if (_autoLoginEnabled.value) {
                _autoLoginEnabled.value = false
                repository.saveAutoLoginEnabled(false)
            }
        }
        _savedCredentials.value = credentialStore.load()
        if (username.isNotBlank() || password.isNotBlank()) {
            webEngine.injectCredentialsToLoginPage(
                username = username.trim(),
                password = password,
                autoSubmit = autoSubmit,
                isBackgroundAuto = false
            )
        } else {
            _authBannerText.value = "请先填写学号和统一认证密码"
        }
    }

    fun clearSavedCredentials() {
        credentialStore.clear()
        _savedCredentials.value = credentialStore.load()
        if (_autoLoginEnabled.value) {
            _autoLoginEnabled.value = false
            repository.saveAutoLoginEnabled(false)
        }
        showGlobalToast("ok", "已清除本地加密保存的学号与密码")
    }

    fun openAuthWebView(targetUrl: String? = null, manualBrowse: Boolean? = null) {
        pendingStartupAutoLogin = false
        stopAutoLoginState()
        autoDismissAuthSheetJob?.cancel()
        val isPortalLogin = targetUrl == null ||
            targetUrl == NetworkRoute.CAMPUS_EHALL.portalUrl ||
            targetUrl == NetworkRoute.ATRUST_WEBVPN.portalUrl
        authSheetOpenedForManualBrowse = manualBrowse ?: (!isPortalLogin || _sessionState.value == SessionState.LIVE_JWGLXT)
        _isWebViewAttached.value = true
        _showAuthSheet.value = true
        val url = targetUrl ?: _networkRoute.value.portalUrl
        webEngine.loadUrl(url)
    }

    fun enterJwglxtFromAuthSheet() {
        _isWebViewAttached.value = true
        _authBannerText.value = "正在通过统一认证单点进入正方教务…"
        webEngine.enterJwglxtViaSso(_networkRoute.value)
    }

    fun openSsoShortcut(appId: String, hashSuffix: String = "") {
        autoDismissAuthSheetJob?.cancel()
        authSheetOpenedForManualBrowse = true
        _isWebViewAttached.value = true
        _showAuthSheet.value = true
        webEngine.loadSsoApp(_networkRoute.value, appId, hashSuffix)
    }

    fun closeAuthWebView() {
        autoDismissAuthSheetJob?.cancel()
        _showAuthSheet.value = false
    }

    fun showGlobalToast(type: String, msg: String, durationMs: Long = if (type == "err") 4200L else 2800L) {
        globalToastJob?.cancel()
        _globalToast.value = type to msg
        globalToastJob = viewModelScope.launch {
            delay(durationMs)
            _globalToast.value = null
        }
    }

    fun dismissGlobalToast() {
        globalToastJob?.cancel()
        _globalToast.value = null
    }

    fun showGrabberToast(type: String, msg: String, durationMs: Long = if (type == "err") 4000L else 2800L) {
        grabberToastJob?.cancel()
        _grabberToast.value = type to msg
        grabberToastJob = viewModelScope.launch {
            delay(durationMs)
            _grabberToast.value = null
        }
    }

    fun dismissGrabberToast() {
        grabberToastJob?.cancel()
        _grabberToast.value = null
    }

    fun showScheduleToast(type: String, msg: String, durationMs: Long = if (type == "err") 4000L else 2600L) {
        scheduleToastJob?.cancel()
        _scheduleToast.value = type to msg
        scheduleToastJob = viewModelScope.launch {
            delay(durationMs)
            _scheduleToast.value = null
        }
    }

    fun dismissScheduleToast() {
        scheduleToastJob?.cancel()
        _scheduleToast.value = null
    }

    fun showGradeToast(type: String, msg: String, durationMs: Long = if (type == "err") 4000L else 2600L) {
        gradeToastJob?.cancel()
        _gradeToast.value = type to msg
        gradeToastJob = viewModelScope.launch {
            delay(durationMs)
            _gradeToast.value = null
        }
    }

    fun dismissGradeToast() {
        gradeToastJob?.cancel()
        _gradeToast.value = null
    }

    fun updateScheduleFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.35f)
        _scheduleFontScale.value = clamped
        repository.saveScheduleFontScale(clamped)
    }

    fun syncFromJwglxtNow() {
        if (webEngine.detectedJwglxtBase.isNullOrBlank() || _sessionState.value == SessionState.NOT_LOGGED_IN) {
            if (_autoLoginEnabled.value && hasSavedCredentials() && !suppressAutoLoginThisSession) {
                showGlobalToast("ok", "正在自动选网并登录教务以同步数据…")
                startAutoNetworkAndLogin(alreadyProbed = false)
                return
            }
            showGlobalToast("warn", "请先完成统一认证登录并进入正方教务")
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        triggerRealSyncAll()
    }

    private fun triggerRealSyncAll() {
        _isWebViewAttached.value = true
        _sessionState.value = SessionState.SYNCING
        val okSchedule = webEngine.fetchScheduleFromJwglxt(_selectedYear.value, _selectedTerm.value, allowAutoDetect = true)
        val okGrades = webEngine.fetchAllGradesFromJwglxt()
        if (!okSchedule && !okGrades) {
            _sessionState.value = SessionState.NOT_LOGGED_IN
            showGlobalToast("warn", "未检测到正方教务会话，请先登录")
        }
    }

    // --- Schedule Module Handlers ---
    fun selectSemester(year: Int, term: Int, initialWeekOverride: Int? = null, initialDayOverride: Int? = null) {
        _selectedYear.value = year
        _selectedTerm.value = term
        val cfg = repository.getSemesterConfig(year, term)
        _semesterConfig.value = cfg
        val wkStatus = ScheduleAndExportUtils.getWeekStatus(cfg.firstMonday, cfg.totalWeeks)
        val targetWeek = when {
            initialWeekOverride == null -> wkStatus.week
            initialWeekOverride < 0 -> cfg.totalWeeks.coerceAtLeast(1)
            else -> initialWeekOverride.coerceIn(1, cfg.totalWeeks.coerceAtLeast(1))
        }
        _previewWeek.value = targetWeek
        if (initialDayOverride != null) {
            _selectedDayIndex.value = initialDayOverride.coerceIn(0, 6)
        }
        dismissScheduleToast()

        // Automatically fetch from live jwglxt if already authenticated
        if (_sessionState.value == SessionState.LIVE_JWGLXT && !webEngine.detectedJwglxtBase.isNullOrBlank()) {
            showScheduleToast("ok", "正在拉取 ${year}-${year + 1} ${if (term == 1) "上" else "下"}学期课表…", 2000L)
            webEngine.fetchScheduleFromJwglxt(year, term)
        }
    }

    fun setCourseColorOverride(canonicalKey: String, colorIndex: Int?) {
        repository.setCourseColorOverride(canonicalKey, colorIndex)
        _courseColorOverrides.value = repository.getCourseColorOverrides()
        repository.touchPrefsUpdated()
        markCloudScopeDirty(SyncScope.PREFS)
    }

    fun setShowWeekend(show: Boolean) {
        _showWeekend.value = show
        repository.saveShowWeekend(show)
        repository.touchPrefsUpdated()
        markCloudScopeDirty(SyncScope.PREFS)
    }

    /**
     * Updates first Monday from Material 3 DatePicker UTC midnight millis.
     * Automatically aligns to the Monday of the chosen week if the user taps Tue–Sun.
     */
    fun updateFirstMondayFromPickerMillis(utcMillis: Long) {
        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val localCal = Calendar.getInstance().apply {
            set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
            set(Calendar.MILLISECOND, 0)
        }
        val dow = localCal.get(Calendar.DAY_OF_WEEK)
        var aligned = false
        if (dow != Calendar.MONDAY) {
            val offsetToMon = if (dow == Calendar.SUNDAY) -6 else (Calendar.MONDAY - dow)
            localCal.add(Calendar.DAY_OF_MONTH, offsetToMon)
            aligned = true
        }
        val formatted = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            localCal.get(Calendar.YEAR),
            localCal.get(Calendar.MONTH) + 1,
            localCal.get(Calendar.DAY_OF_MONTH)
        )
        val updated = _semesterConfig.value.copy(firstMonday = formatted)
        _semesterConfig.value = updated
        repository.saveSemesterConfig(updated)
        repository.touchPrefsUpdated()
        markCloudScopeDirty(SyncScope.PREFS)
        val wkStatus = ScheduleAndExportUtils.getWeekStatus(updated.firstMonday, updated.totalWeeks)
        _previewWeek.value = wkStatus.week
        if (aligned) {
            showScheduleToast("ok", "已自动对齐至所在周周一 ($formatted)")
        } else {
            showScheduleToast("ok", "已设置首周周一为 $formatted")
        }
    }

    fun updateFirstMonday(dateStr: String) {
        if (!dateStr.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
            showScheduleToast("warn", "日期格式需为 YYYY-MM-DD")
            return
        }
        val cal = ScheduleAndExportUtils.parseLocalDate(dateStr)
        if (cal.get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
            showScheduleToast("warn", "所选日期不是周一，请确认首周周一日期")
        } else {
            dismissScheduleToast()
        }
        val updated = _semesterConfig.value.copy(firstMonday = dateStr)
        _semesterConfig.value = updated
        repository.saveSemesterConfig(updated)
        repository.touchPrefsUpdated()
        markCloudScopeDirty(SyncScope.PREFS)
    }

    fun updateTotalWeeks(delta: Int) {
        val next = (_semesterConfig.value.totalWeeks + delta).coerceIn(1, 30)
        val updated = _semesterConfig.value.copy(totalWeeks = next)
        _semesterConfig.value = updated
        repository.saveSemesterConfig(updated)
        repository.touchPrefsUpdated()
        markCloudScopeDirty(SyncScope.PREFS)
        if (_previewWeek.value > next) _previewWeek.value = next
    }

    fun toggleScheduleBanner(enabled: Boolean) {
        val updated = _semesterConfig.value.copy(includeBanner = enabled)
        _semesterConfig.value = updated
        repository.saveSemesterConfig(updated)
    }

    fun toggleSchedulePrac(enabled: Boolean) {
        val updated = _semesterConfig.value.copy(includePrac = enabled)
        _semesterConfig.value = updated
        repository.saveSemesterConfig(updated)
    }

    fun setPreviewWeek(week: Int) {
        val maxW = _semesterConfig.value.totalWeeks.coerceAtLeast(1)
        _previewWeek.value = week.coerceIn(1, maxW)
    }

    fun jumpToCurrentWeekAndToday() {
        val (curY, curT) = ScheduleAndExportUtils.getCurrentAcademicSemester()
        if (_selectedYear.value != curY || _selectedTerm.value != curT) {
            selectSemester(curY, curT)
        }
        val cfg = _semesterConfig.value
        val wkStatus = ScheduleAndExportUtils.getWeekStatus(cfg.firstMonday, cfg.totalWeeks)
        _previewWeek.value = wkStatus.week
        _selectedDayIndex.value = todayDayIndex()
    }

    fun setScheduleViewMode(mode: String) {
        _scheduleViewMode.value = mode
    }

    fun setSelectedDayIndex(dayIdx: Int) {
        _selectedDayIndex.value = dayIdx.coerceIn(0, 6)
    }

    fun exportScheduleIcs(context: Context) {
        val courses = currentSemesterCourses.value
        if (courses.isEmpty()) {
            showScheduleToast("warn", "当前学期暂无课程数据，请先登录并同步")
            return
        }
        val cfg = _semesterConfig.value
        val ics = ScheduleAndExportUtils.buildIcsContent(
            courses = courses,
            firstMondayStr = cfg.firstMonday,
            includeBanner = cfg.includeBanner,
            includePrac = cfg.includePrac,
            totalWeeks = cfg.totalWeeks
        )
        val termName = if (cfg.term == 1) "上" else "下"
        val fileName = "东华理工课表-${cfg.year}-${cfg.year + 1}学年${termName}学期.ics"
        val ok = ScheduleAndExportUtils.exportAndShareFile(
            context = context,
            fileName = fileName,
            content = ics,
            mimeType = "text/calendar",
            preferOpenDirect = true
        )
        if (ok) {
            showScheduleToast("ok", "已导出 ICS 日历（共 ${courses.size} 门课程）")
        }
    }

    fun exportScheduleExcel(context: Context) {
        val courses = currentSemesterCourses.value
        if (courses.isEmpty()) {
            showScheduleToast("warn", "当前学期暂无课程数据，请先登录并同步")
            return
        }
        val cfg = _semesterConfig.value
        val excelContent = ScheduleAndExportUtils.buildScheduleExcelContent(
            courses = courses,
            year = cfg.year,
            term = cfg.term
        )
        val fileName = "${cfg.year}-${cfg.year + 1}-${cfg.term} 课程表.xls"
        val ok = ScheduleAndExportUtils.exportAndShareFile(
            context = context,
            fileName = fileName,
            content = excelContent,
            mimeType = "application/vnd.ms-excel"
        )
        if (ok) {
            showScheduleToast("ok", "已导出 Excel 课表（共 ${courses.size} 门课程）")
        }
    }

    fun exportScheduleJson(context: Context) {
        val courses = currentSemesterCourses.value
        if (courses.isEmpty()) {
            showScheduleToast("warn", "当前学期暂无课程数据可导出")
            return
        }
        val cfg = _semesterConfig.value
        val json = ScheduleAndExportUtils.buildScheduleJsonContent(courses, cfg.year, cfg.term)
        val fileName = "东华理工课表-${cfg.year}-${cfg.year + 1}-${cfg.term}.json"
        val ok = ScheduleAndExportUtils.exportAndShareFile(
            context = context,
            fileName = fileName,
            content = json,
            mimeType = "application/json"
        )
        if (ok) {
            showScheduleToast("ok", "已导出 JSON 课表备份（共 ${courses.size} 门）")
        }
    }

    fun addOrUpdateManualCourse(
        existingId: Long = 0,
        name: String,
        teacher: String,
        position: String,
        day: Int,
        startSec: Int,
        endSec: Int,
        startWeek: Int,
        endWeek: Int,
        weekType: String
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            showScheduleToast("warn", "请填写课程名称")
            return
        }
        val s1 = startSec.coerceIn(1, 12)
        val s2 = endSec.coerceIn(s1, 12)
        val w1 = startWeek.coerceIn(1, 30)
        val w2 = endWeek.coerceIn(w1, 30)
        val weeks = (w1..w2).filter { w ->
            when (weekType) {
                "odd" -> w % 2 == 1
                "even" -> w % 2 == 0
                else -> true
            }
        }.ifEmpty { listOf(w1) }

        viewModelScope.launch {
            val existing = if (existingId != 0L) {
                currentSemesterCourses.value.firstOrNull { it.id == existingId }
            } else null

            val entity = CourseEntity(
                id = existingId,
                year = _selectedYear.value,
                term = _selectedTerm.value,
                name = cleanName,
                teacher = teacher.trim().ifBlank { "未知教师" },
                position = position.trim().ifBlank { "未指定地点" },
                day = day.coerceIn(1, 7),
                sectionsCsv = (s1..s2).joinToString(","),
                weeksCsv = weeks.joinToString(","),
                weekType = weekType,
                originalWeeks = ScheduleAndExportUtils.formatWeeks(weeks),
                isManual = existing?.isManual ?: true,
                syncId = existing?.syncId ?: java.util.UUID.randomUUID().toString().lowercase(),
                updatedAtMillis = System.currentTimeMillis(),
                deletedAtMillis = null
            )
            if (existing != null) {
                repository.updateCourse(entity)
            } else {
                repository.insertManualCourse(entity)
            }
            if (entity.isManual) {
                markCloudScopeDirty(SyncScope.MANUAL_COURSES)
            } else {
                repository.touchEduSnapshotUpdated()
                markCloudScopeDirty(SyncScope.EDU_SNAPSHOT)
            }
            showScheduleToast("ok", if (existingId == 0L) "已手动添加课程「$cleanName」" else "已更新课程「$cleanName」")
        }
    }

    fun deleteCourse(course: CourseEntity) {
        viewModelScope.launch {
            repository.deleteCourse(course)
            if (course.isManual) {
                markCloudScopeDirty(SyncScope.MANUAL_COURSES)
            } else {
                repository.touchEduSnapshotUpdated()
                markCloudScopeDirty(SyncScope.EDU_SNAPSHOT)
            }
            showScheduleToast("ok", "已删除「${course.cleanName}」本时段全部周次")
        }
    }

    fun deleteCourseSingleWeek(course: CourseEntity, week: Int) {
        viewModelScope.launch {
            val removedEntire = repository.deleteCourseSingleWeek(course, week)
            if (course.isManual) {
                markCloudScopeDirty(SyncScope.MANUAL_COURSES)
            } else {
                repository.touchEduSnapshotUpdated()
                markCloudScopeDirty(SyncScope.EDU_SNAPSHOT)
            }
            showScheduleToast(
                "ok",
                if (removedEntire) "已删除「${course.cleanName}」" else "已移除「${course.cleanName}」第${week}周排课"
            )
        }
    }

    fun deleteAllMatchingCourses(course: CourseEntity) {
        viewModelScope.launch {
            val key = canonicalCourseKey(course.name, course.teacher)
            val count = repository.deleteAllMatchingCourses(course.year, course.term, key)
            markCloudScopeDirty(SyncScope.MANUAL_COURSES)
            if (!course.isManual) {
                repository.touchEduSnapshotUpdated()
                markCloudScopeDirty(SyncScope.EDU_SNAPSHOT)
            }
            showScheduleToast("ok", "已删除「${course.cleanName}」共 $count 个排课时段")
        }
    }

    fun importScheduleFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val (fileName, rawText) = withContext(Dispatchers.IO) {
                    var name = uri.lastPathSegment?.substringAfterLast("/") ?: "课表文件"
                    try {
                        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                if (idx >= 0) {
                                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it }
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: ""
                    name to text
                }
                if (rawText.isBlank()) {
                    showScheduleToast("err", "文件内容为空，无法导入")
                    return@launch
                }
                val cfg = _semesterConfig.value
                val trimmed = rawText.trim().removePrefix("\uFEFF")
                val isJson = trimmed.startsWith("{") || trimmed.startsWith("[")
                val isIcs = !isJson && (trimmed.contains("BEGIN:VCALENDAR") || trimmed.contains("BEGIN:VEVENT"))
                if (!isJson && !isIcs) {
                    showScheduleToast("warn", "不支持的文件格式，请选择 JSON 或标准 ICS 文件")
                    return@launch
                }

                if (isJson) {
                    val result = ScheduleAndExportUtils.parseImportedScheduleJsonWithMeta(trimmed, cfg.year, cfg.term)
                    if (result.courses.isEmpty()) {
                        showScheduleToast("warn", "JSON 中未解析到有效课程，请检查文件内容")
                        return@launch
                    }
                    val targetY = result.detectedYear ?: cfg.year
                    val targetT = result.detectedTerm ?: cfg.term
                    _pendingScheduleImport.value = PendingScheduleImport(
                        sourceName = fileName,
                        isIcs = false,
                        rawText = trimmed,
                        detectedYear = result.detectedYear,
                        detectedTerm = result.detectedTerm,
                        targetYear = targetY,
                        targetTerm = targetT,
                        courses = result.courses.map { it.copy(year = targetY, term = targetT) },
                        replaceExisting = false
                    )
                } else {
                    val parsed = ScheduleAndExportUtils.parseImportedScheduleIcs(trimmed, cfg.year, cfg.term, cfg.firstMonday)
                    if (parsed.isEmpty()) {
                        showScheduleToast("warn", "未在当前学期日期范围内解析到有效日程，可在预览中切换目标学期或检查首周周一")
                    }
                    _pendingScheduleImport.value = PendingScheduleImport(
                        sourceName = fileName,
                        isIcs = true,
                        rawText = trimmed,
                        detectedYear = null,
                        detectedTerm = null,
                        targetYear = cfg.year,
                        targetTerm = cfg.term,
                        courses = parsed,
                        replaceExisting = false
                    )
                }
            } catch (e: Exception) {
                showScheduleToast("err", "读取导入文件失败: ${e.message}")
            }
        }
    }

    fun updatePendingImportTargetSemester(year: Int, term: Int) {
        val cur = _pendingScheduleImport.value ?: return
        val updatedCourses = if (cur.isIcs) {
            val targetCfg = repository.getSemesterConfig(year, term)
            ScheduleAndExportUtils.parseImportedScheduleIcs(cur.rawText, year, term, targetCfg.firstMonday)
        } else {
            cur.courses.map { it.copy(year = year, term = term) }
        }
        _pendingScheduleImport.value = cur.copy(
            targetYear = year,
            targetTerm = term,
            courses = updatedCourses
        )
    }

    fun togglePendingImportReplace(replace: Boolean) {
        val cur = _pendingScheduleImport.value ?: return
        _pendingScheduleImport.value = cur.copy(replaceExisting = replace)
    }

    fun confirmPendingScheduleImport() {
        val pending = _pendingScheduleImport.value ?: return
        _pendingScheduleImport.value = null
        if (pending.courses.isEmpty()) {
            showScheduleToast("warn", "当前目标学期无有效课程可导入")
            return
        }
        viewModelScope.launch {
            val (inserted, skipped) = repository.importCoursesWithMode(
                year = pending.targetYear,
                term = pending.targetTerm,
                courses = pending.courses,
                replaceTarget = pending.replaceExisting
            )
            if (_selectedYear.value != pending.targetYear || _selectedTerm.value != pending.targetTerm) {
                _selectedYear.value = pending.targetYear
                _selectedTerm.value = pending.targetTerm
                val cfg = repository.getSemesterConfig(pending.targetYear, pending.targetTerm)
                _semesterConfig.value = cfg
                _previewWeek.value = ScheduleAndExportUtils.getWeekStatus(cfg.firstMonday, cfg.totalWeeks).week
            }
            val modeTxt = if (pending.replaceExisting) "已覆盖导入" else "已合并导入"
            val skipTxt = if (skipped > 0) "（跳过 $skipped 门重复）" else ""
            markCloudScopeDirty(SyncScope.MANUAL_COURSES)
            if (pending.courses.any { !it.isManual }) {
                repository.touchEduSnapshotUpdated()
                markCloudScopeDirty(SyncScope.EDU_SNAPSHOT)
            }
            showScheduleToast("ok", "$modeTxt $inserted 门课程$skipTxt")
        }
    }

    fun dismissPendingScheduleImport() {
        _pendingScheduleImport.value = null
    }

    // --- Pre-Class Notification & Custom Homework/Task Reminder Handlers ---
    fun setPreClassNotifyEnabled(enabled: Boolean) {
        _preClassNotifyEnabled.value = enabled
        repository.savePreClassNotifyEnabled(enabled)
        repository.touchPrefsUpdated()
        markCloudScopeDirty(SyncScope.PREFS)
        val count = NotificationScheduler.reschedulePreClassReminders(
            context = getApplication(),
            courses = currentSemesterCourses.value,
            config = _semesterConfig.value,
            enabled = enabled,
            leadMinutes = _preClassLeadMinutes.value
        )
        if (enabled) {
            showScheduleToast(
                "ok",
                if (count > 0) "已开启课前提醒（未来7天已排程 $count 节）" else "已开启课前提醒（同步或添加课程后自动排程）"
            )
        } else {
            showScheduleToast("ok", "已关闭课前系统提醒")
        }
    }

    fun setPreClassLeadMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(5, 60)
        _preClassLeadMinutes.value = clamped
        repository.savePreClassLeadMinutes(clamped)
        repository.touchPrefsUpdated()
        markCloudScopeDirty(SyncScope.PREFS)
        if (_preClassNotifyEnabled.value) {
            val count = NotificationScheduler.reschedulePreClassReminders(
                context = getApplication(),
                courses = currentSemesterCourses.value,
                config = _semesterConfig.value,
                enabled = true,
                leadMinutes = clamped
            )
            showScheduleToast("ok", "已调整为课前 $clamped 分钟提醒（已更新 $count 节排程）")
        }
    }

    fun addCourseReminder(
        courseName: String,
        title: String,
        note: String,
        triggerAtMillis: Long,
        leadMinutes: Int
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            showScheduleToast("warn", "请输入提醒标题")
            return
        }
        viewModelScope.launch {
            repository.addReminder(
                CourseReminderEntity(
                    courseName = courseName.trim(),
                    title = cleanTitle,
                    note = note.trim(),
                    triggerAtMillis = triggerAtMillis,
                    leadMinutes = leadMinutes.coerceIn(0, 1440),
                    isDone = false
                )
            )
            markCloudScopeDirty(SyncScope.REMINDERS)
            showScheduleToast("ok", "已设置系统提醒「$cleanTitle」")
        }
    }

    fun updateCourseReminder(
        existing: CourseReminderEntity,
        courseName: String,
        title: String,
        note: String,
        triggerAtMillis: Long,
        leadMinutes: Int
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            showScheduleToast("warn", "请输入提醒标题")
            return
        }
        viewModelScope.launch {
            repository.updateReminder(
                existing.copy(
                    courseName = courseName.trim(),
                    title = cleanTitle,
                    note = note.trim(),
                    triggerAtMillis = triggerAtMillis,
                    leadMinutes = leadMinutes.coerceIn(0, 1440)
                )
            )
            markCloudScopeDirty(SyncScope.REMINDERS)
            showScheduleToast("ok", "已更新提醒「$cleanTitle」")
        }
    }

    fun setReminderDone(reminder: CourseReminderEntity, done: Boolean) {
        viewModelScope.launch {
            repository.toggleReminderDone(reminder.id, done)
            markCloudScopeDirty(SyncScope.REMINDERS)
        }
    }

    fun toggleReminderDone(reminder: CourseReminderEntity) {
        viewModelScope.launch {
            repository.toggleReminderDone(reminder.id, !reminder.isDone)
            markCloudScopeDirty(SyncScope.REMINDERS)
        }
    }

    fun deleteReminder(reminder: CourseReminderEntity) {
        viewModelScope.launch {
            repository.deleteReminder(reminder.id)
            markCloudScopeDirty(SyncScope.REMINDERS)
            showScheduleToast("ok", "已删除提醒「${reminder.title}」")
        }
    }

    // --- Grade & GPA Analysis Handlers ---
    fun getSemesterOptions(grades: List<GradeEntity>): List<SemesterOption> {
        return grades
            .groupBy { it.semKey }
            .map { (k, list) ->
                val first = list.first()
                SemesterOption(key = k, label = first.semLabel, sort = first.semSort)
            }
            .sortedBy { it.sort }
    }

    fun setGradeSemesterQuickMode(mode: String, allOptions: List<SemesterOption>) {
        _semTouched.value = true
        if (allOptions.isEmpty()) return
        when (mode) {
            "recent" -> _selectedSemKeys.value = setOf(allOptions.last().key)
            "year" -> {
                val latestYear = allOptions.last().key.substringBefore("|")
                _selectedSemKeys.value = allOptions
                    .filter { it.key.startsWith("$latestYear|") }
                    .map { it.key }
                    .toSet()
            }
            "all" -> _selectedSemKeys.value = emptySet()
        }
    }

    fun toggleSemesterChip(semKey: String) {
        _semTouched.value = true
        val cur = _selectedSemKeys.value.toMutableSet()
        if (cur.contains(semKey)) cur.remove(semKey) else cur.add(semKey)
        _selectedSemKeys.value = cur
    }

    fun toggleSemExpanded() {
        _semExpanded.value = !_semExpanded.value
    }

    fun toggleGradeNature(category: GradeNatureCategory) {
        val cur = _selectedGradeNatures.value.toMutableSet()
        if (cur.contains(category)) {
            cur.remove(category)
        } else {
            cur.add(category)
        }
        _selectedGradeNatures.value = cur
    }

    fun toggleExcludeFail() {
        _excludeFail.value = !_excludeFail.value
    }

    fun setGradeSearchQuery(query: String) {
        _gradeSearchQuery.value = query
    }

    fun toggleGradeSort(key: GradeSortKey) {
        if (_gradeSortKey.value == key) {
            _gradeSortAsc.value = !_gradeSortAsc.value
        } else {
            _gradeSortKey.value = key
            _gradeSortAsc.value = true
        }
    }

    fun toggleExpandedGrade(id: Long) {
        _expandedGradeId.value = if (_expandedGradeId.value == id) null else id
    }

    fun computeFilteredGrades(
        grades: List<GradeEntity>,
        semKeys: Set<String>,
        selectedNatures: Set<GradeNatureCategory>,
        excludeFail: Boolean,
        query: String,
        sortKey: GradeSortKey?,
        sortAsc: Boolean
    ): List<GradeEntity> {
        val filtered = grades.filter { g ->
            if (!selectedNatures.contains(g.natureCategory)) return@filter false
            if (excludeFail && g.isFail) return@filter false
            if (semKeys.isNotEmpty() && !semKeys.contains(g.semKey)) return@filter false
            if (query.isNotBlank() && !ScheduleAndExportUtils.matchGradeQuery(g, query)) return@filter false
            true
        }
        if (sortKey == null) return filtered
        return filtered.sortedWith { a, b ->
            val cmp = when (sortKey) {
                GradeSortKey.NAME -> a.name.compareTo(b.name)
                GradeSortKey.CREDIT -> a.credit.compareTo(b.credit)
                GradeSortKey.SCORE -> a.scoreNum.compareTo(b.scoreNum)
                GradeSortKey.POINT -> a.point.compareTo(b.point)
                GradeSortKey.CREDIT_POINT -> a.creditPoint.compareTo(b.creditPoint)
            }
            if (sortAsc) cmp else -cmp
        }
    }

    fun computeGradeStats(
        visibleGrades: List<GradeEntity>,
        failCountInScope: Int
    ): GradeStats {
        if (visibleGrades.isEmpty()) {
            return GradeStats(
                count = 0,
                totalCredit = 0.0,
                totalCreditPoint = 0.0,
                avgPoint = "-",
                gpa = "-",
                gpaNumeric = 0f,
                arithAvg = "-",
                weightedAvg = "-",
                failCount = failCountInScope
            )
        }
        var totalCredit = 0.0
        var totalCP = 0.0
        var sumScore = 0.0
        var sumWeightedScore = 0.0
        var sumPoint = 0.0
        for (g in visibleGrades) {
            totalCredit += g.credit
            totalCP += g.creditPoint
            sumScore += g.scoreNum
            sumWeightedScore += g.scoreNum * g.credit
            sumPoint += g.point
        }
        val count = visibleGrades.size
        val gpaVal = if (totalCredit > 0) totalCP / totalCredit else 0.0
        val weightVal = if (totalCredit > 0) sumWeightedScore / totalCredit else 0.0
        val arithVal = sumScore / count
        val avgPtVal = sumPoint / count

        return GradeStats(
            count = count,
            totalCredit = String.format(Locale.US, "%.1f", totalCredit).toDouble(),
            totalCreditPoint = String.format(Locale.US, "%.2f", totalCP).toDouble(),
            avgPoint = String.format(Locale.US, "%.2f", avgPtVal),
            gpa = if (totalCredit > 0) String.format(Locale.US, "%.2f", gpaVal) else "-",
            gpaNumeric = gpaVal.toFloat(),
            arithAvg = String.format(Locale.US, "%.2f", arithVal),
            weightedAvg = if (totalCredit > 0) String.format(Locale.US, "%.2f", weightVal) else "-",
            failCount = failCountInScope
        )
    }

    fun currentSemLabel(semKeys: Set<String>, allOptions: List<SemesterOption>): String {
        if (semKeys.isEmpty()) return "全部学期"
        if (semKeys.size == 1) {
            val k = semKeys.first()
            return allOptions.find { it.key == k }?.label ?: "本学期"
        }
        val labels = allOptions.filter { semKeys.contains(it.key) }.map { it.label }
        return "${labels.joinToString(" + ")}（合并）"
    }

    fun exportGradesExcel(context: Context, visibleGrades: List<GradeEntity>, semTitle: String) {
        if (visibleGrades.isEmpty()) return
        val content = ScheduleAndExportUtils.buildGradesExcelContent(visibleGrades, semTitle)
        val student = repository.getStudentName().ifBlank { "学生" }
        val safeSem = semTitle.replace(Regex("[/\\\\:*?\"<>|]"), "_")
        val fileName = "${student}_${safeSem}_成绩明细.xls"
        ScheduleAndExportUtils.exportAndShareFile(
            context = context,
            fileName = fileName,
            content = content,
            mimeType = "application/vnd.ms-excel"
        )
    }

    // --- Course Grabber Assistant Handlers (100% Real DOM Execution) ---
    private fun appendLog(msg: String, level: LogLevel = LogLevel.INFO, code: String? = null) {
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        val logItem = TerminalLog(
            time = timeFmt.format(Date()),
            message = msg,
            level = level,
            courseCode = code
        )
        val current = _terminalLogs.value.toMutableList()
        current.add(logItem)
        if (current.size > 100) current.removeAt(0)
        _terminalLogs.value = current
    }

    fun openGrabberPageInWeb() {
        _isWebViewAttached.value = true
        _showAuthSheet.value = true
        webEngine.openGrabberPage(_networkRoute.value)
    }

    // --- Native Zhengfang V-9.0 Self-Selection Course Browser Handlers ---
    fun setSelectableSearchQuery(q: String) {
        _selectableSearchQuery.value = q
    }

    fun setOnlyAvailableFilter(enabled: Boolean) {
        _onlyAvailableFilter.value = enabled
        if (_selectionMeta.value != null && webEngine.currentLoadedUrl.lowercase().contains("/xsxk/")) {
            fetchCourseSelectionNow(isAppend = false)
        }
    }

    fun toggleClearGradeFilter() {
        _selectionClearGradeFilter.value = !_selectionClearGradeFilter.value
        if (webEngine.detectedJwglxtBase != null) {
            fetchCourseSelectionNow(isAppend = false)
        }
    }

    fun setHideConflictFilter(enabled: Boolean) {
        _hideConflictFilter.value = enabled
    }

    fun fetchCourseSelectionNow(isAppend: Boolean = false, forceReloadIndex: Boolean = false) {
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            _selectionNotice.value = "尚未登录正方教务，请先完成统一认证"
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        _isWebViewAttached.value = true
        val startPage = if (isAppend) (activeSelectionPageEnd + 1).coerceAtLeast(1) else 1
        if (isAppend) {
            _isLoadingMoreSelection.value = true
        } else {
            _isLoadingSelection.value = true
            _selectionNotice.value = "正在通过正方原生接口拉取本轮选课与已选列表…"
        }
        webEngine.fetchCourseSelectionSnapshot(
            route = _networkRoute.value,
            keyword = _selectableSearchQuery.value.trim(),
            onlyAvailableServerSide = _onlyAvailableFilter.value,
            clearGradeFilter = _selectionClearGradeFilter.value,
            startPage = startPage,
            pageSize = 20,
            isAppendPage = isAppend,
            forceReloadIndex = forceReloadIndex
        )
    }

    fun selectSelectionTab(tab: SelectionTabItem) {
        if (tab.isActive) return
        val now = System.currentTimeMillis()
        val elapsedMs = now - lastSelectionTabSwitchMillis
        if (lastSelectionTabSwitchMillis > 0L && elapsedMs < 5000L) {
            val waitSec = ((5000L - elapsedMs + 999L) / 1000L).coerceAtLeast(1L)
            showGrabberToast("warn", "教务系统限制切换分类需间隔 5 秒，请 ${waitSec} 秒后再试")
            return
        }
        lastSelectionTabSwitchMillis = now
        _isLoadingSelection.value = true
        _selectionTabs.value = _selectionTabs.value.map { it.copy(isActive = it.index == tab.index) }
        webEngine.switchSelectionCategoryTab(tab)
    }

    fun toggleCourseGroupExpanded(group: SelectionCourseGroup) {
        val current = _expandedCourseKchIds.value
        if (group.kchId in current) {
            _expandedCourseKchIds.value = current - group.kchId
            return
        }
        _expandedCourseKchIds.value = current + group.kchId
        if (!group.detailsLoaded && !group.isLoadingDetails) {
            refreshCourseGroupDetails(group)
        }
    }

    fun refreshCourseGroupDetails(group: SelectionCourseGroup) {
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        _selectionCourses.value = _selectionCourses.value.map {
            if (it.kchId == group.kchId) it.copy(isLoadingDetails = true) else it
        }
        webEngine.fetchSelectionCourseDetails(group.kchId, group.cxbj, group.fxbj)
    }

    fun requestSelectTeachingClass(cls: SelectionTeachingClass, skipConflictCheck: Boolean = false) {
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        if (cls.requiresSubClassDialog) {
            showGrabberToast("warn", "该课程包含实验/子教学班，正在为你打开教务选课原页选择子班", 3200L)
            openGrabberPageInWeb()
            return
        }
        if (cls.doJxbId.isBlank()) {
            showGrabberToast("warn", "缺少教学班加密编号，请折叠后重新展开刷新该课程")
            return
        }
        if (cls.isCrossCampus && !skipConflictCheck) {
            _pendingSelectionConfirm.value = PendingSelectionConfirm(
                teachingClass = cls,
                title = "跨校区选课提示",
                message = "「${cls.courseName}」位于${cls.campusName.ifBlank { "其他校区" }}，与您当前所属校区不同，确定继续选课吗？",
                skipConflictCheck = false
            )
            return
        }
        _selectionActionBusyJxbId.value = cls.jxbId
        showGrabberToast("ok", "正在直连教务提交选课：${cls.courseName}…", 2000L)
        webEngine.submitDirectCourseSelection(cls, skipConflictCheck = skipConflictCheck)
    }

    fun confirmPendingSelection() {
        val pending = _pendingSelectionConfirm.value ?: return
        _pendingSelectionConfirm.value = null
        _selectionActionBusyJxbId.value = pending.teachingClass.jxbId
        showGrabberToast("ok", "已确认，正在提交选课：${pending.teachingClass.courseName}…", 2000L)
        webEngine.submitDirectCourseSelection(
            cls = pending.teachingClass,
            skipConflictCheck = pending.skipConflictCheck
        )
    }

    fun dismissPendingSelection() {
        _pendingSelectionConfirm.value = null
    }

    fun dropSelectedCourse(
        kchId: String,
        jxbId: String,
        doJxbId: String,
        jxbzls: Int,
        xkkzId: String,
        kklxdm: String,
        courseName: String
    ) {
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        if (doJxbId.isBlank()) {
            showGrabberToast("warn", "未获取到退课凭证，请点击上方「拉取课程」刷新后再试")
            return
        }
        _selectionActionBusyJxbId.value = jxbId
        showGrabberToast("ok", "正在提交退选：$courseName…", 2000L)
        webEngine.submitDirectCourseDrop(
            kchId = kchId,
            jxbId = jxbId,
            doJxbId = doJxbId,
            jxbzls = jxbzls,
            xkkzId = xkkzId,
            kklxdm = kklxdm
        )
    }

    fun addTeachingClassToMonitor(cls: SelectionTeachingClass) {
        val codeOrName = cls.kch.ifBlank { cls.courseName }
        val ok = addGrabTarget(
            code = codeOrName,
            priority = 1,
            replaceCode = "",
            timeFilter = cls.scheduleTime.takeIf { it.isNotBlank() && it.length <= 28 } ?: "",
            teacherFilter = cls.teacherNames.takeIf { it.isNotBlank() && it != "待定" } ?: ""
        )
        if (ok) {
            showGrabberToast("ok", "已加入捡漏监控：${cls.courseName} (${cls.teacherNames})")
        } else {
            showGrabberToast("warn", "「${cls.courseName}」已在监控队列中")
        }
    }

    fun addGrabTarget(
        code: String,
        priority: Int,
        replaceCode: String,
        timeFilter: String,
        teacherFilter: String
    ): Boolean {
        val cleanCode = code.trim()
        if (cleanCode.isEmpty()) return false
        if (grabTargets.value.any { it.code.equals(cleanCode, ignoreCase = true) }) {
            appendLog("课程 [$cleanCode] 已在监控列表中", LogLevel.WARNING)
            return false
        }
        viewModelScope.launch {
            repository.addGrabTarget(
                GrabTargetEntity(
                    code = cleanCode,
                    priority = priority.coerceAtLeast(1),
                    replaceCode = replaceCode.trim(),
                    timeFilterCsv = timeFilter.trim(),
                    teacherFilterCsv = teacherFilter.trim(),
                    status = "PENDING"
                )
            )
            appendLog("已添加 $cleanCode (优先级 P${priority.coerceAtLeast(1)})", LogLevel.SUCCESS)
        }
        return true
    }

    fun deleteGrabTarget(target: GrabTargetEntity) {
        viewModelScope.launch {
            repository.deleteGrabTarget(target.id)
            appendLog("已移除监控课程 ${target.code}", LogLevel.WARNING)
        }
    }

    fun setAutoRefresh(enabled: Boolean) {
        _autoRefresh.value = enabled
        appendLog(
            if (enabled) "开启自动轮询 (每 ${_refreshIntervalSec.value} 秒)" else "关闭自动轮询",
            LogLevel.INFO
        )
    }

    fun setRefreshIntervalSec(sec: Int) {
        // Keep >= 3s floor to avoid triggering Zhengfang server rate limits
        _refreshIntervalSec.value = sec.coerceIn(3, 60)
    }

    fun startGrabber() {
        if (_isGrabberRunning.value) return
        val targets = grabTargets.value
        if (targets.isEmpty()) {
            appendLog("请先添加待捡漏的目标课程", LogLevel.WARNING)
            showGrabberToast("warn", "请先点击「添加目标」添加至少一门待监控课程")
            return
        }
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            appendLog("尚未登录正方教务，正在打开登录窗口…", LogLevel.WARNING)
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        if (!webEngine.currentLoadedUrl.lowercase().contains("/xsxk/")) {
            appendLog("正在后台加载教务自主选课页，就绪后开始直连 API 轮询…", LogLevel.INFO)
            _isWebViewAttached.value = true
            webEngine.openGrabberPage(_networkRoute.value)
        }

        cancelCountdownSchedule()
        _isGrabberRunning.value = true
        _grabAttempts.value = 0

        grabberJob = viewModelScope.launch {
            repository.resetAllGrabTargetStatuses()
            val intervalSec = _refreshIntervalSec.value.coerceIn(3, 60)
            appendLog("已启动正方原生 API 捡漏监控（${targets.size} 门目标 · 间隔 ${intervalSec}s）", LogLevel.SUCCESS)

            while (_isGrabberRunning.value) {
                val attempt = _grabAttempts.value + 1
                _grabAttempts.value = attempt

                val pendingTargets = grabTargets.value
                    .filter { it.status == "PENDING" }
                    .sortedBy { it.priority }

                if (pendingTargets.isEmpty()) {
                    appendLog("所有目标课程均已选上，自动停止监控", LogLevel.SUCCESS)
                    _isGrabberRunning.value = false
                    break
                }

                val targetsJson = webEngine.buildTargetsJson(pendingTargets)
                webEngine.executeApiGrabStep(
                    targetsJson = targetsJson,
                    clearGradeFilter = _selectionClearGradeFilter.value
                )
                val sleepSec = _refreshIntervalSec.value.coerceIn(3, 60)
                delay(sleepSec * 1000L)
            }
        }
    }

    fun stopGrabber() {
        if (!_isGrabberRunning.value) return
        _isGrabberRunning.value = false
        grabberJob?.cancel()
        grabberJob = null
        appendLog("已停止选课监控", LogLevel.WARNING)
    }

    fun startCountdownSchedule(seconds: Int) {
        if (seconds <= 0) return
        countdownJob?.cancel()
        _countdownTotalSec.value = seconds
        _countdownRemainingSec.value = seconds
        appendLog("定时抢课已启动，将在 ${seconds} 秒后自动开抢", LogLevel.INFO)

        countdownJob = viewModelScope.launch {
            while (_countdownRemainingSec.value > 0) {
                delay(1000)
                _countdownRemainingSec.value -= 1
            }
            _countdownTotalSec.value = 0
            startGrabber()
        }
    }

    fun cancelCountdownSchedule() {
        if (countdownJob != null) {
            countdownJob?.cancel()
            countdownJob = null
            _countdownRemainingSec.value = 0
            _countdownTotalSec.value = 0
            appendLog("已取消定时抢课倒计时", LogLevel.WARNING)
        }
    }

    fun clearTerminalLogs() {
        _terminalLogs.value = emptyList()
    }

    // --- Pingjiao Teaching Evaluation Handlers (Native Zhengfang N401605 AJAX) ---
    fun fetchPingjiaoListFromJwglxt() {
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            _pingjiaoStatusMsg.value = "尚未登录正方教务，请先完成统一认证"
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        _isWebViewAttached.value = true
        _isLoadingPingjiaoList.value = true
        _pingjiaoStatusMsg.value = "正在从正方教务拉取评教课程列表…"
        val curUrl = webEngine.currentLoadedUrl.lowercase()
        if (curUrl.contains("/jwglxt") && !curUrl.contains("login_slogin")) {
            webEngine.fetchPingjiaoListAjax()
        } else {
            webEngine.openPingjiaoPage(_networkRoute.value)
        }
    }

    fun openPingjiaoInWebView() {
        val base = webEngine.detectedJwglxtBase
        if (!base.isNullOrBlank()) {
            openAuthWebView(
                targetUrl = "${base.trimEnd('/')}/xspjgl/xspj_cxXspjIndex.html?doType=details&gnmkdm=N401605&layout=default",
                manualBrowse = true
            )
        } else {
            openAuthWebView(_networkRoute.value.portalUrl, manualBrowse = true)
        }
    }

    fun openPingjiaoDetail(index: Int) {
        val list = _pingjiaoCourses.value
        if (index !in list.indices) return
        _currentPingjiaoIndex.value = index
        val item = list[index]
        _isLoadingPingjiaoForm.value = true
        _activePingjiaoForm.value = PingjiaoFormDetail(
            courseId = item.id,
            courseName = item.courseName,
            teacherName = item.teacherName,
            isSubmitted = item.isSubmitted
        )
        _pingjiaoStatusMsg.value = "正在加载【${item.courseName}】(${item.teacherName}) 评价问卷…"
        if (item.jxbId.isNotBlank()) {
            webEngine.fetchPingjiaoFormAjax(item)
        } else {
            webEngine.selectPingjiaoRowInWeb(item.id)
            _isLoadingPingjiaoForm.value = false
        }
    }

    fun closePingjiaoDetail() {
        pingjiaoAdvanceAfterSubmit = false
        _activePingjiaoForm.value = null
    }

    fun selectPingjiaoOption(questionIndex: Int, optionIndex: Int) {
        val cur = _activePingjiaoForm.value ?: return
        if (cur.isSubmitted) return
        val updated = cur.questions.mapIndexed { idx, q ->
            if (idx == questionIndex) q.copy(selectedOptionIndex = optionIndex) else q
        }
        _activePingjiaoForm.value = cur.copy(questions = updated)
    }

    fun updatePingjiaoComment(comment: String) {
        val cur = _activePingjiaoForm.value ?: return
        if (cur.isSubmitted) return
        _activePingjiaoForm.value = cur.copy(comment = comment)
    }

    fun fillActivePingjiaoForm(preset: PingjiaoFillPreset) {
        val cur = _activePingjiaoForm.value ?: return
        if (cur.isSubmitted) return
        val praise = ScheduleAndExportUtils.PRAISE_POOL.random()
        val updated = PingjiaoProtocolParser.applyFillPreset(cur, preset, praise)
        _activePingjiaoForm.value = updated
        _pingjiaoStatusMsg.value = "已按「${preset.label}」填充（预估 ${PingjiaoProtocolParser.formatEstimatedScore(updated.estimatedScore)} 分）"
    }

    fun saveActivePingjiaoForm() {
        val form = _activePingjiaoForm.value ?: return
        val item = _pingjiaoCourses.value.getOrNull(_currentPingjiaoIndex.value) ?: return
        if (!form.allQuestionsAnswered) {
            showGlobalToast("warn", "请先完成所有客观评价项或点击「填充」")
            return
        }
        pingjiaoAdvanceAfterSubmit = false
        _isSubmittingPingjiao.value = true
        webEngine.submitPingjiaoFormAjax(item, form, isFinalSubmit = false)
    }

    fun submitActivePingjiaoFormAndNext() {
        val form = _activePingjiaoForm.value ?: return
        val item = _pingjiaoCourses.value.getOrNull(_currentPingjiaoIndex.value) ?: return
        if (!form.allQuestionsAnswered) {
            showGlobalToast("warn", "请先完成所有客观评价项或点击「填充」")
            return
        }
        pingjiaoAdvanceAfterSubmit = true
        _isSubmittingPingjiao.value = true
        webEngine.submitPingjiaoFormAjax(item, form, isFinalSubmit = true)
    }

    fun selectPingjiaoCourse(index: Int) = openPingjiaoDetail(index)

    fun fillPingjiaoExcellent() = fillActivePingjiaoForm(PingjiaoFillPreset.ALL_EXCELLENT)

    fun fillPingjiaoMixed() = fillActivePingjiaoForm(PingjiaoFillPreset.ANTI_SAME_SCORE)

    fun fillPingjiaoTextOnly() = fillActivePingjiaoForm(PingjiaoFillPreset.TEXT_ONLY)

    fun saveCurrentPingjiao() = saveActivePingjiaoForm()

    fun jumpNextPendingPingjiao() {
        val list = _pingjiaoCourses.value
        if (list.isEmpty()) {
            _pingjiaoStatusMsg.value = "尚未拉取评教列表"
            return
        }
        val curIdx = _currentPingjiaoIndex.value
        val nextAfter = (curIdx + 1 until list.size).firstOrNull { list[it].isPending }
            ?: list.indices.firstOrNull { list[it].isPending }

        if (nextAfter != null) {
            openPingjiaoDetail(nextAfter)
        } else {
            _pingjiaoStatusMsg.value = "当前列表无更多待评课程"
        }
    }

    // --- Academic Progress (N105515) Handlers ---

    fun fetchAcademicProgressNow() {
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            _academicProgressError.value = "请先完成统一认证登录并进入正方教务"
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        _isWebViewAttached.value = true
        _isLoadingAcademicProgress.value = true
        _academicProgressError.value = null
        val ok = webEngine.fetchAcademicProgress()
        if (!ok) {
            _isLoadingAcademicProgress.value = false
            _academicProgressError.value = "未检测到教务会话，请先登录"
        }
    }

    fun openAcademicProgressWebPage() {
        val base = webEngine.detectedJwglxtBase
        if (!base.isNullOrBlank()) {
            openAuthWebView("$base/xsxy/xsxyqk_cxXsxyqkIndex.html?gnmkdm=N105515&layout=default")
        } else {
            openAuthWebView(_networkRoute.value.portalUrl)
        }
    }

    // --- Official Transcript PDF (N558020) Handlers ---
    private var lastTranscriptFormatLabel: String = "中文成绩单"

    fun fetchOfficialTranscriptPdf(isA3: Boolean, formatLabel: String = lastTranscriptFormatLabel) {
        val cleanFormat = formatLabel.trim().ifBlank { "中文成绩单" }
        lastTranscriptFormatLabel = cleanFormat
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            _transcriptPdfState.value = TranscriptPdfState.Error("请先登录正方教务后再获取官方成绩单")
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        _isWebViewAttached.value = true
        val paper = if (isA3) "A3" else "A4"
        _transcriptPdfState.value = TranscriptPdfState.Loading("$paper · $cleanFormat")
        val ok = webEngine.fetchOfficialTranscriptPdf(isA3, cleanFormat)
        if (!ok) {
            _transcriptPdfState.value = TranscriptPdfState.Error("未检测到教务会话，请先登录")
        }
    }

    fun dismissTranscriptPdf() {
        _transcriptPdfState.value = TranscriptPdfState.Idle
    }

    fun openTranscriptWebPage() {
        val base = webEngine.detectedJwglxtBase
        dismissTranscriptPdf()
        if (!base.isNullOrBlank()) {
            openAuthWebView("$base/bysxxcx/xscjzbdy_cxXscjzbdyIndex.html?gnmkdm=N558020&layout=default")
        } else {
            openAuthWebView(_networkRoute.value.portalUrl)
        }
    }

    // --- Empty Classroom Finder (N2155) Handlers ---

    private fun computeCurrentNowSections(): List<Int> {
        val cal = Calendar.getInstance()
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return when {
            mins < 9 * 60 + 40 -> listOf(1, 2)
            mins < 11 * 60 + 50 -> listOf(3, 4)
            mins < 15 * 60 + 40 -> listOf(5, 6)
            mins < 17 * 60 + 50 -> listOf(7, 8)
            mins < 20 * 60 + 40 -> listOf(9, 10)
            else -> listOf(11, 12)
        }
    }

    fun initEmptyClassroomFinder() {
        val cfg = _semesterConfig.value
        val curWk = ScheduleAndExportUtils.getWeekStatus(cfg.firstMonday, cfg.totalWeeks).week
        _emptyRoomWeek.value = curWk
        _emptyRoomDay.value = todayDayIndex() + 1
        if (_emptyRoomPreset.value == "now") {
            _emptyRoomSections.value = computeCurrentNowSections()
        }
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            _emptyRoomError.value = "请先登录正方教务后自动查询空闲教室"
            return
        }
        _isWebViewAttached.value = true
        _isLoadingEmptyRooms.value = true
        _emptyRoomError.value = null
        if (_emptyRoomMeta.value == null) {
            webEngine.loadEmptyClassroomMeta()
        } else {
            queryEmptyClassroomsNow()
        }
    }

    fun selectEmptyRoomPreset(preset: String) {
        _emptyRoomPreset.value = preset
        val cfg = _semesterConfig.value
        val curWk = ScheduleAndExportUtils.getWeekStatus(cfg.firstMonday, cfg.totalWeeks).week
        when (preset) {
            "now" -> {
                _emptyRoomWeek.value = curWk
                _emptyRoomDay.value = todayDayIndex() + 1
                _emptyRoomSections.value = computeCurrentNowSections()
            }
            "morning" -> {
                _emptyRoomWeek.value = curWk
                _emptyRoomDay.value = todayDayIndex() + 1
                _emptyRoomSections.value = listOf(1, 2, 3, 4)
            }
            "afternoon" -> {
                _emptyRoomWeek.value = curWk
                _emptyRoomDay.value = todayDayIndex() + 1
                _emptyRoomSections.value = listOf(5, 6, 7, 8)
            }
            "evening" -> {
                _emptyRoomWeek.value = curWk
                _emptyRoomDay.value = todayDayIndex() + 1
                _emptyRoomSections.value = listOf(9, 10, 11, 12)
            }
            "tomorrow" -> {
                val todayNum = todayDayIndex() + 1
                if (todayNum >= 7) {
                    _emptyRoomWeek.value = (curWk + 1).coerceAtMost(25)
                    _emptyRoomDay.value = 1
                } else {
                    _emptyRoomWeek.value = curWk
                    _emptyRoomDay.value = todayNum + 1
                }
                _emptyRoomSections.value = listOf(1, 2)
            }
            "custom" -> return
        }
        queryEmptyClassroomsNow()
    }

    fun selectEmptyRoomQuickSections(sections: List<Int>) {
        _emptyRoomSections.value = sections.sorted().ifEmpty { listOf(1, 2) }
        if (_emptyRoomPreset.value != "tomorrow") {
            _emptyRoomPreset.value = "custom"
        }
        queryEmptyClassroomsNow()
    }

    fun selectEmptyRoomMinSeats(minSeats: Int) {
        _emptyRoomMinSeats.value = minSeats.coerceAtLeast(0)
    }

    fun updateEmptyRoomCustomTime(week: Int, day: Int, sections: List<Int>) {
        _emptyRoomPreset.value = "custom"
        _emptyRoomWeek.value = week.coerceIn(1, 25)
        _emptyRoomDay.value = day.coerceIn(1, 7)
        _emptyRoomSections.value = sections.sorted().ifEmpty { listOf(1, 2) }
        queryEmptyClassroomsNow()
    }

    fun selectEmptyRoomCampus(campusId: String) {
        if (_emptyRoomCampusId.value == campusId) return
        _emptyRoomCampusId.value = campusId
        repository.saveLastEmptyRoomCampus(campusId)
        _emptyRoomBuildingId.value = ""
        _isLoadingEmptyRooms.value = true
        webEngine.changeEmptyClassroomCampus(campusId)
    }

    fun selectEmptyRoomBuilding(buildingId: String) {
        _emptyRoomBuildingId.value = buildingId
        queryEmptyClassroomsNow()
    }

    fun selectEmptyRoomCategory(categoryId: String) {
        _emptyRoomCategoryId.value = categoryId
        queryEmptyClassroomsNow()
    }

    fun setEmptyRoomKeyword(keyword: String) {
        _emptyRoomKeyword.value = keyword
    }

    fun queryEmptyClassroomsNow() {
        if (webEngine.detectedJwglxtBase.isNullOrBlank()) {
            _emptyRoomError.value = "尚未登录正方教务，请先完成统一认证"
            openAuthWebView(_networkRoute.value.portalUrl)
            return
        }
        val meta = _emptyRoomMeta.value
        if (meta == null) {
            _isWebViewAttached.value = true
            _isLoadingEmptyRooms.value = true
            webEngine.loadEmptyClassroomMeta()
            return
        }
        val xnm = meta.xnm.ifBlank { _selectedYear.value.toString() }
        val xqm = meta.xqm.ifBlank { if (_selectedTerm.value == 1) "3" else "12" }
        _isWebViewAttached.value = true
        _isLoadingEmptyRooms.value = true
        _emptyRoomError.value = null
        webEngine.queryEmptyClassrooms(
            xnm = xnm,
            xqm = xqm,
            campusId = _emptyRoomCampusId.value,
            buildingId = _emptyRoomBuildingId.value,
            categoryId = _emptyRoomCategoryId.value,
            week = _emptyRoomWeek.value,
            dayOfWeek = _emptyRoomDay.value,
            sections = _emptyRoomSections.value,
            keyword = _emptyRoomKeyword.value.trim()
        )
    }

    fun openEmptyClassroomWebPage() {
        val base = webEngine.detectedJwglxtBase
        if (!base.isNullOrBlank()) {
            openAuthWebView("$base/cdjy/cdjy_cxKxcdlb.html?gnmkdm=N2155&layout=default")
        } else {
            openAuthWebView(_networkRoute.value.portalUrl)
        }
    }

    // --- Cross-Platform E2EE Cloud Sync (iOS <-> Android via Cloudflare Workers) ---

    private fun buildCloudSyncUiState(
        isSyncing: Boolean = false,
        isDeletingVault: Boolean = false,
        lastError: String? = null
    ): CloudSyncUiState {
        val secret = cloudSyncStore.loadSecret()
        val hasSecret = secret.isNotBlank()
        val vaultPreview = if (hasSecret) SyncCrypto.deriveVaultId(secret).take(8) else ""
        return CloudSyncUiState(
            isEnabled = cloudSyncStore.isEnabled && hasSecret,
            isSyncing = isSyncing,
            isDeletingVault = isDeletingVault,
            endpointUrl = cloudSyncStore.endpointUrl,
            hasSecret = hasSecret,
            vaultIdPreview = vaultPreview,
            lastSyncMillis = cloudSyncStore.lastSyncMillis,
            lastSyncStatusText = cloudSyncStore.lastSyncStatusText,
            lastError = lastError,
            globalRev = cloudSyncStore.globalRev,
            scopeRevs = cloudSyncStore.allScopeRevs()
        )
    }

    fun loadSavedCloudSyncSecret(): String = cloudSyncStore.loadSecret()

    fun generateNewCloudSyncSecret(): String = SyncCrypto.generateSyncSecret()

    private fun markCloudScopeDirty(scope: SyncScope) {
        cloudSyncStore.setScopeDirty(scope, true)
        if (!cloudSyncStore.isEnabled || cloudSyncStore.loadSecret().isBlank()) return
        cloudSyncDebounceJob?.cancel()
        cloudSyncDebounceJob = viewModelScope.launch {
            delay(2500L)
            triggerCloudSyncNow(force = false, silent = true)
        }
    }

    fun saveCloudSyncConfigAndSync(endpointUrl: String, secret: String) {
        val normalizedSecret = SyncCrypto.normalizeSecret(secret)
        if (normalizedSecret.length < 8) {
            val msg = "同步密钥至少需要 8 个字符，建议使用「生成新密钥」"
            _cloudSyncState.value = buildCloudSyncUiState(lastError = msg)
            showGlobalToast("warn", msg)
            return
        }
        val validatedUrl = SyncCrypto.validateAndNormalizeEndpoint(endpointUrl).getOrElse { err ->
            val msg = err.message ?: "同步服务器地址无效"
            _cloudSyncState.value = buildCloudSyncUiState(lastError = msg)
            showGlobalToast("err", msg)
            return
        }

        val previousSecret = cloudSyncStore.loadSecret()
        val previousEndpoint = cloudSyncStore.endpointUrl
        val configChanged = previousSecret != normalizedSecret || previousEndpoint != validatedUrl

        val saved = cloudSyncStore.saveSecret(normalizedSecret)
        if (!saved) {
            val msg = "系统安全密钥库写入失败，请重试"
            _cloudSyncState.value = buildCloudSyncUiState(lastError = msg)
            showGlobalToast("err", msg)
            return
        }
        cloudSyncStore.endpointUrl = validatedUrl
        cloudSyncStore.isEnabled = true
        if (configChanged) {
            cloudSyncStore.resetSyncCursors()
            cloudSyncStore.markAllScopesDirty()
        }
        _cloudSyncState.value = buildCloudSyncUiState(lastError = null)
        triggerCloudSyncNow(force = true, silent = false)
    }

    fun triggerCloudSyncNow(force: Boolean = true, silent: Boolean = false) {
        if (_cloudSyncState.value.isSyncing || _cloudSyncState.value.isDeletingVault) return
        if (!cloudSyncStore.isEnabled || cloudSyncStore.loadSecret().isBlank()) {
            if (!silent) {
                showGlobalToast("warn", "请先配置同步密钥并开启云同步")
            }
            return
        }
        viewModelScope.launch {
            _cloudSyncState.value = buildCloudSyncUiState(isSyncing = true, lastError = null)
            try {
                val summary = cloudSyncCoordinator.syncAll(force = force)
                if (summary.prefsApplied) {
                    applySyncedPrefsToStateFlows()
                }
                _cloudSyncState.value = buildCloudSyncUiState(isSyncing = false, lastError = null)
                if (!silent) {
                    showGlobalToast("ok", "云同步完成：${summary.statusText}")
                }
            } catch (e: Exception) {
                val errMsg = e.message?.takeIf { it.isNotBlank() } ?: "云同步失败，请检查网络连接"
                _cloudSyncState.value = buildCloudSyncUiState(isSyncing = false, lastError = errMsg)
                if (!silent) {
                    showGlobalToast("err", errMsg)
                }
            }
        }
    }

    fun pauseCloudSync() {
        cloudSyncDebounceJob?.cancel()
        cloudSyncStore.isEnabled = false
        SyncCrypto.clearKeyCache()
        _cloudSyncState.value = buildCloudSyncUiState(lastError = null)
        showGlobalToast("ok", "已暂停跨端云同步（本地数据与密钥已保留）")
    }

    fun deleteCloudVaultAndDisconnect() {
        if (_cloudSyncState.value.isSyncing || _cloudSyncState.value.isDeletingVault) return
        viewModelScope.launch {
            _cloudSyncState.value = buildCloudSyncUiState(isDeletingVault = true, lastError = null)
            try {
                cloudSyncDebounceJob?.cancel()
                cloudSyncCoordinator.deleteRemoteVault()
                cloudSyncStore.isEnabled = false
                cloudSyncStore.deleteSecret()
                cloudSyncStore.resetSyncCursors()
                cloudSyncStore.lastSyncMillis = 0L
                cloudSyncStore.lastSyncStatusText = ""
                _cloudSyncState.value = buildCloudSyncUiState(isDeletingVault = false, lastError = null)
                showGlobalToast("ok", "已清空云端加密库并断开同步（本地课表与成绩已保留）")
            } catch (e: Exception) {
                val errMsg = e.message?.takeIf { it.isNotBlank() } ?: "清空云端加密库失败，请检查网络"
                _cloudSyncState.value = buildCloudSyncUiState(isDeletingVault = false, lastError = errMsg)
                showGlobalToast("err", errMsg)
            }
        }
    }

    private fun applySyncedPrefsToStateFlows() {
        _courseColorOverrides.value = repository.getCourseColorOverrides()
        _showWeekend.value = repository.isShowWeekend()
        val updatedCfg = repository.getSemesterConfig(_selectedYear.value, _selectedTerm.value)
        _semesterConfig.value = updatedCfg
        val wkStatus = ScheduleAndExportUtils.getWeekStatus(updatedCfg.firstMonday, updatedCfg.totalWeeks)
        _previewWeek.value = wkStatus.week

        val notifyEnabled = repository.isPreClassNotifyEnabled()
        val leadMins = repository.getPreClassLeadMinutes()
        _preClassNotifyEnabled.value = notifyEnabled
        _preClassLeadMinutes.value = leadMins
        NotificationScheduler.reschedulePreClassReminders(
            context = getApplication(),
            courses = currentSemesterCourses.value,
            config = updatedCfg,
            enabled = notifyEnabled,
            leadMinutes = leadMins
        )
    }
}

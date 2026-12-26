package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.AccountHubBottomSheet
import com.example.ui.components.ConfettiOverlay
import com.example.ui.components.FloatingToastPill
import com.example.ui.components.TopSessionAndNetworkBar
import com.example.ui.screens.AuthWebViewHost
import com.example.ui.screens.CloudSyncSheet
import com.example.ui.screens.EmptyClassroomScreen
import com.example.ui.screens.GrabberScreen
import com.example.ui.screens.GradeScreen
import com.example.ui.screens.MoreScreen
import com.example.ui.screens.PdfPreviewOverlay
import com.example.ui.screens.PingjiaoScreen
import com.example.ui.screens.ScheduleImportPreviewSheet
import com.example.ui.screens.ScheduleScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ProRed
import com.example.util.ScheduleAndExportUtils
import com.example.viewmodel.EcutViewModel

private data class EcutNavTab(
    val id: String,
    val title: String,
    val navLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    private val ecutViewModel: EcutViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingScheduleIntent(intent)
        setContent {
            EcutToolkitApp(viewModel = ecutViewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingScheduleIntent(intent)
    }

    private fun handleIncomingScheduleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri: Uri = intent.data ?: return
        ecutViewModel.importScheduleFromUri(this, uri)
    }
}

@Composable
fun EcutToolkitApp(viewModel: EcutViewModel) {
    val context = LocalContext.current

    val tabs = remember {
        listOf(
            EcutNavTab(
                id = "schedule",
                title = "课表",
                navLabel = "课表",
                selectedIcon = Icons.Filled.CalendarMonth,
                unselectedIcon = Icons.Outlined.CalendarMonth
            ),
            EcutNavTab(
                id = "grade",
                title = "成绩",
                navLabel = "成绩",
                selectedIcon = Icons.Filled.BarChart,
                unselectedIcon = Icons.Outlined.BarChart
            ),
            EcutNavTab(
                id = "classroom",
                title = "教室",
                navLabel = "教室",
                selectedIcon = Icons.Filled.MeetingRoom,
                unselectedIcon = Icons.Outlined.MeetingRoom
            ),
            EcutNavTab(
                id = "more",
                title = "更多",
                navLabel = "更多",
                selectedIcon = Icons.Filled.Widgets,
                unselectedIcon = Icons.Outlined.Widgets
            )
        )
    }

    var currentTabIdx by rememberSaveable { mutableIntStateOf(0) }
    var gradeSubTab by rememberSaveable { mutableIntStateOf(0) } // 0 = 成绩单, 1 = 学业进度
    var activeToolScreen by rememberSaveable { mutableStateOf<String?>(null) } // "grabber" | "pingjiao"
    var showAccountHub by remember { mutableStateOf(false) }
    var showCloudSyncSheet by remember { mutableStateOf(false) }
    var pendingNotifyAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        pendingNotifyAction?.invoke()
        pendingNotifyAction = null
    }

    val requestNotificationPermissionAndRun: (() -> Unit) -> Unit = remember(context) {
        { action ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    action()
                } else {
                    pendingNotifyAction = action
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                action()
            }
        }
    }

    val currentTab = tabs[currentTabIdx]

    // Observe Network, Auth & Global StateFlows
    val networkDetectMode by viewModel.networkDetectMode.collectAsStateWithLifecycle()
    val networkRoute by viewModel.networkRoute.collectAsStateWithLifecycle()
    val networkProbeDetail by viewModel.networkProbeDetail.collectAsStateWithLifecycle()
    val isProbingNetwork by viewModel.isProbingNetwork.collectAsStateWithLifecycle()
    val savedCredentials by viewModel.savedCredentials.collectAsStateWithLifecycle()
    val autoLoginEnabled by viewModel.autoLoginEnabled.collectAsStateWithLifecycle()
    val isAutoLoggingIn by viewModel.isAutoLoggingIn.collectAsStateWithLifecycle()
    val studentName by viewModel.studentName.collectAsStateWithLifecycle()
    val globalToast by viewModel.globalToast.collectAsStateWithLifecycle()
    val isOnLoginPage by viewModel.isOnLoginPage.collectAsStateWithLifecycle()
    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val isWebViewAttached by viewModel.isWebViewAttached.collectAsStateWithLifecycle()
    val showAuthSheet by viewModel.showAuthSheet.collectAsStateWithLifecycle()
    val currentWebUrl by viewModel.currentWebUrl.collectAsStateWithLifecycle()
    val currentWebTitle by viewModel.currentWebTitle.collectAsStateWithLifecycle()
    val authBannerText by viewModel.authBannerText.collectAsStateWithLifecycle()
    val showConfetti by viewModel.showConfetti.collectAsStateWithLifecycle()

    // Schedule states
    val selectedYear by viewModel.selectedYear.collectAsStateWithLifecycle()
    val selectedTerm by viewModel.selectedTerm.collectAsStateWithLifecycle()
    val semesterConfig by viewModel.semesterConfig.collectAsStateWithLifecycle()
    val previewWeek by viewModel.previewWeek.collectAsStateWithLifecycle()
    val scheduleViewMode by viewModel.scheduleViewMode.collectAsStateWithLifecycle()
    val selectedDayIdx by viewModel.selectedDayIndex.collectAsStateWithLifecycle()
    val scheduleFontScale by viewModel.scheduleFontScale.collectAsStateWithLifecycle()
    val semesterCourses by viewModel.currentSemesterCourses.collectAsStateWithLifecycle()
    val allReminders by viewModel.allReminders.collectAsStateWithLifecycle()
    val preClassNotifyEnabled by viewModel.preClassNotifyEnabled.collectAsStateWithLifecycle()
    val preClassLeadMinutes by viewModel.preClassLeadMinutes.collectAsStateWithLifecycle()
    val courseColorOverrides by viewModel.courseColorOverrides.collectAsStateWithLifecycle()
    val showWeekend by viewModel.showWeekend.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val pendingScheduleImport by viewModel.pendingScheduleImport.collectAsStateWithLifecycle()
    val scheduleToast by viewModel.scheduleToast.collectAsStateWithLifecycle()

    // Grade & Academic Progress states
    val allGrades by viewModel.allGrades.collectAsStateWithLifecycle()
    val selectedSemKeys by viewModel.selectedSemKeys.collectAsStateWithLifecycle()
    val semExpanded by viewModel.semExpanded.collectAsStateWithLifecycle()
    val selectedGradeNatures by viewModel.selectedGradeNatures.collectAsStateWithLifecycle()
    val excludeFail by viewModel.excludeFail.collectAsStateWithLifecycle()
    val gradeSearchQuery by viewModel.gradeSearchQuery.collectAsStateWithLifecycle()
    val gradeSortKey by viewModel.gradeSortKey.collectAsStateWithLifecycle()
    val gradeSortAsc by viewModel.gradeSortAsc.collectAsStateWithLifecycle()
    val expandedGradeId by viewModel.expandedGradeId.collectAsStateWithLifecycle()
    val gradeToast by viewModel.gradeToast.collectAsStateWithLifecycle()
    val academicProgress by viewModel.academicProgress.collectAsStateWithLifecycle()
    val isLoadingAcademicProgress by viewModel.isLoadingAcademicProgress.collectAsStateWithLifecycle()
    val academicProgressError by viewModel.academicProgressError.collectAsStateWithLifecycle()
    val transcriptPdfState by viewModel.transcriptPdfState.collectAsStateWithLifecycle()

    // Course Selection (Zhengfang V-9.0) & Monitor states
    val selectionMeta by viewModel.selectionMeta.collectAsStateWithLifecycle()
    val selectionTabs by viewModel.selectionTabs.collectAsStateWithLifecycle()
    val selectionCourses by viewModel.selectionCourses.collectAsStateWithLifecycle()
    val chosenCourses by viewModel.chosenCourses.collectAsStateWithLifecycle()
    val selectionNotice by viewModel.selectionNotice.collectAsStateWithLifecycle()
    val isLoadingSelection by viewModel.isLoadingSelection.collectAsStateWithLifecycle()
    val isLoadingMoreSelection by viewModel.isLoadingMoreSelection.collectAsStateWithLifecycle()
    val selectableSearchQuery by viewModel.selectableSearchQuery.collectAsStateWithLifecycle()
    val onlyAvailableFilter by viewModel.onlyAvailableFilter.collectAsStateWithLifecycle()
    val selectionClearGradeFilter by viewModel.selectionClearGradeFilter.collectAsStateWithLifecycle()
    val hideConflictFilter by viewModel.hideConflictFilter.collectAsStateWithLifecycle()
    val expandedCourseKchIds by viewModel.expandedCourseKchIds.collectAsStateWithLifecycle()
    val selectionActionBusyJxbId by viewModel.selectionActionBusyJxbId.collectAsStateWithLifecycle()
    val pendingSelectionConfirm by viewModel.pendingSelectionConfirm.collectAsStateWithLifecycle()
    val grabberToast by viewModel.grabberToast.collectAsStateWithLifecycle()
    val grabTargets by viewModel.grabTargets.collectAsStateWithLifecycle()
    val isGrabberRunning by viewModel.isGrabberRunning.collectAsStateWithLifecycle()
    val grabAttempts by viewModel.grabAttempts.collectAsStateWithLifecycle()
    val refreshIntervalSec by viewModel.refreshIntervalSec.collectAsStateWithLifecycle()
    val countdownRemainingSec by viewModel.countdownRemainingSec.collectAsStateWithLifecycle()
    val terminalLogs by viewModel.terminalLogs.collectAsStateWithLifecycle()

    // Pingjiao & Empty Classroom states
    val pingjiaoCourses by viewModel.pingjiaoCourses.collectAsStateWithLifecycle()
    val pingjiaoStats by viewModel.pingjiaoStats.collectAsStateWithLifecycle()
    val currentPingjiaoIdx by viewModel.currentPingjiaoIndex.collectAsStateWithLifecycle()
    val activePingjiaoForm by viewModel.activePingjiaoForm.collectAsStateWithLifecycle()
    val isLoadingPingjiaoList by viewModel.isLoadingPingjiaoList.collectAsStateWithLifecycle()
    val isLoadingPingjiaoForm by viewModel.isLoadingPingjiaoForm.collectAsStateWithLifecycle()
    val isSubmittingPingjiao by viewModel.isSubmittingPingjiao.collectAsStateWithLifecycle()
    val pingjiaoStatusMsg by viewModel.pingjiaoStatusMsg.collectAsStateWithLifecycle()
    val emptyRoomMeta by viewModel.emptyRoomMeta.collectAsStateWithLifecycle()
    val emptyRoomBuildings by viewModel.emptyRoomBuildings.collectAsStateWithLifecycle()
    val emptyClassrooms by viewModel.emptyClassrooms.collectAsStateWithLifecycle()
    val isLoadingEmptyRooms by viewModel.isLoadingEmptyRooms.collectAsStateWithLifecycle()
    val emptyRoomError by viewModel.emptyRoomError.collectAsStateWithLifecycle()
    val emptyRoomCampusId by viewModel.emptyRoomCampusId.collectAsStateWithLifecycle()
    val emptyRoomBuildingId by viewModel.emptyRoomBuildingId.collectAsStateWithLifecycle()
    val emptyRoomCategoryId by viewModel.emptyRoomCategoryId.collectAsStateWithLifecycle()
    val emptyRoomPreset by viewModel.emptyRoomPreset.collectAsStateWithLifecycle()
    val emptyRoomWeek by viewModel.emptyRoomWeek.collectAsStateWithLifecycle()
    val emptyRoomDay by viewModel.emptyRoomDay.collectAsStateWithLifecycle()
    val emptyRoomSections by viewModel.emptyRoomSections.collectAsStateWithLifecycle()
    val emptyRoomMinSeats by viewModel.emptyRoomMinSeats.collectAsStateWithLifecycle()
    val emptyRoomKeyword by viewModel.emptyRoomKeyword.collectAsStateWithLifecycle()

    val pendingPjCount = pingjiaoCourses.count { it.isPending }

    if (currentTabIdx != 0 && !showAuthSheet && activeToolScreen == null) {
        BackHandler {
            currentTabIdx = 0
        }
    }

    MyApplicationTheme {
        val primary = MaterialTheme.colorScheme.primary
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    TopSessionAndNetworkBar(
                        moduleTitle = currentTab.title,
                        networkDetectMode = networkDetectMode,
                        networkRoute = networkRoute,
                        isProbingNetwork = isProbingNetwork,
                        isAutoLoggingIn = isAutoLoggingIn,
                        sessionState = sessionState,
                        onOpenAccountHub = { showAccountHub = true },
                        onSyncNow = { viewModel.syncFromJwglxtNow() }
                    )
                },
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEachIndexed { idx, tab ->
                            val selected = currentTabIdx == idx
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTabIdx = idx },
                                modifier = Modifier.testTag("nav_tab_${tab.id}"),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (tab.id == "more" && isGrabberRunning) {
                                                Badge(containerColor = ProRed) {
                                                    Text("监控", color = Color.White)
                                                }
                                            } else if (tab.id == "more" && pendingPjCount > 0) {
                                                Badge(containerColor = ProRed) {
                                                    Text("$pendingPjCount", color = Color.White)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.navLabel
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.navLabel,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = primary,
                                    selectedTextColor = primary,
                                    indicatorColor = primary.copy(alpha = 0.14f)
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab.id) {
                        "schedule" -> ScheduleScreen(
                            viewModel = viewModel,
                            selectedYear = selectedYear,
                            selectedTerm = selectedTerm,
                            semesterConfig = semesterConfig,
                            previewWeek = previewWeek,
                            viewMode = scheduleViewMode,
                            selectedDayIdx = selectedDayIdx,
                            fontScale = scheduleFontScale,
                            courses = semesterCourses,
                            reminders = allReminders,
                            courseColorOverrides = courseColorOverrides,
                            showWeekend = showWeekend,
                            preClassNotifyEnabled = preClassNotifyEnabled,
                            preClassLeadMinutes = preClassLeadMinutes,
                            toastMsg = scheduleToast,
                            onRequestNotificationPermission = requestNotificationPermissionAndRun
                        )
                        "grade" -> GradeScreen(
                            viewModel = viewModel,
                            allGrades = allGrades,
                            selectedSemKeys = selectedSemKeys,
                            semExpanded = semExpanded,
                            selectedNatures = selectedGradeNatures,
                            excludeFail = excludeFail,
                            searchQuery = gradeSearchQuery,
                            sortKey = gradeSortKey,
                            sortAsc = gradeSortAsc,
                            expandedGradeId = expandedGradeId,
                            toastMsg = gradeToast,
                            selectedSubTab = gradeSubTab,
                            onSelectSubTab = { gradeSubTab = it },
                            academicProgress = academicProgress,
                            isLoadingAcademicProgress = isLoadingAcademicProgress,
                            academicProgressError = academicProgressError,
                            onRequestTranscriptPdf = { isA3, formatLabel -> viewModel.fetchOfficialTranscriptPdf(isA3, formatLabel) }
                        )
                        "classroom" -> EmptyClassroomScreen(
                            viewModel = viewModel,
                            meta = emptyRoomMeta,
                            buildings = emptyRoomBuildings,
                            classrooms = emptyClassrooms,
                            isLoading = isLoadingEmptyRooms,
                            errorMessage = emptyRoomError,
                            campusId = emptyRoomCampusId,
                            buildingId = emptyRoomBuildingId,
                            categoryId = emptyRoomCategoryId,
                            preset = emptyRoomPreset,
                            week = emptyRoomWeek,
                            day = emptyRoomDay,
                            sections = emptyRoomSections,
                            minSeats = emptyRoomMinSeats,
                            keyword = emptyRoomKeyword,
                            isEmbeddedTab = true,
                            onBack = { currentTabIdx = 0 }
                        )
                        "more" -> MoreScreen(
                            studentName = studentName,
                            networkDetectMode = networkDetectMode,
                            networkRoute = networkRoute,
                            networkProbeDetail = networkProbeDetail,
                            isProbingNetwork = isProbingNetwork,
                            sessionState = sessionState,
                            savedCredentials = savedCredentials,
                            autoLoginEnabled = autoLoginEnabled,
                            isAutoLoggingIn = isAutoLoggingIn,
                            isGrabberRunning = isGrabberRunning,
                            pendingPingjiaoCount = pendingPjCount,
                            preClassNotifyEnabled = preClassNotifyEnabled,
                            preClassLeadMinutes = preClassLeadMinutes,
                            cloudSyncState = cloudSyncState,
                            onOpenCloudSync = { showCloudSyncSheet = true },
                            onQuickCloudSync = { viewModel.triggerCloudSyncNow(force = true, silent = false) },
                            onSelectDetectMode = { viewModel.setNetworkDetectMode(it) },
                            onReprobeNow = { viewModel.reprobeNetworkNow(silent = false) },
                            onOpenAuthSheet = { url -> viewModel.openAuthWebView(url) },
                            onToggleAutoLogin = { viewModel.setAutoLoginEnabled(it) },
                            onTriggerAutoLoginNow = { viewModel.startAutoNetworkAndLogin(alreadyProbed = false) },
                            onLogout = { clearCreds -> viewModel.logoutManual(clearCreds) },
                            onClearSavedCredentials = { viewModel.clearSavedCredentials() },
                            onTogglePreClassNotify = { enabled ->
                                if (enabled) {
                                    requestNotificationPermissionAndRun { viewModel.setPreClassNotifyEnabled(true) }
                                } else {
                                    viewModel.setPreClassNotifyEnabled(false)
                                }
                            },
                            onSelectLeadMinutes = { viewModel.setPreClassLeadMinutes(it) },
                            onOpenGrabber = { activeToolScreen = "grabber" },
                            onOpenPingjiao = { activeToolScreen = "pingjiao" },
                            onRequestTranscriptPdf = { isA3, formatLabel -> viewModel.fetchOfficialTranscriptPdf(isA3, formatLabel) },
                            onOpenAcademicProgress = {
                                gradeSubTab = 1
                                currentTabIdx = 1
                                if (academicProgress == null) {
                                    viewModel.fetchAcademicProgressNow()
                                }
                            },
                            onOpenSsoApp = { appId, hash -> viewModel.openSsoShortcut(appId, hash) }
                        )
                    }
                }
            }

            // Full-Screen Tool Sub-Screens (Course Selection Grabber / Pingjiao)
            when (activeToolScreen) {
                "grabber" -> GrabberScreen(
                    viewModel = viewModel,
                    sessionState = sessionState,
                    currentSemesterCourses = semesterCourses,
                    selectionMeta = selectionMeta,
                    selectionTabs = selectionTabs,
                    selectionCourses = selectionCourses,
                    chosenCourses = chosenCourses,
                    selectionNotice = selectionNotice,
                    isLoadingSelection = isLoadingSelection,
                    isLoadingMoreSelection = isLoadingMoreSelection,
                    selectableSearchQuery = selectableSearchQuery,
                    onlyAvailableFilter = onlyAvailableFilter,
                    clearGradeFilter = selectionClearGradeFilter,
                    hideConflictFilter = hideConflictFilter,
                    expandedCourseKchIds = expandedCourseKchIds,
                    busyJxbId = selectionActionBusyJxbId,
                    pendingSelectionConfirm = pendingSelectionConfirm,
                    targets = grabTargets,
                    isRunning = isGrabberRunning,
                    attempts = grabAttempts,
                    refreshIntervalSec = refreshIntervalSec,
                    countdownRemainingSec = countdownRemainingSec,
                    terminalLogs = terminalLogs,
                    toastMsg = grabberToast,
                    onBack = { activeToolScreen = null }
                )
                "pingjiao" -> PingjiaoScreen(
                    viewModel = viewModel,
                    sessionState = sessionState,
                    courses = pingjiaoCourses,
                    stats = pingjiaoStats,
                    currentIndex = currentPingjiaoIdx,
                    activeForm = activePingjiaoForm,
                    isLoadingList = isLoadingPingjiaoList,
                    isLoadingForm = isLoadingPingjiaoForm,
                    isSubmitting = isSubmittingPingjiao,
                    statusMessage = pingjiaoStatusMsg,
                    onBack = { activeToolScreen = null }
                )
            }

            // Account & Network Hub BottomSheet (triggered from Top Bar pill/icon)
            if (showAccountHub) {
                AccountHubBottomSheet(
                    networkDetectMode = networkDetectMode,
                    networkRoute = networkRoute,
                    networkProbeDetail = networkProbeDetail,
                    isProbingNetwork = isProbingNetwork,
                    sessionState = sessionState,
                    savedCredentials = savedCredentials,
                    autoLoginEnabled = autoLoginEnabled,
                    isAutoLoggingIn = isAutoLoggingIn,
                    preClassNotifyEnabled = preClassNotifyEnabled,
                    preClassLeadMinutes = preClassLeadMinutes,
                    onSelectDetectMode = { viewModel.setNetworkDetectMode(it) },
                    onReprobeNow = { viewModel.reprobeNetworkNow(silent = false) },
                    onOpenAuthSheet = { url -> viewModel.openAuthWebView(url) },
                    onToggleAutoLogin = { viewModel.setAutoLoginEnabled(it) },
                    onTriggerAutoLoginNow = { viewModel.startAutoNetworkAndLogin(alreadyProbed = false) },
                    onLogout = { clearCreds -> viewModel.logoutManual(clearCreds) },
                    onClearSavedCredentials = { viewModel.clearSavedCredentials() },
                    onTogglePreClassNotify = { enabled ->
                        if (enabled) {
                            requestNotificationPermissionAndRun { viewModel.setPreClassNotifyEnabled(true) }
                        } else {
                            viewModel.setPreClassNotifyEnabled(false)
                        }
                    },
                    onSelectLeadMinutes = { viewModel.setPreClassLeadMinutes(it) },
                    onOpenSsoApp = { appId, hash -> viewModel.openSsoShortcut(appId, hash) },
                    onDismiss = { showAccountHub = false }
                )
            }

            // Cross-Platform E2EE Cloud Sync Configuration Sheet
            if (showCloudSyncSheet) {
                val initialSecret = remember(showCloudSyncSheet) { viewModel.loadSavedCloudSyncSecret() }
                CloudSyncSheet(
                    state = cloudSyncState,
                    initialSecret = initialSecret,
                    onGenerateSecret = { viewModel.generateNewCloudSyncSecret() },
                    onSaveAndSync = { endpoint, secret -> viewModel.saveCloudSyncConfigAndSync(endpoint, secret) },
                    onSyncNow = { viewModel.triggerCloudSyncNow(force = true, silent = false) },
                    onPauseSync = { viewModel.pauseCloudSync() },
                    onDeleteCloudVault = { viewModel.deleteCloudVaultAndDisconnect() },
                    onShowTip = { type, msg -> viewModel.showGlobalToast(type, msg) },
                    onDismiss = { showCloudSyncSheet = false }
                )
            }

            // Schedule Import Preview Sheet (JSON / ICS from picker or system ACTION_VIEW)
            pendingScheduleImport?.let { pending ->
                val (curAcademicY, _) = remember { ScheduleAndExportUtils.getCurrentAcademicSemester() }
                ScheduleImportPreviewSheet(
                    pending = pending,
                    curAcademicY = curAcademicY,
                    onChangeTargetSemester = { y, t -> viewModel.updatePendingImportTargetSemester(y, t) },
                    onToggleReplace = { viewModel.togglePendingImportReplace(it) },
                    onConfirm = {
                        currentTabIdx = 0
                        viewModel.confirmPendingScheduleImport()
                    },
                    onDismiss = { viewModel.dismissPendingScheduleImport() }
                )
            }

            // Official Transcript PDF Native Preview Overlay
            PdfPreviewOverlay(
                state = transcriptPdfState,
                onRetry = { isA3 -> viewModel.fetchOfficialTranscriptPdf(isA3) },
                onOpenWebFallback = { viewModel.openTranscriptWebPage() },
                onDismiss = { viewModel.dismissTranscriptPdf() }
            )

            // Persistent WebView host (lazy initialized only when user logs in or syncs)
            if (isWebViewAttached) {
                AuthWebViewHost(
                    visible = showAuthSheet,
                    viewModel = viewModel,
                    networkRoute = networkRoute,
                    sessionState = sessionState,
                    isOnLoginPage = isOnLoginPage,
                    savedCredentials = savedCredentials,
                    autoLoginEnabled = autoLoginEnabled,
                    currentUrl = currentWebUrl,
                    currentTitle = currentWebTitle,
                    bannerText = authBannerText,
                    onToggleAutoLogin = { viewModel.setAutoLoginEnabled(it, silentIfNoCreds = true) },
                    onDismiss = { viewModel.closeAuthWebView() }
                )
            }

            // Cross-Tab Global Floating Status Toast (Auto-login, Network Probe, Logout)
            FloatingToastPill(
                toast = globalToast,
                onDismiss = { viewModel.dismissGlobalToast() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 86.dp)
            )

            // Celebration Confetti Overlay
            ConfettiOverlay(visible = showConfetti)
        }
    }
}

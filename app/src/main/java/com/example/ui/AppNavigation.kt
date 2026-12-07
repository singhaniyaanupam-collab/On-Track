package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.FirestorePlannerRepository
import com.example.data.ThemePreferenceRepository
import com.example.domain.model.PlannerDataBundle
import com.example.domain.model.RescheduleSlotOption
import com.example.domain.model.StudyTask
import com.example.domain.model.ThemeMode
import com.example.ui.analytics.AnalyticsScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.calendar.CalendarScreen
import com.example.ui.components.EmptyStateCard
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.planner.DailyPlannerScreen
import com.example.ui.planner.RescheduleDialog
import com.example.ui.settings.SettingsScreen
import com.example.ui.subjects.SubjectsProgressScreen
import com.example.ui.welcome.WelcomeScreen
import com.example.ui.wizard.FeasibilityWarningDialog
import com.example.ui.wizard.SetupWizardScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
    PLANNER("Planner", Icons.Rounded.ViewAgenda),
    CALENDAR("Calendar", Icons.Rounded.CalendarMonth),
    SUBJECTS("Subjects", Icons.Rounded.MenuBook),
    ANALYTICS("Analytics", Icons.Rounded.Analytics)
}

@Composable
fun AppNavigation(
    themePreferenceRepository: ThemePreferenceRepository,
    themeMode: ThemeMode,
    auth: FirebaseAuth = Firebase.auth
) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = auth.currentUser }
        )
    } else {
        key(user.uid) {
            AuthenticatedRoot(
                currentUserId = user.uid,
                userDisplayName = user.displayName,
                userEmail = user.email,
                themePreferenceRepository = themePreferenceRepository,
                themeMode = themeMode
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedRoot(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
    themePreferenceRepository: ThemePreferenceRepository,
    themeMode: ThemeMode
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    repository = FirestorePlannerRepository(db),
                    themeRepository = themePreferenceRepository,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val uiState by viewModel.plannerState.collectAsStateWithLifecycle()
    val wizardActive by viewModel.wizardActive.collectAsStateWithLifecycle()
    val wizardStep by viewModel.wizardStep.collectAsStateWithLifecycle()
    val wizardDraft by viewModel.wizardDraft.collectAsStateWithLifecycle()
    val selectedDateIso by viewModel.selectedDateIso.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val feasibilityDialogReport by viewModel.pendingFeasibilityDialog.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    fun performSignOut() {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    when (val state = uiState) {
        UiState.Loading -> {
            Scaffold { innerPadding ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }

        is UiState.Error -> {
            Scaffold { innerPadding ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Refresh,
                        title = "Unable to Sync Planner",
                        subtitle = state.message,
                        action = {
                            Button(onClick = { performSignOut() }) {
                                Text("Sign Out & Retry")
                            }
                        }
                    )
                }
            }
        }

        is UiState.Success -> {
            val bundle = state.data
            val hasPlanner = bundle.config?.hasGeneratedPlanner == true

            if (wizardActive) {
                SetupWizardScreen(
                    step = wizardStep,
                    draft = wizardDraft,
                    isBusy = isBusy,
                    feasibilityDialogReport = feasibilityDialogReport,
                    onStepChange = viewModel::setWizardStep,
                    onClose = viewModel::exitWizard,
                    onSaveSubject = viewModel::addOrUpdateDraftSubject,
                    onDeleteSubject = viewModel::deleteDraftSubject,
                    onSetLectureDuration = viewModel::setDraftLectureDuration,
                    onSetTargetDate = viewModel::setDraftTargetDate,
                    onUpdateRoutine = viewModel::updateDraftRoutine,
                    onSetAttendsLive = viewModel::setDraftAttendsLiveClasses,
                    onSaveLiveClass = viewModel::addOrUpdateDraftLiveClass,
                    onDeleteLiveClass = viewModel::deleteDraftLiveClass,
                    onSaveActivity = viewModel::addOrUpdateDraftActivity,
                    onDeleteActivity = viewModel::deleteDraftActivity,
                    onUpdatePreferences = viewModel::updateDraftPreferences,
                    onEvaluateFeasibility = viewModel::evaluateDraftFeasibility,
                    onGenerateClick = viewModel::requestGenerateFromWizard,
                    onDismissFeasibilityDialog = viewModel::dismissFeasibilityDialog
                )
            } else if (!hasPlanner) {
                WelcomeScreen(
                    userDisplayName = userDisplayName,
                    onCreatePlannerClick = viewModel::startFreshWizard,
                    onSignOutClick = ::performSignOut
                )
            } else {
                MainPlannerShell(
                    bundle = bundle,
                    viewModel = viewModel,
                    selectedDateIso = selectedDateIso,
                    themeMode = themeMode,
                    userEmail = userEmail,
                    feasibilityDialogReport = feasibilityDialogReport,
                    snackbarHostState = snackbarHostState,
                    onSignOutClick = ::performSignOut
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainPlannerShell(
    bundle: PlannerDataBundle,
    viewModel: MainViewModel,
    selectedDateIso: String,
    themeMode: ThemeMode,
    userEmail: String?,
    feasibilityDialogReport: com.example.domain.model.PlannerFeasibilityReport?,
    snackbarHostState: SnackbarHostState,
    onSignOutClick: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AppTab.DASHBOARD) }
    var showSettings by remember { mutableStateOf(false) }

    var rescheduleTarget by remember { mutableStateOf<StudyTask?>(null) }
    var rescheduleOptions by remember { mutableStateOf<List<RescheduleSlotOption>>(emptyList()) }

    if (showSettings) {
        BackHandler { showSettings = false }
    } else if (activeTab != AppTab.DASHBOARD) {
        BackHandler { activeTab = AppTab.DASHBOARD }
    }

    if (rescheduleTarget != null) {
        RescheduleDialog(
            task = rescheduleTarget!!,
            options = rescheduleOptions,
            onDismiss = { rescheduleTarget = null },
            onConfirmOption = { opt ->
                viewModel.confirmRescheduleTask(rescheduleTarget!!, opt)
                rescheduleTarget = null
            }
        )
    }

    if (feasibilityDialogReport != null) {
        FeasibilityWarningDialog(
            report = feasibilityDialogReport,
            onAdjustPlan = viewModel::dismissFeasibilityDialog,
            onGenerateAnyway = { viewModel.regenerateFromSaved(forceProceed = true) }
        )
    }

    val summary = remember(bundle) { viewModel.computeSummary(bundle) }
    val todayTasks = remember(bundle.tasks, summary.todayIso) {
        bundle.tasks.filter { it.dateIso == summary.todayIso }
    }
    val selectedDayTasks = remember(bundle.tasks, selectedDateIso) {
        bundle.tasks.filter { it.dateIso == selectedDateIso }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (showSettings) "Settings & Routine" else activeTab.label,
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        if (!useRail) {
                            IconButton(
                                onClick = { showSettings = !showSettings },
                                modifier = Modifier.testTag("settings_icon_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Settings",
                                    tint = if (showSettings) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = !showSettings && activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { showSettings = false; activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        AppTab.entries.forEach { tab ->
                            val selected = !showSettings && activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { showSettings = false; activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                        NavigationRailItem(
                            selected = showSettings,
                            onClick = { showSettings = true },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (showSettings) {
                        SettingsScreen(
                            config = bundle.config,
                            subjects = bundle.subjects,
                            liveClasses = bundle.liveClasses,
                            extraActivities = bundle.extraActivities,
                            themeMode = themeMode,
                            userEmail = userEmail,
                            onThemeModeChange = viewModel::setThemeMode,
                            onUpdateConfig = viewModel::updateSavedConfig,
                            onSaveLiveClass = viewModel::saveSavedLiveClass,
                            onDeleteLiveClass = viewModel::deleteSavedLiveClass,
                            onSaveActivity = viewModel::saveSavedExtraActivity,
                            onDeleteActivity = viewModel::deleteSavedExtraActivity,
                            onManageSubjectsClick = { showSettings = false; activeTab = AppTab.SUBJECTS },
                            onRegenerateConfirmed = { viewModel.regenerateFromSaved(false) },
                            onSignOutClick = onSignOutClick
                        )
                    } else {
                        when (activeTab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                summary = summary,
                                config = bundle.config,
                                todayTasks = todayTasks,
                                onToggleTask = viewModel::toggleTaskCompletion,
                                onOpenDailyPlanner = {
                                    viewModel.selectDate(summary.todayIso)
                                    activeTab = AppTab.PLANNER
                                },
                                onOpenSubjects = { activeTab = AppTab.SUBJECTS },
                                onRescheduleMissedTask = { missed ->
                                    rescheduleOptions = viewModel.findRescheduleOptions(missed)
                                    rescheduleTarget = missed
                                }
                            )
                            AppTab.PLANNER -> DailyPlannerScreen(
                                selectedDateIso = selectedDateIso,
                                tasksForDate = selectedDayTasks,
                                subjects = bundle.subjects,
                                onShiftDate = viewModel::shiftSelectedDate,
                                onSelectDate = viewModel::selectDate,
                                onToggleTask = viewModel::toggleTaskCompletion,
                                onSkipTask = viewModel::skipTask,
                                onFindRescheduleSlots = viewModel::findRescheduleOptions,
                                onConfirmReschedule = viewModel::confirmRescheduleTask,
                                onSaveOrUpdateTask = viewModel::saveOrUpdateManualTask,
                                onDeleteTask = viewModel::deleteTask
                            )
                            AppTab.CALENDAR -> CalendarScreen(
                                selectedDateIso = selectedDateIso,
                                config = bundle.config,
                                allTasks = bundle.tasks,
                                onSelectDate = viewModel::selectDate,
                                onOpenDayTimeline = { iso ->
                                    viewModel.selectDate(iso)
                                    activeTab = AppTab.PLANNER
                                }
                            )
                            AppTab.SUBJECTS -> SubjectsProgressScreen(
                                subjectProgress = summary.subjectProgress,
                                onSaveSubject = viewModel::saveSavedSubject,
                                onDeleteSubject = viewModel::deleteSavedSubject,
                                onRegenerateRequested = { viewModel.regenerateFromSaved(false) }
                            )
                            AppTab.ANALYTICS -> AnalyticsScreen(summary = summary)
                        }
                    }
                }
            }
        }
    }
}

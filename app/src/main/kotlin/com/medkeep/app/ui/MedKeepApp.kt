package com.medkeep.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medkeep.app.data.DocumentStorage
import com.medkeep.app.data.cloud.CloudSyncService
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.model.AppTab
import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.RecordFilter
import com.medkeep.app.model.Vaccination
import com.medkeep.app.pdf.EmergencyPdfGenerator
import com.medkeep.app.ui.components.BrandMark
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.FamilyMemberStrip
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.TealSoft
import com.medkeep.app.ui.dialogs.CaregiversDialog
import com.medkeep.app.ui.dialogs.ConfirmDeleteDialog
import com.medkeep.app.ui.dialogs.DataErasureDialog
import com.medkeep.app.ui.dialogs.EncryptionVaultDialog
import com.medkeep.app.ui.dialogs.LabReportDialog
import com.medkeep.app.ui.dialogs.MedicineDialog
import com.medkeep.app.ui.dialogs.MemberDialog
import com.medkeep.app.ui.dialogs.PrescriptionDialog
import com.medkeep.app.ui.dialogs.RefillDialog
import com.medkeep.app.ui.dialogs.VaccinationDialog
import com.medkeep.app.data.ReminderSettingsStore
import com.medkeep.app.domain.PendingDoseEvaluator
import com.medkeep.app.notifications.DoseConfirmationEvents
import com.medkeep.app.notifications.SnoozeStateStore
import com.medkeep.app.scanner.ExtractedPrescriptionDraft
import com.medkeep.app.scanner.ScannedSourcePage
import com.medkeep.app.ui.dialogs.PendingMedicinesBottomSheet
import com.medkeep.app.ui.main.MedKeepUiState
import com.medkeep.app.ui.screens.AdherenceReportSection
import com.medkeep.app.ui.screens.BpMonitorSection
import com.medkeep.app.ui.screens.CloudWorkspaceScreen
import com.medkeep.app.ui.screens.EmergencyScreen
import com.medkeep.app.ui.screens.MedsScreen
import com.medkeep.app.ui.screens.PrescriptionScanScreen
import com.medkeep.app.ui.screens.RecordsScreen
import com.medkeep.app.ui.screens.SettingsScreen
import com.medkeep.app.ui.screens.TodayScreen
import com.medkeep.app.ui.theme.MedKeepTheme
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedKeepApp(
    state: MedKeepUiState,
    openPendingSheetNonce: Int = 0,
    openPendingMemberId: Long? = null,
    onSelectMember: (Long) -> Unit,
    onSelectCaregiver: (Long) -> Unit,
    onSaveCaregiver: (Caregiver) -> Unit,
    onDeleteCaregiver: (Caregiver) -> Unit,
    onSelectTab: (AppTab) -> Unit,
    onSelectRecordFilter: (RecordFilter) -> Unit,
    onSaveMember: (FamilyMember) -> Unit,
    onDeleteMember: (FamilyMember) -> Unit,
    onSaveMedicine: (Medicine) -> Unit,
    onDeleteMedicine: (Medicine) -> Unit,
    onRefillMedicine: (Medicine, Double) -> Unit,
    onTakeDose: (Medicine, DoseSlot) -> Unit,
    onSnoozeDose: (Medicine, DoseSlot) -> Unit = { _, _ -> },
    onUndoDose: (DoseLog, String) -> Unit,
    onSavePrescription: (Prescription) -> Unit,
    onSavePrescriptionWithMedicines: (Prescription, List<Medicine>) -> Unit = { rx, _ -> onSavePrescription(rx) },
    onSaveScannedPrescription: (FamilyMember, List<ScannedSourcePage>, ExtractedPrescriptionDraft, Boolean) -> Unit,
    onDeletePrescription: (Prescription) -> Unit,
    onSaveLabReport: (LabReport) -> Unit,
    onDeleteLabReport: (LabReport) -> Unit,
    onSaveVaccination: (Vaccination) -> Unit,
    onDeleteVaccination: (Vaccination) -> Unit,
    onExportBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onToastShown: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var editingMember by remember { mutableStateOf<FamilyMember?>(null) }
    var showMemberDialog by remember { mutableStateOf(false) }
    var editingMedicine by remember { mutableStateOf<Medicine?>(null) }
    var archiving by remember { mutableStateOf<Medicine?>(null) }
    var completing by remember { mutableStateOf<Medicine?>(null) }
    var scan by remember { mutableStateOf(false) }
    var history by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showMedicineDialog by remember { mutableStateOf(false) }
    var refillTarget by remember { mutableStateOf<Medicine?>(null) }
    var editingPrescription by remember { mutableStateOf<Prescription?>(null) }
    var showPrescriptionDialog by remember { mutableStateOf(false) }
    var editingLab by remember { mutableStateOf<LabReport?>(null) }
    var showLabDialog by remember { mutableStateOf(false) }
    var editingVax by remember { mutableStateOf<Vaccination?>(null) }
    var showVaxDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var showTimeline by remember { mutableStateOf(false) }
    var showCaregiversDialog by remember { mutableStateOf(false) }
    var showCloudDialog by remember { mutableStateOf(false) }
    var cloudPaused by remember { mutableStateOf(LocalVaultKeyStore.isCloudSyncPaused(context)) }
    var pendingDelete by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }
    var showPendingSheet by remember { mutableStateOf(false) }
    var dismissedPendingMembers by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val cloudCfg = remember(showCloudDialog, showSettingsDialog) { SupabaseConfigStore.load(context) }
    val roomDb = remember { MedKeepRoomDatabase.getInstance(context) }
    val pendingOutboxCount by roomDb.syncOutboxDao().observePendingCount().collectAsState(initial = 0)
    val isOnline = remember(showCloudDialog, state.selectedTab, cloudPaused) { CloudSyncService.isOnline(context) }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbar.showSnackbar(msg)
            onToastShown()
        }
    }

    var doseRefreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        DoseConfirmationEvents.refreshed.collect { doseRefreshTick++ }
    }

    val activeMember = state.activeMember
    val reminderPrefs = remember(showSettingsDialog, showPendingSheet, doseRefreshTick) {
        ReminderSettingsStore.load(context)
    }
    val activeSnoozes = remember(state.snapshot.todayIso, state.memberTodayLogs, showPendingSheet, doseRefreshTick) {
        SnoozeStateStore.getAllActiveSnoozesForDate(context, state.snapshot.todayIso)
    }
    val pendingSummary = remember(state.memberMedicines, state.memberTodayLogs, reminderPrefs, state.snapshot.todayIso, activeSnoozes) {
        PendingDoseEvaluator.evaluate(
            medicines = state.memberMedicines,
            todayLogs = state.memberTodayLogs,
            prefs = reminderPrefs,
            dateIso = state.snapshot.todayIso,
            activeSnoozes = activeSnoozes
        )
    }
    val upcomingFollowUps = remember(state.memberPrescriptions, state.snapshot.todayIso) {
        state.memberPrescriptions
            .filter { it.followUpDateIso.isNotBlank() && it.followUpDateIso >= state.snapshot.todayIso }
            .sortedBy { it.followUpDateIso }
    }

    LaunchedEffect(openPendingSheetNonce) {
        if (openPendingSheetNonce > 0) {
            onSelectTab(AppTab.TODAY)
            openPendingMemberId?.let { dismissedPendingMembers = dismissedPendingMembers - it }
            showPendingSheet = true
        }
    }

    fun openAddForCurrentTab() {
        if (activeMember == null) {
            editingMember = null
            showMemberDialog = true
            return
        }
        when (state.selectedTab) {
            AppTab.TODAY, AppTab.MEDS -> {
                editingMedicine = null
                showMedicineDialog = true
            }
            AppTab.RECORDS -> when (state.recordFilter) {
                RecordFilter.PRESCRIPTIONS -> {
                    editingPrescription = null
                    showPrescriptionDialog = true
                }
                RecordFilter.LAB_REPORTS -> {
                    editingLab = null
                    showLabDialog = true
                }
                RecordFilter.VACCINES -> {
                    editingVax = null
                    showVaxDialog = true
                }
                RecordFilter.BP, RecordFilter.REPORTS -> {
                    // Handled inline in BpMonitorSection / AdherenceReportSection
                }
            }
            AppTab.EMERGENCY -> {
                editingMember = activeMember
                showMemberDialog = true
            }
        }
    }

    if (showTimeline && activeMember != null) {
        BackHandler { showTimeline = false }
        com.medkeep.app.ui.screens.HealthTimelineScreen(
            member = activeMember,
            snapshot = state.snapshot,
            onBack = { showTimeline = false }
        )
    } else if (history && activeMember != null) {
        com.medkeep.app.ui.screens.HistoryScreen(
            snapshot = state.snapshot,
            members = state.visibleMembers,
            current = activeMember.id,
            onRestartMedicine = { past ->
                editingMedicine = past.copy(
                    id = 0,
                    memberId = activeMember.id,
                    startDateIso = java.time.LocalDate.now().toString(),
                    endDateIso = "",
                    completedOn = "",
                    archivedOn = "",
                    active = true
                )
                history = false
                showMedicineDialog = true
            }
        ) {
            history = false
        }
    } else if (scan && activeMember != null) {
        BackHandler { scan = false }
        PrescriptionScanScreen(activeMember,state.memberMedicines,{scan=false}) { pages,draft,create ->
            scan=false
            onSaveScannedPrescription(activeMember,pages,draft,create)
        }
    } else if (showCloudDialog) {
        BackHandler { showCloudDialog = false }
        CloudWorkspaceScreen(
            onBack = { showCloudDialog = false },
            snackbarHostState = snackbar,
            onMessage = onShowMessage
        )
    } else if (showSettingsDialog) {
        BackHandler { showSettingsDialog = false }
        SettingsScreen(
            onBack = { showSettingsDialog = false },
            snackbarHostState = snackbar,
            onExportBackupJson = onExportBackupJson,
            onRestoreBackupJson = onRestoreBackupJson,
            onOpenCloudSync = { showCloudDialog = true },
            onCloudPauseChanged = { paused ->
                cloudPaused = paused
                if (!paused && cloudCfg.isConfigured) com.medkeep.app.workers.MedKeepSyncWorker.enqueue(context)
            },
            onMessage = onShowMessage
        )
    } else {
    Scaffold(
        containerColor = SurfaceCanvas,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(modifier = Modifier.background(Color.White)) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BrandMark()
                            Column {
                                Text(
                                    text = "MedKeep",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TealDark
                                )
                                Text(
                                    text = buildString {
                                        val who = activeMember?.name ?: "Family"
                                        append(who)
                                        state.activeCaregiver?.let { append("  |  ${it.name}") }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    actions = {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(TealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(onClick = { showGlobalSearch = true }) {
                                Icon(
                                    imageVector = MedIcons.Search,
                                    contentDescription = "Search MedKeep",
                                    tint = TealDark,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        if (!cloudPaused) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(TealSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                IconButton(onClick = { showCloudDialog = true }) {
                                    Icon(
                                        imageVector = MedIcons.Cloud,
                                        contentDescription = "Cloud Sync & Workspace",
                                        tint = TealDark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(TealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(onClick = { showCaregiversDialog = true }) {
                                Icon(
                                    imageVector = MedIcons.Users,
                                    contentDescription = "Family Caregivers",
                                    tint = TealDark,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(TealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(onClick = { showSettingsDialog = true }) {
                                Icon(
                                    imageVector = MedIcons.Settings,
                                    contentDescription = "Settings",
                                    tint = TealDark,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
                FamilyMemberStrip(
                    members = state.visibleMembers,
                    selectedMemberId = activeMember?.id,
                    onSelect = onSelectMember,
                    onAddMember = {
                        editingMember = null
                        showMemberDialog = true
                    }
                )
                HorizontalDivider(color = BorderSubtle)
            }
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp, color = Color.White) {
                NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                    AppTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            AppTab.TODAY -> MedIcons.Calendar
                            AppTab.MEDS -> MedIcons.Pill
                            AppTab.RECORDS -> MedIcons.Folder
                            AppTab.EMERGENCY -> MedIcons.Shield
                        }
                        NavigationBarItem(
                            selected = state.selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label, modifier = Modifier.size(22.dp)) },
                            label = { Text(tab.label, fontWeight = if (state.selectedTab == tab) FontWeight.Bold else FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TealDark,
                                selectedTextColor = TealDark,
                                indicatorColor = TealContainer
                            )
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (activeMember != null && state.selectedTab != AppTab.EMERGENCY && !(state.selectedTab == AppTab.RECORDS && (state.recordFilter == RecordFilter.BP || state.recordFilter == RecordFilter.REPORTS))) {
                FloatingActionButton(
                    onClick = { openAddForCurrentTab() },
                    containerColor = TealPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        MedIcons.Plus,
                        contentDescription = when (state.selectedTab) {
                            AppTab.TODAY, AppTab.MEDS -> "Add medicine"
                            AppTab.RECORDS -> when (state.recordFilter) {
                                RecordFilter.PRESCRIPTIONS -> "Add prescription"
                                RecordFilter.LAB_REPORTS -> "Add lab report"
                                RecordFilter.VACCINES -> "Add vaccination"
                                RecordFilter.BP -> "Add blood pressure reading"
                                RecordFilter.REPORTS -> "Reports"
                            }
                            AppTab.EMERGENCY -> "Add"
                        }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!cloudPaused && cloudCfg.isConfigured && (!isOnline || pendingOutboxCount > 0)) {
                Surface(
                    color = if (!isOnline) AmberBg else TealSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (!isOnline) {
                            "No connection. Sync will resume when online."
                        } else {
                            "Syncing $pendingOutboxCount pending cloud change(s)..."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!isOnline) AmberWarning else TealDark,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
            if (activeMember == null) {
                EmptyStateCard(
                    title = "Welcome to MedKeep",
                    subtitle = "Add yourself, parents, or kids to track daily doses, refill countdowns, prescriptions, lab PDFs, and emergency cards offline.",
                    actionLabel = "+ Add First Member",
                    onAction = {
                        editingMember = null
                        showMemberDialog = true
                    },
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                when (state.selectedTab) {
                    AppTab.TODAY -> TodayScreen(
                        member = activeMember,
                        medicines = state.memberMedicines,
                        todayLogs = state.memberTodayLogs,
                        recentLogs = state.memberRecentLogs,
                        todayIso = state.snapshot.todayIso,
                        pendingSummary = pendingSummary,
                        upcomingFollowUps = upcomingFollowUps,
                        onOpenPendingSheet = { showPendingSheet = true },
                        onTakeDose = onTakeDose,
                        onUndoDose = onUndoDose,
                        onQuickRefill = { refillTarget = it },
                        onAddMedicine = {
                            editingMedicine = null
                            showMedicineDialog = true
                        }
                    )

                    AppTab.MEDS -> MedsScreen(
                        onScanPrescription = { scan=true },
                        today = state.snapshot.todayIso,
                        onArchive = { archiving=it },
                        onComplete = { completing=it },
                        onHistory = { history=true },
                        member = activeMember,
                        medicines = state.memberMedicines,
                        onAddMedicine = {
                            editingMedicine = null
                            showMedicineDialog = true
                        },
                        onEditMedicine = {
                            editingMedicine = it
                            showMedicineDialog = true
                        },
                        onDeleteMedicine = { med ->
                            pendingDelete = Triple(
                                "Delete ${med.name}?",
                                "This removes the medicine and its dose history for ${activeMember.name}."
                            ) { onDeleteMedicine(med) }
                        },
                        onRefillMedicine = { refillTarget = it }
                    )

                    AppTab.RECORDS -> if (state.recordFilter == RecordFilter.BP || state.recordFilter == RecordFilter.REPORTS) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RecordFilter.entries.forEach { rf ->
                                    androidx.compose.material3.FilterChip(
                                        selected = state.recordFilter == rf,
                                        onClick = { onSelectRecordFilter(rf) },
                                        shape = RoundedCornerShape(999.dp),
                                        label = { Text(rf.label, maxLines = 1, softWrap = false) },
                                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TealContainer,
                                            selectedLabelColor = TealDark
                                        )
                                    )
                                }
                            }
                            if (state.recordFilter == RecordFilter.BP) {
                                BpMonitorSection(member = activeMember, onShowMessage = onShowMessage)
                            } else {
                                AdherenceReportSection(
                                    member = activeMember,
                                    medicines = state.memberMedicines,
                                    allLogs = state.memberAllLogs,
                                    stockTransactions = state.memberStockTransactions,
                                    todayIso = state.snapshot.todayIso,
                                    onShowMessage = onShowMessage
                                )
                            }
                        }
                    } else {
                        RecordsScreen(
                            member = activeMember,
                            filter = state.recordFilter,
                            prescriptions = state.memberPrescriptions,
                            labReports = state.memberLabReports,
                            vaccinations = state.memberVaccinations,
                            onFilterChange = onSelectRecordFilter,
                            onAddRecord = { openAddForCurrentTab() },
                            onOpenTimeline = { showTimeline = true },
                            onOpenAttachment = { path ->
                                val intent = DocumentStorage.createViewIntent(context, path)
                                if (intent != null) {
                                    runCatching { context.startActivity(intent) }
                                        .onFailure { onShowMessage("No app installed to open this file.") }
                                } else {
                                    onShowMessage("Attachment file was not found.")
                                }
                            },
                            onEditPrescription = {
                                editingPrescription = it
                                showPrescriptionDialog = true
                            },
                            onDeletePrescription = { rx ->
                                pendingDelete = Triple(
                                    "Delete prescription?",
                                    "Remove prescription from Dr. ${rx.doctorName}?"
                                ) { onDeletePrescription(rx) }
                            },
                            onEditLabReport = {
                                editingLab = it
                                showLabDialog = true
                            },
                            onDeleteLabReport = { lab ->
                                pendingDelete = Triple(
                                    "Delete lab report?",
                                    "Remove ${lab.testName} and its attached file?"
                                ) { onDeleteLabReport(lab) }
                            },
                            onEditVaccination = {
                                editingVax = it
                                showVaxDialog = true
                            },
                            onDeleteVaccination = { vax ->
                                pendingDelete = Triple(
                                    "Delete vaccination?",
                                    "Remove ${vax.vaccineName} (${vax.doseLabel})?"
                                ) { onDeleteVaccination(vax) }
                            }
                        )
                    }

                    AppTab.EMERGENCY -> EmergencyScreen(
                        member = activeMember,
                        activeMedicines = state.memberMedicines.filter { it.current(state.snapshot.todayIso) },
                        prescriptions = state.memberPrescriptions,
                        labReports = state.memberLabReports,
                        vaccinations = state.memberVaccinations,
                        onShareText = {
                            val summary = MedKeepRules.buildEmergencySummaryText(
                                member = activeMember,
                                activeMedicines = state.memberMedicines.filter { it.current(state.snapshot.todayIso) },
                                vaccinations = state.memberVaccinations,
                                prescriptions = state.memberPrescriptions,
                                labReports = state.memberLabReports
                            )
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "${activeMember.name} - Emergency Medical Summary")
                                putExtra(Intent.EXTRA_TEXT, summary)
                            }
                            context.startActivity(Intent.createChooser(send, "Share Emergency Summary"))
                        },
                        onExportPdf = {
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        EmergencyPdfGenerator.generate(
                                            context = context,
                                            member = activeMember,
                                            activeMedicines = state.memberMedicines.filter { it.current(state.snapshot.todayIso) },
                                            prescriptions = state.memberPrescriptions,
                                            labReports = state.memberLabReports,
                                            vaccinations = state.memberVaccinations
                                        )
                                    }
                                }
                                result.onSuccess { file ->
                                    val share = DocumentStorage.createShareFileIntent(
                                        context,
                                        file,
                                        "application/pdf",
                                        "Share Doctor Visit PDF"
                                    )
                                    context.startActivity(share)
                                }.onFailure { err ->
                                    onShowMessage(err.message ?: "Could not export PDF.")
                                }
                            }
                        },
                        onCallPhone = { phone ->
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                            runCatching { context.startActivity(dial) }
                        },
                        onEditMember = {
                            editingMember = activeMember
                            showMemberDialog = true
                        },
                        onDeleteMember = {
                            pendingDelete = Triple(
                                "Remove ${activeMember.name}?",
                                "This deletes all medicines, dose logs, prescriptions, lab reports, and vaccines for this profile."
                            ) { onDeleteMember(activeMember) }
                        }
                    )
                }
            }
        }
    }
    }

    if (showMemberDialog) {
        MemberDialog(
            initial = editingMember,
            onDismiss = { showMemberDialog = false },
            onSave = {
                showMemberDialog = false
                onSaveMember(it)
            }
        )
    }

    if (showGlobalSearch) {
        com.medkeep.app.ui.dialogs.GlobalSearchDialog(
            snapshot = state.snapshot,
            authorizedMembers = state.visibleMembers,
            onDismiss = { showGlobalSearch = false },
            onSelectHit = { hit ->
                showGlobalSearch = false
                onSelectMember(hit.memberId)
                onSelectTab(hit.targetTab)
                hit.recordFilter?.let { onSelectRecordFilter(it) }
            }
        )
    }

    if (showMedicineDialog && activeMember != null) {
        MedicineDialog(
            memberId = activeMember.id,
            initial = editingMedicine,
            existing = state.memberMedicines,
            prescriptions = state.memberPrescriptions,
            onDismiss = { showMedicineDialog = false },
            onSave = {
                showMedicineDialog = false
                onSaveMedicine(it)
            }
        )
    }

    refillTarget?.let { med ->
        RefillDialog(
            medicine = med,
            onDismiss = { refillTarget = null },
            onRefill = { added ->
                refillTarget = null
                onRefillMedicine(med, added)
            }
        )
    }

    if (showPrescriptionDialog && activeMember != null) {
        PrescriptionDialog(
            memberId = activeMember.id,
            initial = editingPrescription,
            onDismiss = { showPrescriptionDialog = false },
            onSave = {
                showPrescriptionDialog = false
                onSavePrescription(it)
            },
            onSaveWithMedicines = { rx, meds ->
                showPrescriptionDialog = false
                onSavePrescriptionWithMedicines(rx, meds)
            }
        )
    }

    if (showLabDialog && activeMember != null) {
        LabReportDialog(
            memberId = activeMember.id,
            initial = editingLab,
            onDismiss = { showLabDialog = false },
            onSave = {
                showLabDialog = false
                onSaveLabReport(it)
            }
        )
    }

    if (showVaxDialog && activeMember != null) {
        VaccinationDialog(
            memberId = activeMember.id,
            initial = editingVax,
            onDismiss = { showVaxDialog = false },
            onSave = {
                showVaxDialog = false
                onSaveVaccination(it)
            }
        )
    }

    if (showCaregiversDialog) {
        CaregiversDialog(
            caregivers = state.snapshot.caregivers,
            activeCaregiverId = state.activeCaregiver?.id,
            allMembers = state.snapshot.members,
            onDismiss = { showCaregiversDialog = false },
            onSelectCaregiver = onSelectCaregiver,
            onSaveCaregiver = onSaveCaregiver,
            onDeleteCaregiver = onDeleteCaregiver,
            onShareHandoff = {
                val target = activeMember ?: return@CaregiversDialog
                val handoff = MedKeepRules.buildCareHandoffText(
                    caregiver = state.activeCaregiver,
                    member = target,
                    activeMedicines = state.memberMedicines.filter { it.current(state.snapshot.todayIso) },
                    todayLogs = state.memberTodayLogs
                )
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "${target.name} - MedKeep Care Handoff")
                    putExtra(Intent.EXTRA_TEXT, handoff)
                }
                context.startActivity(Intent.createChooser(send, "Share Care Handoff"))
            }
        )
    }

    archiving?.let { med ->
        val restore = med.archivedOn.isNotBlank()
        val label = if (restore) "Restore" else "Stop & archive"
        val product = listOf(med.name,med.strength).filter(String::isNotBlank).joinToString(" ")
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { archiving = null },
            title = { Text("$label $product?") },
            text = {
                Text(if (restore) "Return this medicine to Meds. Scheduled doses and reminders will resume if the course is active."
                     else "Remove this medicine from Today and stop its reminders. Dose history and stock will be kept in Archived.")
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = {
                state.memberMedicines.firstOrNull { it.id == med.id && it.memberId == med.memberId }?.let {
                    onSaveMedicine(it.copy(archivedOn = if (restore) "" else state.snapshot.todayIso))
                }
                archiving = null
            }) { Text(label) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { archiving=null }) { Text("Cancel") } }
        )
    }

    completing?.let { med ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest={ completing=null },
            title={ Text("Complete ${med.name}?") },
            text={ Text("Stop pending doses and reminders for this course. Your dose history will be kept.") },
            confirmButton={ androidx.compose.material3.TextButton(onClick={
                state.memberMedicines.firstOrNull { it.id==med.id }?.let {
                    onSaveMedicine(it.copy(completedOn=state.snapshot.todayIso))
                }
                completing=null
            }) { Text("Complete course") } },
            dismissButton={ androidx.compose.material3.TextButton(onClick={completing=null}) { Text("Cancel") } }
        )
    }

    pendingDelete?.let { (title, message, action) ->
        ConfirmDeleteDialog(
            title = title,
            message = message,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                action()
            }
        )
    }

    if (showPendingSheet && activeMember != null) {
        PendingMedicinesBottomSheet(
            member = activeMember,
            summary = pendingSummary,
            snoozeMinutes = reminderPrefs.snoozeMinutes,
            onDismiss = {
                dismissedPendingMembers = dismissedPendingMembers + activeMember.id
                showPendingSheet = false
            },
            onMarkTaken = onTakeDose,
            onSnooze = onSnoozeDose
        )
    }
}

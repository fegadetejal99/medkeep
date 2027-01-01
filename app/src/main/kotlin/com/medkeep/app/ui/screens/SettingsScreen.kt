package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.BuildConfig
import com.medkeep.app.data.UiPreferences
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.dialogs.BackupRestoreDialog
import com.medkeep.app.ui.dialogs.RemindersDialog
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft

/**
 * Full-screen Material 3 Settings screen with grouped native cards
 * instead of a cramped modal popup.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onExportBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onOpenCloudSync: () -> Unit,
    onCloudPauseChanged: (Boolean) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var cloudPaused by remember { mutableStateOf(LocalVaultKeyStore.isCloudSyncPaused(context)) }
    val compactTheme by UiPreferences.compactTheme.collectAsState()
    val cloudCfg = remember(cloudPaused) { SupabaseConfigStore.load(context) }

    var showReminders by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showDeleteBackupsConfirm by remember { mutableStateOf(false) }
    var autoBackupUri by remember { mutableStateOf(com.medkeep.app.workers.AutoBackupStore.folderUri(context)) }
    var autoBackupFreq by remember { mutableStateOf(com.medkeep.app.workers.AutoBackupStore.frequency(context)) }
    val autoBackupFolderLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            com.medkeep.app.workers.AutoBackupStore.setFolderUri(context, uri.toString())
            autoBackupUri = uri.toString()
            if (autoBackupFreq == com.medkeep.app.workers.AutoBackupFrequency.OFF) {
                autoBackupFreq = com.medkeep.app.workers.AutoBackupFrequency.WEEKLY
                com.medkeep.app.workers.AutoBackupStore.setFrequency(context, autoBackupFreq)
            }
            onMessage("Auto-backup folder saved (${autoBackupFreq.label})")
        }
    }
    val notificationsEnabled = remember(showReminders) {
        androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val exactAlarmsAllowed = remember(showReminders) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            (context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager).canScheduleExactAlarms()
        } else {
            true
        }
    }

    val dimens = LocalDimens.current
    Scaffold(
        containerColor = SurfaceCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(Color.White)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(MedIcons.ArrowBack, contentDescription = "Back", tint = SlateInk, modifier = Modifier.size(22.dp))
                        }
                    },
                    title = {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.titleLarge,
                            color = SlateInk
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
                HorizontalDivider(color = BorderSubtle)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = dimens.screenPadH, vertical = dimens.screenPadV),
            verticalArrangement = Arrangement.spacedBy(dimens.sectionGap)
        ) {
            // Section 1: Reminders & Local Backup
            item {
                SettingsGroup(title = "DAILY CARE & BACKUP") {
                    SettingsRow(
                        icon = MedIcons.Clock,
                        iconBg = TealSoft,
                        iconTint = TealDark,
                        title = "Dose Reminders & Alarms",
                        subtitle = if (notificationsEnabled && exactAlarmsAllowed) {
                            "Alerts & exact alarms are enabled"
                        } else {
                            "Action needed: check notification / exact alarm permission"
                        },
                        badgeText = if (notificationsEnabled && exactAlarmsAllowed) "OK" else "Check",
                        onClick = { showReminders = true }
                    )
                    GroupDivider()
                    SettingsRow(
                        icon = MedIcons.Folder,
                        iconBg = Color(0xFFE0F2FE),
                        iconTint = Color(0xFF0369A1),
                        title = "Auto Backup Folder",
                        subtitle = when {
                            autoBackupUri == null -> "Pick a folder to back up automatically (offline)"
                            autoBackupFreq == com.medkeep.app.workers.AutoBackupFrequency.OFF -> "Folder set • Auto-backup paused"
                            else -> "Backing up ${autoBackupFreq.label.lowercase()} automatically"
                        },
                        badgeText = autoBackupFreq.label.takeIf { autoBackupUri != null && autoBackupFreq != com.medkeep.app.workers.AutoBackupFrequency.OFF },
                        onClick = {
                            if (autoBackupUri == null) {
                                autoBackupFolderLauncher.launch(null)
                            } else {
                                val next = when (autoBackupFreq) {
                                    com.medkeep.app.workers.AutoBackupFrequency.OFF -> com.medkeep.app.workers.AutoBackupFrequency.DAILY
                                    com.medkeep.app.workers.AutoBackupFrequency.DAILY -> com.medkeep.app.workers.AutoBackupFrequency.WEEKLY
                                    com.medkeep.app.workers.AutoBackupFrequency.WEEKLY -> com.medkeep.app.workers.AutoBackupFrequency.OFF
                                }
                                autoBackupFreq = next
                                com.medkeep.app.workers.AutoBackupStore.setFrequency(context, next)
                                onMessage("Auto-backup set to ${next.label}")
                            }
                        }
                    )
                    GroupDivider()
                    SettingsRow(
                        icon = MedIcons.Folder,
                        iconBg = Color(0xFFE0F2FE),
                        iconTint = Color(0xFF0369A1),
                        title = "Backup & Restore",
                        subtitle = "Save/restore offline JSON • Android asks to keep data on uninstall",
                        onClick = { showBackup = true }
                    )
                    if (autoBackupUri != null) {
                        GroupDivider()
                        SettingsRow(
                            icon = MedIcons.Trash,
                            iconBg = RedBg,
                            iconTint = RedAlert,
                            title = "Delete local auto-backups",
                            subtitle = "Remove saved backup files from your backup folder",
                            titleColor = RedAlert,
                            onClick = { showDeleteBackupsConfirm = true }
                        )
                    }
                }
            }

            // Section 2: Appearance
            item {
                SettingsGroup(title = "APPEARANCE") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Switch) {
                                val next = !compactTheme
                                UiPreferences.setCompactTheme(context, next)
                                onMessage(if (next) "Compact theme enabled" else "Standard theme restored")
                            }
                            .padding(horizontal = dimens.cardPadH, vertical = dimens.cardPadV),
                        horizontalArrangement = Arrangement.spacedBy(dimens.rowGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RowIcon(
                            icon = MedIcons.Edit,
                            bg = if (compactTheme) TealSoft else Color(0xFFF1F5F9),
                            tint = if (compactTheme) TealDark else SlateMuted
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Compact theme", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            Text(
                                text = if (compactTheme) "On — showing more content per screen" else "Tighter spacing, cards, and forms across the app",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        Switch(
                            checked = compactTheme,
                            onCheckedChange = { enabled ->
                                UiPreferences.setCompactTheme(context, enabled)
                                onMessage(if (enabled) "Compact theme enabled" else "Standard theme restored")
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = TealPrimary)
                        )
                    }
                }
            }

            // Section 3: Cloud & Family Sync
            item {
                SettingsGroup(title = "STORAGE & CLOUD SYNC") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.cardPadH, vertical = dimens.cardPadV),
                        horizontalArrangement = Arrangement.spacedBy(dimens.rowGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RowIcon(
                            icon = MedIcons.Shield,
                            bg = if (cloudPaused) GreenBg else TealSoft,
                            tint = if (cloudPaused) GreenOk else TealDark
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Cloud backup & sync", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            Text(
                                text = if (cloudPaused) "Backup is off. Medicine search still works online." else "Sync health records with a connected workspace.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        Switch(
                            checked = !cloudPaused,
                            onCheckedChange = { enabled ->
                                cloudPaused = !enabled
                                LocalVaultKeyStore.setCloudSyncPaused(context, !enabled)
                                onCloudPauseChanged(!enabled)
                                onMessage(
                                    if (enabled) "Cloud sync allowed for connected workspaces"
                                    else "Cloud backup and sync paused"
                                )
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = TealPrimary)
                        )
                    }
                    GroupDivider()
                    SettingsRow(
                        icon = MedIcons.Cloud,
                        iconBg = if (cloudPaused) Color(0xFFF1F5F9) else TealSoft,
                        iconTint = if (cloudPaused) SlateMuted else TealDark,
                        title = "Family workspace",
                        subtitle = when {
                            cloudPaused -> "Manage your account and family invites"
                            cloudCfg.isConfigured -> "Connected: ${cloudCfg.activeFamilyName.ifBlank { cloudCfg.userEmail }}"
                            cloudCfg.isSignedIn -> "Signed in as ${cloudCfg.userEmail}"
                            else -> "Optional sign-in to share & track with family"
                        },
                        badgeText = when {
                            cloudPaused -> null
                            cloudCfg.isConfigured -> "Connected"
                            else -> null
                        },
                        enabled = true,
                        onClick = onOpenCloudSync
                    )
                }
            }

            // Section 3: About Footer
            item {
                SettingsGroup(title = "ABOUT") {
                    SettingsRow(
                        icon = MedIcons.Pill,
                        iconBg = TealSoft,
                        iconTint = TealDark,
                        title = "What's New in v${BuildConfig.VERSION_NAME}",
                        subtitle = "Build ${BuildConfig.VERSION_CODE} • Release details & privacy notes",
                        onClick = { showAbout = true }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "MedKeep v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }
    }

    if (showReminders) {
        RemindersScreen(
            onBack = { showReminders = false },
            onMessage = onMessage
        )
        return
    }

    if (showBackup) {
        BackupRestoreDialog(
            onDismiss = { showBackup = false },
            onExportBackupJson = onExportBackupJson,
            onRestoreBackupJson = onRestoreBackupJson,
            onDone = onBack,
            onMessage = onMessage
        )
    }

    if (showDeleteBackupsConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteBackupsConfirm = false },
            title = { Text("Delete local auto-backups?") },
            text = {
                Text(
                    "This deletes all MedKeep JSON backups inside your selected backup folder. Your current app records will remain on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteBackupsConfirm = false
                        val count = com.medkeep.app.workers.AutoBackupStore.deleteAllBackupsInFolder(context)
                        autoBackupUri = null
                        autoBackupFreq = com.medkeep.app.workers.AutoBackupFrequency.OFF
                        onMessage(if (count > 0) "Deleted $count backup file(s)" else "Auto-backup folder cleared")
                    }
                ) { Text("Delete", color = RedAlert) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteBackupsConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("About MedKeep v${BuildConfig.VERSION_NAME}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleSmall, color = TealDark)
                    Text(
                        "• Standard high-priority dose notifications\n" +
                            "• Refill threshold defaults to 0 (= off) with refill reminder notifications when enabled\n" +
                            "• Redesigned Add Medicine, Prescription, Lab Report, BP & Settings screens\n" +
                            "• Live Exact Alarm permission refresh\n" +
                            "• Cloud backup & sync, protected cloud records & data erasure",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    val dimens = LocalDimens.current
    Column(verticalArrangement = Arrangement.spacedBy(dimens.itemGap / 2)) {
        Text(
            text = title,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = SlateMuted,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(dimens.cardRadius),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle),
            shadowElevation = 0.5.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    titleColor: Color = SlateInk,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val dimens = LocalDimens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = dimens.cardPadH, vertical = dimens.cardPadV),
        horizontalArrangement = Arrangement.spacedBy(dimens.rowGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon = icon, bg = iconBg, tint = iconTint)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) titleColor else SlateMuted
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }
        if (badgeText != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (badgeText == "ON") GreenBg else Color(0xFFF1F5F9)
            ) {
                Text(
                    text = badgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (badgeText == "ON") GreenOk else SlateMuted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Icon(
            imageVector = MedIcons.ChevronRight,
            contentDescription = null,
            tint = if (enabled) SlateMuted else SlateMuted.copy(alpha = 0.4f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun RowIcon(icon: ImageVector, bg: Color, tint: Color) {
    val dimens = LocalDimens.current
    Box(
        modifier = Modifier
            .size(dimens.iconBox)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(dimens.iconSize)
        )
    }
}

@Composable
private fun GroupDivider() {
    val dimens = LocalDimens.current
    HorizontalDivider(
        color = BorderSubtle,
        modifier = Modifier.padding(start = dimens.dividerStart, end = dimens.cardPadH)
    )
}

package com.medkeep.app.ui.dialogs

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.medkeep.app.data.MedKeepBackup
import com.medkeep.app.data.NotificationPrivacyMode
import com.medkeep.app.data.ReminderPreferences
import com.medkeep.app.data.ReminderSettingsStore
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.notifications.ReminderScheduler
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Clean, split Settings Menu: keeps Reminders, Backup & Restore, Cloud Sync,
 * and Privacy/Encryption/Erasure neatly separated instead of one long scrolling dialog.
 */
@Composable
fun SettingsDialog(
    onDismiss: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onOpenCloudSync: () -> Unit = {},
    onOpenEncryption: () -> Unit = {},
    onOpenDataErasure: () -> Unit = {},
    onOfflineModeChanged: (Boolean) -> Unit = {},
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var offlineOnly by remember { mutableStateOf(LocalVaultKeyStore.isOfflineOnlyMode(context)) }
    var showReminders by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    if (showReminders) {
        RemindersDialog(
            onDismiss = { showReminders = false },
            onMessage = onMessage
        )
        return
    }

    if (showBackup) {
        BackupRestoreDialog(
            onDismiss = { showBackup = false },
            onExportBackupJson = onExportBackupJson,
            onRestoreBackupJson = onRestoreBackupJson,
            onDone = onDismiss,
            onMessage = onMessage
        )
        return
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("About MedKeep v${com.medkeep.app.BuildConfig.VERSION_NAME}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Version ${com.medkeep.app.BuildConfig.VERSION_NAME} (Build ${com.medkeep.app.BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleSmall, color = TealDark)
                    Text("What's New:", style = MaterialTheme.typography.labelLarge, color = SlateInk)
                    Text(
                        "• Standard high-priority dose notifications (removed lock-screen takeover permission)\n" +
                            "• Refill threshold defaults to 0 (= off) with instant refill reminder alerts when enabled\n" +
                            "• Redesigned Add Medicine, Prescription, Lab Report & BP screens\n" +
                            "• Split Settings menu & live Exact Alarm permission refresh\n" +
                            "• Offline-Only Mode, protected cloud records & data erasure",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Close") } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsMenuCard(
                    title = "Dose Reminders & Alarms",
                    subtitle = "Schedule times, exact alarms, test notification",
                    onClick = { showReminders = true }
                )

                SettingsMenuCard(
                    title = "Backup & Restore",
                    subtitle = "Export or restore offline JSON backup file",
                    onClick = { showBackup = true }
                )

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline-Only Mode", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                        Text(
                            "Keep all data strictly local and block all cloud sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }
                    Switch(
                        checked = offlineOnly,
                        onCheckedChange = { enabled ->
                            offlineOnly = enabled
                            LocalVaultKeyStore.setOfflineOnlyMode(context, enabled)
                            onOfflineModeChanged(enabled)
                            onMessage(if (enabled) "Offline-Only Mode ON — cloud sync blocked" else "Cloud sync enabled")
                        }
                    )
                }

                SettingsMenuCard(
                    title = "Cloud Sync & Workspace",
                    subtitle = if (offlineOnly) "Locked while Offline-Only Mode is ON" else "Account sign-in, invites, activity log",
                    enabled = !offlineOnly,
                    onClick = onOpenCloudSync
                )

                SettingsMenuCard(
                    title = "Protect Cloud Health Data",
                    subtitle = "Encryption and recovery options",
                    onClick = onOpenEncryption
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDataErasure() }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Request Data Erasure", style = MaterialTheme.typography.titleSmall, color = RedAlert)
                        Text("Permanently erase local or cloud data (GDPR/DPDP)", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                    }
                }

                SettingsMenuCard(
                    title = "About & What's New",
                    subtitle = "MedKeep v${com.medkeep.app.BuildConfig.VERSION_NAME} (Build ${com.medkeep.app.BuildConfig.VERSION_CODE})",
                    onClick = { showAbout = true }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun SettingsMenuCard(
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) TealSoft.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) SlateInk else SlateMuted)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = if (enabled) TealDark else SlateMuted)
        }
    }
}

@Composable
fun RemindersDialog(
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var prefs by remember { mutableStateOf(ReminderSettingsStore.load(context)) }
    var hasNotifPerm by remember { mutableStateOf(ReminderScheduler.hasNotificationPermission(context)) }
    fun checkExactAlarm(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
        } else true
    var canExactAlarms by remember { mutableStateOf(checkExactAlarm()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = ReminderScheduler.hasNotificationPermission(context)
                val nowExact = checkExactAlarm()
                if (nowExact && !canExactAlarms) {
                    ReminderScheduler.scheduleAll(context)
                }
                canExactAlarms = nowExact
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPerm = granted
        if (granted) {
            ReminderScheduler.scheduleAll(context)
            onMessage("Notifications enabled")
        } else {
            onMessage("Notification permission denied. Enable it in system settings for dose alerts.")
        }
    }

    fun updatePrefs(next: ReminderPreferences) {
        prefs = next
        ReminderSettingsStore.save(context, next)
        ReminderScheduler.scheduleAll(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dose Reminders & Alarms") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberBg,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Notifications are turned off", color = AmberWarning, style = MaterialTheme.typography.labelMedium)
                            Button(onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Allow Notifications")
                            }
                        }
                    }
                }

                if (!canExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberBg,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Exact alarms are disabled", color = AmberWarning, style = MaterialTheme.typography.labelMedium)
                            Text("Grant Alarms & reminders permission for precise dose alarm timing.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            Button(onClick = {
                                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                                runCatching { context.startActivity(intent) }
                            }) { Text("Allow Exact Alarms") }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Daily Dose Reminders", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                        Text("Offline alerts only when doses are still pending.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                    }
                    Switch(
                        checked = prefs.globalEnabled,
                        onCheckedChange = { enabled ->
                            updatePrefs(prefs.copy(globalEnabled = enabled))
                            if (enabled && !hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )
                }

                prefs.slots.forEach { cfg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (prefs.globalEnabled && cfg.enabled) TealSoft else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cfg.slot.label, style = MaterialTheme.typography.labelMedium, color = SlateInk)
                                TextButton(onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            val updated = prefs.slots.map {
                                                if (it.slot == cfg.slot) it.copy(hour = h, minute = m) else it
                                            }
                                            updatePrefs(prefs.copy(slots = updated))
                                        },
                                        cfg.hour, cfg.minute, false
                                    ).show()
                                }) {
                                    Text(MedKeepRules.formatReminderTime(cfg.hour, cfg.minute), fontWeight = FontWeight.Bold)
                                }
                            }
                            Switch(
                                checked = cfg.enabled,
                                enabled = prefs.globalEnabled,
                                onCheckedChange = { checked ->
                                    val updated = prefs.slots.map {
                                        if (it.slot == cfg.slot) it.copy(enabled = checked) else it
                                    }
                                    updatePrefs(prefs.copy(slots = updated))
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Snooze Duration", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReminderPreferences.SNOOZE_OPTIONS.forEach { mins ->
                            FilterChip(
                                selected = prefs.snoozeMinutes == mins,
                                onClick = { updatePrefs(prefs.copy(snoozeMinutes = mins)) },
                                label = { Text("${mins}m") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealSoft,
                                    selectedLabelColor = TealDark
                                )
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Notification Privacy", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        NotificationPrivacyMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.privacyMode == mode,
                                onClick = { updatePrefs(prefs.copy(privacyMode = mode)) },
                                label = { Text(mode.label, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealSoft,
                                    selectedLabelColor = TealDark
                                )
                            )
                        }
                    }
                    Text(prefs.privacyMode.description, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                }

                OutlinedButton(
                    onClick = {
                        if (!hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            ReminderScheduler.postTestNotification(context)
                            onMessage("Test notification sent")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Send Test Notification") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Back") } }
    )
}

@Composable
fun BackupRestoreDialog(
    onDismiss: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onRestoreBackupJson: (String) -> Unit,
    onDone: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingRestoreRaw by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onExportBackupJson()
                    MedKeepBackup.writeToUri(context, uri, json)
                }.onSuccess {
                    onMessage("Backup exported successfully")
                }.onFailure { err ->
                    onMessage(err.message ?: "Backup export failed")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { MedKeepBackup.readFromUri(context, uri) }
                .onSuccess { raw -> pendingRestoreRaw = raw }
                .onFailure { err -> onMessage(err.message ?: "Could not read backup file") }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Backup & Restore") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Export all family profiles, medicines, dose history, prescriptions, lab reports, and vaccinations to a safe local JSON file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                Button(
                    onClick = { exportLauncher.launch("medkeep-backup-${LocalDate.now()}.json") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Export Local Backup (.json)") }
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Restore from Backup File") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Back") } }
    )

    pendingRestoreRaw?.let { raw ->
        ConfirmDeleteDialog(
            title = "Restore backup?",
            message = "This replaces current family profiles, medicines, and dose logs with the selected backup file.",
            onDismiss = { pendingRestoreRaw = null },
            onConfirm = {
                pendingRestoreRaw = null
                onRestoreBackupJson(raw)
                onDone()
            }
        )
    }
}

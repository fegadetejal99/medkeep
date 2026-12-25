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
import androidx.compose.foundation.layout.Arrangement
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
import com.medkeep.app.data.MedKeepBackup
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
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.launch
import java.time.LocalDate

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
    val scope = rememberCoroutineScope()
    var prefs by remember { mutableStateOf(ReminderSettingsStore.load(context)) }
    var offlineOnly by remember { mutableStateOf(LocalVaultKeyStore.isOfflineOnlyMode(context)) }
    var hasNotifPerm by remember { mutableStateOf(ReminderScheduler.hasNotificationPermission(context)) }
    val canExactAlarms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(AlarmManager::class.java)
            am?.canScheduleExactAlarms() ?: true
        } else true
    }
    var pendingRestoreRaw by remember { mutableStateOf<String?>(null) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasNotifPerm = granted
        if (granted) {
            ReminderScheduler.scheduleAll(context)
            onMessage("Notifications enabled")
        } else {
            onMessage("Notification permission denied. Enable it in system settings for dose alerts.")
        }
    }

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

    fun updatePrefs(next: ReminderPreferences) {
        prefs = next
        ReminderSettingsStore.save(context, next)
        ReminderScheduler.scheduleAll(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminders & Backup") },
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
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Notifications are turned off",
                                color = AmberWarning,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Button(onClick = { permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                                Text("Allow Notifications")
                            }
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
                        Text(
                            "Offline alerts only when doses are still pending.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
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
                                TextButton(
                                    onClick = {
                                        TimePickerDialog(
                                            context,
                                            { _, h, m ->
                                                val updated = prefs.slots.map {
                                                    if (it.slot == cfg.slot) it.copy(hour = h, minute = m) else it
                                                }
                                                updatePrefs(prefs.copy(slots = updated))
                                            },
                                            cfg.hour,
                                            cfg.minute,
                                            false
                                        ).show()
                                    }
                                ) {
                                    Text(
                                        MedKeepRules.formatReminderTime(cfg.hour, cfg.minute),
                                        fontWeight = FontWeight.Bold
                                    )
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
                ) {
                    Text("Send Test Notification")
                }

                if (!canExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberBg,
                        border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Exact alarms are disabled",
                                color = AmberWarning,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                "Grant Alarms & reminders permission for precise dose alarm timing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            Button(onClick = {
                                val intent = Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}")
                                )
                                runCatching { context.startActivity(intent) }
                            }) {
                                Text("Allow Exact Alarms")
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline-Only Mode (Local Only)", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                        Text(
                            "Keep all medicines strictly on this device. Blocks all cloud sync and network requests.",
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
                            onMessage(if (enabled) "Offline-Only Mode ON — all cloud sync blocked" else "Cloud sync allowed again")
                        }
                    )
                }

                Text("Cloud Sync & Family Workspace", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                Text(
                    if (offlineOnly) "Disabled while Offline-Only Mode is active."
                    else "Connect a Supabase account to sync family profiles, BP logs, and activity history across devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                OutlinedButton(
                    enabled = !offlineOnly,
                    onClick = onOpenCloudSync,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (offlineOnly) "Cloud Sync Locked (Offline-Only)" else "Open Cloud Sync & Workspace")
                }

                HorizontalDivider()

                Text("Privacy, Encryption & Compliance", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                OutlinedButton(onClick = onOpenEncryption, modifier = Modifier.fillMaxWidth()) {
                    Text("Encryption & Key Fingerprint (AES-256)")
                }
                OutlinedButton(onClick = onOpenDataErasure, modifier = Modifier.fillMaxWidth()) {
                    Text("Request Data Erasure", color = RedAlert)
                }

                HorizontalDivider()

                Text("Backup & Restore (Offline JSON)", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                Text(
                    "Export all family profiles, medicines, dose history, prescriptions, labs, and vaccines to a safe local file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { exportLauncher.launch("medkeep-backup-${LocalDate.now()}.json") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Export") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Restore") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )

    pendingRestoreRaw?.let { raw ->
        ConfirmDeleteDialog(
            title = "Restore backup?",
            message = "This replaces current family profiles, medicines, and dose logs with the selected backup file.",
            onDismiss = { pendingRestoreRaw = null },
            onConfirm = {
                pendingRestoreRaw = null
                onRestoreBackupJson(raw)
                onDismiss()
            }
        )
    }
}

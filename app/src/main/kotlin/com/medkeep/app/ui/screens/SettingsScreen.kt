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
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.dialogs.BackupRestoreDialog
import com.medkeep.app.ui.dialogs.RemindersDialog
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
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
    onOpenEncryption: () -> Unit,
    onOpenDataErasure: () -> Unit,
    onOfflineModeChanged: (Boolean) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var offlineOnly by remember { mutableStateOf(LocalVaultKeyStore.isOfflineOnlyMode(context)) }
    val cloudCfg = remember(offlineOnly) { SupabaseConfigStore.load(context) }

    var showReminders by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = SurfaceCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(Color.White)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Text("←", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = SlateInk)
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Section 1: Reminders & Local Backup
            item {
                SettingsGroup(title = "DAILY CARE & BACKUP") {
                    SettingsRow(
                        icon = MedIcons.Clock,
                        iconBg = TealSoft,
                        iconTint = TealDark,
                        title = "Dose Reminders & Alarms",
                        subtitle = "Morning, afternoon, evening, night alerts & exact alarms",
                        onClick = { showReminders = true }
                    )
                    GroupDivider()
                    SettingsRow(
                        icon = MedIcons.Folder,
                        iconBg = Color(0xFFE0F2FE),
                        iconTint = Color(0xFF0369A1),
                        title = "Backup & Restore",
                        subtitle = "Save or restore an offline JSON backup file",
                        onClick = { showBackup = true }
                    )
                }
            }

            // Section 2: Cloud & Family Sync
            item {
                SettingsGroup(title = "STORAGE & CLOUD SYNC") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RowIcon(
                            icon = MedIcons.Shield,
                            bg = if (offlineOnly) GreenBg else TealSoft,
                            tint = if (offlineOnly) GreenOk else TealDark
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Offline-Only Mode", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            Text(
                                text = if (offlineOnly) "Cloud sync is paused; this device keeps working offline" else "Optional cloud sync is allowed",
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
                                onMessage(
                                    if (enabled) "Offline-Only Mode ON — cloud sync blocked"
                                    else "Offline-Only Mode OFF — cloud sync remains optional"
                                )
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = TealPrimary)
                        )
                    }
                    GroupDivider()
                    SettingsRow(
                        icon = MedIcons.Cloud,
                        iconBg = if (offlineOnly) Color(0xFFF1F5F9) else TealSoft,
                        iconTint = if (offlineOnly) SlateMuted else TealDark,
                        title = "Cloud Sync & Family Workspace",
                        subtitle = when {
                            offlineOnly -> "Disabled while Offline-Only Mode is ON"
                            cloudCfg.isConfigured -> "Connected: ${cloudCfg.activeFamilyName.ifBlank { cloudCfg.userEmail }}"
                            cloudCfg.isSignedIn -> "Signed in as ${cloudCfg.userEmail}"
                            else -> "Optional sign-in to share & track with family"
                        },
                        badgeText = when {
                            offlineOnly -> "OFF"
                            cloudCfg.isConfigured -> "ON"
                            else -> null
                        },
                        enabled = !offlineOnly,
                        onClick = onOpenCloudSync
                    )
                }
            }

            // Section 3: Privacy & Compliance
            item {
                SettingsGroup(title = "PRIVACY & SECURITY") {
                    SettingsRow(
                        icon = MedIcons.Shield,
                        iconBg = GreenBg,
                        iconTint = GreenOk,
                        title = "Protect Cloud Health Data",
                        subtitle = "Encryption and recovery options",
                        onClick = onOpenEncryption
                    )
                    GroupDivider()
                    SettingsRow(
                        icon = MedIcons.Trash,
                        iconBg = RedBg,
                        iconTint = RedAlert,
                        title = "Request Data Erasure",
                        subtitle = "Permanently wipe local or cloud data (GDPR / DPDP)",
                        titleColor = RedAlert,
                        onClick = onOpenDataErasure
                    )
                }
            }

            // Section 4: About Footer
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
        RemindersDialog(
            onDismiss = { showReminders = false },
            onMessage = onMessage
        )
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
                            "• Offline-Only Mode, protected cloud records & data erasure",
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = SlateMuted,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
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
        Text(
            text = "›",
            fontSize = 22.sp,
            color = if (enabled) SlateMuted else SlateMuted.copy(alpha = 0.4f)
        )
    }
}

@Composable
private fun RowIcon(icon: ImageVector, bg: Color, tint: Color) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        color = BorderSubtle,
        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
    )
}

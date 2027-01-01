package com.medkeep.app.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.medkeep.app.data.NotificationPrivacyMode
import com.medkeep.app.data.ReminderPreferences
import com.medkeep.app.data.ReminderSettingsStore
import com.medkeep.app.data.SlotReminderConfig
import com.medkeep.app.notifications.ReminderScheduler
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberBorder
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenBorder
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var prefs by remember { mutableStateOf(ReminderSettingsStore.load(context)) }

    fun checkNotif() = NotificationManagerCompat.from(context).areNotificationsEnabled()
    fun checkExact(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    } else true

    var notifGranted by remember { mutableStateOf(checkNotif()) }
    var exactGranted by remember { mutableStateOf(checkExact()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = checkNotif()
                exactGranted = checkExact()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted || checkNotif()
    }

    fun update(next: ReminderPreferences) {
        prefs = next
        ReminderSettingsStore.save(context, next)
        ReminderScheduler.scheduleAll(context)
    }

    fun updateSlot(updated: SlotReminderConfig) {
        update(prefs.copy(slots = prefs.slots.map { if (it.slot == updated.slot) updated else it }))
    }

    fun formatTime(hour: Int, minute: Int): String {
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val amPm = if (hour < 12) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d %s", h12, minute, amPm)
    }

    fun pickTime(hour: Int, minute: Int, onPicked: (Int, Int) -> Unit) {
        TimePickerDialog(context, { _, h, m -> onPicked(h, m) }, hour, minute, false).show()
    }

    BackHandler { onBack() }

    Scaffold(
        containerColor = SurfaceCanvas,
        topBar = {
            Column(modifier = Modifier.background(Color.White)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(MedIcons.ArrowBack, contentDescription = "Back", tint = SlateInk, modifier = Modifier.size(22.dp))
                        }
                    },
                    title = {
                        Text("Dose Reminders", style = MaterialTheme.typography.titleLarge, color = SlateInk)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
                HorizontalDivider(color = BorderSubtle)
            }
        }
    ) { padding ->
        val dimens = LocalDimens.current
    LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = dimens.screenPadH, vertical = dimens.screenPadV),
            verticalArrangement = Arrangement.spacedBy(dimens.sectionGap)
        ) {
            // Show permission strip ONLY when action is needed (hide "OK" banners)
            if (!notifGranted || !exactGranted) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!notifGranted) {
                            PermissionPill(
                                label = "Enable Notifications",
                                ok = false,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )
                        }
                        if (!exactGranted) {
                            PermissionPill(
                                label = "Allow Exact Alarms",
                                ok = false,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Master toggle
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(TealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(MedIcons.Clock, contentDescription = null, tint = TealDark, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily Dose Reminders", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            Text("Alerts fire offline only when doses are pending", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                        Switch(
                            checked = prefs.globalEnabled,
                            onCheckedChange = {
                                update(prefs.copy(globalEnabled = it))
                                onMessage(if (it) "Daily reminders enabled" else "Daily reminders paused")
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = TealPrimary)
                        )
                    }
                }
            }

            // All 4 time-slot cards visible at once
            item {
                Text(
                    text = "DOSE SCHEDULE",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        prefs.slots.forEachIndexed { idx, cfg ->
                            SlotTimeRow(
                                label = cfg.slot.label,
                                time = formatTime(cfg.hour, cfg.minute),
                                enabled = cfg.enabled,
                                onPickTime = {
                                    pickTime(cfg.hour, cfg.minute) { h, m ->
                                        updateSlot(cfg.copy(hour = h, minute = m))
                                    }
                                },
                                onToggle = { updateSlot(cfg.copy(enabled = it)) }
                            )
                            if (idx < prefs.slots.lastIndex) {
                                HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(start = 16.dp))
                            }
                        }
                    }
                }
            }

            // Snooze interval
            item {
                Text(
                    text = "SNOOZE DURATION",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { mins ->
                        FilterChip(
                            selected = prefs.snoozeMinutes == mins,
                            onClick = { update(prefs.copy(snoozeMinutes = mins)) },
                            shape = RoundedCornerShape(999.dp),
                            label = { Text("${mins}m") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealContainer,
                                selectedLabelColor = TealDark
                            )
                        )
                    }
                }
            }

            // Reminder sound selector + test button
            item {
                Text(
                    text = "REMINDER SOUND",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.medkeep.app.data.ReminderSoundMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.soundMode == mode,
                                onClick = {
                                    update(prefs.copy(soundMode = mode))
                                    com.medkeep.app.notifications.MedicineNotificationHelper.ensureChannels(context)
                                    onMessage("Sound set to ${mode.label}")
                                },
                                shape = RoundedCornerShape(999.dp),
                                label = {
                                    Text(
                                        when (mode) {
                                            com.medkeep.app.data.ReminderSoundMode.CHIME -> "Chime"
                                            com.medkeep.app.data.ReminderSoundMode.ALARM -> "Alarm"
                                            com.medkeep.app.data.ReminderSoundMode.VIBRATE_ONLY -> "Vibrate"
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealContainer,
                                    selectedLabelColor = TealDark
                                )
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            com.medkeep.app.notifications.MedicineNotificationHelper.sendTestNotification(context)
                            onMessage("Test notification sent (${prefs.soundMode.label})")
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Send test notification")
                    }
                }
            }

            // Notification privacy mode
            item {
                Text(
                    text = "LOCK-SCREEN PRIVACY",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        NotificationPrivacyMode.entries.forEachIndexed { idx, mode ->
                            val selected = prefs.privacyMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { update(prefs.copy(privacyMode = mode)) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mode.label, style = MaterialTheme.typography.titleSmall, color = if (selected) TealDark else SlateInk)
                                    Text(mode.description, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                }
                                if (selected) {
                                    Icon(MedIcons.Check, contentDescription = "Selected", tint = TealPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < NotificationPrivacyMode.entries.lastIndex) {
                                HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(start = 16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPill(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (ok) GreenBg else AmberBg,
        border = BorderStroke(1.dp, if (ok) GreenBorder else AmberBorder),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = if (ok) GreenOk else AmberWarning,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun SlotTimeRow(
    label: String,
    time: String,
    enabled: Boolean,
    onPickTime: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPickTime)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = SlateInk)
            TextButton(
                onClick = onPickTime,
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(time, color = TealDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = TealPrimary)
        )
    }
}

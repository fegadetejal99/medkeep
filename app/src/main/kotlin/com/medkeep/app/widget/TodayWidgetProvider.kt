package com.medkeep.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.medkeep.app.MainActivity
import com.medkeep.app.R
import com.medkeep.app.data.MedKeepDatabase
import com.medkeep.app.model.DoseSlot
import java.time.LocalDate

class TodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        Thread {
            try {
                val db = MedKeepDatabase(context.applicationContext)
                val today = LocalDate.now().toString()
                val activeMember = runCatching { db.listMembers().firstOrNull() }.getOrNull()
                val activeMeds = runCatching { db.listMedicines() }.getOrDefault(emptyList()).filter {
                    activeMember != null && it.memberId == activeMember.id && it.current(today)
                }
                val todayLogs = runCatching { db.listDoseLogsForDate(today) }.getOrDefault(emptyList()).filter {
                    activeMember != null && it.memberId == activeMember.id
                }
                val scheduled = activeMeds.sumOf { med -> med.slots.count { it != DoseSlot.AS_NEEDED } }
                val taken = activeMeds.sumOf { med ->
                    med.slots.count { slot ->
                        slot != DoseSlot.AS_NEEDED && todayLogs.any { it.medicineId == med.id && it.slot == slot }
                    }
                }
                val remaining = (scheduled - taken).coerceAtLeast(0)
                val nextSlot = DoseSlot.entries.firstOrNull { slot ->
                    slot != DoseSlot.AS_NEEDED && activeMeds.any { med ->
                        slot in med.slots && todayLogs.none { it.medicineId == med.id && it.slot == slot }
                    }
                }

                val progressText = if (scheduled == 0) "No doses" else "$taken / $scheduled taken"
                val subtitle = when {
                    scheduled == 0 -> "Tap to add or review medicines"
                    remaining == 0 -> "All doses done for today"
                    nextSlot != null -> "$remaining left · Next: ${nextSlot.label}"
                    else -> "$remaining doses remaining"
                }

                val launchIntent = Intent(context, MainActivity::class.java)
                val launchPending = PendingIntent.getActivity(
                    context,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                for (id in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_today).apply {
                        setTextViewText(R.id.widget_title, activeMember?.let { "MedKeep · ${it.name}" } ?: "MedKeep · Today")
                        setTextViewText(R.id.widget_progress, progressText)
                        setTextViewText(R.id.widget_subtitle, subtitle)
                        setOnClickPendingIntent(R.id.widget_root, launchPending)
                    }
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}

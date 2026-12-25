package com.medkeep.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.medkeep.app.data.local.MedKeepRoomDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BpGlanceWidget : GlanceAppWidget() {
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val db = MedKeepRoomDatabase.getInstance(context)
        val boundPatientId = prefs[KEY_PATIENT_ID]
            ?: db.medKeepDao().getAllPatients().firstOrNull()?.id.orEmpty()
        val patient = if (boundPatientId.isNotBlank()) db.medKeepDao().getPatientById(boundPatientId) else null
        val latest = if (boundPatientId.isNotBlank()) db.medKeepDao().getLatestBpReading(boundPatientId) else null
        val timeText = latest?.let {
            SimpleDateFormat("dd MMM, h:mm a", Locale.getDefault()).format(Date(it.measuredAtMs))
        } ?: "Tap to add reading"

        val quickIntent = Intent(context, QuickBpEntryActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(QuickBpEntryActivity.EXTRA_PATIENT_ID, boundPatientId)
        }

        provideContent {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(Color(0xFF0F766E))
                    .padding(12.dp)
                    .clickable(actionStartActivity(quickIntent)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = patient?.name ?: "MedKeep BP",
                    style = TextStyle(color = ColorProvider(Color(0xFFCCFBF1)), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                )
                Text(
                    text = latest?.let { "${it.systolic}/${it.diastolic}" } ?: "--/--",
                    style = TextStyle(color = ColorProvider(Color.White), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    text = latest?.pulse?.let { "$it bpm  |  $timeText" } ?: timeText,
                    style = TextStyle(color = ColorProvider(Color(0xFFE6FFFA)), fontSize = 10.sp)
                )
            }
        }
    }

    companion object {
        val KEY_PATIENT_ID = stringPreferencesKey("bound_patient_id")
    }
}

class BpWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BpGlanceWidget()
}

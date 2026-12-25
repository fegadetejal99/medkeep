package com.medkeep.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.PatientEntity
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.MedKeepTheme
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.launch

/**
 * Widget configuration screen allowing multiple home-screen BP widgets bound to different family members.
 */
class BpWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            MedKeepTheme {
                val scope = rememberCoroutineScope()
                var patients by remember { mutableStateOf<List<PatientEntity>>(emptyList()) }
                var selectedId by remember { mutableStateOf("") }

                LaunchedEffect(Unit) {
                    patients = MedKeepRoomDatabase.getInstance(applicationContext).medKeepDao().getAllPatients()
                    selectedId = patients.firstOrNull()?.id.orEmpty()
                }

                Surface(shape = MaterialTheme.shapes.large, tonalElevation = 4.dp) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Select Family Member for BP Widget", style = MaterialTheme.typography.titleMedium, color = SlateInk)
                        if (patients.isEmpty()) {
                            Text(
                                "No synced patients found yet. You can still place the widget and it will bind automatically once you add a reading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        } else {
                            patients.forEach { p ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selectedId == p.id) TealSoft else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, BorderSubtle),
                                    modifier = Modifier.fillMaxWidth().clickable { selectedId = p.id }
                                ) {
                                    Text(
                                        text = "${p.name} (${p.relationship})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    val glanceId = GlanceAppWidgetManager(applicationContext).getGlanceIdBy(appWidgetId)
                                    updateAppWidgetState(applicationContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                                        prefs.toMutablePreferences().apply {
                                            if (selectedId.isNotBlank()) this[BpGlanceWidget.KEY_PATIENT_ID] = selectedId
                                        }
                                    }
                                    BpGlanceWidget().update(applicationContext, glanceId)
                                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                                    finish()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Widget") }
                        TextButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
                    }
                }
            }
        }
    }
}

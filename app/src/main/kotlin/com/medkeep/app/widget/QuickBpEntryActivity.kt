package com.medkeep.app.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.SyncOutboxEntity
import com.medkeep.app.model.BpContext
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.ui.theme.MedKeepTheme
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.workers.MedKeepSyncWorker
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

class QuickBpEntryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val patientId = intent.getStringExtra(EXTRA_PATIENT_ID).orEmpty()

        setContent {
            MedKeepTheme {
                val scope = rememberCoroutineScope()
                var sys by remember { mutableStateOf("") }
                var dia by remember { mutableStateOf("") }
                var pulse by remember { mutableStateOf("") }
                var error by remember { mutableStateOf<String?>(null) }

                Surface(shape = MaterialTheme.shapes.large, tonalElevation = 4.dp) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Quick BP Reading", style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(sys, { sys = it.filter(Char::isDigit); error = null }, label = { Text("Systolic *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(dia, { dia = it.filter(Char::isDigit); error = null }, label = { Text("Diastolic *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(pulse, { pulse = it.filter(Char::isDigit) }, label = { Text("Pulse (optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { finish() }) { Text("Cancel") }
                            Button(onClick = {
                                val s = sys.toIntOrNull()
                                val d = dia.toIntOrNull()
                                if (s == null || d == null || s !in 40..300 || d !in 20..200 || s <= d) {
                                    error = "Enter valid values (systolic > diastolic)."
                                    return@Button
                                }
                                val p = pulse.toIntOrNull()
                                scope.launch {
                                    val db = MedKeepRoomDatabase.getInstance(applicationContext)
                                    val targetId = patientId.ifBlank { db.medKeepDao().getAllPatients().firstOrNull()?.id.orEmpty() }
                                    if (targetId.isBlank()) { finish(); return@launch }
                                    val familyId = SupabaseConfigStore.load(applicationContext).activeFamilyId
                                        .ifBlank { db.medKeepDao().getPatientById(targetId)?.familyId.orEmpty() }
                                    val now = System.currentTimeMillis()
                                    val id = UUID.randomUUID().toString()
                                    val reading = BpReadingEntity(id, familyId, targetId, s, d, p, now, BpContext.RESTING, updatedAtMs = now, syncStatus = SyncStatus.PENDING)
                                    db.withTransaction {
                                        db.medKeepDao().upsertBpReading(reading)
                                        db.syncOutboxDao().enqueue(
                                            SyncOutboxEntity(
                                                UUID.randomUUID().toString(), familyId, "bp_readings", id, OutboxOperation.UPSERT,
                                                JSONObject().put("id", id).put("family_id", familyId).put("patient_id", targetId)
                                                    .put("systolic", s).put("diastolic", d).put("pulse", p ?: JSONObject.NULL).toString(),
                                                UUID.randomUUID().toString(), createdAtMs = now
                                            )
                                        )
                                    }
                                    BpGlanceWidget().updateAll(applicationContext)
                                    MedKeepSyncWorker.enqueue(applicationContext)
                                    finish()
                                }
                            }) { Text("Save") }
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_PATIENT_ID = "extra_patient_id"
    }
}

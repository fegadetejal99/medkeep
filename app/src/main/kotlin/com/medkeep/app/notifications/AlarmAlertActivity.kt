package com.medkeep.app.notifications

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.ui.theme.MedKeepTheme
import com.medkeep.app.ui.theme.TealBright
import com.medkeep.app.ui.theme.TealDeep
import com.medkeep.app.ui.theme.TealPrimary

class AlarmAlertActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val medId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID).orEmpty()
        val patientId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_PATIENT_ID).orEmpty()
        val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: DoseSlot.MORNING
        val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO).orEmpty()
        val repeatIdx = intent.getIntExtra(MedicineAlarmScheduler.EXTRA_REPEAT_INDEX, 0)

        setContent {
            MedKeepTheme {
                var title by remember { mutableStateOf("Time for Medicine") }
                var subtitle by remember { mutableStateOf("${slot.label} dose due now") }
                LaunchedEffect(medId) {
                    val db = MedKeepRoomDatabase.getInstance(applicationContext)
                    val med = db.medKeepDao().getMedicineById(medId)
                    val pat = db.medKeepDao().getPatientById(patientId)
                    if (med != null) {
                        title = "${med.name} ${med.strength}".trim()
                        subtitle = listOfNotNull(pat?.name, "${med.doseAmount} ${med.unit}", med.instructions).joinToString("  |  ")
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(TealDeep, TealPrimary, TealBright)))
                        .padding(28.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 64.dp)) {
                        Text("MEDICINE ALARM", color = Color(0xFFCCFBF1), style = MaterialTheme.typography.labelSmall)
                        Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(subtitle, color = Color(0xFFE6FFFA), style = MaterialTheme.typography.bodyMedium)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                        Button(
                            onClick = { dispatchAndFinish(MedicineAlarmScheduler.ACTION_MARK_TAKEN, medId, patientId, slot, dateIso, repeatIdx) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TealDeep),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("MARK TAKEN", fontWeight = FontWeight.Bold) }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { dispatchAndFinish(MedicineAlarmScheduler.ACTION_SNOOZE, medId, patientId, slot, dateIso, repeatIdx) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("SNOOZE", color = Color.White) }
                            TextButton(
                                onClick = { MedicineAlarmService.stop(this@AlarmAlertActivity); finish() },
                                modifier = Modifier.weight(1f)
                            ) { Text("DISMISS", color = Color(0xFFCCFBF1)) }
                        }
                    }
                }
            }
        }
    }

    private fun dispatchAndFinish(action: String, medId: String, patientId: String, slot: DoseSlot, dateIso: String, repeatIdx: Int) {
        sendBroadcast(Intent(this, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID, medId)
            putExtra(MedicineAlarmScheduler.EXTRA_PATIENT_ID, patientId)
            putExtra(MedicineAlarmScheduler.EXTRA_SLOT, slot.name)
            putExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO, dateIso)
            putExtra(MedicineAlarmScheduler.EXTRA_REPEAT_INDEX, repeatIdx)
        })
        finish()
    }
}

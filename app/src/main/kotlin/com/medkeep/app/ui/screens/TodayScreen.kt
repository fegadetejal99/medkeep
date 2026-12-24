package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.domain.AdherenceDay
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import java.time.LocalDate
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.SectionTitle
import com.medkeep.app.ui.components.StockBadge
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary

@Composable
fun TodayScreen(
    member: FamilyMember,
    medicines: List<Medicine>,
    todayLogs: List<DoseLog>,
    recentLogs: List<DoseLog>,
    todayIso: String,
    onTakeDose: (Medicine, DoseSlot) -> Unit,
    onUndoDose: (DoseLog, String) -> Unit,
    onQuickRefill: (Medicine) -> Unit,
    onAddMedicine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMeds = medicines.filter { it.active }
    val scheduledSlots = DoseSlot.entries.filter { it != DoseSlot.AS_NEEDED }
    val totalScheduled = activeMeds.sumOf { med -> med.slots.count { it != DoseSlot.AS_NEEDED } }
    val completedScheduled = activeMeds.sumOf { med ->
        med.slots.count { slot ->
            slot != DoseSlot.AS_NEEDED && todayLogs.any { it.medicineId == med.id && it.slot == slot }
        }
    }
    val lowStockMeds = activeMeds.filter { MedKeepRules.isLowStock(it) }
    val progress = if (totalScheduled > 0) completedScheduled.toFloat() / totalScheduled.toFloat() else 0f
    val todayDate = MedKeepRules.parseDateOrNull(todayIso) ?: LocalDate.now()
    val adherenceDays = MedKeepRules.computeWeeklyAdherence(activeMeds, recentLogs, todayDate)
    val streak = MedKeepRules.computeStreakDays(adherenceDays)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(TealPrimary, TealDark)))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Today's Doses",
                                color = Color(0xFFCCFBF1),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = if (totalScheduled == 0) "No scheduled doses"
                                else "$completedScheduled of $totalScheduled taken",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = MedKeepRules.formatDisplayDate(todayIso),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (totalScheduled > 0) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                    Text(
                        text = "${member.name}  |  ${activeMeds.size} active med(s)  |  ${lowStockMeds.size} low stock",
                        color = Color(0xFFCCFBF1),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (totalScheduled > 0) {
            item {
                AdherenceStripCard(days = adherenceDays, streak = streak)
            }
        }

        if (lowStockMeds.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = AmberBg),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Refill Alerts (${lowStockMeds.size})",
                            color = AmberWarning,
                            style = MaterialTheme.typography.titleSmall
                        )
                        lowStockMeds.forEach { med ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" "),
                                        color = SlateInk,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        text = MedKeepRules.stockBadgeText(med),
                                        color = AmberWarning,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                TextButton(onClick = { onQuickRefill(med) }) {
                                    Text("Refill +", color = TealDark, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeMeds.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No medicines added for ${member.name}",
                    subtitle = "Add daily prescriptions, vitamins, or as-needed medicines to track doses and stock countdowns.",
                    actionLabel = "+ Add Medicine",
                    onAction = onAddMedicine
                )
            }
        } else {
            scheduledSlots.forEach { slot ->
                val medsInSlot = activeMeds.filter { slot in it.slots }
                if (medsInSlot.isNotEmpty()) {
                    item(key = "hdr_${slot.name}") {
                        SectionTitle(text = slot.label, trailing = slot.timeHint, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(medsInSlot, key = { "${slot.name}_${it.id}" }) { med ->
                        val log = todayLogs.firstOrNull { it.medicineId == med.id && it.slot == slot }
                        DoseCard(
                            medicine = med,
                            slot = slot,
                            takenLog = log,
                            onTake = { onTakeDose(med, slot) },
                            onUndo = { if (log != null) onUndoDose(log, med.name) }
                        )
                    }
                }
            }

            val prnMeds = activeMeds.filter { DoseSlot.AS_NEEDED in it.slots }
            if (prnMeds.isNotEmpty()) {
                item(key = "hdr_prn") {
                    SectionTitle(text = "As Needed", trailing = "Tap whenever taken", modifier = Modifier.padding(top = 4.dp))
                }
                items(prnMeds, key = { "prn_${it.id}" }) { med ->
                    val latestPrn = todayLogs.firstOrNull { it.medicineId == med.id && it.slot == DoseSlot.AS_NEEDED }
                    DoseCard(
                        medicine = med,
                        slot = DoseSlot.AS_NEEDED,
                        takenLog = latestPrn,
                        allowRepeat = true,
                        onTake = { onTakeDose(med, DoseSlot.AS_NEEDED) },
                        onUndo = { if (latestPrn != null) onUndoDose(latestPrn, med.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdherenceStripCard(days: List<AdherenceDay>, streak: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("7-Day Adherence", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                Text(
                    text = if (streak > 0) "$streak-day streak" else "Build a streak today",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (streak > 0) GreenOk else SlateMuted
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                days.forEach { day ->
                    val bg = when {
                        day.isComplete -> GreenOk
                        day.taken > 0 -> AmberWarning
                        else -> Color(0xFFE2E8F0)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .height(26.dp)
                                .width(26.dp)
                                .clip(CircleShape)
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${day.taken}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (day.taken > 0) Color.White else SlateMuted
                            )
                        }
                        Text(
                            text = if (day.label == "Today") "Now" else day.label,
                            fontSize = 10.sp,
                            color = SlateMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DoseCard(
    medicine: Medicine,
    slot: DoseSlot,
    takenLog: DoseLog?,
    allowRepeat: Boolean = false,
    onTake: () -> Unit,
    onUndo: () -> Unit
) {
    val isDone = takenLog != null && !allowRepeat
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = if (isDone) GreenBg.copy(alpha = 0.45f) else Color.White),
        border = BorderStroke(1.dp, if (isDone) GreenOk.copy(alpha = 0.35f) else BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = listOf(medicine.name, medicine.strength).filter { it.isNotBlank() }.joinToString(" "),
                    style = MaterialTheme.typography.titleSmall,
                    color = SlateInk
                )
                Text(
                    text = buildString {
                        append("${MedKeepRules.formatAmount(medicine.doseAmount)} ${medicine.unit}")
                        if (medicine.instructions.isNotBlank()) append("  |  ${medicine.instructions}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                StockBadge(medicine = medicine)
            }
            Spacer(Modifier.width(10.dp))
            if (isDone) {
                OutlinedButton(
                    onClick = onUndo,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, GreenOk.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Taken (Undo)", color = GreenOk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onTake,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(if (allowRepeat && takenLog != null) "Log Again" else "Take", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

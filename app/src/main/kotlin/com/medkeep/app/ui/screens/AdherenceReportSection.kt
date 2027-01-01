package com.medkeep.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.medkeep.app.data.DocumentStorage
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.domain.PendingDoseEvaluator
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.StockTransaction
import com.medkeep.app.pdf.ExportEngine
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

private enum class ReportRange(val label: String, val days: Long) {
    DAILY("Today", 0),
    WEEKLY("7 Days", 6),
    MONTHLY("30 Days", 29),
    QUARTER("90 Days", 89)
}

@Composable
fun AdherenceReportSection(
    member: FamilyMember,
    medicines: List<Medicine>,
    allLogs: List<DoseLog>,
    stockTransactions: List<StockTransaction>,
    todayIso: String,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedRange by remember { mutableStateOf(ReportRange.WEEKLY) }

    val today = remember(todayIso) { MedKeepRules.parseDateOrNull(todayIso) ?: LocalDate.now() }
    val fromDate = remember(today, selectedRange) { today.minusDays(selectedRange.days) }

    val ledger = remember(stockTransactions,fromDate,today) {
        stockTransactions.filter { tx ->
            val day = java.time.Instant.ofEpochMilli(tx.createdAtMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            day in fromDate..today
        }
    }
    val dailyStats = remember(medicines, allLogs, today) {
        PendingDoseEvaluator.computeAdherenceStats(medicines, allLogs, today, today)
    }
    val weeklyStats = remember(medicines, allLogs, today) {
        PendingDoseEvaluator.computeAdherenceStats(medicines, allLogs, today.minusDays(6), today)
    }
    val monthlyStats = remember(medicines, allLogs, today) {
        PendingDoseEvaluator.computeAdherenceStats(medicines, allLogs, today.minusDays(29), today)
    }
    val selectedStats = remember(medicines, allLogs, fromDate, today) {
        PendingDoseEvaluator.computeAdherenceStats(medicines, allLogs, fromDate, today)
    }

    val ledgerByMed = remember(ledger) { ledger.groupBy { it.medicineId } }
    val txTimeFmt = remember { SimpleDateFormat("dd MMM, h:mm a", Locale.US) }

    val dimens = LocalDimens.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dimens.screenPadH, end = dimens.screenPadH, top = dimens.screenPadV / 2, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(dimens.itemGap)
    ) {
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(range.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealDark
                        )
                    )
                }
            }
        }

        // Daily / Weekly / Monthly Overview
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdherenceMetricTile("Today", "${dailyStats.adherencePercent}%", "${dailyStats.totalTaken}/${dailyStats.totalScheduled}", Modifier.weight(1f))
                AdherenceMetricTile("7 Days", "${weeklyStats.adherencePercent}%", "${weeklyStats.totalTaken}/${weeklyStats.totalScheduled}", Modifier.weight(1f))
                AdherenceMetricTile("30 Days", "${monthlyStats.adherencePercent}%", "${monthlyStats.totalTaken}/${monthlyStats.totalScheduled}", Modifier.weight(1f))
            }
        }

        // Selected Range Summary & Exports
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${member.name} • ${selectedRange.label} Summary",
                        style = MaterialTheme.typography.titleSmall,
                        color = SlateInk
                    )
                    Text(
                        text = "Scheduled: ${selectedStats.totalScheduled}  |  Taken: ${selectedStats.totalTaken}  |  Missed: ${selectedStats.totalMissed}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    if (selectedStats.frequentlyMissed.isNotEmpty()) {
                        Text("Missed Doses by Medicine:", style = MaterialTheme.typography.labelMedium, color = TealDark)
                        selectedStats.frequentlyMissed.forEach { (medName, missedCount) ->
                            Text("• $medName: $missedCount missed", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        ExportEngine.exportAdherenceCsv(
                                            context, member.name, selectedRange.label, selectedStats, medicines, ledger
                                        )
                                    }
                                    context.startActivity(DocumentStorage.createShareFileIntent(context, file, "text/csv", "Share Adherence CSV"))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Export CSV") }
                        Button(
                            onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        ExportEngine.exportAdherencePdf(
                                            context, member.name, selectedRange.label, selectedStats, medicines, ledger
                                        )
                                    }
                                    context.startActivity(DocumentStorage.createShareFileIntent(context, file, "application/pdf", "Share Adherence PDF"))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.weight(1f)
                        ) { Text("Export PDF") }
                    }
                }
            }
        }

        // Medicine-Specific History (with nested collapsible Stock & Dose Ledger)
        if (medicines.isNotEmpty()) {
            item {
                Text("Medicine-Specific History (${selectedRange.label})", style = MaterialTheme.typography.titleSmall, color = SlateInk)
            }
            items(medicines, key = { "med_hist_${it.id}" }) { med ->
                val medLogs = allLogs.filter {
                    it.medicineId == med.id && it.dateIso >= fromDate.toString() && it.dateIso <= today.toString()
                }
                val medLedger = ledgerByMed[med.id].orEmpty()
                var expanded by remember(med.id) { mutableStateOf(false) }

                Surface(
                    onClick = { if (medLedger.isNotEmpty()) expanded = !expanded },
                    shape = RoundedCornerShape(dimens.cardRadius),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth().animateContentSize()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = dimens.cardPadH, vertical = dimens.cardPadV),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${med.name} ${med.strength}".trim(), style = MaterialTheme.typography.titleSmall, color = SlateInk)
                                Text(
                                    text = "Stock: ${MedKeepRules.formatAmount(med.stockCount)} ${med.unit} • ${med.courseStatus(todayIso)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Surface(shape = RoundedCornerShape(999.dp), color = GreenBg) {
                                    Text(
                                        text = "${medLogs.size} taken",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GreenOk,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (medLedger.isNotEmpty()) {
                                    Text(
                                        text = if (expanded) "Hide history" else "History (${medLedger.size}) ›",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TealDark
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = expanded && medLedger.isNotEmpty(),
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                HorizontalDivider(color = BorderSubtle)
                                medLedger.forEachIndexed { idx, tx ->
                                    val sign = if (tx.deltaAmount >= 0) "+" else ""
                                    val actorSuffix = if (tx.actorName.isNotBlank()) " • by ${tx.actorName}" else ""
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            text = "$sign${MedKeepRules.formatAmount(tx.deltaAmount)} (bal ${MedKeepRules.formatAmount(tx.balanceAfter)})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SlateInk
                                        )
                                        Text(
                                            text = "${tx.reason} • ${txTimeFmt.format(Date(tx.createdAtMs))}$actorSuffix",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateMuted
                                        )
                                    }
                                    if (idx < medLedger.lastIndex) {
                                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdherenceMetricTile(
    label: String,
    percent: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
            Text(percent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TealDark)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
        }
    }
}

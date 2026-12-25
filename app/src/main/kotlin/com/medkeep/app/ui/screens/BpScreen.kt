package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.medkeep.app.data.DocumentStorage
import com.medkeep.app.data.cloud.CloudSyncService
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.domain.BpAnalyzer
import com.medkeep.app.model.BpContext
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.pdf.ExportEngine
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.dialogs.ConfirmDeleteDialog
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BpRange(val label: String, val daysBack: Int?) {
    DAY("24h", 1),
    WEEK("7d", 7),
    MONTH("30d", 30),
    YEAR("1y", 365),
    ALL("All", null)
}

@Composable
fun BpMonitorSection(
    member: FamilyMember,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roomDb = remember { MedKeepRoomDatabase.getInstance(context) }

    val allPatients by roomDb.medKeepDao().observePatients().collectAsState(initial = emptyList())
    val resolvedPatientId = remember(allPatients, member.id, member.name) {
        allPatients.firstOrNull { it.name.equals(member.name, ignoreCase = true) }?.id ?: "local-member-${member.id}"
    }
    val allReadings by remember(resolvedPatientId) {
        roomDb.medKeepDao().observeBpReadings(resolvedPatientId)
    }.collectAsState(initial = emptyList())

    var selectedRange by remember { mutableStateOf(BpRange.MONTH) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingReading by remember { mutableStateOf<BpReadingEntity?>(null) }
    var deletingReading by remember { mutableStateOf<BpReadingEntity?>(null) }

    val filtered = remember(allReadings, selectedRange) {
        val days = selectedRange.daysBack ?: return@remember allReadings
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        allReadings.filter { it.measuredAtMs >= cutoff }
    }
    val stats = remember(filtered) { BpAnalyzer.summarize(filtered) }
    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Blood Pressure — ${member.name}", style = MaterialTheme.typography.titleMedium, color = SlateInk)
                Button(onClick = { editingReading = null; showAddDialog = true }) {
                    Text("+ Log BP")
                }
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BpRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = { Text(range.label) }
                    )
                }
            }
        }

        if (stats.latest != null) {
            item {
                val latest = stats.latest
                val cat = BpAnalyzer.categoryLabel(latest.systolic, latest.diastolic)
                val (bg, fg) = when {
                    cat.startsWith("Normal") -> GreenBg to GreenOk
                    cat.startsWith("Elevated") -> AmberBg to AmberWarning
                    else -> RedBg to RedAlert
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Latest Reading", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                Text(
                                    "${latest.systolic}/${latest.diastolic} mmHg",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TealDark
                                )
                            }
                            Surface(shape = RoundedCornerShape(999.dp), color = bg) {
                                Text(cat, color = fg, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            StatPill("Avg", "${stats.avgSystolic}/${stats.avgDiastolic}")
                            StatPill("Sys Range", "${stats.minSystolic}–${stats.maxSystolic}")
                            StatPill("Pulse", stats.avgPulse?.let { "$it bpm" } ?: "—")
                        }
                    }
                }
            }

            if (filtered.size >= 2) {
                item {
                    BpTrendChart(readings = filtered.sortedBy { it.measuredAtMs })
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val file = withContext(Dispatchers.IO) { ExportEngine.exportBpCsv(context, member.name, filtered) }
                                context.startActivity(DocumentStorage.createShareFileIntent(context, file, "text/csv", "Export BP CSV"))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Export CSV") }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val file = withContext(Dispatchers.IO) { ExportEngine.exportBpPdf(context, member.name, filtered) }
                                context.startActivity(DocumentStorage.createShareFileIntent(context, file, "application/pdf", "Export BP PDF"))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Export PDF") }
                }
            }
        } else {
            item {
                EmptyStateCard(
                    title = "No BP readings yet",
                    subtitle = "Log systolic, diastolic, and optional pulse readings to track trends and export reports.",
                    actionLabel = "+ Add First Reading",
                    onAction = { editingReading = null; showAddDialog = true }
                )
            }
        }

        items(filtered, key = { it.id }) { reading ->
            val cat = BpAnalyzer.categoryLabel(reading.systolic, reading.diastolic)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${reading.systolic}/${reading.diastolic} mmHg" + (reading.pulse?.let { "  •  $it bpm" } ?: ""),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateInk
                        )
                        Text(
                            "$cat  •  ${reading.context.label}  •  ${dateFmt.format(Date(reading.measuredAtMs))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                        if (reading.notes.isNotBlank()) {
                            Text(reading.notes, style = MaterialTheme.typography.bodySmall, color = SlateInk)
                        }
                    }
                    Row {
                        IconButton(onClick = { editingReading = reading; showAddDialog = true }) {
                            Icon(MedIcons.Edit, contentDescription = "Edit", tint = TealDark)
                        }
                        IconButton(onClick = { deletingReading = reading }) {
                            Icon(MedIcons.Trash, contentDescription = "Delete", tint = RedAlert)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        BpEntryDialog(
            initial = editingReading,
            onDismiss = { showAddDialog = false },
            onSave = { sys, dia, pulse, ctx, notes ->
                showAddDialog = false
                scope.launch {
                    CloudSyncService.saveBpReading(
                        context = context,
                        patientId = resolvedPatientId,
                        patientName = member.name,
                        systolic = sys,
                        diastolic = dia,
                        pulse = pulse,
                        bpContext = ctx,
                        notes = notes,
                        existingId = editingReading?.id
                    )
                    onShowMessage("Saved BP reading $sys/$dia")
                }
            }
        )
    }

    deletingReading?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete BP reading?",
            message = "Remove ${target.systolic}/${target.diastolic} mmHg reading?",
            onDismiss = { deletingReading = null },
            onConfirm = {
                deletingReading = null
                scope.launch {
                    CloudSyncService.deleteBpReading(context, target)
                    onShowMessage("Deleted BP reading")
                }
            }
        )
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SlateInk)
    }
}

@Composable
private fun BpTrendChart(readings: List<BpReadingEntity>) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("BP Trend (Systolic / Diastolic)", style = MaterialTheme.typography.labelMedium, color = SlateInk)
            Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                val minVal = (readings.minOf { it.diastolic } - 10).coerceAtLeast(40).toFloat()
                val maxVal = (readings.maxOf { it.systolic } + 10).coerceAtMost(240).toFloat()
                val span = (maxVal - minVal).coerceAtLeast(20f)
                val stepX = if (readings.size > 1) size.width / (readings.size - 1) else size.width

                val sysPath = Path()
                val diaPath = Path()
                readings.forEachIndexed { idx, r ->
                    val x = idx * stepX
                    val sysY = size.height - ((r.systolic - minVal) / span) * size.height
                    val diaY = size.height - ((r.diastolic - minVal) / span) * size.height
                    if (idx == 0) {
                        sysPath.moveTo(x, sysY)
                        diaPath.moveTo(x, diaY)
                    } else {
                        sysPath.lineTo(x, sysY)
                        diaPath.lineTo(x, diaY)
                    }
                    drawCircle(color = TealPrimary, radius = 4.dp.toPx(), center = Offset(x, sysY))
                    drawCircle(color = SlateMuted, radius = 3.dp.toPx(), center = Offset(x, diaY))
                }
                drawPath(sysPath, color = TealPrimary, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                drawPath(diaPath, color = SlateMuted, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("● Systolic", color = TealPrimary, style = MaterialTheme.typography.labelSmall)
                Text("● Diastolic", color = SlateMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun BpEntryDialog(
    initial: BpReadingEntity?,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int?, BpContext, String) -> Unit
) {
    var sys by remember { mutableStateOf(initial?.systolic?.toString().orEmpty()) }
    var dia by remember { mutableStateOf(initial?.diastolic?.toString().orEmpty()) }
    var pulse by remember { mutableStateOf(initial?.pulse?.toString().orEmpty()) }
    var ctx by remember { mutableStateOf(initial?.context ?: BpContext.RESTING) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Log Blood Pressure" else "Edit Blood Pressure") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        sys, { sys = it.filter(Char::isDigit); error = null },
                        label = { Text("Systolic *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        dia, { dia = it.filter(Char::isDigit); error = null },
                        label = { Text("Diastolic *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    pulse, { pulse = it.filter(Char::isDigit) },
                    label = { Text("Pulse bpm (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BpContext.entries.forEach { item ->
                        FilterChip(selected = ctx == item, onClick = { ctx = item }, label = { Text(item.label) })
                    }
                }
                OutlinedTextField(
                    notes, { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(onClick = {
                val s = sys.toIntOrNull()
                val d = dia.toIntOrNull()
                if (s == null || d == null || s !in 40..300 || d !in 20..200 || s <= d) {
                    error = "Enter valid values (systolic must be greater than diastolic)."
                    return@Button
                }
                onSave(s, d, pulse.toIntOrNull(), ctx, notes)
            }) { Text("Save") }
        }
    )
}

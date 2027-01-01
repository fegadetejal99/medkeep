package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.data.DocumentStorage
import com.medkeep.app.data.cloud.CloudSyncService
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.domain.BpAnalyzer
import com.medkeep.app.model.BpContext
import com.medkeep.app.notifications.SmartEventReminderScheduler
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.pdf.ExportEngine
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.FormSectionCard
import com.medkeep.app.ui.components.FullScreenFormDialog
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.dialogs.ConfirmDeleteDialog
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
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
import java.util.Date
import java.util.Locale

private enum class BpRange(val label: String, val daysBack: Int?) {
    DAY("24h", 1),
    WEEK("7d", 7),
    MONTH("30d", 30),
    YEAR("1y", 365),
    ALL("All", null)
}

private fun bpColors(category: String): Pair<Color, Color> = when {
    category.startsWith("Normal") -> GreenBg to GreenOk
    category.startsWith("Elevated") -> AmberBg to AmberWarning
    else -> RedBg to RedAlert
}

@Composable
fun BpMonitorSection(
    member: FamilyMember,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roomDb = remember { MedKeepRoomDatabase.getInstance(context) }

    val resolvedPatientId = "local-member-${member.id}"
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

    val dimens = LocalDimens.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dimens.screenPadH, end = dimens.screenPadH, top = dimens.screenPadV / 2, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(dimens.itemGap)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Blood Pressure",
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = { editingReading = null; showAddDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("+ Log BP", maxLines = 1, softWrap = false)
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
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(range.label, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealDark
                        )
                    )
                }
            }
        }

        if (stats.latest != null) {
            item {
                val latest = stats.latest
                val cat = BpAnalyzer.categoryLabel(latest.systolic, latest.diastolic)
                val (bg, fg) = bpColors(cat)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Latest Reading", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                Text(
                                    dateFmt.format(Date(latest.measuredAtMs)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "${latest.systolic}/${latest.diastolic}",
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = TealDark
                                    )
                                    Text(
                                        "mmHg",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateMuted,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                            }
                            Surface(shape = RoundedCornerShape(999.dp), color = bg) {
                                Text(
                                    cat,
                                    color = fg,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatTile("Average", "${stats.avgSystolic}/${stats.avgDiastolic}", Modifier.weight(1f))
                            StatTile("Sys Range", "${stats.minSystolic}–${stats.maxSystolic}", Modifier.weight(1f))
                            StatTile("Avg Pulse", stats.avgPulse?.let { "$it bpm" } ?: "—", Modifier.weight(1f))
                        }
                        Text(
                            "Categories are for tracking only, not a diagnosis.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted
                        )
                    }
                }
            }

            if (filtered.size >= 2) {
                item {
                    BpTrendChart(readings = filtered.sortedBy { it.measuredAtMs })
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val file = withContext(Dispatchers.IO) { ExportEngine.exportBpCsv(context, member.name, filtered) }
                                context.startActivity(DocumentStorage.createShareFileIntent(context, file, "text/csv", "Export BP CSV"))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Export CSV", maxLines = 1, softWrap = false) }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val file = withContext(Dispatchers.IO) { ExportEngine.exportBpPdf(context, member.name, filtered) }
                                context.startActivity(DocumentStorage.createShareFileIntent(context, file, "application/pdf", "Export BP PDF"))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Export PDF", maxLines = 1, softWrap = false) }
                }
            }
        } else {
            item {
                EmptyStateCard(
                    title = if (allReadings.isEmpty()) "No BP readings yet" else "No readings in this range",
                    subtitle = if (allReadings.isEmpty()) {
                        "Log a blood pressure reading to track trends and share a report with your clinician."
                    } else {
                        "Try a longer time range, or log a new reading."
                    },
                    actionLabel = if (allReadings.isEmpty()) "+ Log First Reading" else "+ Log Reading",
                    onAction = { editingReading = null; showAddDialog = true }
                )
            }
        }

        if (filtered.isNotEmpty()) {
            item {
                Text(
                    "History (${filtered.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = SlateInk,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        items(filtered, key = { it.id }) { reading ->
            val cat = BpAnalyzer.categoryLabel(reading.systolic, reading.diastolic)
            val (bg, fg) = bpColors(cat)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "${reading.systolic}/${reading.diastolic} mmHg",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateInk
                            )
                            Text(
                                buildString {
                                    reading.pulse?.let { append("$it bpm  •  ") }
                                    append(reading.context.label)
                                    append("  •  ")
                                    append(dateFmt.format(Date(reading.measuredAtMs)))
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(shape = RoundedCornerShape(999.dp), color = bg) {
                            Text(
                                cat,
                                color = fg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (reading.notes.isNotBlank()) {
                        Text(reading.notes, style = MaterialTheme.typography.bodySmall, color = SlateInk)
                    }
                    HorizontalDivider(color = BorderSubtle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { editingReading = reading; showAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(MedIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("  Edit", maxLines = 1, softWrap = false)
                        }
                        TextButton(
                            onClick = { deletingReading = reading },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(MedIcons.Trash, contentDescription = null, tint = RedAlert, modifier = Modifier.size(16.dp))
                            Text("  Delete", color = RedAlert, maxLines = 1, softWrap = false)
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
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = TealSoft.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SlateMuted, maxLines = 1)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SlateInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BpTrendChart(readings: List<BpReadingEntity>) {
    val minVal = remember(readings) { (minOf(readings.minOf { it.diastolic }, 70) - 10).coerceAtLeast(40) }
    val maxVal = remember(readings) { (maxOf(readings.maxOf { it.systolic }, 130) + 10).coerceAtMost(240) }
    val midVal = (minVal + maxVal) / 2

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("BP Trend", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                Text("${readings.size} readings", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(150.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier.height(136.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text("$maxVal", fontSize = 10.sp, color = SlateMuted)
                    Text("$midVal", fontSize = 10.sp, color = SlateMuted)
                    Text("$minVal", fontSize = 10.sp, color = SlateMuted)
                }
                Canvas(modifier = Modifier.weight(1f).height(136.dp)) {
                    val padX = 12.dp.toPx()
                    val padY = 10.dp.toPx()
                    val plotW = (size.width - padX * 2).coerceAtLeast(10f)
                    val plotH = (size.height - padY * 2).coerceAtLeast(10f)
                    val span = (maxVal - minVal).toFloat().coerceAtLeast(20f)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                    // Clinical BP risk-zone bands (matches the redesigned BP PDF)
                    val zoneTop = { hi: Int -> (padY + plotH - ((hi - minVal) / span) * plotH).coerceIn(padY, padY + plotH) }
                    val zoneBot = { lo: Int -> (padY + plotH - ((lo - minVal) / span) * plotH).coerceIn(padY, padY + plotH) }
                    fun drawZone(lo: Int, hi: Int, color: Color) {
                        val t = zoneTop(hi)
                        val b = zoneBot(lo)
                        if (b > t) {
                            drawRect(
                                color = color,
                                topLeft = Offset(0f, t),
                                size = androidx.compose.ui.geometry.Size(size.width, b - t)
                            )
                        }
                    }
                    drawZone(minVal, 120, Color(0x28A7F3D0)) // Green: Normal
                    drawZone(120, 130, Color(0x30FDE68A))    // Amber: Elevated
                    drawZone(130, 140, Color(0x30FED7AA))    // Orange: Stage 1
                    drawZone(140, maxVal, Color(0x28FECACA)) // Red: Stage 2+

                    // Subtle reference lines for 120 and 80 mmHg
                    listOf(120, 80).forEach { ref ->
                        if (ref in minVal..maxVal) {
                            val ry = padY + plotH - ((ref - minVal) / span) * plotH
                            drawLine(
                                color = Color(0xFFCBD5E1),
                                start = Offset(0f, ry),
                                end = Offset(size.width, ry),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash
                            )
                        }
                    }

                    val stepX = if (readings.size > 1) plotW / (readings.size - 1) else plotW
                    val sysPath = Path()
                    val diaPath = Path()
                    readings.forEachIndexed { idx, r ->
                        val x = padX + idx * stepX
                        val sysY = padY + plotH - ((r.systolic - minVal) / span) * plotH
                        val diaY = padY + plotH - ((r.diastolic - minVal) / span) * plotH

                        if (idx == 0) {
                            sysPath.moveTo(x, sysY)
                            diaPath.moveTo(x, diaY)
                        } else {
                            sysPath.lineTo(x, sysY)
                            diaPath.lineTo(x, diaY)
                        }
                        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(x, sysY))
                        drawCircle(color = TealPrimary, radius = 4.dp.toPx(), center = Offset(x, sysY))
                        drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(x, diaY))
                        drawCircle(color = SlateMuted, radius = 3.2.dp.toPx(), center = Offset(x, diaY))
                    }
                    drawPath(sysPath, color = TealPrimary, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(diaPath, color = SlateMuted, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(TealPrimary, "Systolic")
                LegendDot(SlateMuted, "Diastolic")
                Text("Zones: <120 · 120–129 · 130–139 · 140+", fontSize = 10.sp, color = SlateMuted)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).background(color, RoundedCornerShape(999.dp)))
        Text(label, fontSize = 11.sp, color = SlateInk)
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
    var ctx by remember {
        mutableStateOf(
            initial?.context ?: run {
                val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                when {
                    hour < 12 -> BpContext.MORNING
                    hour >= 17 -> BpContext.EVENING
                    else -> BpContext.RESTING
                }
            }
        )
    }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val previewCategory = remember(sys, dia) {
        val s = sys.toIntOrNull()
        val d = dia.toIntOrNull()
        if (s != null && d != null && s in 40..300 && d in 20..200 && s > d) {
            BpAnalyzer.categoryLabel(s, d)
        } else null
    }

    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = com.medkeep.app.ui.components.stylishFieldColors()

    FullScreenFormDialog(
        title = if (initial == null) "Log Blood Pressure" else "Edit Blood Pressure",
        subtitle = "Auto-classified by clinical risk zones",
        onDismiss = onDismiss,
        saveLabel = "Save Reading",
        errorMessage = error,
        onSave = {
            val s = sys.toIntOrNull()
            val d = dia.toIntOrNull()
            if (s == null || d == null || s !in 40..300 || d !in 20..200 || s <= d) {
                error = "Enter valid values (systolic must be greater than diastolic)."
                return@FullScreenFormDialog
            }
            onSave(s, d, pulse.toIntOrNull(), ctx, notes)
        }
    ) {
        FormSectionCard(title = "Reading", icon = MedIcons.Clock) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    sys, { sys = it.filter(Char::isDigit).take(3); error = null },
                    label = { Text("Systolic *") },
                    placeholder = { Text("120") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    dia, { dia = it.filter(Char::isDigit).take(3); error = null },
                    label = { Text("Diastolic *") },
                    placeholder = { Text("80") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    pulse, { pulse = it.filter(Char::isDigit).take(3) },
                    label = { Text("Pulse") },
                    placeholder = { Text("72") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(0.9f)
                )
            }
            previewCategory?.let { cat ->
                val (bg, fg) = bpColors(cat)
                val isElevatedAlert = cat.contains("Stage 2", true) || cat.equals("Crisis", true)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
                        Text(
                            "Category: $cat",
                            color = fg,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    if (isElevatedAlert) {
                        val localCtx = androidx.compose.ui.platform.LocalContext.current
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RedBg,
                            border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (cat.equals("Crisis", true)) "Very high reading — rest & seek care if unwell." else "High reading — consider rechecking calmly.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RedAlert,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        SmartEventReminderScheduler.scheduleBpRecheckIn15Minutes(localCtx, "BP Check")
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Recheck 15m", color = RedAlert, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        FormSectionCard(title = "Context & Notes", icon = MedIcons.Edit) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BpContext.entries.forEach { item ->
                    FilterChip(
                        selected = ctx == item,
                        onClick = { ctx = item },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(item.label, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealDark
                        )
                    )
                }
            }
            OutlinedTextField(
                notes, { notes = it },
                label = { Text("Notes (optional)") },
                placeholder = { Text("After rest, symptoms, arm used...") },
                shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

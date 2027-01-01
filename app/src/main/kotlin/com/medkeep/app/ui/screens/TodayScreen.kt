package com.medkeep.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.domain.AdherenceDay
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.domain.PendingDoseSummary
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.SectionTitle
import com.medkeep.app.ui.components.StockBadge
import com.medkeep.app.ui.components.StockLevelBar
import com.medkeep.app.ui.theme.AmberAccent
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberBorder
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenAccent
import com.medkeep.app.ui.theme.LocalCompactMode
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenBorder
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.SurfaceMuted
import com.medkeep.app.ui.theme.TealBright
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealDeep
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft
import java.time.LocalDate

@Composable
fun TodayScreen(
    member: FamilyMember,
    medicines: List<Medicine>,
    todayLogs: List<DoseLog>,
    recentLogs: List<DoseLog>,
    todayIso: String,
    pendingSummary: PendingDoseSummary? = null,
    upcomingFollowUps: List<Prescription> = emptyList(),
    onOpenPendingSheet: () -> Unit = {},
    onTakeDose: (Medicine, DoseSlot) -> Unit,
    onUndoDose: (DoseLog, String) -> Unit,
    onQuickRefill: (Medicine) -> Unit,
    onAddMedicine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMeds = androidx.compose.runtime.remember(medicines, todayIso) { medicines.filter { it.current(todayIso) } }
    val scheduledSlots = androidx.compose.runtime.remember { DoseSlot.entries.filter { it != DoseSlot.AS_NEEDED } }
    val totalScheduled = androidx.compose.runtime.remember(activeMeds) { activeMeds.sumOf { med -> med.slots.count { it != DoseSlot.AS_NEEDED } } }
    val completedScheduled = androidx.compose.runtime.remember(activeMeds, todayLogs) {
        activeMeds.sumOf { med ->
            med.slots.count { slot ->
                slot != DoseSlot.AS_NEEDED && todayLogs.any { it.medicineId == med.id && it.slot == slot }
            }
        }
    }
    val lowStockMeds = androidx.compose.runtime.remember(activeMeds) { activeMeds.filter { MedKeepRules.isLowStock(it) } }
    val progress = if (totalScheduled > 0) completedScheduled.toFloat() / totalScheduled.toFloat() else 0f
    val adherenceDays = androidx.compose.runtime.remember(medicines, recentLogs, todayIso) {
        val todayDate = MedKeepRules.parseDateOrNull(todayIso) ?: LocalDate.now()
        MedKeepRules.computeWeeklyAdherence(medicines, recentLogs, todayDate)
    }
    val totalWeeklySched = adherenceDays.sumOf { it.scheduled }
    val totalWeeklyTaken = adherenceDays.sumOf { it.taken }
    val weeklyPercent = if (totalWeeklySched > 0) ((totalWeeklyTaken * 100.0) / totalWeeklySched).toInt().coerceIn(0, 100) else 0

    val dimens = LocalDimens.current
    val compact = LocalCompactMode.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dimens.screenPadH, end = dimens.screenPadH, top = if (compact) 4.dp else 8.dp, bottom = if (compact) 84.dp else 116.dp),
        verticalArrangement = Arrangement.spacedBy(dimens.itemGap)
    ) {
        // Hero Wellness Card with Circular Progress Ring
        item {
            Card(
                shape = RoundedCornerShape(if (compact) 14.dp else 22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(TealDeep, TealPrimary, TealBright)))
                ) {
                    // Subtle decorative translucent glow arcs
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = size.height * 0.85f,
                            center = Offset(size.width * 0.96f, size.height * 0.1f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.05f),
                            radius = size.height * 0.55f,
                            center = Offset(size.width * 0.12f, size.height * 1.05f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (compact) 9.dp else 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = MedKeepRules.formatDisplayDate(todayIso),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = when {
                                    activeMeds.isEmpty() -> "No medicines yet"
                                    totalScheduled == 0 -> "No scheduled doses"
                                    completedScheduled >= totalScheduled -> "All doses done"
                                    totalScheduled - completedScheduled == 1 -> "1 dose left"
                                    else -> "${totalScheduled - completedScheduled} doses left"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HeroMiniPill("${activeMeds.size} active")
                                if (lowStockMeds.isNotEmpty()) {
                                    HeroMiniPill("${lowStockMeds.size} low stock", Color(0xFFFDE68A).copy(alpha = 0.28f))
                                }
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        ProgressRing(
                            progress = progress,
                            centerText = if (totalScheduled == 0) "—" else "$completedScheduled/$totalScheduled",
                            subText = if (totalScheduled == 0) "Scheduled" else "Taken"
                        )
                    }
                }
            }
        }

        // 7-Day Adherence Card
        if (totalScheduled > 0) {
            item {
                AdherenceStripCard(days = adherenceDays, adherencePercent = weeklyPercent)
            }
        }

        // Compact Pending Status Bar (hidden when all doses are already done to keep Today calm & clean)
        if (pendingSummary != null && pendingSummary.pendingCount > 0) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = TealSoft),
                    border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "${pendingSummary.pendingCount} pending • ${pendingSummary.overdueCount} overdue",
                                style = MaterialTheme.typography.titleSmall,
                                color = TealDark
                            )
                            Text(
                                text = "${pendingSummary.completedCount} of ${pendingSummary.totalScheduled} logged today",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenPendingSheet,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.35f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = "Pending List",
                                color = TealDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Upcoming Follow-up Appointments
        if (upcomingFollowUps.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Upcoming Follow-Ups (${upcomingFollowUps.size})", style = MaterialTheme.typography.titleSmall, color = TealDark)
                        upcomingFollowUps.take(3).forEach { rx ->
                            Text(
                                text = "${MedKeepRules.formatDisplayDate(rx.followUpDateIso)} • Dr. ${rx.doctorName.removePrefix("Dr. ").trim()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateInk
                            )
                        }
                    }
                }
            }
        }

        // Refill Alert Card
        if (lowStockMeds.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = AmberBg),
                    border = BorderStroke(1.dp, AmberBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AmberAccent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = MedIcons.AlertTriangle,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "Refill Soon (${lowStockMeds.size})",
                                color = AmberWarning,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        lowStockMeds.forEach { med ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = SurfaceCard,
                                border = BorderStroke(1.dp, AmberBorder.copy(alpha = 0.8f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" "),
                                            color = SlateInk,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = MedKeepRules.stockBadgeText(med),
                                            color = AmberWarning,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        StockLevelBar(med, modifier = Modifier.padding(end = 12.dp))
                                    }
                                    Button(
                                        onClick = { onQuickRefill(med) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Refill +", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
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
                if (medicines.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(dimens.cardRadius),
                        color = TealSoft.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = dimens.cardPadH, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Reinstalled MedKeep?", style = MaterialTheme.typography.titleSmall, color = TealDark)
                            Text(
                                "Restore your saved JSON backup from Settings → Backup & Restore.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    }
                }
            }
        } else {
            scheduledSlots.forEach { slot ->
                val medsInSlot = activeMeds.filter { slot in it.slots }
                if (medsInSlot.isNotEmpty()) {
                    val pendingInSlot = medsInSlot.filter { med ->
                        todayLogs.none { it.medicineId == med.id && it.slot == slot }
                    }
                    item(key = "hdr_${slot.name}") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionTitle(
                                text = slot.label,
                                trailing = slot.timeHint,
                                modifier = Modifier.weight(1f)
                            )
                            if (pendingInSlot.size >= 2) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    onClick = { pendingInSlot.forEach { onTakeDose(it, slot) } },
                                    shape = RoundedCornerShape(999.dp),
                                    color = TealSoft,
                                    border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "Take all (${pendingInSlot.size})",
                                        color = TealDark,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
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
                    SectionTitle(
                        text = "As Needed",
                        trailing = "Tap whenever taken",
                        modifier = Modifier.padding(top = 4.dp)
                    )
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
private fun HeroMiniPill(text: String, bg: Color = Color.White.copy(alpha = 0.16f)) {
    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ProgressRing(progress: Float, centerText: String, subText: String) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(420),
        label = "heroProgressRing"
    )
    Box(modifier = Modifier.size(76.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = Color.White,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerText,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subText,
                color = Color(0xFFCCFBF1),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun AdherenceStripCard(days: List<AdherenceDay>, adherencePercent: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, BorderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("7-Day Adherence", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (adherencePercent >= 80) GreenBg else SurfaceMuted,
                    border = BorderStroke(0.8.dp, if (adherencePercent >= 80) GreenBorder else BorderSubtle)
                ) {
                    Text(
                        text = "$adherencePercent%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (adherencePercent >= 80) GreenOk else SlateMuted,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                days.forEach { day ->
                    val isToday = day.label == "Today"
                    val targetBg = when {
                        day.isComplete -> GreenAccent
                        day.taken > 0 -> AmberAccent
                        else -> SurfaceMuted
                    }
                    val bg by animateColorAsState(targetBg, tween(240), label = "adherenceDayBg")
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            if (day.isComplete) {
                                Icon(
                                    imageVector = MedIcons.Check,
                                    contentDescription = "Complete",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = "${day.taken}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (day.taken > 0) Color.White else SlateMuted
                                )
                            }
                        }
                        Text(
                            text = if (isToday) "Today" else day.label,
                            fontSize = 10.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                            color = if (isToday) TealDark else SlateMuted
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
    val slotTint = when (slot) {
        DoseSlot.MORNING -> Color(0xFFFEF3C7) to Color(0xFFB45309)
        DoseSlot.AFTERNOON -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
        DoseSlot.EVENING -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
        DoseSlot.NIGHT -> Color(0xFFEDE9FE) to Color(0xFF5B21B6)
        DoseSlot.AS_NEEDED -> TealSoft to TealDark
    }

    val cardBg by animateColorAsState(
        targetValue = if (isDone) GreenBg.copy(alpha = 0.6f) else SurfaceCard,
        animationSpec = tween(260),
        label = "doseCardBg"
    )
    val cardBorder by animateColorAsState(
        targetValue = if (isDone) GreenBorder else BorderSubtle,
        animationSpec = tween(260),
        label = "doseCardBorder"
    )
    val iconBoxBg by animateColorAsState(
        targetValue = if (isDone) GreenAccent.copy(alpha = 0.14f) else slotTint.first,
        animationSpec = tween(260),
        label = "doseIconBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isDone) GreenOk else slotTint.second,
        animationSpec = tween(260),
        label = "doseIconTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isDone) 1f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "doseIconScale"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDone) 0.dp else 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .scale(iconScale)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconBoxBg),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(targetState = isDone, animationSpec = tween(200), label = "doseIconFade") { done ->
                    Icon(
                        imageVector = if (done) MedIcons.Check else MedIcons.Pill,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = listOf(medicine.name, medicine.strength).filter { it.isNotBlank() }.joinToString(" "),
                    style = MaterialTheme.typography.titleSmall,
                    color = SlateInk
                )
                val doseStr = MedKeepRules.formatAmount(medicine.doseAmount)
                val unitStr = if (medicine.doseAmount == 1.0 && medicine.unit.endsWith("s", ignoreCase = true) && medicine.unit.length > 2) {
                    medicine.unit.dropLast(1)
                } else {
                    medicine.unit
                }
                Text(
                    text = buildString {
                        append("$doseStr $unitStr")
                        if (medicine.instructions.isNotBlank()) append("  •  ${medicine.instructions}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                AnimatedVisibility(
                    visible = takenLog != null && takenLog.takenByName.isNotBlank(),
                    enter = expandVertically(tween(220)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
                ) {
                    Text(
                        text = takenLog?.let { "Logged by ${it.takenByName}" }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = GreenOk
                    )
                }
                StockBadge(medicine = medicine)
            }
            AnimatedContent(
                targetState = isDone,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.92f, animationSpec = tween(200)))
                        .togetherWith(fadeOut(tween(140)))
                },
                label = "doseActionSwap"
            ) { done ->
                if (done) {
                    OutlinedButton(
                        onClick = onUndo,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GreenBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text("Undo", color = GreenOk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                } else {
                    Button(
                        onClick = onTake,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = if (allowRepeat && takenLog != null) "Log +" else "Take",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

package com.medkeep.app.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.medkeep.app.domain.DoseDueCategory
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.domain.PendingDoseItem
import com.medkeep.app.domain.PendingDoseSummary
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.ui.theme.BorderSubtle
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
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberWarning
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class PendingSheetFilter(val label: String) {
    ALL("All"),
    OVERDUE("Overdue"),
    DUE_NOW("Due now"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingMedicinesBottomSheet(
    member: FamilyMember,
    summary: PendingDoseSummary,
    snoozeMinutes: Int,
    onDismiss: () -> Unit,
    onMarkTaken: (Medicine, DoseSlot) -> Unit,
    onSnooze: (Medicine, DoseSlot) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filter by remember { mutableStateOf(PendingSheetFilter.ALL) }

    val visibleItems = remember(summary.items, filter) {
        when (filter) {
            PendingSheetFilter.ALL -> summary.items
            PendingSheetFilter.OVERDUE -> summary.items.filter { it.category == DoseDueCategory.OVERDUE }
            PendingSheetFilter.DUE_NOW -> summary.items.filter { it.category == DoseDueCategory.DUE_NOW }
            PendingSheetFilter.UPCOMING -> summary.items.filter { it.category == DoseDueCategory.UPCOMING }
            PendingSheetFilter.COMPLETED -> summary.items.filter { it.category == DoseDueCategory.COMPLETED }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${member.name} — Today's Medicines",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SlateInk
                    )
                    Text(
                        text = "${summary.completedCount} of ${summary.totalScheduled} completed • ${summary.pendingCount} pending",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }

            val progress = if (summary.totalScheduled > 0) {
                summary.completedCount.toFloat() / summary.totalScheduled.toFloat()
            } else 1f
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = TealPrimary,
                trackColor = TealSoft
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val counts = mapOf(
                    PendingSheetFilter.ALL to summary.totalScheduled,
                    PendingSheetFilter.OVERDUE to summary.overdueCount,
                    PendingSheetFilter.DUE_NOW to summary.dueNowCount,
                    PendingSheetFilter.UPCOMING to summary.upcomingCount,
                    PendingSheetFilter.COMPLETED to summary.completedCount
                )
                PendingSheetFilter.entries.forEach { tab ->
                    val count = counts[tab] ?: 0
                    FilterChip(
                        selected = filter == tab,
                        onClick = { filter = tab },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text("${tab.label} ($count)", maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealDark
                        )
                    )
                }
            }

            if (visibleItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = TealSoft,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No medicines in this filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(
                        items = visibleItems,
                        key = { "${it.medicine.id}_${it.slot.name}" }
                    ) { item ->
                        PendingMedicineItemCard(
                            item = item,
                            snoozeMinutes = snoozeMinutes,
                            onMarkTaken = { onMarkTaken(item.medicine, item.slot) },
                            onSnooze = { onSnooze(item.medicine, item.slot) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingMedicineItemCard(
    item: PendingDoseItem,
    snoozeMinutes: Int,
    onMarkTaken: () -> Unit,
    onSnooze: () -> Unit
) {
    val med = item.medicine
    val isDone = item.category == DoseDueCategory.COMPLETED
    val (statusLabel, statusBg, statusFg) = when {
        isDone -> Triple("Taken", GreenBg, GreenOk)
        item.isSnoozed -> {
            val until = item.snoozedUntilMs?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime()
                    .format(DateTimeFormatter.ofPattern("h:mm a"))
            }.orEmpty()
            Triple(if (until.isNotBlank()) "Snoozed until $until" else "Snoozed", AmberBg, AmberWarning)
        }
        item.category == DoseDueCategory.OVERDUE -> Triple("Overdue", RedBg, RedAlert)
        item.category == DoseDueCategory.DUE_NOW -> Triple("Due now", AmberBg, AmberWarning)
        else -> Triple("Upcoming", TealSoft, TealDark)
    }

    val animatedStatusBg by animateColorAsState(statusBg, tween(220), label = "pendingStatusBg")
    val animatedStatusFg by animateColorAsState(statusFg, tween(220), label = "pendingStatusFg")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SlateInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.slot.label} (${item.scheduledTimeLabel}) • ${MedKeepRules.formatAmount(med.doseAmount)} ${med.unit}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    if (med.instructions.isNotBlank()) {
                        Text(
                            text = med.instructions,
                            style = MaterialTheme.typography.labelSmall,
                            color = TealDark
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(999.dp), color = animatedStatusBg) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = animatedStatusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = !isDone,
                enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSnooze,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Text("Snooze ${snoozeMinutes}m", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onMarkTaken,
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Text("MARK TAKEN", maxLines = 1, softWrap = false)
                        }
                    }
                    if (item.category == DoseDueCategory.OVERDUE) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val todayIso = remember { java.time.LocalDate.now().toString() }
                        var savedRes by remember(med.id, item.slot, todayIso) {
                            mutableStateOf(
                                com.medkeep.app.data.DoseResolutionStore.get(ctx, med.memberId, med.id, item.slot, todayIso)
                            )
                        }
                        AnimatedVisibility(
                            visible = savedRes != null,
                            enter = fadeIn(tween(180)),
                            exit = fadeOut(tween(120))
                        ) {
                            Text(
                                text = savedRes?.let { "Resolved: ${it.resolution.label}" }.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = TealDark
                            )
                        }
                        AnimatedVisibility(
                            visible = savedRes == null,
                            enter = fadeIn(tween(180)),
                            exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                com.medkeep.app.data.MissedDoseResolution.entries.forEach { res ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            com.medkeep.app.data.DoseResolutionStore.save(ctx, med.memberId, med.id, item.slot, todayIso, res)
                                            savedRes = com.medkeep.app.data.DoseResolutionStore.get(ctx, med.memberId, med.id, item.slot, todayIso)
                                            if (res == com.medkeep.app.data.MissedDoseResolution.TAKEN_LATE) {
                                                onMarkTaken()
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        label = { Text(res.label, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

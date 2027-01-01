package com.medkeep.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import com.medkeep.app.pdf.ExportEngine
import com.medkeep.app.data.DocumentStorage
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.InfoChip
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.SearchField
import com.medkeep.app.ui.components.StockBadge
import com.medkeep.app.ui.components.StockLevelBar
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.SurfaceMuted
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft

private enum class MedFilter(val label: String) {
    ALL("List"),
    ACTIVE("Active"),
    ARCHIVED("Archived"),
    LOW_STOCK("Low Stock"),
    PAUSED("Paused"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed")
}

@Composable
fun MedsScreen(
    member: FamilyMember,
    medicines: List<Medicine>,
    onAddMedicine: () -> Unit,
    onHistory: () -> Unit = {},
    onArchive: (Medicine) -> Unit,
    onComplete: (Medicine) -> Unit = {},
    today: String = java.time.LocalDate.now().toString(),
    onScanPrescription: () -> Unit = {},
    onEditMedicine: (Medicine) -> Unit,
    onDeleteMedicine: (Medicine) -> Unit,
    onRefillMedicine: (Medicine) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(MedFilter.ALL) }
    var search by remember { mutableStateOf("") }
    val filtered = remember(medicines, filter, search,today) {
        val q = search.trim().lowercase()
        medicines.filter { med ->
            val matchesFilter = when (filter) {
                MedFilter.ALL -> med.archivedOn.isBlank()
                MedFilter.LOW_STOCK -> MedKeepRules.isLowStock(med)
                else -> med.courseStatus(today) == filter.label
            }
            val matchesQuery = q.isEmpty() ||
                med.name.lowercase().contains(q) || med.productJson.contains(q,true) ||
                med.strength.lowercase().contains(q) ||
                med.prescribedBy.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    val dimens = LocalDimens.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dimens.screenPadH, end = dimens.screenPadH, top = dimens.screenPadV / 2, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(dimens.itemGap)
    ) {
        item {
            var exportMenuOpen by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onHistory,
                    shape = RoundedCornerShape(999.dp),
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(MedIcons.Clock, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Medicine history", style = MaterialTheme.typography.labelMedium, color = SlateInk, maxLines = 1, softWrap = false)
                    }
                }
                Surface(
                    onClick = onScanPrescription,
                    shape = RoundedCornerShape(999.dp),
                    color = TealSoft,
                    border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(MedIcons.Plus, contentDescription = null, tint = TealDark, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Scan prescription", style = MaterialTheme.typography.labelMedium, color = TealDark, maxLines = 1, softWrap = false)
                    }
                }
                Box {
                    val enabled = filtered.isNotEmpty()
                    Surface(
                        onClick = { if (enabled) exportMenuOpen = true },
                        enabled = enabled,
                        shape = RoundedCornerShape(999.dp),
                        color = if (enabled) SurfaceCard else SurfaceMuted,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Text(
                            text = "Export",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (enabled) SlateInk else SlateMuted,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    DropdownMenu(expanded = exportMenuOpen, onDismissRequest = { exportMenuOpen = false }) {
                        listOf("PDF", "CSV").forEach { type ->
                            DropdownMenuItem(
                                text = { Text("Export $type") },
                                onClick = {
                                    exportMenuOpen = false
                                    scope.launch {
                                        val pdf = type == "PDF"
                                        runCatching {
                                            val file = withContext(Dispatchers.IO) {
                                                if (pdf) ExportEngine.exportMedicinesPdf(context, member.name, filtered)
                                                else ExportEngine.exportMedicinesCsv(context, member.name, filtered)
                                            }
                                            context.startActivity(
                                                DocumentStorage.createShareFileIntent(
                                                    context,
                                                    file,
                                                    if (pdf) "application/pdf" else "text/csv",
                                                    "Share medicine list"
                                                )
                                            )
                                        }.onFailure {
                                            android.widget.Toast.makeText(context, "Export unavailable", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                val refillText = remember(member.name, medicines) {
                    com.medkeep.app.domain.RefillListFormatter.formatForShare(member.name, medicines)
                }
                if (refillText.isNotBlank()) {
                    Surface(
                        onClick = {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, refillText)
                            }
                            runCatching {
                                context.startActivity(android.content.Intent.createChooser(send, "Share refill list"))
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = com.medkeep.app.ui.theme.AmberBg,
                        border = BorderStroke(1.dp, com.medkeep.app.ui.theme.AmberBorder)
                    ) {
                        Text(
                            text = "Share refill list",
                            style = MaterialTheme.typography.labelMedium,
                            color = com.medkeep.app.ui.theme.AmberWarning,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            SearchField(
                value = search,
                onValueChange = { search = it },
                placeholder = "Search medicine, strength, doctor..."
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MedFilter.entries.forEach { option ->
                    val count = when (option) {
                        MedFilter.ALL -> medicines.count { it.archivedOn.isBlank() }
                        MedFilter.LOW_STOCK -> medicines.count { MedKeepRules.isLowStock(it) }
                        else -> medicines.count { it.courseStatus(today) == option.label }
                    }
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text("${option.label} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealDark
                        )
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = if (medicines.isEmpty()) "No medicines yet" else "No matching medicines",
                    subtitle = if (medicines.isEmpty()) "Add ${member.name}'s daily medicines and stock counts to start tracking."
                    else "Clear your search or filters to see the full medicine list.",
                    actionLabel = if (medicines.isEmpty()) "+ Add Medicine" else "Clear search & filters",
                    onAction = if (medicines.isEmpty()) onAddMedicine else ({ search = ""; filter = MedFilter.ALL })
                )
            }
        } else {
            items(filtered, key = { it.id }) { med ->
                Card(
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                    shape = RoundedCornerShape(dimens.cardRadius),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, BorderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = dimens.cardPadH, vertical = dimens.cardPadV),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(TealSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = MedIcons.Pill,
                                    contentDescription = null,
                                    tint = TealPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" "),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SlateInk
                                )
                                val doseText = MedKeepRules.formatAmount(med.doseAmount)
                                val displayUnit = if (med.doseAmount == 1.0 && med.unit.endsWith("s", ignoreCase = true) && med.unit.length > 2) {
                                    med.unit.dropLast(1)
                                } else {
                                    med.unit
                                }
                                Text(
                                    text = "${med.form}  •  $doseText $displayUnit per dose",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            Box {
                                var expanded by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = { expanded = true },
                                    modifier = Modifier.semantics { contentDescription = "More options for ${med.name} ${med.strength}".trim() }
                                ) {
                                    Icon(MedIcons.MoreVert, contentDescription = null, tint = SlateMuted, modifier = Modifier.size(20.dp))
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    val archived = med.archivedOn.isNotBlank()
                                    if (!archived) {
                                        DropdownMenuItem(text = { Text("Edit") }, onClick = { expanded=false; onEditMedicine(med) })
                                        if (med.current(today)) DropdownMenuItem(text = { Text("Complete course") },
                                            onClick = { expanded=false; onComplete(med) })
                                    }
                                    DropdownMenuItem(text = { Text(if (archived) "Restore" else "Stop & archive") },
                                        onClick = { expanded=false; onArchive(med) })
                                    HorizontalDivider()
                                    DropdownMenuItem(text = { Text("Delete",color=RedAlert) }, onClick = { expanded=false; onDeleteMedicine(med) })
                                }
                            }
                        }

                        if (med.archivedOn.isBlank()) StockLevelBar(med)

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InfoChip(med.courseStatus(today), bg = SurfaceMuted, fg = SlateMuted)
                            med.slots.forEach { slot -> InfoChip(slot.label, bg = TealSoft, fg = TealDark) }
                        }

                        if (med.instructions.isNotBlank() || med.prescribedBy.isNotBlank()) {
                            val plainInstructions = remember(med.instructions) {
                                com.medkeep.app.domain.PrescriptionDecoder.decodeInstructions(med.instructions)
                            }
                            Text(
                                text = listOf(
                                    plainInstructions,
                                    med.prescribedBy.takeIf { it.isNotBlank() }?.let { "By $it" }
                                ).filterNotNull().filter { it.isNotBlank() }.joinToString("  |  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        if (med.completedOn.isNotBlank()) {
                            Text(
                                text = "Completed ${MedKeepRules.formatDisplayDate(med.completedOn)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        } else if (med.endDateIso.isNotBlank()) {
                            Text(
                                text = "Last day · ${MedKeepRules.formatDisplayDate(med.endDateIso)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        if (med.archivedOn.isNotBlank()) {
                            Text(
                                text = "Archived ${MedKeepRules.formatDisplayDate(med.archivedOn)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        val decodedInfo = remember(med.productJson) { com.medkeep.app.data.ProductIndex.decode(med.productJson) }
                        val invMeta = remember(med.productJson) { com.medkeep.app.domain.InventoryMetaCodec.read(med.productJson) }
                        val expiryAlert = remember(invMeta.expiryDateIso, today) { com.medkeep.app.domain.InventoryMetaCodec.expiryAlert(invMeta.expiryDateIso, today) }
                        val supplyDays = remember(med.stockCount, med.doseAmount, med.slots) {
                            com.medkeep.app.domain.InventoryMetaCodec.estimatedSupplyDays(
                                med.stockCount,
                                med.doseAmount,
                                med.slots.count { it != com.medkeep.app.model.DoseSlot.AS_NEEDED }
                            )
                        }
                        if (expiryAlert != com.medkeep.app.domain.ExpiryAlert.NONE) {
                            InfoChip(
                                text = if (expiryAlert == com.medkeep.app.domain.ExpiryAlert.EXPIRED) "Expired ${invMeta.expiryDateIso}" else "Expires ${invMeta.expiryDateIso}",
                                bg = if (expiryAlert == com.medkeep.app.domain.ExpiryAlert.EXPIRED) com.medkeep.app.ui.theme.RedBg else com.medkeep.app.ui.theme.AmberBg,
                                fg = if (expiryAlert == com.medkeep.app.domain.ExpiryAlert.EXPIRED) RedAlert else com.medkeep.app.ui.theme.AmberWarning
                            )
                        }
                        val genericName = remember(decodedInfo) { com.medkeep.app.data.ProductIndex.display(decodedInfo, "generic") }
                        val manufacturer = remember(decodedInfo) { com.medkeep.app.data.ProductIndex.display(decodedInfo, "manufacturer") }
                        val route = remember(decodedInfo) { com.medkeep.app.data.ProductIndex.display(decodedInfo, "route") }
                        val hasExtraInfo = genericName.isNotBlank() || manufacturer.isNotBlank() || route.isNotBlank() ||
                            med.symptoms.isNotBlank() || med.purpose.isNotBlank() || med.notes.isNotBlank() ||
                            invMeta.batchNumber.isNotBlank() || invMeta.expiryDateIso.isNotBlank() || supplyDays != null
                        if (hasExtraInfo) {
                            var showInfo by remember(med.id) { mutableStateOf(false) }
                            TextButton(
                                onClick = { showInfo = !showInfo },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    text = if (showInfo) "− Hide medicine information" else "+ Expand medicine information",
                                    color = TealDark,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            AnimatedVisibility(
                                visible = showInfo,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SurfaceMuted.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        if (genericName.isNotBlank()) Text("Generic · $genericName", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                                        if (route.isNotBlank()) Text("Route · $route", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                        if (manufacturer.isNotBlank()) Text("Manufacturer · $manufacturer", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                        if (supplyDays != null && med.archivedOn.isBlank()) Text("Estimated supply · ~$supplyDays day(s)", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                                        if (invMeta.batchNumber.isNotBlank()) Text("Batch · ${invMeta.batchNumber}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                        if (invMeta.expiryDateIso.isNotBlank()) Text("Expiry · ${invMeta.expiryDateIso}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                        if (med.symptoms.isNotBlank()) Text("Taken for · ${med.symptoms.replace("|", ", ")}", style = MaterialTheme.typography.bodySmall, color = TealDark)
                                        if (med.purpose.isNotBlank()) Text("Reason · ${med.purpose}", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                                        if (med.notes.isNotBlank()) Text("Notes · ${med.notes}", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                                    }
                                }
                            }
                        }

                        if (med.archivedOn.isBlank()) Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StockBadge(medicine = med)
                            OutlinedButton(
                                onClick = { onRefillMedicine(med) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.4f)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Refill +", color = TealDark, maxLines = 1, softWrap = false)
                            }

                        }
                    }
                }
            }
        }
    }
}

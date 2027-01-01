package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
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
    ALL("All"),
    LOW_STOCK("Low Stock"),
    ACTIVE("Active"),
    PAUSED("Paused"), UPCOMING("Upcoming"), COMPLETED("Completed")
}

@Composable
fun MedsScreen(
    member: FamilyMember,
    medicines: List<Medicine>,
    onAddMedicine: () -> Unit,
    onHistory: () -> Unit = {},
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
                MedFilter.ALL -> true
                MedFilter.LOW_STOCK -> MedKeepRules.isLowStock(med)
                else -> med.courseStatus() == filter.label
            }
            val matchesQuery = q.isEmpty() ||
                med.name.lowercase().contains(q) || med.productJson.contains(q,true) ||
                med.strength.lowercase().contains(q) ||
                med.prescribedBy.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                androidx.compose.material3.TextButton(onClick=onHistory) { Text("Medicine history") }
                TextButton(onClick=onScanPrescription) { Text("Scan prescription") }
                listOf("PDF","CSV").forEach { type ->
                    TextButton(enabled=filtered.isNotEmpty(),onClick={
                        scope.launch {
                            val pdf = type=="PDF"
                            runCatching {
                                val file = withContext(Dispatchers.IO) {
                                    if (pdf) ExportEngine.exportMedicinesPdf(context,member.name,filtered)
                                    else ExportEngine.exportMedicinesCsv(context,member.name,filtered)
                                }
                                context.startActivity(DocumentStorage.createShareFileIntent(context,file,
                                    if (pdf) "application/pdf" else "text/csv","Share medicine list"))
                            }.onFailure { android.widget.Toast.makeText(context,"Export unavailable",android.widget.Toast.LENGTH_SHORT).show() }
                        }
                    }) { Text("Export $type") }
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
                        MedFilter.ALL -> medicines.size
                        MedFilter.LOW_STOCK -> medicines.count { MedKeepRules.isLowStock(it) }
                        else -> medicines.count { it.courseStatus() == option.label }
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
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, BorderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                Text(
                                    text = "${med.form}  |  ${MedKeepRules.formatAmount(med.doseAmount)} ${med.unit} per dose",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            StockBadge(medicine = med)
                        }

                        StockLevelBar(med)

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InfoChip(med.courseStatus(today), bg = SurfaceMuted, fg = SlateMuted)
                            med.slots.forEach { slot -> InfoChip(slot.label, bg = TealSoft, fg = TealDark) }
                        }

                        if (med.instructions.isNotBlank() || med.prescribedBy.isNotBlank()) {
                            Text(
                                text = listOf(
                                    med.instructions,
                                    med.prescribedBy.takeIf { it.isNotBlank() }?.let { "By $it" }
                                ).filterNotNull().filter { it.isNotBlank() }.joinToString("  |  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        if (med.completedOn.isNotBlank()) Text("Completed ${med.completedOn}")
                        else if (med.endDateIso.isNotBlank()) Text("Last day · ${med.endDateIso}")
                        if (med.current(today)) TextButton(onClick={ onComplete(med) }) { Text("Complete course") }
                        if (med.notes.isNotBlank()) {
                            Text(text = med.notes, style = MaterialTheme.typography.bodySmall, color = SlateInk)
                        }

                        HorizontalDivider(color = BorderSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onRefillMedicine(med) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.4f)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Refill +", color = TealDark, maxLines = 1, softWrap = false)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { onEditMedicine(med) }) {
                                    Icon(MedIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("  Edit", maxLines = 1, softWrap = false)
                                }
                                TextButton(onClick = { onDeleteMedicine(med) }) {
                                    Icon(MedIcons.Trash, contentDescription = null, tint = RedAlert, modifier = Modifier.size(16.dp))
                                    Text("  Delete", color = RedAlert, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

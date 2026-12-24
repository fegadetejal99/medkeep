package com.medkeep.app.ui.screens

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.InfoChip
import com.medkeep.app.ui.components.StockBadge
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark

private enum class MedFilter(val label: String) {
    ALL("All"),
    LOW_STOCK("Low Stock"),
    ACTIVE("Active"),
    PAUSED("Paused")
}

@Composable
fun MedsScreen(
    member: FamilyMember,
    medicines: List<Medicine>,
    onAddMedicine: () -> Unit,
    onEditMedicine: (Medicine) -> Unit,
    onDeleteMedicine: (Medicine) -> Unit,
    onRefillMedicine: (Medicine) -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by remember { mutableStateOf(MedFilter.ALL) }
    var search by remember { mutableStateOf("") }
    val filtered = remember(medicines, filter, search) {
        val q = search.trim().lowercase()
        medicines.filter { med ->
            val matchesFilter = when (filter) {
                MedFilter.ALL -> true
                MedFilter.LOW_STOCK -> MedKeepRules.isLowStock(med)
                MedFilter.ACTIVE -> med.active
                MedFilter.PAUSED -> !med.active
            }
            val matchesQuery = q.isEmpty() ||
                med.name.lowercase().contains(q) ||
                med.strength.lowercase().contains(q) ||
                med.prescribedBy.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search medicine, strength, doctor...") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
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
                        MedFilter.ACTIVE -> medicines.count { it.active }
                        MedFilter.PAUSED -> medicines.count { !it.active }
                    }
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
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
                    else "Try switching the filter chip above.",
                    actionLabel = if (medicines.isEmpty()) "+ Add Medicine" else null,
                    onAction = if (medicines.isEmpty()) onAddMedicine else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { med ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            med.slots.forEach { slot -> InfoChip(slot.label) }
                            if (!med.active) InfoChip("Paused", bg = Color(0xFFFEE2E2), fg = RedAlert)
                        }
                        if (med.instructions.isNotBlank() || med.prescribedBy.isNotBlank()) {
                            Text(
                                text = listOf(med.instructions, med.prescribedBy.takeIf { it.isNotBlank() }?.let { "By $it" })
                                    .filterNotNull().filter { it.isNotBlank() }.joinToString("  |  "),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        if (med.notes.isNotBlank()) {
                            Text(
                                text = med.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateInk
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onRefillMedicine(med) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Refill +")
                            }
                            TextButton(onClick = { onEditMedicine(med) }) {
                                Text("Edit")
                            }
                            TextButton(onClick = { onDeleteMedicine(med) }) {
                                Text("Delete", color = RedAlert)
                            }
                        }
                    }
                }
            }
        }
    }
}

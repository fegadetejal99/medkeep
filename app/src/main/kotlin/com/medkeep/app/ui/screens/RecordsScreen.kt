package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.RecordFilter
import com.medkeep.app.model.Vaccination
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.InfoChip
import com.medkeep.app.ui.components.VaccineBadge
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealSoft

@Composable
fun RecordsScreen(
    member: FamilyMember,
    filter: RecordFilter,
    prescriptions: List<Prescription>,
    labReports: List<LabReport>,
    vaccinations: List<Vaccination>,
    onFilterChange: (RecordFilter) -> Unit,
    onAddRecord: () -> Unit,
    onOpenAttachment: (String) -> Unit,
    onEditPrescription: (Prescription) -> Unit,
    onDeletePrescription: (Prescription) -> Unit,
    onEditLabReport: (LabReport) -> Unit,
    onDeleteLabReport: (LabReport) -> Unit,
    onEditVaccination: (Vaccination) -> Unit,
    onDeleteVaccination: (Vaccination) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecordFilter.entries.forEach { tab ->
                    FilterChip(
                        selected = filter == tab,
                        onClick = { onFilterChange(tab) },
                        label = { Text(tab.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealDark
                        )
                    )
                }
            }
        }

        when (filter) {
            RecordFilter.PRESCRIPTIONS -> {
                if (prescriptions.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No prescriptions saved",
                            subtitle = "Save doctor visit notes and attach prescription photos or PDFs for ${member.name}.",
                            actionLabel = "+ Add Prescription",
                            onAction = onAddRecord
                        )
                    }
                } else {
                    items(prescriptions, key = { "rx_${it.id}" }) { rx ->
                        RecordCard(
                            title = "Dr. ${rx.doctorName}",
                            subtitle = listOf(MedKeepRules.formatDisplayDate(rx.dateIso), rx.clinicName)
                                .filter { it.isNotBlank() }.joinToString("  |  "),
                            highlight = rx.diagnosis,
                            notes = rx.notes,
                            attachmentName = rx.attachmentName,
                            onOpenFile = if (rx.attachmentPath.isNotBlank()) ({ onOpenAttachment(rx.attachmentPath) }) else null,
                            onEdit = { onEditPrescription(rx) },
                            onDelete = { onDeletePrescription(rx) }
                        )
                    }
                }
            }

            RecordFilter.LAB_REPORTS -> {
                if (labReports.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No lab reports saved",
                            subtitle = "Attach past blood test PDFs, X-rays, and key values to share quickly at doctor visits.",
                            actionLabel = "+ Add Lab Report",
                            onAction = onAddRecord
                        )
                    }
                } else {
                    items(labReports, key = { "lab_${it.id}" }) { lab ->
                        RecordCard(
                            title = lab.testName,
                            subtitle = listOf(MedKeepRules.formatDisplayDate(lab.dateIso), lab.labName)
                                .filter { it.isNotBlank() }.joinToString("  |  "),
                            highlight = lab.keyFindings,
                            notes = "",
                            attachmentName = lab.attachmentName,
                            onOpenFile = if (lab.attachmentPath.isNotBlank()) ({ onOpenAttachment(lab.attachmentPath) }) else null,
                            onEdit = { onEditLabReport(lab) },
                            onDelete = { onDeleteLabReport(lab) }
                        )
                    }
                }
            }

            RecordFilter.VACCINES -> {
                if (vaccinations.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No vaccinations logged",
                            subtitle = "Track childhood immunizations, annual flu shots, and booster due dates.",
                            actionLabel = "+ Add Vaccination",
                            onAction = onAddRecord
                        )
                    }
                } else {
                    items(vaccinations, key = { "vax_${it.id}" }) { vax ->
                        val status = MedKeepRules.vaccineStatus(vax)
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
                                        Text(vax.vaccineName, style = MaterialTheme.typography.titleMedium, color = SlateInk)
                                        Text(
                                            text = "${vax.doseLabel}  |  Given ${MedKeepRules.formatDisplayDate(vax.givenDateIso)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateMuted
                                        )
                                    }
                                    VaccineBadge(status)
                                }
                                if (vax.nextDueDateIso.isNotBlank()) {
                                    InfoChip(
                                        text = "Next due: ${MedKeepRules.formatDisplayDate(vax.nextDueDateIso)}",
                                        bg = TealSoft,
                                        fg = TealDark
                                    )
                                }
                                if (vax.facility.isNotBlank() || vax.notes.isNotBlank()) {
                                    Text(
                                        text = listOf(vax.facility, vax.notes).filter { it.isNotBlank() }.joinToString("  |  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateMuted
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { onEditVaccination(vax) }) { Text("Edit") }
                                    TextButton(onClick = { onDeleteVaccination(vax) }) { Text("Delete", color = RedAlert) }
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
private fun RecordCard(
    title: String,
    subtitle: String,
    highlight: String,
    notes: String,
    attachmentName: String,
    onOpenFile: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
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
            Text(title, style = MaterialTheme.typography.titleMedium, color = SlateInk)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
            }
            if (highlight.isNotBlank()) {
                InfoChip(text = highlight, bg = TealSoft, fg = TealDark)
            }
            if (notes.isNotBlank()) {
                Text(notes, style = MaterialTheme.typography.bodySmall, color = SlateInk)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onOpenFile != null) {
                    OutlinedButton(
                        onClick = onOpenFile,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(attachmentName.ifBlank { "Open File" }.take(22))
                    }
                }
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onDelete) { Text("Delete", color = RedAlert) }
            }
        }
    }
}

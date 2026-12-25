package com.medkeep.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.RecordFilter
import com.medkeep.app.model.Vaccination
import com.medkeep.app.ui.components.EmptyStateCard
import com.medkeep.app.ui.components.InfoChip
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.SearchField
import com.medkeep.app.ui.components.VaccineBadge
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun RecordsScreen(
    member: FamilyMember,
    filter: RecordFilter,
    prescriptions: List<Prescription>,
    labReports: List<LabReport>,
    vaccinations: List<Vaccination>,
    onFilterChange: (RecordFilter) -> Unit,
    onAddRecord: () -> Unit,
    onScanPrescription: () -> Unit = {},
    onOpenAttachment: (String) -> Unit,
    onEditPrescription: (Prescription) -> Unit,
    onDeletePrescription: (Prescription) -> Unit,
    onEditLabReport: (LabReport) -> Unit,
    onDeleteLabReport: (LabReport) -> Unit,
    onEditVaccination: (Vaccination) -> Unit,
    onDeleteVaccination: (Vaccination) -> Unit,
    modifier: Modifier = Modifier
) {
    var search by remember { mutableStateOf("") }
    val q = search.trim().lowercase()
    val filteredRx = remember(prescriptions, q) {
        if (q.isEmpty()) prescriptions else prescriptions.filter {
            it.doctorName.lowercase().contains(q) || it.clinicName.lowercase().contains(q) ||
                it.diagnosis.lowercase().contains(q) || it.notes.lowercase().contains(q)
        }
    }
    val filteredLabs = remember(labReports, q) {
        if (q.isEmpty()) labReports else labReports.filter {
            it.testName.lowercase().contains(q) || it.labName.lowercase().contains(q) ||
                it.keyFindings.lowercase().contains(q)
        }
    }
    val filteredVax = remember(vaccinations, q) {
        if (q.isEmpty()) vaccinations else vaccinations.filter {
            it.vaccineName.lowercase().contains(q) || it.facility.lowercase().contains(q) ||
                it.doseLabel.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SearchField(
                value = search,
                onValueChange = { search = it },
                placeholder = "Search doctor, lab test, vaccine..."
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecordFilter.entries.forEach { tab ->
                    FilterChip(
                        selected = filter == tab,
                        onClick = { onFilterChange(tab) },
                        shape = RoundedCornerShape(999.dp),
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
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = TealSoft),
                        border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.25f))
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
                                    text = "Scan Prescription",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TealDark
                                )
                                Text(
                                    text = "Auto-extract doctor & medicines on-device",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                            Button(
                                onClick = onScanPrescription,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text("Scan Prescription", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                if (filteredRx.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = if (prescriptions.isEmpty()) "No prescriptions saved" else "No matching prescriptions",
                            subtitle = if (prescriptions.isEmpty()) "Save doctor visit notes and attach prescription photos or PDFs for ${member.name}."
                            else "Try clearing your search.",
                            actionLabel = if (prescriptions.isEmpty()) "+ Add Prescription" else "Clear search",
                            onAction = if (prescriptions.isEmpty()) onAddRecord else ({ search = "" })
                        )
                    }
                } else {
                    items(filteredRx, key = { "rx_${it.id}" }) { rx ->
                        val pageCount = rx.attachmentPathsCsv.split("|").count { it.isNotBlank() }
                        val extraSubtitle = listOfNotNull(
                            MedKeepRules.formatDisplayDate(rx.dateIso),
                            rx.clinicName.takeIf { it.isNotBlank() },
                            rx.doctorRegNo.takeIf { it.isNotBlank() }?.let { "Reg: $it" },
                            rx.followUpDateIso.takeIf { it.isNotBlank() }?.let { "Follow-up: ${MedKeepRules.formatDisplayDate(it)}" },
                            if (pageCount > 1) "$pageCount pages" else null
                        ).joinToString("  |  ")
                        VaultRecordCard(
                            tag = "RX",
                            tagBg = Color(0xFFE0F2FE),
                            tagFg = Color(0xFF0369A1),
                            title = if (rx.doctorName.startsWith("Dr.", ignoreCase = true)) rx.doctorName else "Dr. ${rx.doctorName}",
                            subtitle = extraSubtitle,
                            highlight = rx.diagnosis,
                            notes = rx.notes,
                            attachmentName = rx.attachmentName,
                            attachmentPath = rx.attachmentPath,
                            onOpenFile = if (rx.attachmentPath.isNotBlank()) ({ onOpenAttachment(rx.attachmentPath) }) else null,
                            onEdit = { onEditPrescription(rx) },
                            onDelete = { onDeletePrescription(rx) }
                        )
                    }
                }
            }

            RecordFilter.LAB_REPORTS -> {
                if (filteredLabs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = if (labReports.isEmpty()) "No lab reports saved" else "No matching lab reports",
                            subtitle = if (labReports.isEmpty()) "Attach past blood test PDFs, X-rays, and key values to share quickly at doctor visits."
                            else "Try clearing your search.",
                            actionLabel = if (labReports.isEmpty()) "+ Add Lab Report" else "Clear search",
                            onAction = if (labReports.isEmpty()) onAddRecord else ({ search = "" })
                        )
                    }
                } else {
                    items(filteredLabs, key = { "lab_${it.id}" }) { lab ->
                        VaultRecordCard(
                            tag = "LAB",
                            tagBg = Color(0xFFEDE9FE),
                            tagFg = Color(0xFF5B21B6),
                            title = lab.testName,
                            subtitle = listOf(MedKeepRules.formatDisplayDate(lab.dateIso), lab.labName)
                                .filter { it.isNotBlank() }.joinToString("  |  "),
                            highlight = lab.keyFindings,
                            notes = "",
                            attachmentName = lab.attachmentName,
                            attachmentPath = lab.attachmentPath,
                            onOpenFile = if (lab.attachmentPath.isNotBlank()) ({ onOpenAttachment(lab.attachmentPath) }) else null,
                            onEdit = { onEditLabReport(lab) },
                            onDelete = { onDeleteLabReport(lab) }
                        )
                    }
                }
            }

            RecordFilter.VACCINES -> {
                if (filteredVax.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = if (vaccinations.isEmpty()) "No vaccinations logged" else "No matching vaccinations",
                            subtitle = if (vaccinations.isEmpty()) "Track childhood immunizations, annual flu shots, and booster due dates."
                            else "Try clearing your search.",
                            actionLabel = if (vaccinations.isEmpty()) "+ Add Vaccination" else "Clear search",
                            onAction = if (vaccinations.isEmpty()) onAddRecord else ({ search = "" })
                        )
                    }
                } else {
                    items(filteredVax, key = { "vax_${it.id}" }) { vax ->
                        val status = MedKeepRules.vaccineStatus(vax)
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
                                    TagSquare("VAX", TealSoft, TealDark)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                                HorizontalDivider(color = BorderSubtle)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { onEditVaccination(vax) }) {
                                        Icon(MedIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("  Edit", maxLines = 1, softWrap = false)
                                    }
                                    TextButton(onClick = { onDeleteVaccination(vax) }) {
                                        Icon(MedIcons.Trash, contentDescription = null, tint = RedAlert, modifier = Modifier.size(16.dp))
                                        Text("  Delete", color = RedAlert, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            RecordFilter.BP, RecordFilter.REPORTS -> Unit
        }
    }
}

@Composable
private fun TagSquare(label: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun VaultRecordCard(
    tag: String,
    tagBg: Color,
    tagFg: Color,
    title: String,
    subtitle: String,
    highlight: String,
    notes: String,
    attachmentName: String,
    attachmentPath: String,
    onOpenFile: (() -> Unit)?,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isImage = remember(attachmentPath, attachmentName) {
        val lower = "$attachmentPath $attachmentName".lowercase()
        lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") || lower.contains(".webp")
    }
    val thumbnail by produceState<ImageBitmap?>(null, attachmentPath, isImage) {
        value = withContext(Dispatchers.IO) {
            if (!isImage || attachmentPath.isBlank()) {
                null
            } else {
                runCatching {
                    val file = File(attachmentPath)
                    if (!file.exists()) return@runCatching null
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                    var sample = 1
                    while (opts.outWidth / sample > 240 || opts.outHeight / sample > 240) sample *= 2
                    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                        ?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val loadedThumbnail = thumbnail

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
                TagSquare(tag, tagBg, tagFg)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = SlateInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (highlight.isNotBlank()) {
                InfoChip(text = highlight, bg = TealSoft, fg = TealDark)
            }
            if (notes.isNotBlank()) {
                Text(notes, style = MaterialTheme.typography.bodySmall, color = SlateInk)
            }
            if (onOpenFile != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = TealSoft,
                    border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onOpenFile)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (loadedThumbnail != null) {
                            Image(
                                bitmap = loadedThumbnail,
                                contentDescription = "Attachment preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isImage) "IMG" else "PDF",
                                    color = TealDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = attachmentName.ifBlank { if (isImage) "Attached photo" else "Attached document" },
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isImage) "Image attachment • Tap to open" else "Document • Tap to open",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TealPrimary
                        ) {
                            Text(
                                text = "View",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = BorderSubtle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (onOpenFile != null) "File attached" else "No file attached",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                    maxLines = 1
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(MedIcons.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("  Edit", maxLines = 1, softWrap = false)
                    }
                    TextButton(
                        onClick = onDelete,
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

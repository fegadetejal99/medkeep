package com.medkeep.app.ui.dialogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.medkeep.app.data.DocumentStorage
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.BloodGroup
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Relationship
import com.medkeep.app.model.Vaccination
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealSoft
import java.time.LocalDate
import com.medkeep.app.domain.MedicineHistory
import com.medkeep.app.model.TreatmentType

@Composable
fun MemberDialog(
    initial: FamilyMember?,
    onDismiss: () -> Unit,
    onSave: (FamilyMember) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var relationship by remember(initial) { mutableStateOf(initial?.relationship ?: Relationship.SELF) }
    var ageText by remember(initial) { mutableStateOf(initial?.age?.toString() ?: "") }
    var bloodGroup by remember(initial) { mutableStateOf(initial?.bloodGroup ?: BloodGroup.UNKNOWN) }
    var allergies by remember(initial) { mutableStateOf(initial?.allergies ?: "") }
    var conditions by remember(initial) { mutableStateOf(initial?.chronicConditions ?: "") }
    var doctor by remember(initial) { mutableStateOf(initial?.primaryDoctor ?: "") }
    var doctorPhone by remember(initial) { mutableStateOf(initial?.doctorPhone ?: "") }
    var ecName by remember(initial) { mutableStateOf(initial?.emergencyContactName ?: "") }
    var ecPhone by remember(initial) { mutableStateOf(initial?.emergencyContactPhone ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Family Member" else "Edit Profile") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Relationship", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Relationship.entries.forEach { rel ->
                        FilterChip(selected = relationship == rel, onClick = { relationship = rel }, label = { Text(rel.label) })
                    }
                }
                OutlinedTextField(
                    ageText, { ageText = it.filter(Char::isDigit) },
                    label = { Text("Age (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Blood Group", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BloodGroup.entries.forEach { bg ->
                        FilterChip(selected = bloodGroup == bg, onClick = { bloodGroup = bg }, label = { Text(bg.label) })
                    }
                }
                OutlinedTextField(allergies, { allergies = it }, label = { Text("Known Allergies") }, placeholder = { Text("e.g. Penicillin, Peanuts") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(conditions, { conditions = it }, label = { Text("Chronic Conditions") }, placeholder = { Text("e.g. Diabetes, Hypertension") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(doctor, { doctor = it }, label = { Text("Primary Doctor") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(doctorPhone, { doctorPhone = it }, label = { Text("Doctor Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ecName, { ecName = it }, label = { Text("Emergency Contact Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(ecPhone, { ecPhone = it }, label = { Text("Emergency Contact Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) {
                    error = "Please enter a name."
                    return@Button
                }
                onSave(
                    FamilyMember(
                        id = initial?.id ?: 0,
                        name = name.trim(),
                        relationship = relationship,
                        age = ageText.toIntOrNull(),
                        bloodGroup = bloodGroup,
                        allergies = allergies.trim(),
                        chronicConditions = conditions.trim(),
                        primaryDoctor = doctor.trim(),
                        doctorPhone = doctorPhone.trim(),
                        emergencyContactName = ecName.trim(),
                        emergencyContactPhone = ecPhone.trim(),
                        notes = initial?.notes ?: ""
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun MedicineDialog(
    memberId: Long,
    initial: Medicine?,
    existing: List<Medicine> = emptyList(),
    prescriptions: List<Prescription> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (Medicine) -> Unit
) {
    var completed by remember(initial) { mutableStateOf(initial?.completedOn.orEmpty()) }
    var product by remember(initial) { mutableStateOf(initial?.productJson.orEmpty()) }
    var searching by remember(initial) { mutableStateOf(initial == null) }
    var duplicate by remember(initial) { mutableStateOf<Medicine?>(null) }
    val saved = remember(existing,memberId) { existing.filter { it.memberId == memberId } }
    var symptoms by remember(initial) { mutableStateOf(initial?.symptoms.orEmpty().split("|").filter(String::isNotBlank)) }
    var purpose by remember(initial) { mutableStateOf(initial?.purpose.orEmpty()) }
    var diagnosis by remember(initial) { mutableStateOf(initial?.diagnosis.orEmpty()) }
    var origin by remember(initial) { mutableStateOf(initial?.origin.orEmpty()) }
    var start by remember(initial) { mutableStateOf(initial?.startDateIso ?: LocalDate.now().toString()) }
    var end by remember(initial) { mutableStateOf(initial?.endDateIso.orEmpty()) }
    var rx by remember(initial) { mutableStateOf(initial?.sourcePrescriptionId) }
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var strength by remember(initial) { mutableStateOf(initial?.strength ?: "") }
    var form by remember(initial) { mutableStateOf(initial?.form.orEmpty()) }
    var doseText by remember(initial) { mutableStateOf(initial?.doseAmount?.let { MedKeepRules.formatAmount(it) }.orEmpty()) }
    var unit by remember(initial) { mutableStateOf(initial?.unit.orEmpty()) }
    var selectedSlots by remember(initial) { mutableStateOf((initial?.slots ?: listOf(DoseSlot.MORNING)).toSet()) }
    var instructions by remember(initial) { mutableStateOf(initial?.instructions.orEmpty()) }
    var stockText by remember(initial) { mutableStateOf(MedKeepRules.formatAmount(initial?.stockCount ?: 0.0)) }
    var thresholdText by remember(initial) { mutableStateOf(MedKeepRules.formatAmount(initial?.refillThreshold ?: 0.0)) }
    var prescribedBy by remember(initial) { mutableStateOf(initial?.prescribedBy ?: "") }
    var active by remember(initial) { mutableStateOf(initial?.active ?: true) }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    duplicate?.let { record ->
        AlertDialog(onDismissRequest={ duplicate=null },title={ Text("Possible duplicate") },
            text={ Text("An active record already uses this name, strength and form. Check the product and schedule before saving a separate record.") },
            confirmButton={ TextButton(onClick={duplicate=null; onSave(record)}) { Text("Keep both") } },
            dismissButton={ TextButton(onClick={duplicate=null}) { Text("Review") } })
    }

    val parsedThresh = thresholdText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(if (initial == null) "Add Medicine" else "Edit Medicine")
                error?.let { Text(it, color=RedAlert, style=MaterialTheme.typography.bodySmall) }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Medicine Details", style = MaterialTheme.typography.labelLarge, color = TealDark)
                        OutlinedTextField(
                            name, {
                                name = it
                                if (product.isNotBlank() && com.medkeep.app.data.ProductIndex.decode(product).has("id")) {
                                    product = ""
                                    strength = ""
                                    form = ""
                                    unit = ""
                                    doseText = ""
                                }
                                error = null
                            },
                            label = { Text("Medicine Name *") },
                            placeholder = { Text("e.g. Medicine name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(onClick={ searching=!searching }) {
                            Text(if (searching) "Enter manually" else "Search catalog")
                        }
                        if (searching) Catalog(name,saved) { item ->
                            name = item.getString("name")
                            form = item.optString("form")
                            strength = item.optString("strength")
                            product = item.toString()
                            unit = ""
                            doseText = ""
                            searching = false
                        }
                        ProductReview(product) { product=it }
                        Choices(MedicineHistory.units.keys.toList(),listOf(form)) {
                            if (!form.equals(it,true)) unit=""
                            form=it
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(strength, { strength = it }, label = { Text("Strength") }, placeholder = { Text("500 mg") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(form, { form = it; unit = "" }, label = { Text("Form") }, placeholder = { Text("Tablet") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        val units = com.medkeep.app.domain.CatalogMatch.units(form,
                            com.medkeep.app.data.ProductIndex.display(com.medkeep.app.data.ProductIndex.decode(product),"route"))
                        if (units.isNotEmpty()) Choices(units,listOf(unit)) { unit=it }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(doseText, { doseText = it }, label = { Text("Dose qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(unit, { unit = it }, label = { Text("Unit") }, placeholder = { Text("tablets") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("After food", "Before food", "With meals", "Empty stomach").forEach { hint ->
                                FilterChip(
                                    selected = instructions.equals(hint, ignoreCase = true),
                                    onClick = { instructions = hint },
                                    shape = RoundedCornerShape(999.dp),
                                    label = { Text(hint, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TealContainer,
                                        selectedLabelColor = TealDark
                                    )
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Schedule", style = MaterialTheme.typography.labelLarge, color = TealDark)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DoseSlot.entries.forEach { slot ->
                                val picked = slot in selectedSlots
                                FilterChip(
                                    selected = picked,
                                    onClick = {
                                        selectedSlots = if (picked && selectedSlots.size > 1) selectedSlots - slot else selectedSlots + slot
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    label = { Text(slot.label, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TealContainer,
                                        selectedLabelColor = TealDark
                                    )
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable scheduled tracking", style = MaterialTheme.typography.bodyMedium, color = SlateInk)
                                Text("Shown during the treatment dates", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            }
                            Switch(checked = active, onCheckedChange = { active = it })
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = TealSoft.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Stock & Refill Reminder", style = MaterialTheme.typography.labelLarge, color = TealDark)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(stockText, { stockText = it }, label = { Text("Stock left") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(thresholdText, { thresholdText = it }, label = { Text("Refill at (0 = off)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (parsedThresh <= 0.0) MaterialTheme.colorScheme.surface else TealContainer
                        ) {
                            Text(
                                text = if (parsedThresh <= 0.0) {
                                    "Refill reminders OFF"
                                } else {
                                    "Remind to refill at ≤ ${MedKeepRules.formatAmount(parsedThresh)} left"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (parsedThresh <= 0.0) SlateMuted else TealDark,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (initial != null) {
                    FilterChip(completed.isNotEmpty(),{
                        completed = if (completed.isEmpty()) LocalDate.now().toString() else ""
                    },label={Text(if(completed.isEmpty()) "Mark course completed" else "Completed $completed · Undo")})
                }
                Text("Treatment dates", style=MaterialTheme.typography.titleMedium)
                OutlinedTextField(start,{start=it},label={Text("Start · YYYY-MM-DD")})
                OutlinedTextField(end,{end=it},label={Text("Last day · YYYY-MM-DD")})
                Text("Why are you taking this medicine?",style=MaterialTheme.typography.titleMedium)
                Choices(MedicineHistory.symptoms,symptoms) { symptoms=if(it in symptoms) symptoms-it else symptoms+it }
                OutlinedTextField(purpose,{purpose=it},label={Text("Reason (optional)")})
                OutlinedTextField(diagnosis,{diagnosis=it},label={Text("Recorded diagnosis (optional)")})
                Choices(listOf("Prescribed","Self-reported"),listOf(origin)) { origin=if(origin==it) "" else it }
                if (prescriptions.isNotEmpty()) Text("Link a prescription")
                prescriptions.filter { it.memberId==memberId }.forEach { p ->
                    FilterChip(rx==p.id,{rx=if(rx==p.id) null else p.id},label={Text("${p.dateIso} · ${p.doctorName}")})
                }
                OutlinedTextField(prescribedBy, { prescribedBy = it }, label = { Text("Prescribed by (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) {
                    error = "Please enter a medicine name."
                    return@Button
                }
                val doseVal = doseText.toDoubleOrNull()
                val stockVal = stockText.toDoubleOrNull()
                val threshVal = thresholdText.toDoubleOrNull()
                if (doseVal == null || !doseVal.isFinite() || doseVal <= 0 || unit.isBlank() || form.isBlank()) {
                    error = "Enter a form, positive dose and administration unit."
                    return@Button
                }
                if (stockVal == null || !stockVal.isFinite() || stockVal < 0 || threshVal == null || !threshVal.isFinite() || threshVal < 0) {
                    error = "Stock and refill threshold must be zero or more."
                    return@Button
                }
                if (listOf(start,end).any { it.isNotBlank() && runCatching { LocalDate.parse(it) }.isFailure } || (end.isNotBlank() && end < start)) {
                    error = "Check treatment dates. Use YYYY-MM-DD."
                    return@Button
                }
                val candidate = Medicine(
                        id = initial?.id ?: 0,
                        memberId = memberId,
                        name = name.trim(),
                        strength = strength.trim(),
                        form = form.trim().ifBlank { "Tablet" },
                        doseAmount = doseVal,
                        unit = unit.trim().ifBlank { "tablets" },
                        slots = DoseSlot.entries.filter { it in selectedSlots },
                        instructions = instructions.trim(),
                        stockCount = stockVal,
                        refillThreshold = threshVal,
                        prescribedBy = prescribedBy.trim(),
                        active = active,
                        completedOn = completed,
                        archivedOn = initial?.archivedOn.orEmpty(),
                        productJson = com.medkeep.app.data.ProductIndex.decode(product).apply {
                            if (!has("source")) put("source","Manual")
                        }.toString(), symptoms = symptoms.joinToString("|"), purpose = purpose.trim(),
                        diagnosis = diagnosis.trim(), origin = origin, sourcePrescriptionId = rx,
                        startDateIso = start.trim(), endDateIso = end.trim(),
                        treatmentType = when {
                            selectedSlots == setOf(DoseSlot.AS_NEEDED) -> TreatmentType.PRN
                            end.isNotBlank() && end == start -> TreatmentType.ONE_TIME
                            end.isNotBlank() -> TreatmentType.TEMPORARY
                            else -> TreatmentType.REGULAR
                        },
                        notes = notes.trim()
                    )
                if (saved.any { it.id != candidate.id && it.current() &&
                    it.name.equals(candidate.name,true) && it.strength.equals(candidate.strength,true) &&
                    it.form.equals(candidate.form,true) }) duplicate = candidate
                else onSave(candidate)
            }) { Text("Save", maxLines = 1, softWrap = false) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", maxLines = 1, softWrap = false) } }
    )
}

@Composable
fun RefillDialog(
    medicine: Medicine,
    onDismiss: () -> Unit,
    onRefill: (Double) -> Unit
) {
    var amountText by remember { mutableStateOf("10") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Refill ${medicine.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Current stock: ${MedKeepRules.formatAmount(medicine.stockCount)} ${medicine.unit}", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("10", "15", "30", "60").forEach { preset ->
                        FilterChip(selected = amountText == preset, onClick = { amountText = preset }, label = { Text("+$preset") })
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Quantity to add (${medicine.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val added = amountText.toDoubleOrNull() ?: 0.0
                if (added > 0) onRefill(added)
            }) { Text("Add Stock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

data class PrescriptionMedicineDraft(
    val name: String = "",
    val strength: String = "",
    val instructions: String = ""
)

@Composable
fun PrescriptionDialog(
    memberId: Long,
    initial: Prescription?,
    onDismiss: () -> Unit,
    onSave: (Prescription) -> Unit,
    onSaveWithMedicines: ((Prescription, List<Medicine>) -> Unit)? = null
) {
    val context = LocalContext.current
    val todayIso = remember { LocalDate.now().toString() }
    var doctor by remember(initial) { mutableStateOf(initial?.doctorName ?: "") }
    var clinic by remember(initial) { mutableStateOf(initial?.clinicName ?: "") }
    var dateIso by remember(initial) { mutableStateOf(initial?.dateIso ?: todayIso) }
    var diagnosis by remember(initial) { mutableStateOf(initial?.diagnosis ?: "") }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var attachPath by remember(initial) { mutableStateOf(initial?.attachmentPath ?: "") }
    var attachName by remember(initial) { mutableStateOf(initial?.attachmentName ?: "") }
    var selectedSymptoms by remember(initial) { mutableStateOf(emptySet<String>()) }
    var rxMedicines by remember(initial) { mutableStateOf(listOf<PrescriptionMedicineDraft>()) }
    var addToActive by remember(initial) { mutableStateOf((initial?.dateIso ?: todayIso) >= todayIso) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val stored = DocumentStorage.importFromUri(context, uri)
            if (stored != null) {
                attachPath = stored.path
                attachName = stored.displayName
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Prescription" else "Edit Prescription") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(doctor, { doctor = it; error = null }, label = { Text("Doctor Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(clinic, { clinic = it }, label = { Text("Clinic / Hospital") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dateIso, { dateIso = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(diagnosis, { diagnosis = it }, label = { Text("Diagnosis / Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                // Multi-select symptom chips so future symptom recall works automatically
                Text("Symptoms (for future recall)", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.medkeep.app.domain.MedicineHistory.symptoms.forEach { symptom ->
                        val selected = symptom in selectedSymptoms
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedSymptoms = if (selected) selectedSymptoms - symptom else selectedSymptoms + symptom
                            },
                            label = { Text(symptom, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                // Inline medicines prescribed (links directly to this prescription for recall)
                if (initial == null && onSaveWithMedicines != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Medicines prescribed", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                        TextButton(
                            onClick = { rxMedicines = rxMedicines + PrescriptionMedicineDraft() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("+ Add medicine")
                        }
                    }
                    rxMedicines.forEachIndexed { idx, draft ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TealSoft.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = draft.name,
                                        onValueChange = { v ->
                                            rxMedicines = rxMedicines.toMutableList().apply { this[idx] = draft.copy(name = v) }
                                        },
                                        label = { Text("Medicine name") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    OutlinedTextField(
                                        value = draft.strength,
                                        onValueChange = { v ->
                                            rxMedicines = rxMedicines.toMutableList().apply { this[idx] = draft.copy(strength = v) }
                                        },
                                        label = { Text("Strength") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = draft.instructions,
                                        onValueChange = { v ->
                                            rxMedicines = rxMedicines.toMutableList().apply { this[idx] = draft.copy(instructions = v) }
                                        },
                                        label = { Text("Dose / instructions (optional)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        rxMedicines = rxMedicines.toMutableList().apply { removeAt(idx) }
                                    }) {
                                        Text("Remove", color = RedAlert, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                    if (rxMedicines.any { it.name.isNotBlank() }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = addToActive,
                                onCheckedChange = { addToActive = it }
                            )
                            Text(
                                text = "Also track on Today's active schedule",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateInk
                            )
                        }
                    }
                }

                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (attachName.isBlank()) "Attach PDF or Photo" else "Change: $attachName",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (attachName.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = attachName,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { attachPath = ""; attachName = "" }) {
                            Text("Remove", color = RedAlert, maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (doctor.isBlank()) {
                    error = "Please enter the doctor name."
                    return@Button
                }
                val finalDate = dateIso.trim().ifBlank { todayIso }
                val symptomsCsv = selectedSymptoms.joinToString("|")
                val combinedDiagnosis = listOf(diagnosis.trim(), selectedSymptoms.joinToString(", "))
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" · ")
                val rx = (initial ?: Prescription(memberId = memberId, doctorName = "", dateIso = "")).copy(
                    id = initial?.id ?: 0,
                    memberId = memberId,
                    doctorName = doctor.trim(),
                    clinicName = clinic.trim(),
                    dateIso = finalDate,
                    diagnosis = combinedDiagnosis,
                    notes = notes.trim(),
                    attachmentPath = attachPath,
                    attachmentName = attachName
                )
                val validMeds = rxMedicines.filter { it.name.isNotBlank() }.map { draft ->
                    Medicine(
                        memberId = memberId,
                        name = draft.name.trim(),
                        strength = draft.strength.trim(),
                        form = "Tablet",
                        doseAmount = 1.0,
                        unit = "tablet",
                        slots = listOf(DoseSlot.AS_NEEDED),
                        instructions = draft.instructions.trim(),
                        stockCount = 0.0,
                        refillThreshold = 0.0,
                        prescribedBy = doctor.trim(),
                        notes = "",
                        startDateIso = finalDate,
                        archivedOn = if (addToActive) "" else todayIso,
                        symptoms = symptomsCsv,
                        diagnosis = combinedDiagnosis,
                        origin = "Prescribed"
                    )
                }
                if (initial == null && onSaveWithMedicines != null && validMeds.isNotEmpty()) {
                    onSaveWithMedicines(rx, validMeds)
                } else {
                    onSave(rx)
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun LabReportDialog(
    memberId: Long,
    initial: LabReport?,
    onDismiss: () -> Unit,
    onSave: (LabReport) -> Unit
) {
    val context = LocalContext.current
    var testName by remember(initial) { mutableStateOf(initial?.testName ?: "") }
    var labName by remember(initial) { mutableStateOf(initial?.labName ?: "") }
    var dateIso by remember(initial) { mutableStateOf(initial?.dateIso ?: LocalDate.now().toString()) }
    var findings by remember(initial) { mutableStateOf(initial?.keyFindings ?: "") }
    var attachPath by remember(initial) { mutableStateOf(initial?.attachmentPath ?: "") }
    var attachName by remember(initial) { mutableStateOf(initial?.attachmentName ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val stored = DocumentStorage.importFromUri(context, uri)
            if (stored != null) {
                attachPath = stored.path
                attachName = stored.displayName
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Lab Report" else "Edit Lab Report") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(testName, { testName = it; error = null }, label = { Text("Test Name *") }, placeholder = { Text("e.g. HbA1c, CBC") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(labName, { labName = it }, label = { Text("Lab Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dateIso, { dateIso = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(findings, { findings = it }, label = { Text("Key Findings / Values") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (attachName.isBlank()) "Attach Lab PDF or Image" else "Change: $attachName",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (attachName.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = attachName,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { attachPath = ""; attachName = "" }) {
                            Text("Remove", color = RedAlert, maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (testName.isBlank()) {
                    error = "Please enter a test name."
                    return@Button
                }
                onSave(
                    LabReport(
                        id = initial?.id ?: 0,
                        memberId = memberId,
                        testName = testName.trim(),
                        labName = labName.trim(),
                        dateIso = dateIso.trim().ifBlank { LocalDate.now().toString() },
                        keyFindings = findings.trim(),
                        attachmentPath = attachPath,
                        attachmentName = attachName
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun VaccinationDialog(
    memberId: Long,
    initial: Vaccination?,
    onDismiss: () -> Unit,
    onSave: (Vaccination) -> Unit
) {
    var vaccineName by remember(initial) { mutableStateOf(initial?.vaccineName ?: "") }
    var doseLabel by remember(initial) { mutableStateOf(initial?.doseLabel ?: "Dose 1") }
    var givenDate by remember(initial) { mutableStateOf(initial?.givenDateIso ?: LocalDate.now().toString()) }
    var nextDueDate by remember(initial) { mutableStateOf(initial?.nextDueDateIso ?: "") }
    var facility by remember(initial) { mutableStateOf(initial?.facility ?: "") }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Vaccination" else "Edit Vaccination") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(vaccineName, { vaccineName = it; error = null }, label = { Text("Vaccine Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(doseLabel, { doseLabel = it }, label = { Text("Dose Label") }, placeholder = { Text("Dose 1 / Booster") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(givenDate, { givenDate = it }, label = { Text("Given Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nextDueDate, { nextDueDate = it }, label = { Text("Next Due Date (optional)") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(facility, { facility = it }, label = { Text("Clinic / Hospital") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (vaccineName.isBlank()) {
                    error = "Please enter a vaccine name."
                    return@Button
                }
                onSave(
                    Vaccination(
                        id = initial?.id ?: 0,
                        memberId = memberId,
                        vaccineName = vaccineName.trim(),
                        doseLabel = doseLabel.trim().ifBlank { "Dose 1" },
                        givenDateIso = givenDate.trim().ifBlank { LocalDate.now().toString() },
                        nextDueDateIso = nextDueDate.trim(),
                        facility = facility.trim(),
                        notes = notes.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = RedAlert)
            ) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

package com.medkeep.app.ui.dialogs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.medkeep.app.ui.components.CollapsibleFormCard
import com.medkeep.app.ui.components.FormSectionCard
import com.medkeep.app.ui.components.FullScreenFormDialog
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.stylishFieldColors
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
    var showContacts by remember { mutableStateOf(doctor.isNotBlank() || ecName.isNotBlank() || ecPhone.isNotBlank()) }
    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = stylishFieldColors()
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = TealContainer,
        selectedLabelColor = TealDark
    )

    FullScreenFormDialog(
        title = if (initial == null) "Add Family Member" else "Edit Profile",
        subtitle = "Medical ID, blood group, allergies & emergency contacts",
        onDismiss = onDismiss,
        saveLabel = if (initial == null) "Add Member" else "Save Profile",
        errorMessage = error,
        onSave = {
            if (name.isBlank()) {
                error = "Please enter a name."
                return@FullScreenFormDialog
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
        }
    ) {
        FormSectionCard(title = "Basic Profile", icon = MedIcons.Users) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it; error = null },
                    label = { Text("Name *") },
                    singleLine = true, shape = fieldShape, colors = fieldColors,
                    modifier = Modifier.weight(1.7f)
                )
                OutlinedTextField(
                    ageText, { ageText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Age") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, shape = fieldShape, colors = fieldColors,
                    modifier = Modifier.weight(0.8f)
                )
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Relationship.entries.forEach { rel ->
                    FilterChip(
                        selected = relationship == rel,
                        onClick = { relationship = rel },
                        shape = RoundedCornerShape(999.dp),
                        colors = chipColors,
                        label = { Text(rel.label, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }
        FormSectionCard(title = "Medical ID", icon = MedIcons.Shield) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BloodGroup.entries.forEach { bg ->
                    FilterChip(
                        selected = bloodGroup == bg,
                        onClick = { bloodGroup = bg },
                        shape = RoundedCornerShape(999.dp),
                        colors = chipColors,
                        label = { Text(bg.label, maxLines = 1, softWrap = false) }
                    )
                }
            }
            OutlinedTextField(
                allergies, { allergies = it },
                label = { Text("Known Allergies") },
                placeholder = { Text("e.g. Penicillin, Peanuts") },
                shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                conditions, { conditions = it },
                label = { Text("Chronic Conditions") },
                placeholder = { Text("e.g. Diabetes, Hypertension") },
                shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
        CollapsibleFormCard(
            title = "Doctor & Emergency Contacts",
            summary = listOf(doctor, ecName).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Optional phone numbers" },
            expanded = showContacts,
            onToggle = { showContacts = !showContacts },
            icon = MedIcons.Phone
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(doctor, { doctor = it }, label = { Text("Primary Doctor") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(doctorPhone, { doctorPhone = it }, label = { Text("Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(ecName, { ecName = it }, label = { Text("Emergency Contact") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(ecPhone, { ecPhone = it }, label = { Text("Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val initialInv = remember(initial) { com.medkeep.app.domain.InventoryMetaCodec.read(initial?.productJson.orEmpty()) }
    var invStrips by remember(initial) { mutableStateOf(if (initialInv.strips > 0) initialInv.strips.toString() else "") }
    var invPerStrip by remember(initial) { mutableStateOf(if (initialInv.unitsPerStrip > 0) initialInv.unitsPerStrip.toString() else "") }
    var invBatch by remember(initial) { mutableStateOf(initialInv.batchNumber) }
    var invExpiry by remember(initial) { mutableStateOf(initialInv.expiryDateIso) }
    var error by remember { mutableStateOf<String?>(null) }

    duplicate?.let { record ->
        AlertDialog(onDismissRequest={ duplicate=null },title={ Text("Possible duplicate") },
            text={ Text("An active record already uses this name, strength and form. Check the product and schedule before saving a separate record.") },
            confirmButton={ TextButton(onClick={duplicate=null; onSave(record)}) { Text("Keep both") } },
            dismissButton={ TextButton(onClick={duplicate=null}) { Text("Review") } })
    }

    val parsedThresh = thresholdText.toDoubleOrNull() ?: 0.0

    val saveMedicineAction: () -> Unit = saveAction@{
        if (name.isBlank()) {
            error = "Please enter a medicine name."
            return@saveAction
        }
        val doseVal = doseText.toDoubleOrNull()
        val stockVal = stockText.toDoubleOrNull()
        val threshVal = thresholdText.toDoubleOrNull()
        if (doseVal == null || !doseVal.isFinite() || doseVal <= 0 || unit.isBlank() || form.isBlank()) {
            error = "Enter a form, positive dose and administration unit."
            return@saveAction
        }
        if (stockVal == null || !stockVal.isFinite() || stockVal < 0 || threshVal == null || !threshVal.isFinite() || threshVal < 0) {
            error = "Stock and refill threshold must be zero or more."
            return@saveAction
        }
        if (listOf(start, end).any { it.isNotBlank() && runCatching { LocalDate.parse(it) }.isFailure } || (end.isNotBlank() && end < start)) {
            error = "Check treatment dates. Use YYYY-MM-DD."
            return@saveAction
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
            productJson = run {
                val baseJson = com.medkeep.app.data.ProductIndex.decode(product).apply {
                    if (!has("source")) put("source", "Manual")
                }.toString()
                com.medkeep.app.domain.InventoryMetaCodec.write(
                    baseJson,
                    com.medkeep.app.domain.InventoryMeta(
                        strips = invStrips.toIntOrNull() ?: 0,
                        unitsPerStrip = invPerStrip.toIntOrNull() ?: 0,
                        batchNumber = invBatch.trim(),
                        expiryDateIso = invExpiry.trim()
                    )
                )
            },
            symptoms = symptoms.joinToString("|"),
            purpose = purpose.trim(),
            diagnosis = diagnosis.trim(),
            origin = origin,
            sourcePrescriptionId = rx,
            startDateIso = start.trim(),
            endDateIso = end.trim(),
            treatmentType = when {
                selectedSlots == setOf(DoseSlot.AS_NEEDED) -> TreatmentType.PRN
                end.isNotBlank() && end == start -> TreatmentType.ONE_TIME
                end.isNotBlank() -> TreatmentType.TEMPORARY
                else -> TreatmentType.REGULAR
            },
            notes = notes.trim()
        )
        if (saved.any {
                it.id != candidate.id && it.current() &&
                    it.name.equals(candidate.name, true) && it.strength.equals(candidate.strength, true) &&
                    it.form.equals(candidate.form, true)
            }
        ) duplicate = candidate
        else onSave(candidate)
    }

    var showMoreDetails by remember(initial) { mutableStateOf(false) }
    var addingCustomSymptom by remember { mutableStateOf(false) }
    var customSymptomText by remember { mutableStateOf("") }
    val recentMeds = remember(saved) {
        saved.sortedByDescending { it.startDateIso }.distinctBy { "${it.name.lowercase()}|${it.strength.lowercase()}" }.take(5)
    }
    val rememberedSymptoms = remember(existing) {
        (MedicineHistory.symptoms + existing.flatMap { it.symptoms.split("|") })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }
    val fieldColors = com.medkeep.app.ui.components.stylishFieldColors()
    val fieldShape = RoundedCornerShape(12.dp)
    val decodedProduct = remember(product) { com.medkeep.app.data.ProductIndex.decode(product) }
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
            name = spoken
            searching = true
            error = null
        }
    }

    FullScreenFormDialog(
        title = if (initial == null) "Add Medicine" else "Edit Medicine",
        subtitle = "Search 246k+ Indian & global medicines offline",
        onDismiss = onDismiss,
        saveLabel = if (initial == null) "Save Medicine" else "Update Medicine",
        errorMessage = error,
        onSave = saveMedicineAction
    ) {
        FormSectionCard(title = "Medicine", icon = MedIcons.Pill) {
            OutlinedTextField(
                name, {
                    name = it
                    if (product.isNotBlank() && decodedProduct.has("id")) {
                        product = ""
                        strength = ""
                        form = ""
                        unit = ""
                        doseText = ""
                    }
                    error = null
                },
                label = { Text("Medicine Name *") },
                placeholder = { Text("Type Dolo, Pan-D, Crocin…") },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (name.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    name = ""; product = ""; strength = ""; form = ""; unit = ""; doseText = ""; searching = true
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("×", fontSize = 16.sp, color = SlateMuted)
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say medicine name")
                                    }
                                    runCatching { voiceLauncher.launch(intent) }
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text("Mic", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                            }
                        }
                        TextButton(
                            onClick = { searching = !searching },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text(if (searching) "Manual" else "Catalog", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                        }
                    }
                },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            if (searching && name.trim().length >= 3) {
                Catalog(
                    query = name,
                    saved = saved,
                    onManualEntry = { searching = false }
                ) { item ->
                    name = item.getString("name")
                    form = item.optString("form")
                    strength = item.optString("strength")
                    product = item.toString()
                    unit = ""
                    doseText = ""
                    searching = false
                }
            }
            val selectedRoute = com.medkeep.app.data.ProductIndex.display(decodedProduct, "route")
            val summaryTags = listOf(form, strength, selectedRoute).filter { it.isNotBlank() }
            if (summaryTags.isNotEmpty() && !searching) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    summaryTags.forEach { tag ->
                        Surface(shape = RoundedCornerShape(6.dp), color = TealSoft) {
                            Text(tag, color = TealDark, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }
            }
            Choices(MedicineHistory.units.keys.toList(), listOf(form)) {
                if (!form.equals(it, true)) unit = ""
                form = it
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(strength, { strength = it }, label = { Text("Strength") }, placeholder = { Text("500 mg / 120 mg/5 mL") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(form, { form = it; unit = "" }, label = { Text("Form") }, placeholder = { Text("Tablet") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
            val units = com.medkeep.app.domain.CatalogMatch.units(form, selectedRoute)
            if (units.isNotEmpty()) Choices(units, listOf(unit)) { unit = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(doseText, { doseText = it }, label = { Text("Dose qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(unit, { unit = it }, label = { Text("Unit") }, placeholder = { Text("tablets / mL") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
            if (initial == null && name.isBlank() && recentMeds.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    recentMeds.forEach { rec ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                name = rec.name
                                strength = rec.strength
                                form = rec.form
                                unit = rec.unit
                                doseText = MedKeepRules.formatAmount(rec.doseAmount)
                                symptoms = rec.symptoms.split("|").filter(String::isNotBlank)
                                searching = false
                            },
                            shape = RoundedCornerShape(999.dp),
                            label = { Text("Recent: ${rec.name}", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    "Once daily" to setOf(DoseSlot.MORNING),
                    "Twice daily" to setOf(DoseSlot.MORNING, DoseSlot.NIGHT),
                    "3× daily" to setOf(DoseSlot.MORNING, DoseSlot.AFTERNOON, DoseSlot.NIGHT),
                    "As needed" to setOf(DoseSlot.AS_NEEDED)
                ).forEach { (presetLabel, slots) ->
                    FilterChip(
                        selected = selectedSlots == slots,
                        onClick = { selectedSlots = slots },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(presetLabel, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealContainer, selectedLabelColor = TealDark)
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("3d" to 2L, "5d" to 4L, "7d" to 6L, "14d" to 13L, "Ongoing" to -1L).forEach { (lbl, offsetDays) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            if (offsetDays < 0) {
                                end = ""
                            } else {
                                val baseDate = runCatching { LocalDate.parse(start.trim()) }.getOrElse { LocalDate.now() }
                                start = baseDate.toString()
                                end = baseDate.plusDays(offsetDays).toString()
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(lbl, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(start, { start = it }, label = { Text("Start date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(end, { end = it }, label = { Text("End date") }, placeholder = { Text("Optional") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DoseSlot.entries.forEach { slot ->
                    val picked = slot in selectedSlots
                    FilterChip(
                        selected = picked,
                        onClick = {
                            selectedSlots = if (picked && selectedSlots.size > 1) selectedSlots - slot else selectedSlots + slot
                        },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(slot.label, maxLines = 1, softWrap = false, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealContainer, selectedLabelColor = TealDark)
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("After food", "Before food", "With meals", "Empty stomach").forEach { hint ->
                    FilterChip(
                        selected = instructions.equals(hint, ignoreCase = true),
                        onClick = { instructions = hint },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(hint, maxLines = 1, softWrap = false, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealContainer, selectedLabelColor = TealDark)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Track on Today's schedule", style = MaterialTheme.typography.bodyMedium, color = SlateInk)
                    Text("Active reminders during treatment dates", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                }
                Switch(checked = active, onCheckedChange = { active = it })
            }
        }

        FormSectionCard(title = "Taken for", icon = MedIcons.Edit) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rememberedSymptoms.forEach { sym ->
                    val picked = symptoms.any { it.equals(sym, ignoreCase = true) }
                    FilterChip(
                        selected = picked,
                        onClick = {
                            symptoms = if (picked) symptoms.filterNot { it.equals(sym, ignoreCase = true) } else symptoms + sym
                        },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(sym, maxLines = 1, softWrap = false, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealContainer, selectedLabelColor = TealDark)
                    )
                }
                FilterChip(
                    selected = addingCustomSymptom,
                    onClick = { addingCustomSymptom = !addingCustomSymptom },
                    shape = RoundedCornerShape(999.dp),
                    label = { Text("+ Add", maxLines = 1, softWrap = false, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
            if (addingCustomSymptom) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        customSymptomText, { customSymptomText = it },
                        label = { Text("Custom symptom") },
                        singleLine = true, shape = fieldShape, colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val cleaned = customSymptomText.trim()
                            if (cleaned.isNotBlank() && symptoms.none { it.equals(cleaned, true) }) {
                                symptoms = symptoms + cleaned
                            }
                            customSymptomText = ""
                            addingCustomSymptom = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) { Text("Add", fontSize = 12.sp) }
                }
            }
            OutlinedTextField(
                purpose, { purpose = it },
                label = { Text("Description (optional)") },
                placeholder = { Text("Describe symptoms or reason…") },
                singleLine = true, shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            val memberRx = prescriptions.filter { it.memberId == memberId }
            if (memberRx.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    memberRx.take(6).forEach { p ->
                        FilterChip(
                            selected = rx == p.id,
                            onClick = { rx = if (rx == p.id) null else p.id },
                            shape = RoundedCornerShape(999.dp),
                            label = { Text("Rx: ${p.doctorName} · ${p.dateIso}", fontSize = 11.sp, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealContainer, selectedLabelColor = TealDark)
                        )
                    }
                }
            }
        }

        CollapsibleFormCard(
            title = "Medicine details",
            summary = "Stock, refill, generic/manufacturer, prescriber & notes",
            expanded = showMoreDetails,
            onToggle = { showMoreDetails = !showMoreDetails },
            icon = MedIcons.Folder
        ) {
            if (product.isNotBlank()) ProductReview(product) { product = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(stockText, { stockText = it }, label = { Text("Stock left") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(thresholdText, { thresholdText = it }, label = { Text("Refill at (0 = off)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(invStrips, { invStrips = it.filter(Char::isDigit).take(3) }, label = { Text("Strips/packs") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(invPerStrip, { invPerStrip = it.filter(Char::isDigit).take(4) }, label = { Text("Units/pack") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                val packTotal = (invStrips.toIntOrNull() ?: 0) * (invPerStrip.toIntOrNull() ?: 0)
                if (packTotal > 0) {
                    TextButton(onClick = { stockText = packTotal.toString() }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                        Text("= $packTotal", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TealDark)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(invBatch, { invBatch = it }, label = { Text("Batch #") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
                OutlinedTextField(invExpiry, { invExpiry = it }, label = { Text("Expiry (YYYY-MM-DD)") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
            if (initial != null) {
                FilterChip(
                    selected = completed.isNotEmpty(),
                    onClick = { completed = if (completed.isEmpty()) LocalDate.now().toString() else "" },
                    shape = RoundedCornerShape(999.dp),
                    label = { Text(if (completed.isEmpty()) "Mark course completed" else "Completed $completed · Undo") }
                )
            }
            OutlinedTextField(diagnosis, { diagnosis = it }, label = { Text("Diagnosis (optional)") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            Choices(listOf("Prescribed", "Self-reported"), listOf(origin)) { origin = if (origin == it) "" else it }
            OutlinedTextField(prescribedBy, { prescribedBy = it }, label = { Text("Prescribed by (optional)") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
        }
    }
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
    var showNotesAttach by remember { mutableStateOf(notes.isNotBlank() || attachName.isNotBlank()) }
    var error by remember { mutableStateOf<String?>(null) }
    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = stylishFieldColors()
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = TealContainer,
        selectedLabelColor = TealDark
    )

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val stored = DocumentStorage.importFromUri(context, uri)
            if (stored != null) {
                attachPath = stored.path
                attachName = stored.displayName
            }
        }
    }

    FullScreenFormDialog(
        title = if (initial == null) "Add Prescription" else "Edit Prescription",
        subtitle = "Link symptoms & medicines for instant future recall",
        onDismiss = onDismiss,
        saveLabel = if (initial == null) "Save Prescription" else "Update Prescription",
        errorMessage = error,
        onSave = {
            if (doctor.isBlank()) {
                error = "Please enter the doctor name."
                return@FullScreenFormDialog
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
        }
    ) {
        FormSectionCard(title = "Doctor & Visit", icon = MedIcons.Folder) {
            OutlinedTextField(doctor, { doctor = it; error = null }, label = { Text("Doctor Name *") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(clinic, { clinic = it }, label = { Text("Clinic / Hospital") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1.2f))
                OutlinedTextField(dateIso, { dateIso = it }, label = { Text("Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(diagnosis, { diagnosis = it }, label = { Text("Diagnosis / Reason") }, singleLine = true, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
        }

        FormSectionCard(title = "Symptoms & Medicines", icon = MedIcons.Pill) {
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
                        shape = RoundedCornerShape(999.dp),
                        colors = chipColors,
                        label = { Text(symptom, maxLines = 1, softWrap = false) }
                    )
                }
            }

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
                        Text("+ Add medicine", color = TealDark, fontWeight = FontWeight.SemiBold)
                    }
                }
                rxMedicines.forEachIndexed { idx, draft ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TealSoft.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = draft.name,
                                    onValueChange = { v ->
                                        rxMedicines = rxMedicines.toMutableList().apply { this[idx] = draft.copy(name = v) }
                                    },
                                    label = { Text("Medicine name") },
                                    singleLine = true, shape = fieldShape, colors = fieldColors,
                                    modifier = Modifier.weight(1.4f)
                                )
                                OutlinedTextField(
                                    value = draft.strength,
                                    onValueChange = { v ->
                                        rxMedicines = rxMedicines.toMutableList().apply { this[idx] = draft.copy(strength = v) }
                                    },
                                    label = { Text("Strength") },
                                    singleLine = true, shape = fieldShape, colors = fieldColors,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = draft.instructions,
                                    onValueChange = { v ->
                                        rxMedicines = rxMedicines.toMutableList().apply { this[idx] = draft.copy(instructions = v) }
                                    },
                                    label = { Text("Dose / instructions") },
                                    singleLine = true, shape = fieldShape, colors = fieldColors,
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
        }

        CollapsibleFormCard(
            title = "Notes & Attachment",
            summary = if (attachName.isNotBlank()) attachName else if (notes.isNotBlank()) notes else "Attach PDF, photo, or notes",
            expanded = showNotesAttach,
            onToggle = { showNotesAttach = !showNotesAttach },
            icon = MedIcons.Edit
        ) {
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, shape = fieldShape, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
                shape = RoundedCornerShape(12.dp),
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
        }
    }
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

    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = stylishFieldColors()

    FullScreenFormDialog(
        title = if (initial == null) "Add Lab Report" else "Edit Lab Report",
        subtitle = "Store test values & attach PDF or photo",
        onDismiss = onDismiss,
        saveLabel = if (initial == null) "Save Report" else "Update Report",
        errorMessage = error,
        onSave = {
            if (testName.isBlank()) {
                error = "Please enter a test name."
                return@FullScreenFormDialog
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
        }
    ) {
        FormSectionCard(title = "Test Details", icon = MedIcons.Folder) {
            OutlinedTextField(
                testName, { testName = it; error = null },
                label = { Text("Test Name *") },
                placeholder = { Text("e.g. HbA1c, CBC") },
                singleLine = true, shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    labName, { labName = it },
                    label = { Text("Lab Name") },
                    singleLine = true, shape = fieldShape, colors = fieldColors,
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    dateIso, { dateIso = it },
                    label = { Text("Date") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true, shape = fieldShape, colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        FormSectionCard(title = "Findings & File", icon = MedIcons.Edit) {
            OutlinedTextField(
                findings, { findings = it },
                label = { Text("Key Findings / Values") },
                placeholder = { Text("e.g. HbA1c 6.1%, Vitamin D 28 ng/mL") },
                shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
                shape = RoundedCornerShape(12.dp),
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
        }
    }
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
    var showExtra by remember { mutableStateOf(nextDueDate.isNotBlank() || facility.isNotBlank() || notes.isNotBlank()) }
    var error by remember { mutableStateOf<String?>(null) }
    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = stylishFieldColors()

    FullScreenFormDialog(
        title = if (initial == null) "Add Vaccination" else "Edit Vaccination",
        subtitle = "Track doses & optional next-due reminders",
        onDismiss = onDismiss,
        saveLabel = if (initial == null) "Save Vaccine" else "Update Vaccine",
        errorMessage = error,
        onSave = {
            if (vaccineName.isBlank()) {
                error = "Please enter a vaccine name."
                return@FullScreenFormDialog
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
        }
    ) {
        FormSectionCard(title = "Vaccine Details", icon = MedIcons.Shield) {
            OutlinedTextField(
                vaccineName, { vaccineName = it; error = null },
                label = { Text("Vaccine Name *") },
                placeholder = { Text("e.g. Influenza, Tdap") },
                singleLine = true, shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    doseLabel, { doseLabel = it },
                    label = { Text("Dose Label") },
                    placeholder = { Text("Dose 1 / Booster") },
                    singleLine = true, shape = fieldShape, colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    givenDate, { givenDate = it },
                    label = { Text("Given Date") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true, shape = fieldShape, colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        CollapsibleFormCard(
            title = "Next Due & Notes",
            summary = listOf(nextDueDate, facility).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Reminder date, clinic, notes" },
            expanded = showExtra,
            onToggle = { showExtra = !showExtra },
            icon = MedIcons.Calendar
        ) {
            OutlinedTextField(
                nextDueDate, { nextDueDate = it },
                label = { Text("Next Due Date (optional)") },
                placeholder = { Text("YYYY-MM-DD") },
                singleLine = true, shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                facility, { facility = it },
                label = { Text("Clinic / Hospital") },
                singleLine = true, shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                notes, { notes = it },
                label = { Text("Notes") },
                shape = fieldShape, colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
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

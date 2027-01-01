package com.medkeep.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.data.MedKeepSnapshot
import com.medkeep.app.domain.MedKeepRules.formatDisplayDate
import com.medkeep.app.domain.MedKeepRules.parseDateOrNull
import com.medkeep.app.domain.MedicineHistory
import com.medkeep.app.domain.PriorMedicineRecallEngine
import com.medkeep.app.domain.RecallSuggestion
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.ui.components.InfoChip
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.SearchField
import com.medkeep.app.ui.dialogs.Choices
import com.medkeep.app.ui.theme.*

private data class HistoryRow(
    val medicine: Medicine,
    val member: String,
    val prescription: Prescription?,
    val lastDose: String?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    snapshot: MedKeepSnapshot,
    members: List<FamilyMember>,
    current: Long,
    onRestartMedicine: ((Medicine) -> Unit)? = null,
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable(current) { mutableStateOf<Long?>(current) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var symptom by rememberSaveable { mutableStateOf("Any symptom") }
    var recallSymptoms by remember { mutableStateOf(setOf<String>()) }
    var source by rememberSaveable { mutableStateOf("Any source") }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    val valid = listOf(from,to).all { it.isBlank() || parseDateOrNull(it) != null } &&
        (to.isBlank() || from <= to)
    val filterCount = listOf(from.isNotBlank() || to.isNotBlank(), symptom != "Any symptom",
        source != "Any source").count { it }
    fun reset() {
        from = ""
        to = ""
        symptom = "Any symptom"
        source = "Any source"
    }
    BackHandler {
        if (filtersOpen) filtersOpen = false else onBack()
    }
    val logs = remember(snapshot.allLogs) { snapshot.allLogs.groupBy { it.medicineId } }
    val rows = remember(snapshot, members, selected, query, symptom, source, from, to) {
        val authorized = members.filter { selected == null || it.id == selected }.associateBy { it.id }
        val prescriptions = snapshot.prescriptions.associateBy { it.id }
        snapshot.medicines.mapNotNull { med ->
            val owner = authorized[med.memberId] ?: return@mapNotNull null
            val rx = prescriptions[med.sourcePrescriptionId]?.takeIf { it.memberId == owner.id }
            val dates = logs[med.id].orEmpty().filter { it.memberId == owner.id }.map { it.dateIso }
            if (symptom != "Any symptom" && symptom !in med.symptoms.split("|")) return@mapNotNull null
            if (!valid || (source != "Any source" && med.origin != source) ||
                !MedicineHistory.matches(med,owner,query,rx,dates,from,to)) return@mapNotNull null
            HistoryRow(med,owner.name,rx,dates.maxOrNull())
        }.sortedByDescending { it.lastDose ?: it.medicine.startDateIso }
    }
    val recallMatches = remember(snapshot, members, selected, query, recallSymptoms) {
        if (recallSymptoms.isEmpty()) emptyList()
        else PriorMedicineRecallEngine.findMatches(
            members = members,
            selectedMemberId = selected,
            selectedSymptoms = recallSymptoms,
            freeTextQuery = query,
            medicines = snapshot.medicines,
            prescriptions = snapshot.prescriptions,
            doseLogs = snapshot.allLogs
        )
    }
    LaunchedEffect(selected,query,symptom,source,from,to,filtersOpen,recallSymptoms) { list.scrollToItem(0) }

    val dimens = LocalDimens.current
    Scaffold(
        containerColor = SurfaceCanvas,
        topBar = {
            TopAppBar(
                title = { Text("Medicine history",color=SlateInk) },
                navigationIcon = {
                    IconButton(onClick=onBack, modifier=Modifier.semantics { contentDescription="Back to medicines" }) {
                        Icon(MedIcons.ArrowBack,contentDescription=null,tint=SlateInk,modifier=Modifier.size(22.dp))
                    }
                },
                actions = {
                    TextButton(onClick={ focus.clearFocus(); filtersOpen = !filtersOpen }) {
                        Text(if (filtersOpen) "Done" else if (filterCount == 0) "Filters" else "Filters ($filterCount)",color=TealDark)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor=SurfaceCard)
            )
        }
    ) { padding ->
        LazyColumn(
            state=list,
            modifier=Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding=PaddingValues(bottom=24.dp),
            verticalArrangement=Arrangement.spacedBy(dimens.itemGap)
        ) {
            item {
                Column(Modifier.fillMaxWidth().background(SurfaceCard).padding(horizontal=dimens.screenPadH,vertical=8.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    SearchField(query,{query=it},"Search medicines or symptoms")
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        val colors = FilterChipDefaults.filterChipColors(selectedContainerColor=TealContainer,
                            selectedLabelColor=TealDark,labelColor=SlateSecondary)
                        FilterChip(selected==null,{selected=null},label={Text("Family")},shape=CircleShape,colors=colors)
                        members.sortedByDescending { it.id==current }.forEach { person ->
                            FilterChip(selected==person.id,{selected=person.id},
                                label={ Text("${person.name} · ${person.relationship.label}") },shape=CircleShape,colors=colors)
                        }
                    }
                    Text("Find by symptoms",style=MaterialTheme.typography.labelSmall,color=SlateMuted,
                        modifier=Modifier.padding(top=2.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        val sColors = FilterChipDefaults.filterChipColors(selectedContainerColor=TealPrimary,
                            selectedLabelColor=SurfaceCard,labelColor=SlateSecondary)
                        MedicineHistory.symptoms.forEach { sym ->
                            val picked = sym in recallSymptoms
                            FilterChip(
                                selected = picked,
                                onClick = { recallSymptoms = if (picked) recallSymptoms - sym else recallSymptoms + sym },
                                label = { Text(sym, maxLines = 1, softWrap = false) },
                                shape = CircleShape,
                                colors = sColors
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = filtersOpen,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HorizontalDivider(color=BorderSubtle)
                            Text("Symptoms",style=MaterialTheme.typography.titleSmall,color=SlateInk)
                            Choices(listOf("Any symptom")+MedicineHistory.symptoms,listOf(symptom)) { symptom=it }
                            Text("Source",style=MaterialTheme.typography.titleSmall,color=SlateInk)
                            Choices(listOf("Any source","Prescribed","Self-reported"),listOf(source)) { source=it }
                            Text("Date range",style=MaterialTheme.typography.titleSmall,color=SlateInk)
                            Text("Use YYYY-MM-DD",style=MaterialTheme.typography.bodySmall,color=SlateSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(from,{from=it},Modifier.weight(1f),label={Text("From")},singleLine=true)
                                OutlinedTextField(to,{to=it},Modifier.weight(1f),label={Text("To")},singleLine=true)
                            }
                            if (!valid) Text("Check the dates and enter the earlier date first.",color=RedAlert)
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                TextButton(onClick={reset()}) { Text("Reset filters") }
                                Button(enabled=valid,onClick={focus.clearFocus();filtersOpen=false}) {
                                    Text("Show results (${rows.size})")
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color=BorderSubtle)
            }
            item {
                Column(Modifier.padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("Previously recorded medicines",style=MaterialTheme.typography.titleMedium,color=SlateInk)
                    Text("Consult a qualified healthcare professional before taking medication again.",
                        style=MaterialTheme.typography.bodySmall,color=SlateSecondary)
                    if (!filtersOpen && filterCount>0) {
                        Text(listOfNotNull(symptom.takeUnless { it=="Any symptom" },source.takeUnless { it=="Any source" },
                            from.takeIf(String::isNotBlank)?.let { "From $it" },to.takeIf(String::isNotBlank)?.let { "To $it" })
                            .joinToString(" · "),color=TealDark,style=MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (recallSymptoms.isNotEmpty()) {
                item {
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal=16.dp),
                        color = AmberBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AmberBorder)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Showing prior records for: ${recallSymptoms.joinToString(", ")}. Consult a doctor before taking again.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberWarning,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { recallSymptoms = emptySet() }) {
                                Text("Clear", color = AmberWarning)
                            }
                        }
                    }
                }
                if (recallMatches.isEmpty()) {
                    item {
                        Surface(Modifier.fillMaxWidth().padding(horizontal=16.dp),color=SurfaceCard,shape=RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                Icon(MedIcons.Search,contentDescription=null,tint=TealPrimary)
                                Spacer(Modifier.height(10.dp))
                                Text("No past medicines match those symptoms",color=SlateInk,style=MaterialTheme.typography.titleMedium)
                                Text("Add symptoms when saving a prescription to build your recall history.",
                                    style=MaterialTheme.typography.bodySmall,color=SlateSecondary)
                                TextButton(onClick={ recallSymptoms = emptySet(); query = "" }) { Text("Show all history") }
                            }
                        }
                    }
                } else {
                    items(recallMatches, key = { "rec_${it.medicine.id}_${it.memberName}" }) { match ->
                        RecallSuggestionCard(match)
                    }
                }
            } else {
                if (rows.isEmpty()) item {
                    Surface(Modifier.fillMaxWidth().padding(horizontal=16.dp),color=SurfaceCard,shape=RoundedCornerShape(18.dp)) {
                        Column(Modifier.padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Icon(MedIcons.Search,contentDescription=null,tint=TealPrimary)
                            Spacer(Modifier.height(10.dp))
                            Text(if(valid) "No matching records" else "Invalid date range",color=SlateInk,style=MaterialTheme.typography.titleMedium)
                            if (filterCount>0 || query.isNotEmpty()) {
                                TextButton(onClick={query="";reset();filtersOpen=false}) { Text("Clear search and filters") }
                            }
                        }
                    }
                }
                items(rows,key={it.medicine.id}) { row -> HistoryCard(row, onRestartMedicine) }
            }
        }
    }
}

@Composable
private fun HistoryCard(row: HistoryRow, onRestartMedicine: ((Medicine) -> Unit)? = null) {
    val med = row.medicine
    val status = med.courseStatus()
    var expanded by remember(med.id) { mutableStateOf(false) }
    val dimens = LocalDimens.current
    Surface(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadH).animateContentSize(),
        color = SurfaceCard,
        shape = RoundedCornerShape(dimens.cardRadius),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(Modifier.padding(horizontal = dimens.cardPadH, vertical = dimens.cardPadV), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = listOf(med.name, med.strength).filter(String::isNotBlank).joinToString(" "),
                    style = MaterialTheme.typography.titleSmall,
                    color = SlateInk,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = row.lastDose?.let { formatDisplayDate(it) } ?: med.startDateIso.takeIf(String::isNotBlank)?.let { formatDisplayDate(it) }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            Text(
                text = listOf(med.form, med.strength, if (status == "Active") "Active" else status).filter(String::isNotBlank).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = SlateSecondary
            )
            if (med.symptoms.isNotBlank()) {
                Text(
                    text = med.symptoms.split("|").filter(String::isNotBlank).joinToString(" · "),
                    color = TealDark,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Taken by: ${row.member}", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                Text(if (expanded) "Hide" else "Details ›", style = MaterialTheme.typography.labelMedium, color = TealDark)
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HorizontalDivider(color = BorderSubtle)
                    listOf("Reason" to med.purpose, "Diagnosis" to med.diagnosis, "Notes" to med.notes).forEach { (label, value) ->
                        if (value.isNotBlank()) Text("$label · $value", color = SlateInk, style = MaterialTheme.typography.bodySmall)
                    }
                    row.prescription?.let {
                        Text(
                            listOf("Prescription", it.doctorName, formatDisplayDate(it.dateIso), it.notes)
                                .filter(String::isNotBlank).joinToString(" · "),
                            color = SlateSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (onRestartMedicine != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(
                                onClick = { onRestartMedicine(med) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text("Start again", color = TealDark, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecallSuggestionCard(match: RecallSuggestion) {
    val med = match.medicine
    val matchLabel = "${match.matchedSymptoms.size}/${match.totalQuerySymptoms} matched"
    Surface(
        Modifier.fillMaxWidth().padding(horizontal=16.dp),
        color = SurfaceCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (match.allergyWarning != null) RedBorder else BorderSubtle)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(if (match.allergyWarning != null) RedBg else TealSoft, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(MedIcons.Pill, contentDescription = null, tint = if (match.allergyWarning != null) RedAlert else TealPrimary, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(listOf(med.name, med.strength).filter(String::isNotBlank).joinToString(" "), style = MaterialTheme.typography.titleMedium, color = SlateInk)
                    Text(
                        listOf(match.memberName, if (match.timesPrescribed > 1) "Prescribed ${match.timesPrescribed}×" else "Recorded once")
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateSecondary
                    )
                }
                InfoChip(matchLabel, GreenBg, GreenOk)
            }
            if (match.allergyWarning != null) {
                Surface(shape = RoundedCornerShape(10.dp), color = RedBg, border = BorderStroke(1.dp, RedBorder), modifier = Modifier.fillMaxWidth()) {
                    Text(match.allergyWarning, color = RedAlert, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
            Text("Matched: ${match.matchedSymptoms.joinToString(", ")}", color = TealDark, style = MaterialTheme.typography.labelLarge)
            match.latestPrescription?.let { rx ->
                val doc = if (rx.doctorName.startsWith("Dr.", true)) rx.doctorName else "Dr. ${rx.doctorName}"
                Text(
                    listOf(doc, formatDisplayDate(rx.dateIso), rx.diagnosis).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateSecondary
                )
            }
            if (med.instructions.isNotBlank()) {
                Text("Instructions · ${med.instructions}", style = MaterialTheme.typography.bodySmall, color = SlateInk)
            }
            HorizontalDivider(color = BorderSubtle)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(MedIcons.Clock, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(16.dp))
                Text(
                    match.lastDoseIso?.let { "Last dose logged · ${formatDisplayDate(it)}" } ?: "Saved from history (no dose logged)",
                    style = MaterialTheme.typography.labelLarge,
                    color = SlateSecondary
                )
            }
        }
    }
}

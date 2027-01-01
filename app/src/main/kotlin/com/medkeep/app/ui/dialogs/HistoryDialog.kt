package com.medkeep.app.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.medkeep.app.model.*
import com.medkeep.app.domain.MedicineHistory
import com.medkeep.app.data.MedKeepSnapshot
import java.time.LocalDate

@Composable
internal fun Choices(values: List<String>, selected: Collection<String>, choose: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEach { value ->
            FilterChip(value in selected, { choose(value) }, label = { Text(value) })
        }
    }
}

@Composable
fun HistoryDialog(snapshot: MedKeepSnapshot, members: List<FamilyMember>, current: Long, dismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var selected by remember(current) { mutableStateOf<Long?>(current) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var symptom by remember { mutableStateOf("Any symptom") }
    var source by remember { mutableStateOf("Any source") }
    val authorized = members.filter { selected == null || it.id == selected }.associateBy { it.id }
    val logs = remember(snapshot) { snapshot.allLogs.groupBy { it.medicineId } }
    val valid = listOf(from,to).all { it.isBlank() || runCatching { LocalDate.parse(it) }.isSuccess } && (to.isBlank() || from <= to)
    val rows = snapshot.medicines.mapNotNull { med ->
        val owner = authorized[med.memberId] ?: return@mapNotNull null
        val rx = snapshot.prescriptions.firstOrNull { it.memberId == owner.id && it.id == med.sourcePrescriptionId }
        val dates = logs[med.id].orEmpty().filter { it.memberId == owner.id }.map { it.dateIso }
        if (symptom != "Any symptom" && symptom !in med.symptoms.split("|")) return@mapNotNull null
        if (!valid || (source != "Any source" && med.origin != source) ||
            !MedicineHistory.matches(med,owner,query,rx,dates,from,to)) return@mapNotNull null
        Triple(med,owner.name,listOf(med.symptoms.replace("|",", "),med.purpose,med.diagnosis,med.origin,med.notes,
            dates.maxOrNull()?.let { "Last logged $it" } ?: "No recorded dose",
            rx?.let { "Prescription · ${it.doctorName} · ${it.dateIso}  ${it.notes}" }.orEmpty()).filter(String::isNotBlank).joinToString("\n"))
    }
    AlertDialog(onDismissRequest=dismiss, title={ Text("Medicine history") }, text={
        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            item {
                Text("Previously recorded medicines. Consult a qualified healthcare professional before taking medication again.")
                OutlinedTextField(query,{query=it},label={ Text("Search symptoms or medicines") })
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(selected == null,{selected=null},label={Text("Family")})
                    members.forEach { m -> FilterChip(selected==m.id,{selected=m.id},label={Text("${m.name} · ${m.relationship.label}")}) }
                }
                Choices(listOf("Any symptom")+MedicineHistory.symptoms,listOf(symptom)) { symptom=it }
                Choices(listOf("Any source","Prescribed","Self-reported"),listOf(source)) { source=it }
                OutlinedTextField(from,{from=it},label={Text("From · YYYY-MM-DD")},singleLine=true)
                OutlinedTextField(to,{to=it},label={Text("To · YYYY-MM-DD")},singleLine=true)
                if (!valid) Text("Check the date range")
                else Text("${rows.size} matching records")
            }
            items(rows) { (m,person,details) ->
                HorizontalDivider()
                Text("${m.name} ${m.strength} · ${m.form}",style=MaterialTheme.typography.titleMedium)
                Text("$person · ${m.courseStatus()}  ${m.startDateIso}")
                Text(details)
            }
        }
    },confirmButton={TextButton(onClick=dismiss){Text("Close")}})
}

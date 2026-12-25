package com.medkeep.app.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.CaregiverRole
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.ui.components.InfoChip
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft

@Composable
fun CaregiversDialog(
    caregivers: List<Caregiver>,
    activeCaregiverId: Long?,
    allMembers: List<FamilyMember>,
    onDismiss: () -> Unit,
    onSelectCaregiver: (Long) -> Unit,
    onSaveCaregiver: (Caregiver) -> Unit,
    onDeleteCaregiver: (Caregiver) -> Unit,
    onShareHandoff: () -> Unit
) {
    var editing by remember { mutableStateOf<Caregiver?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Caregiver?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Family Caregivers") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Switch who is logging doses so everyone sees who gave each medicine and avoids double-dosing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )

                if (caregivers.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TealSoft,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No caregivers added yet. Add yourself or family helpers below to track who logs each dose.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateInk,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                caregivers.forEach { cg ->
                    val isActive = cg.id == activeCaregiverId
                    val scopeLabel = if (cg.role == CaregiverRole.OWNER || cg.assignedMemberIds.isEmpty()) {
                        "All family members"
                    } else {
                        val names = allMembers.filter { it.id in cg.assignedMemberIds }.map { it.name }
                        if (names.isEmpty()) "All family members" else names.joinToString(", ")
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) TealSoft else SurfaceCard,
                        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) TealPrimary else BorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCaregiver(cg.id) }
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (isActive) TealPrimary else TealContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = MedKeepRules.initials(cg.name),
                                        color = if (isActive) Color.White else TealDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cg.name, style = MaterialTheme.typography.titleSmall, color = SlateInk)
                                    Text(
                                        text = listOf(cg.role.label, cg.phone).filter { it.isNotBlank() }.joinToString("  |  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateMuted
                                    )
                                }
                                if (isActive) {
                                    InfoChip("Active", bg = GreenBg, fg = GreenOk)
                                }
                            }
                            Text(
                                text = "Access: $scopeLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isActive) {
                                    OutlinedButton(
                                        onClick = { onSelectCaregiver(cg.id) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                    ) { Text("Switch", fontSize = 12.sp) }
                                }
                                TextButton(onClick = { editing = cg; showForm = true }) { Text("Edit", fontSize = 12.sp) }
                                if (cg.role != CaregiverRole.OWNER && caregivers.size > 1) {
                                    TextButton(onClick = { pendingDelete = cg }) {
                                        Text("Remove", color = RedAlert, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle)

                Button(
                    onClick = { editing = null; showForm = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("+ Add Caregiver")
                }

                OutlinedButton(
                    onClick = onShareHandoff,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Share Care Handoff", color = TealDark)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )

    if (showForm) {
        CaregiverFormDialog(
            initial = editing,
            allMembers = allMembers,
            onDismiss = { showForm = false },
            onSave = {
                showForm = false
                onSaveCaregiver(it)
            }
        )
    }

    pendingDelete?.let { cg ->
        ConfirmDeleteDialog(
            title = "Remove ${cg.name}?",
            message = "Past dose logs will keep their name for history.",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                onDeleteCaregiver(cg)
            }
        )
    }
}

@Composable
private fun CaregiverFormDialog(
    initial: Caregiver?,
    allMembers: List<FamilyMember>,
    onDismiss: () -> Unit,
    onSave: (Caregiver) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var role by remember(initial) { mutableStateOf(initial?.role ?: CaregiverRole.CO_CAREGIVER) }
    var phone by remember(initial) { mutableStateOf(initial?.phone ?: "") }
    var email by remember(initial) { mutableStateOf(initial?.email ?: "") }
    var assigned by remember(initial) { mutableStateOf(initial?.assignedMemberIds ?: emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Caregiver" else "Edit Caregiver") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Name *") },
                    placeholder = { Text("e.g. Family member name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Role", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CaregiverRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = { role = r },
                            label = { Text(r.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (role != CaregiverRole.OWNER && allMembers.isNotEmpty()) {
                    Text(
                        "Assign Family Members (leave unselected for all)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allMembers.forEach { member ->
                            val picked = member.id in assigned
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    assigned = if (picked) assigned - member.id else assigned + member.id
                                },
                                label = { Text(member.name) }
                            )
                        }
                    }
                }
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) {
                    error = "Please enter a caregiver name."
                    return@Button
                }
                onSave(
                    Caregiver(
                        id = initial?.id ?: 0L,
                        name = name.trim(),
                        role = role,
                        phone = phone.trim(),
                        email = email.trim(),
                        assignedMemberIds = if (role == CaregiverRole.OWNER) emptySet() else assigned,
                        active = true
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

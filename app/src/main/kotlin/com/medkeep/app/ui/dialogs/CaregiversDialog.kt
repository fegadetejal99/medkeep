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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.medkeep.app.ui.components.FormSectionCard
import com.medkeep.app.ui.components.FullScreenFormDialog
import com.medkeep.app.ui.components.InfoChip
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.stylishFieldColors
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft

@OptIn(ExperimentalMaterial3Api::class)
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            containerColor = SurfaceCanvas,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .statusBarsPadding(),
            topBar = {
                Column(modifier = Modifier.background(Color.White)) {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = MedIcons.ArrowBack,
                                    contentDescription = "Back",
                                    tint = SlateInk,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        },
                        title = {
                            Column {
                                Text("Family Caregivers", style = MaterialTheme.typography.titleLarge, color = SlateInk)
                                Text(
                                    "Switch who is logging doses to prevent double-dosing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted,
                                    maxLines = 1
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                    )
                    HorizontalDivider(color = BorderSubtle)
                }
            },
            bottomBar = {
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onShareHandoff,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.45f)),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Share Handoff", color = TealDark, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        Button(
                            onClick = { editing = null; showForm = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.weight(1.2f).height(48.dp)
                        ) {
                            Text("+ Add Caregiver", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (caregivers.isEmpty()) {
                    FormSectionCard(title = "Getting Started", icon = MedIcons.Users) {
                        Text(
                            "No caregivers added yet. Add yourself or family helpers below to track who logs each dose.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateInk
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
                        shape = RoundedCornerShape(16.dp),
                        color = if (isActive) TealSoft else SurfaceCard,
                        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, if (isActive) TealPrimary else BorderSubtle),
                        shadowElevation = 0.5.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectCaregiver(cg.id) }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (isActive) TealPrimary else TealContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = MedKeepRules.initials(cg.name),
                                        color = if (isActive) Color.White else TealDark,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cg.name, style = MaterialTheme.typography.titleSmall, color = SlateInk)
                                    Text(
                                        text = listOf(cg.role.label, cg.phone).filter { it.isNotBlank() }.joinToString(" · "),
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isActive) {
                                    OutlinedButton(
                                        onClick = { onSelectCaregiver(cg.id) },
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                        modifier = Modifier.height(34.dp)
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
            }
        }
    }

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
    var phone by remember(initial) { mutableStateOf(initial?.phone ?: "") }
    var email by remember(initial) { mutableStateOf(initial?.email ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    val fieldShape = RoundedCornerShape(12.dp)
    val fieldColors = stylishFieldColors()

    FullScreenFormDialog(
        title = if (initial == null) "Add Caregiver" else "Edit Caregiver",
        subtitle = "Track who logs each dose for your family",
        onDismiss = onDismiss,
        saveLabel = if (initial == null) "Add Caregiver" else "Save Changes",
        errorMessage = error,
        onSave = {
            if (name.isBlank()) {
                error = "Please enter a caregiver name."
                return@FullScreenFormDialog
            }
            onSave(
                Caregiver(
                    id = initial?.id ?: 0L,
                    name = name.trim(),
                    role = initial?.role ?: CaregiverRole.CO_CAREGIVER,
                    phone = phone.trim(),
                    email = email.trim(),
                    assignedMemberIds = initial?.assignedMemberIds ?: emptySet(),
                    active = true
                )
            )
        }
    ) {
        FormSectionCard(title = "Caregiver Details", icon = MedIcons.Users) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Name *") },
                placeholder = { Text("e.g. Family member name") },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Phone (optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email (optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

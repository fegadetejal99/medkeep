package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Vaccination
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.StockBadge
import com.medkeep.app.ui.components.VaccineBadge
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberBorder
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenBorder
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
import com.medkeep.app.ui.theme.RedBorder
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealBright
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealDeep
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft

@Composable
fun EmergencyScreen(
    member: FamilyMember,
    activeMedicines: List<Medicine>,
    prescriptions: List<Prescription>,
    labReports: List<LabReport>,
    vaccinations: List<Vaccination>,
    onShareText: () -> Unit,
    onExportPdf: () -> Unit,
    onCallPhone: (String) -> Unit,
    onEditMember: () -> Unit,
    onDeleteMember: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allergyInfoMissing = member.allergies.isBlank()
    val hasKnownAllergy = !allergyInfoMissing && !member.allergies.equals("None known", ignoreCase = true)
    val allergyBg = when {
        allergyInfoMissing -> AmberBg
        hasKnownAllergy -> RedBg
        else -> GreenBg
    }
    val allergyBorder = when {
        allergyInfoMissing -> AmberBorder
        hasKnownAllergy -> RedBorder
        else -> GreenBorder
    }
    val allergyColor = when {
        allergyInfoMissing -> AmberWarning
        hasKnownAllergy -> RedAlert
        else -> GreenOk
    }
    val allergyLabel = when {
        allergyInfoMissing -> "ALLERGY INFORMATION"
        hasKnownAllergy -> "KNOWN ALLERGIES"
        else -> "ALLERGIES"
    }
    val allergyValue = when {
        allergyInfoMissing -> "Not recorded"
        hasKnownAllergy -> member.allergies
        else -> "No known allergies"
    }

    val dimens = LocalDimens.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = dimens.screenPadH, end = dimens.screenPadH, top = dimens.screenPadV / 2, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(dimens.itemGap)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                border = BorderStroke(1.dp, BorderSubtle),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(TealDeep, TealPrimary, TealBright)))
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.08f),
                                radius = size.height * 0.9f,
                                center = Offset(size.width * 0.95f, size.height * 0.05f)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "MEDICAL ID CARD",
                                    color = Color(0xFFCCFBF1),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                )
                                Text(
                                    text = member.name,
                                    color = Color.White,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    text = buildString {
                                        append(member.relationship.label)
                                        if (member.age != null) append("  |  ${member.age} yrs")
                                    },
                                    color = Color(0xFFCCFBF1),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("BLOOD", color = Color(0xFFCCFBF1), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                                    Text(
                                        text = member.bloodGroup.label,
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = allergyBg,
                            border = BorderStroke(1.dp, allergyBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(allergyColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (allergyInfoMissing || hasKnownAllergy) MedIcons.AlertTriangle else MedIcons.Shield,
                                        contentDescription = null,
                                        tint = allergyColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = allergyLabel,
                                        color = allergyColor,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        text = allergyValue,
                                        color = SlateInk,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                            }
                        }

                        if (member.chronicConditions.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("CHRONIC CONDITIONS", color = SlateMuted, style = MaterialTheme.typography.labelSmall)
                                Text(member.chronicConditions, color = SlateInk, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onExportPdf,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Doctor Visit PDF", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onShareText,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.4f)),
                                contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Share Summary", color = TealDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        if (member.primaryDoctor.isNotBlank() || member.doctorPhone.isNotBlank() ||
            member.emergencyContactName.isNotBlank() || member.emergencyContactPhone.isNotBlank()
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, BorderSubtle),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Quick Contacts", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                        if (member.emergencyContactName.isNotBlank() || member.emergencyContactPhone.isNotBlank()) {
                            ContactRow(
                                label = "Emergency Contact",
                                name = member.emergencyContactName.ifBlank { "Family Contact" },
                                phone = member.emergencyContactPhone,
                                onCall = { onCallPhone(member.emergencyContactPhone) }
                            )
                        }
                        if (member.primaryDoctor.isNotBlank() || member.doctorPhone.isNotBlank()) {
                            ContactRow(
                                label = "Primary Doctor",
                                name = if (member.primaryDoctor.isBlank() || member.primaryDoctor.startsWith("Dr.", ignoreCase = true)) {
                                    member.primaryDoctor.ifBlank { "Doctor" }
                                } else {
                                    "Dr. ${member.primaryDoctor}"
                                },
                                phone = member.doctorPhone,
                                onCall = { onCallPhone(member.doctorPhone) }
                            )
                        }
                    }
                }
            }
        }

        item {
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
                    Text(
                        text = "Active Medications (${activeMedicines.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = SlateInk
                    )
                    if (activeMedicines.isEmpty()) {
                        Text("No active medications recorded.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                    } else {
                        activeMedicines.forEach { med ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TealSoft,
                                border = BorderStroke(0.8.dp, TealPrimary.copy(alpha = 0.14f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" "),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SlateInk
                                        )
                                        Text(
                                            text = "${MedKeepRules.formatAmount(med.doseAmount)} ${med.unit}  |  ${med.slots.joinToString(", ") { it.label }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateMuted
                                        )
                                    }
                                    StockBadge(medicine = med)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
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
                    Text("Records Snapshot", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                    Text(
                        text = "${prescriptions.size} prescription(s)  |  ${labReports.size} lab report(s)  |  ${vaccinations.size} vaccination(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    vaccinations.take(3).forEach { vax ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${vax.vaccineName} (${vax.doseLabel})",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateInk,
                                modifier = Modifier.weight(1f)
                            )
                            VaccineBadge(MedKeepRules.vaccineStatus(vax))
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(onClick = onEditMember, shape = RoundedCornerShape(12.dp)) {
                    Text("Edit Profile")
                }
                TextButton(onClick = onDeleteMember) {
                    Text("Remove Member", color = RedAlert)
                }
            }
        }
    }
}

@Composable
private fun ContactRow(label: String, name: String, phone: String, onCall: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(TealSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MedIcons.Phone,
                contentDescription = null,
                tint = TealPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = SlateMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(name, color = SlateInk, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (phone.isNotBlank()) Text(phone, color = SlateMuted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (phone.isNotBlank()) {
            Button(
                onClick = onCall,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(MedIcons.Phone, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(5.dp))
                Text("Call", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

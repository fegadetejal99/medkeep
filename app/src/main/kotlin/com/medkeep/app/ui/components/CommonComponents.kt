package com.medkeep.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Relationship
import com.medkeep.app.model.StockStatus
import com.medkeep.app.model.VaccineStatus
import com.medkeep.app.ui.theme.AmberAccent
import com.medkeep.app.ui.theme.AmberBg
import com.medkeep.app.ui.theme.AmberBorder
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenAccent
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenBorder
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAccent
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
import com.medkeep.app.ui.theme.RedBorder
import com.medkeep.app.ui.theme.RoleChildBg
import com.medkeep.app.ui.theme.RoleChildFg
import com.medkeep.app.ui.theme.RoleFatherBg
import com.medkeep.app.ui.theme.RoleFatherFg
import com.medkeep.app.ui.theme.RoleMotherBg
import com.medkeep.app.ui.theme.RoleMotherFg
import com.medkeep.app.ui.theme.RoleOtherBg
import com.medkeep.app.ui.theme.RoleOtherFg
import com.medkeep.app.ui.theme.RoleSelfBg
import com.medkeep.app.ui.theme.RoleSelfFg
import com.medkeep.app.ui.theme.RoleSpouseBg
import com.medkeep.app.ui.theme.RoleSpouseFg
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.SurfaceMuted
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft

fun roleAvatarColors(relationship: Relationship): Pair<Color, Color> = when (relationship) {
    Relationship.MOTHER -> RoleMotherBg to RoleMotherFg
    Relationship.FATHER -> RoleFatherBg to RoleFatherFg
    Relationship.SPOUSE -> RoleSpouseBg to RoleSpouseFg
    Relationship.CHILD -> RoleChildBg to RoleChildFg
    Relationship.SELF -> RoleSelfBg to RoleSelfFg
    Relationship.OTHER -> RoleOtherBg to RoleOtherFg
}

@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(TealPrimary),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = MedIcons.Cross,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun FamilyMemberStrip(
    members: List<FamilyMember>,
    selectedMemberId: Long?,
    onSelect: (Long) -> Unit,
    onAddMember: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        members.forEach { member ->
            val selected = member.id == selectedMemberId
            val (roleBg, roleFg) = roleAvatarColors(member.relationship)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) TealPrimary else SurfaceMuted,
                border = BorderStroke(1.dp, if (selected) TealPrimary else BorderSubtle),
                shadowElevation = if (selected) 2.dp else 0.dp,
                modifier = Modifier.selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = { onSelect(member.id) }
                )
            ) {
                Row(
                    modifier = Modifier.padding(start = 5.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White.copy(alpha = 0.22f) else roleBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = MedKeepRules.initials(member.name),
                            color = if (selected) Color.White else roleFg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = member.name,
                        color = if (selected) Color.White else SlateInk,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = TealSoft,
            border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.35f)),
            modifier = Modifier.clickable(role = Role.Button, onClick = onAddMember)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = MedIcons.Plus,
                    contentDescription = null,
                    tint = TealDark,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Add member",
                    color = TealDark,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = SlateMuted, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = {
            Icon(
                imageVector = MedIcons.Search,
                contentDescription = null,
                tint = SlateMuted,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                TextButton(onClick = { onValueChange("") }) { Text("Clear") }
            }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SurfaceCard,
            unfocusedContainerColor = SurfaceCard,
            focusedBorderColor = TealPrimary,
            unfocusedBorderColor = BorderSubtle
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun StockBadge(medicine: Medicine, modifier: Modifier = Modifier) {
    val status = MedKeepRules.stockStatus(medicine)
    val (bg, border, fg) = when (status) {
        StockStatus.EMPTY, StockStatus.CRITICAL -> Triple(RedBg, RedBorder, RedAlert)
        StockStatus.LOW -> Triple(AmberBg, AmberBorder, AmberWarning)
        StockStatus.OK -> Triple(GreenBg, GreenBorder, GreenOk)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(0.8.dp, border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = MedKeepRules.stockBadgeText(medicine),
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StockLevelBar(medicine: Medicine, modifier: Modifier = Modifier) {
    val status = MedKeepRules.stockStatus(medicine)
    val maxRef = maxOf(medicine.refillThreshold * 3.0, medicine.stockCount, 1.0)
    val fraction = (medicine.stockCount / maxRef).toFloat().coerceIn(0f, 1f)
    val barColor = when (status) {
        StockStatus.EMPTY, StockStatus.CRITICAL -> RedAccent
        StockStatus.LOW -> AmberAccent
        StockStatus.OK -> GreenAccent
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(SurfaceMuted)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(barColor)
        )
    }
}

@Composable
fun VaccineBadge(status: VaccineStatus, modifier: Modifier = Modifier) {
    val (bg, border, fg) = when (status) {
        VaccineStatus.OVERDUE -> Triple(RedBg, RedBorder, RedAlert)
        VaccineStatus.DUE_SOON -> Triple(AmberBg, AmberBorder, AmberWarning)
        VaccineStatus.UPCOMING -> Triple(TealSoft, TealContainer, TealDark)
        VaccineStatus.COMPLETED -> Triple(GreenBg, GreenBorder, GreenOk)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(0.8.dp, border),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, BorderSubtle),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(TealSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MedIcons.Cross,
                    contentDescription = null,
                    tint = TealPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = SlateInk,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateMuted,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
                ) {
                    Text(text = actionLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun InfoChip(text: String, bg: Color = SurfaceMuted, fg: Color = SlateInk) {
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SectionTitle(text: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = SlateMuted,
            letterSpacing = 0.8.sp
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }
    }
}

object MedIcons {
    val Cross: ImageVector by lazy {
        ImageVector.Builder("Cross", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 3f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }.build()
    }

    val Calendar: ImageVector by lazy {
        ImageVector.Builder("Calendar", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 6f); lineTo(19f, 6f); lineTo(19f, 20f); lineTo(5f, 20f); close()
                moveTo(8f, 3f); lineTo(8f, 6f)
                moveTo(16f, 3f); lineTo(16f, 6f)
                moveTo(5f, 10f); lineTo(19f, 10f)
                moveTo(9f, 14.5f); lineTo(11f, 16.5f); lineTo(15f, 12.5f)
            }
        }.build()
    }

    val Pill: ImageVector by lazy {
        ImageVector.Builder("Pill", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10.5f, 4.5f)
                lineTo(19.5f, 13.5f)
                curveTo(21.2f, 15.2f, 21.2f, 17.8f, 19.5f, 19.5f)
                curveTo(17.8f, 21.2f, 15.2f, 21.2f, 13.5f, 19.5f)
                lineTo(4.5f, 10.5f)
                curveTo(2.8f, 8.8f, 2.8f, 6.2f, 4.5f, 4.5f)
                curveTo(6.2f, 2.8f, 8.8f, 2.8f, 10.5f, 4.5f)
                close()
                moveTo(8.5f, 15.5f); lineTo(15.5f, 8.5f)
            }
        }.build()
    }

    val Folder: ImageVector by lazy {
        ImageVector.Builder("Folder", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 6f); lineTo(10f, 6f); lineTo(12f, 8.5f); lineTo(20f, 8.5f)
                lineTo(20f, 19f); lineTo(4f, 19f); close()
                moveTo(8.5f, 13.5f); lineTo(15.5f, 13.5f)
            }
        }.build()
    }

    val Shield: ImageVector by lazy {
        ImageVector.Builder("Shield", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f); lineTo(19.5f, 6f); lineTo(19.5f, 11.5f)
                curveTo(19.5f, 16f, 16.3f, 19.8f, 12f, 21f)
                curveTo(7.7f, 19.8f, 4.5f, 16f, 4.5f, 11.5f)
                lineTo(4.5f, 6f); close()
                moveTo(12f, 9f); lineTo(12f, 15f)
                moveTo(9f, 12f); lineTo(15f, 12f)
            }
        }.build()
    }

    val Plus: ImageVector by lazy {
        ImageVector.Builder("Plus", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.4f, strokeLineCap = StrokeCap.Round) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }.build()
    }

    val Check: ImageVector by lazy {
        ImageVector.Builder("Check", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
            }
        }.build()
    }

    val Search: ImageVector by lazy {
        ImageVector.Builder("Search", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                moveTo(11f, 4f)
                curveTo(14.87f, 4f, 18f, 7.13f, 18f, 11f)
                curveTo(18f, 14.87f, 14.87f, 18f, 11f, 18f)
                curveTo(7.13f, 18f, 4f, 14.87f, 4f, 11f)
                curveTo(4f, 7.13f, 7.13f, 4f, 11f, 4f)
                close()
                moveTo(16.2f, 16.2f); lineTo(20f, 20f)
            }
        }.build()
    }

    val Phone: ImageVector by lazy {
        ImageVector.Builder("Phone", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 4f); lineTo(9.5f, 4f); lineTo(11f, 8f); lineTo(8.8f, 9.8f)
                curveTo(9.8f, 12f, 12f, 14.2f, 14.2f, 15.2f)
                lineTo(16f, 13f); lineTo(20f, 14.5f); lineTo(20f, 17.5f)
                curveTo(20f, 19f, 18.8f, 20f, 17.2f, 20f)
                curveTo(10.5f, 19.6f, 4.4f, 13.5f, 4f, 6.8f)
                curveTo(4f, 5.2f, 5f, 4f, 6.5f, 4f)
                close()
            }
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder("Settings", 24.dp, 24.dp, 24f, 24f).apply {
            // Crisp gear outline with inner ring
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 9.2f)
                curveTo(13.55f, 9.2f, 14.8f, 10.45f, 14.8f, 12f)
                curveTo(14.8f, 13.55f, 13.55f, 14.8f, 12f, 14.8f)
                curveTo(10.45f, 14.8f, 9.2f, 13.55f, 9.2f, 12f)
                curveTo(9.2f, 10.45f, 10.45f, 9.2f, 12f, 9.2f)
                close()
                moveTo(10.3f, 3.2f); lineTo(13.7f, 3.2f); lineTo(14.2f, 5.5f)
                lineTo(16.2f, 6.4f); lineTo(18.2f, 5.0f); lineTo(20.6f, 7.4f); lineTo(19.2f, 9.4f)
                lineTo(20.1f, 11.4f); lineTo(22.4f, 11.9f); lineTo(22.4f, 12.1f)
                lineTo(20.1f, 12.6f); lineTo(19.2f, 14.6f); lineTo(20.6f, 16.6f); lineTo(18.2f, 19.0f)
                lineTo(16.2f, 17.6f); lineTo(14.2f, 18.5f); lineTo(13.7f, 20.8f); lineTo(10.3f, 20.8f)
                lineTo(9.8f, 18.5f); lineTo(7.8f, 17.6f); lineTo(5.8f, 19.0f); lineTo(3.4f, 16.6f)
                lineTo(4.8f, 14.6f); lineTo(3.9f, 12.6f); lineTo(1.6f, 12.1f); lineTo(1.6f, 11.9f)
                lineTo(3.9f, 11.4f); lineTo(4.8f, 9.4f); lineTo(3.4f, 7.4f); lineTo(5.8f, 5.0f)
                lineTo(7.8f, 6.4f); lineTo(9.8f, 5.5f); close()
            }
        }.build()
    }

    val Clock: ImageVector by lazy {
        ImageVector.Builder("Clock", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f)
                curveTo(16.4f, 4f, 20f, 7.6f, 20f, 12f)
                curveTo(20f, 16.4f, 16.4f, 20f, 12f, 20f)
                curveTo(7.6f, 20f, 4f, 16.4f, 4f, 12f)
                curveTo(4f, 7.6f, 7.6f, 4f, 12f, 4f)
                close()
                moveTo(12f, 7.5f); lineTo(12f, 12f); lineTo(15.2f, 13.8f)
            }
        }.build()
    }

    val AlertTriangle: ImageVector by lazy {
        ImageVector.Builder("AlertTriangle", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f); lineTo(20.5f, 19f); lineTo(3.5f, 19f); close()
                moveTo(12f, 10f); lineTo(12f, 13.5f)
                moveTo(12f, 16.3f); lineTo(12f, 16.5f)
            }
        }.build()
    }

    val Users: ImageVector by lazy {
        ImageVector.Builder("Users", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 5.5f)
                curveTo(10.66f, 5.5f, 12f, 6.84f, 12f, 8.5f)
                curveTo(12f, 10.16f, 10.66f, 11.5f, 9f, 11.5f)
                curveTo(7.34f, 11.5f, 6f, 10.16f, 6f, 8.5f)
                curveTo(6f, 6.84f, 7.34f, 5.5f, 9f, 5.5f)
                close()
                moveTo(3.5f, 19f)
                curveTo(3.5f, 15.8f, 6f, 13.8f, 9f, 13.8f)
                curveTo(12f, 13.8f, 14.5f, 15.8f, 14.5f, 19f)
                moveTo(16f, 6.2f)
                curveTo(17.4f, 6.6f, 18.2f, 7.8f, 18.2f, 9.2f)
                curveTo(18.2f, 10.6f, 17.4f, 11.7f, 16f, 12.1f)
                moveTo(16.8f, 14.4f)
                curveTo(18.9f, 14.9f, 20.5f, 16.7f, 20.5f, 19f)
            }
        }.build()
    }

    val Edit: ImageVector by lazy {
        ImageVector.Builder("Edit", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 20f); lineTo(8.5f, 19f); lineTo(19f, 8.5f); lineTo(15.5f, 5f); lineTo(5f, 15.5f); close()
                moveTo(13.5f, 7f); lineTo(17f, 10.5f)
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        ImageVector.Builder("Trash", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
                moveTo(10f, 11f); lineTo(10f, 16.5f)
                moveTo(14f, 11f); lineTo(14f, 16.5f)
            }
        }.build()
    }

    val ArrowBack: ImageVector by lazy {
        ImageVector.Builder("ArrowBack", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(19f, 12f); lineTo(5f, 12f)
                moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
            }
        }.build()
    }

    val ChevronRight: ImageVector by lazy {
        ImageVector.Builder("ChevronRight", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }.build()
    }

    val MoreVert: ImageVector by lazy {
        ImageVector.Builder("MoreVert", 24.dp, 24.dp, 24f, 24f).apply {
            listOf(6f, 12f, 18f).forEach { cy ->
                path(fill = SolidColor(Color.Black)) {
                    moveTo(12f, cy - 1.7f)
                    curveTo(12.94f, cy - 1.7f, 13.7f, cy - 0.94f, 13.7f, cy)
                    curveTo(13.7f, cy + 0.94f, 12.94f, cy + 1.7f, 12f, cy + 1.7f)
                    curveTo(11.06f, cy + 1.7f, 10.3f, cy + 0.94f, 10.3f, cy)
                    curveTo(10.3f, cy - 0.94f, 11.06f, cy - 1.7f, 12f, cy - 1.7f)
                    close()
                }
            }
        }.build()
    }

    val Cloud: ImageVector by lazy {
        ImageVector.Builder("Cloud", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6.5f, 18.5f)
                lineTo(17.5f, 18.5f)
                curveTo(19.99f, 18.5f, 22f, 16.49f, 22f, 14f)
                curveTo(22f, 11.78f, 20.4f, 9.93f, 18.3f, 9.57f)
                curveTo(17.7f, 6.4f, 14.92f, 4f, 11.58f, 4f)
                curveTo(8.11f, 4f, 5.26f, 6.57f, 4.82f, 9.91f)
                curveTo(3.2f, 10.52f, 2f, 12.08f, 2f, 13.92f)
                curveTo(2f, 16.45f, 4.01f, 18.5f, 6.5f, 18.5f)
                close()
            }
        }.build()
    }
}

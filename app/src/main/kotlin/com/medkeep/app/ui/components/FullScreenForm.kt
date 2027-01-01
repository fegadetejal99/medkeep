package com.medkeep.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.LocalCompactMode
import com.medkeep.app.ui.theme.LocalDimens
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft

/**
 * Shared rich full-screen Material 3 form wrapper replacing cramped AlertDialog popups.
 * Includes a solid white TopAppBar with vector back arrow, scrollable grouped-card body,
 * keyboard-safe imePadding(), inline error banner, and a sticky elevated Save footer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenFormDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    saveLabel: String = "Save",
    saveEnabled: Boolean = true,
    errorMessage: String? = null,
    onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val dimens = LocalDimens.current
    val compact = LocalCompactMode.current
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
                                    contentDescription = "Cancel",
                                    tint = SlateInk,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = SlateInk,
                                    maxLines = 1
                                )
                                if (!subtitle.isNullOrBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateMuted,
                                        maxLines = 1
                                    )
                                }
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dimens.screenPadH, vertical = if (compact) 8.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
                    ) {
                        if (!errorMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RedBg,
                                border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage,
                                    color = RedAlert,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.height(dimens.buttonHeight)
                            ) {
                                Text("Cancel", color = SlateMuted, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = onSave,
                                enabled = saveEnabled,
                                shape = RoundedCornerShape(dimens.cardRadius),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                                contentPadding = PaddingValues(vertical = if (compact) 8.dp else 13.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(dimens.buttonHeight)
                            ) {
                                Text(
                                    text = saveLabel,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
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
                    .padding(horizontal = dimens.screenPadH, vertical = dimens.screenPadV),
                verticalArrangement = Arrangement.spacedBy(dimens.itemGap),
                content = content
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun stylishFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color(0xFFF8FAFC),
    unfocusedContainerColor = Color(0xFFF8FAFC),
    focusedBorderColor = TealPrimary,
    unfocusedBorderColor = BorderSubtle,
    focusedLabelColor = TealDark,
    unfocusedLabelColor = SlateMuted
)

@Composable
fun FormSectionCard(
    title: String,
    icon: ImageVector? = null,
    iconBg: Color = TealSoft,
    iconTint: Color = TealDark,
    content: @Composable ColumnScope.() -> Unit
) {
    val dimens = LocalDimens.current
    val compact = LocalCompactMode.current
    Surface(
        shape = RoundedCornerShape(dimens.cardRadius),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle),
        shadowElevation = 0.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.cardPadH, vertical = dimens.cardPadV),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(iconBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted,
                    letterSpacing = 0.8.sp
                )
            }
            content()
        }
    }
}

@Composable
fun CollapsibleFormCard(
    title: String,
    summary: String = "",
    expanded: Boolean,
    onToggle: () -> Unit,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, BorderSubtle),
        shadowElevation = 0.5.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(TealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = TealDark,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = SlateInk,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (summary.isNotBlank()) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    text = if (expanded) "Hide" else "Edit",
                    style = MaterialTheme.typography.labelMedium,
                    color = TealDark,
                    fontWeight = FontWeight.SemiBold
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

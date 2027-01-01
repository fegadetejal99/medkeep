package com.medkeep.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.data.MedKeepSnapshot
import com.medkeep.app.domain.HealthTimelineEngine
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.domain.TimelineCategory
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.LocalDimens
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
fun HealthTimelineScreen(
    member: FamilyMember,
    snapshot: MedKeepSnapshot,
    onBack: () -> Unit
) {
    var category by remember { mutableStateOf<TimelineCategory?>(null) }
    val events = remember(snapshot, member.id, category) {
        val all = HealthTimelineEngine.buildForMember(snapshot, member.id)
        if (category == null) all else all.filter { it.category == category }
    }

    Scaffold(
        containerColor = SurfaceCanvas,
        topBar = {
            Column(modifier = Modifier.background(Color.White)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(MedIcons.ArrowBack, contentDescription = "Back", tint = SlateInk, modifier = Modifier.size(22.dp))
                        }
                    },
                    title = {
                        Column {
                            Text("Health Timeline", style = MaterialTheme.typography.titleLarge, color = SlateInk)
                            Text(member.name, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val chipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TealContainer,
                        selectedLabelColor = TealDark
                    )
                    FilterChip(
                        selected = category == null,
                        onClick = { category = null },
                        shape = RoundedCornerShape(999.dp),
                        colors = chipColors,
                        label = { Text("All", fontSize = 12.sp) }
                    )
                    TimelineCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            shape = RoundedCornerShape(999.dp),
                            colors = chipColors,
                            label = { Text(item.label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                HorizontalDivider(color = BorderSubtle)
            }
        }
    ) { padding ->
        val dimens = LocalDimens.current
    LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = dimens.screenPadH, vertical = dimens.screenPadV),
            verticalArrangement = Arrangement.spacedBy(dimens.itemGap)
        ) {
            if (events.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No timeline events yet for ${member.name}. Add prescriptions, medicines, lab reports, or vaccinations to build a chronological view.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(events, key = { it.id }) { event ->
                    val (badgeBg, badgeFg) = when (event.category) {
                        TimelineCategory.PRESCRIPTION -> Color(0xFFE0F2FE) to Color(0xFF0369A1)
                        TimelineCategory.MEDICINE -> TealSoft to TealDark
                        TimelineCategory.LAB -> Color(0xFFEDE9FE) to Color(0xFF5B21B6)
                        TimelineCategory.VACCINE -> Color(0xFFDCFCE7) to Color(0xFF166534)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 12.dp)
                                .size(10.dp)
                                .background(TealPrimary, CircleShape)
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = MedKeepRules.formatDisplayDate(event.dateIso),
                                        fontSize = 11.sp,
                                        color = SlateMuted,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                                        Text(
                                            text = event.category.label,
                                            color = badgeFg,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(event.title, style = MaterialTheme.typography.titleSmall, color = SlateInk)
                                if (event.subtitle.isNotBlank()) {
                                    Text(event.subtitle, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

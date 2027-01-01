package com.medkeep.app.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.medkeep.app.data.MedKeepSnapshot
import com.medkeep.app.domain.GlobalSearchEngine
import com.medkeep.app.domain.GlobalSearchHit
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.components.SearchField
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchDialog(
    snapshot: MedKeepSnapshot,
    authorizedMembers: List<FamilyMember>,
    onDismiss: () -> Unit,
    onSelectHit: (GlobalSearchHit) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val grouped = remember(snapshot, authorizedMembers, query) {
        GlobalSearchEngine.search(snapshot, authorizedMembers, query)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Scaffold(
            containerColor = SurfaceCanvas,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .statusBarsPadding()
                .navigationBarsPadding(),
            topBar = {
                Column(modifier = Modifier.background(Color.White)) {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(MedIcons.ArrowBack, contentDescription = "Close search", tint = SlateInk, modifier = Modifier.size(22.dp))
                            }
                        },
                        title = { Text("Search MedKeep", style = MaterialTheme.typography.titleLarge, color = SlateInk) },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                    )
                    SearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Medicines, symptoms, doctors, labs, family…",
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                    )
                    HorizontalDivider(color = BorderSubtle)
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (query.trim().length < 2) {
                    item {
                        Text(
                            "Search across all authorized family records — medicines (typo-tolerant), symptoms, prescriptions, lab reports, vaccines, and members.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else if (grouped.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "No records matched \"$query\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SlateMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    grouped.forEach { (section, hits) ->
                        item(key = "hdr_${section.name}") {
                            Text(
                                text = "${section.label.uppercase()} (${hits.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = TealDark,
                                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                            )
                        }
                        items(hits, key = { it.id }) { hit ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceCard,
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectHit(hit) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(hit.title, style = MaterialTheme.typography.titleSmall, color = SlateInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (hit.subtitle.isNotBlank()) {
                                            Text(hit.subtitle, style = MaterialTheme.typography.bodySmall, color = SlateMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Icon(MedIcons.ChevronRight, contentDescription = null, tint = SlateMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.medkeep.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.data.cloud.CloudSyncService
import com.medkeep.app.data.cloud.InvitationSummary
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.data.cloud.WorkspaceSummary
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealBright
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealDeep
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/**
 * Full-screen, opaque Material 3 Cloud Sync & Family Workspace screen.
 * Keeps technical server config completely hidden while using the built-in default backend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudWorkspaceScreen(
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val syncPaused = LocalVaultKeyStore.isCloudSyncPaused(context)
    val scope = rememberCoroutineScope()
    val roomDb = remember { MedKeepRoomDatabase.getInstance(context) }

    var cfg by remember { mutableStateOf(SupabaseConfigStore.load(context)) }
    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf(cfg.userEmail) }
    var password by remember { mutableStateOf("") }

    var familyName by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf(cfg.displayName) }
    var inviteCodeInput by remember { mutableStateOf("") }
    var generatedCode by remember { mutableStateOf<String?>(null) }

    var workspaces by remember { mutableStateOf<List<WorkspaceSummary>>(emptyList()) }
    var invitations by remember { mutableStateOf<List<InvitationSummary>>(emptyList()) }
    var showInvites by remember { mutableStateOf(false) }
    var showActivity by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val pendingOutbox by roomDb.syncOutboxDao().observePendingCount().collectAsState(initial = 0)
    var latestSyncError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingOutbox) {
        latestSyncError = if (pendingOutbox > 0) roomDb.syncOutboxDao().getLatestError() else null
    }
    val activityLogs by remember(cfg.activeFamilyId) {
        roomDb.medKeepDao().observeActivityLogs(cfg.activeFamilyId.ifBlank { "local-family" }, 40)
    }.collectAsState(initial = emptyList())

    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LaunchedEffect(cfg.isSignedIn, cfg.activeFamilyId) {
        if (cfg.isSignedIn) {
            runCatching { workspaces = CloudSyncService.listMyWorkspaces(context) }
                .onFailure { errorText = it.message ?: "Could not load family workspaces." }
        }
    }

    Scaffold(
        containerColor = SurfaceCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.background(Color.White)) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Text("←", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = SlateInk)
                        }
                    },
                    title = {
                        Text(
                            text = "Cloud & Family Sync",
                            style = MaterialTheme.typography.titleLarge,
                            color = SlateInk
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
                HorizontalDivider(color = BorderSubtle)
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!cfg.isSignedIn) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(TealDeep, TealPrimary, TealBright)))
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MedIcons.Cloud, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Text("Optional Family Cloud Sync", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Keep your family's medicines, blood pressure readings, and records in sync. Sensitive details are encrypted before upload; basic information needed to organize records may remain visible to the cloud service.",
                                color = Color(0xFFCCFBF1),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // Segmented Sign In / Sign Up pill toggle
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFF1F5F9),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(4.dp)) {
                                    SegmentPill("Sign In", !isSignUp, Modifier.weight(1f)) { isSignUp = false; errorText = null }
                                    SegmentPill("Sign Up", isSignUp, Modifier.weight(1f)) { isSignUp = true; errorText = null }
                                }
                            }

                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it; errorText = null },
                                label = { Text("Email address") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it; errorText = null },
                                label = { Text("Password (min 6 characters)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (!cfg.hasServerConfig) {
                                ErrorBanner("Cloud sync is not configured in this build.")
                            }
                            errorText?.let { ErrorBanner(it) }

                            Button(
                                enabled = !loading && cfg.hasServerConfig && email.isNotBlank() && password.length >= 6,
                                onClick = {
                                    loading = true; errorText = null
                                    scope.launch {
                                        runCatching {
                                            if (isSignUp) {
                                                val (next, needsConfirm) = CloudSyncService.signUp(context, cfg.projectUrl, cfg.anonKey, email, password)
                                                if (needsConfirm) {
                                                    onMessage("Check your email to confirm your account, then sign in.")
                                                    isSignUp = false
                                                } else {
                                                    cfg = next
                                                    onMessage("Account created!")
                                                }
                                            } else {
                                                cfg = CloudSyncService.signIn(context, cfg.projectUrl, cfg.anonKey, email, password)
                                                onMessage("Signed in as ${cfg.userEmail}")
                                            }
                                        }.onFailure { err -> errorText = err.message ?: "Authentication failed" }
                                        loading = false
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (loading) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White, modifier = Modifier.size(18.dp))
                                } else {
                                    Text(if (isSignUp) "Create Account" else "Sign In", modifier = Modifier.padding(vertical = 4.dp))
                                }
                            }

                            TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                                Text("Continue without signing in", color = SlateMuted)
                            }
                        }
                    }
                }
            } else if (cfg.activeFamilyId.isBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = GreenBg,
                        border = BorderStroke(1.dp, GreenOk.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(36.dp).clip(CircleShape).background(GreenOk.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(MedIcons.Check, contentDescription = null, tint = GreenOk, modifier = Modifier.size(18.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Signed in", style = MaterialTheme.typography.labelSmall, color = GreenOk)
                                Text(cfg.userEmail, style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Your Profile Name", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = { Text("Display name shown to family") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Create a Family Workspace", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            Text(
                                "Start a private encrypted workspace and invite family members to track medicines together.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            OutlinedTextField(
                                value = familyName,
                                onValueChange = { familyName = it },
                                label = { Text("Family workspace name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                enabled = !loading && familyName.isNotBlank() && displayName.isNotBlank(),
                                onClick = {
                                    loading = true; errorText = null
                                    scope.launch {
                                        runCatching {
                                            cfg = CloudSyncService.createFamilyWorkspace(context, familyName, displayName)
                                            onMessage(if (syncPaused) "Workspace created. Backup remains off." else "Family workspace created. Sync is enabled.")
                                        }.onFailure { errorText = it.message }
                                        loading = false
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Create Workspace", modifier = Modifier.padding(vertical = 4.dp)) }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Join Existing Family", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            Text(
                                "Have an 8-character invite code from a family member? Enter it below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                            OutlinedTextField(
                                value = inviteCodeInput,
                                onValueChange = {
                                    inviteCodeInput = it.uppercase()
                                        .filter { char -> char in '0'..'9' || char in 'A'..'F' }
                                        .take(8)
                                    errorText = null
                                },
                                label = { Text("8-character invite code") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                enabled = !loading && inviteCodeInput.length == 8 && displayName.isNotBlank(),
                                onClick = {
                                    loading = true; errorText = null
                                    scope.launch {
                                        runCatching {
                                            cfg = CloudSyncService.joinFamilyWorkspace(context, inviteCodeInput, displayName)
                                            onMessage("Joined ${cfg.activeFamilyName.ifBlank { "family workspace" }}!")
                                        }.onFailure { errorText = it.message }
                                        loading = false
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Join Workspace", modifier = Modifier.padding(vertical = 4.dp)) }
                        }
                    }
                }

                errorText?.let { msg -> item { ErrorBanner(msg) } }

                item {
                    TextButton(
                        onClick = { scope.launch { CloudSyncService.signOut(context); cfg = SupabaseConfigStore.load(context) } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Sign Out", color = RedAlert) }
                }
            } else {
                // Connected Workspace View
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(TealDeep, TealPrimary, TealBright)))
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(cfg.activeFamilyName.ifBlank { "Family Workspace" }, color = Color.White, style = MaterialTheme.typography.titleLarge)
                                Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.22f)) {
                                    Text(
                                        cfg.userRole.ifBlank { "MEMBER" },
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(cfg.userEmail, color = Color(0xFFCCFBF1), style = MaterialTheme.typography.bodySmall)
                            val lastSync = if (cfg.lastSyncedAtMs > 0L) timeFmt.format(Date(cfg.lastSyncedAtMs)) else "Not synced yet"
                            Text(
                                "Last refreshed: $lastSync  •  $pendingOutbox changes waiting",
                                color = Color.White.copy(alpha = 0.9f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                val remoteFp = workspaces.firstOrNull { it.familyId == cfg.activeFamilyId }?.vaultFingerprint.orEmpty()
                if (remoteFp.isNotBlank() && !LocalVaultKeyStore.verifyFingerprint(context, remoteFp)) {
                    item {
                        ErrorBanner("This device does not have this family's recovery key. Restore the family recovery bundle in Settings → Protect Cloud Health Data.")
                    }
                }
                latestSyncError?.let { syncErr ->
                    item {
                        ErrorBanner("Sync issue ($pendingOutbox pending): $syncErr")
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            enabled = !loading && !syncPaused,
                            onClick = {
                                loading = true; errorText = null
                                scope.launch {
                                    runCatching {
                                        cfg = CloudSyncService.syncNow(context)
                                        onMessage("Cloud data refreshed. Pending changes will sync in the background.")
                                    }.onFailure { errorText = it.message }
                                    loading = false
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (syncPaused) "Sync off" else if (loading) "Syncing..." else "Sync Now") }
                        OutlinedButton(
                            onClick = { showActivity = !showActivity },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text(if (showActivity) "Hide Activity" else "Activity Log") }
                    }
                }

                if (workspaces.size > 1) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Switch Workspace", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                                workspaces.forEach { ws ->
                                    val isActive = ws.familyId == cfg.activeFamilyId
                                    OutlinedButton(
                                        enabled = !loading && !isActive,
                                        onClick = {
                                            loading = true
                                            scope.launch {
                                                runCatching {
                                                    cfg = CloudSyncService.switchWorkspace(context, ws)
                                                    onMessage("Switched to ${ws.familyName}")
                                                }.onFailure { errorText = it.message }
                                                loading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(if (isActive) "${ws.familyName} (Active)" else "${ws.familyName} (${ws.role})")
                                    }
                                }
                            }
                        }
                    }
                }

                if (cfg.userRole == "OWNER") {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Invite Family Members", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        enabled = !loading,
                                        onClick = {
                                            loading = true; errorText = null
                                            scope.launch {
                                                runCatching {
                                                    val (code, _) = CloudSyncService.createInviteCode(context)
                                                    generatedCode = code
                                                }.onFailure { errorText = it.message }
                                                loading = false
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text("New Code") }
                                    OutlinedButton(
                                        enabled = !loading,
                                        onClick = {
                                            showInvites = !showInvites
                                            if (showInvites) {
                                                scope.launch {
                                                    runCatching { invitations = CloudSyncService.listInvitations(context) }
                                                        .onFailure { errorText = it.message }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { Text(if (showInvites) "Hide" else "Manage") }
                                }
                                generatedCode?.let { code ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = TealSoft, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text("Valid for 72 hours", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                                Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = TealDark)
                                            }
                                            Button(onClick = {
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, "Join our MedKeep family workspace (${cfg.activeFamilyName}) with invite code: $code")
                                                }
                                                context.startActivity(Intent.createChooser(share, "Share Invite Code"))
                                            }, shape = RoundedCornerShape(10.dp)) { Text("Share") }
                                        }
                                    }
                                }
                                if (showInvites) {
                                    if (invitations.isEmpty()) {
                                        Text("No invitations created yet.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                    } else {
                                        invitations.take(8).forEach { inv ->
                                            val expiresAtMs = runCatching { Instant.parse(inv.expiresAt).toEpochMilli() }.getOrNull()
                                            val status = when {
                                                inv.acceptedAt != null -> "Accepted"
                                                inv.revokedAt != null -> "Revoked"
                                                expiresAtMs != null && expiresAtMs <= System.currentTimeMillis() -> "Expired"
                                                else -> "Active"
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("Invitation · $status", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                                                    if (expiresAtMs != null && (status == "Active" || status == "Expired")) {
                                                        Text(
                                                            text = if (status == "Expired") "Expired ${timeFmt.format(Date(expiresAtMs))}"
                                                            else "Expires ${timeFmt.format(Date(expiresAtMs))}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = SlateMuted
                                                        )
                                                    }
                                                }
                                                if (status == "Active") {
                                                    TextButton(onClick = {
                                                        scope.launch {
                                                            runCatching {
                                                                CloudSyncService.revokeInvitation(context, inv.id)
                                                                invitations = CloudSyncService.listInvitations(context)
                                                                onMessage("Invitation revoked")
                                                            }.onFailure { errorText = it.message }
                                                        }
                                                    }) { Text("Revoke", color = RedAlert) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showActivity) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Recent Family Activity", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                                if (activityLogs.isEmpty()) {
                                    Text("No cloud activity yet.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                } else {
                                    activityLogs.take(20).forEach { log ->
                                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                            Text(log.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = SlateInk)
                                            Text("${log.actorName.ifBlank { "Member" }}  •  ${timeFmt.format(Date(log.createdAtMs))}", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                        }
                                        HorizontalDivider(color = BorderSubtle)
                                    }
                                }
                            }
                        }
                    }
                }

                errorText?.let { msg -> item { ErrorBanner(msg) } }

                item {
                    OutlinedButton(
                        onClick = { scope.launch { CloudSyncService.signOut(context); cfg = SupabaseConfigStore.load(context); generatedCode = null } },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Sign Out", color = RedAlert) }
                }
            }
        }
    }
}

@Composable
private fun SegmentPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(10.dp),
        color = if (selected) TealPrimary else Color.Transparent
    ) {
        Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else SlateMuted
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = RedBg,
        border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = RedAlert,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp)
        )
    }
}

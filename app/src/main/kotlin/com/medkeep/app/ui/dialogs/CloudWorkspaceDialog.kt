package com.medkeep.app.ui.dialogs

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.medkeep.app.data.cloud.CloudSyncService
import com.medkeep.app.data.cloud.InvitationSummary
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.data.cloud.WorkspaceSummary
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CloudWorkspaceDialog(
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roomDb = remember { MedKeepRoomDatabase.getInstance(context) }

    var cfg by remember { mutableStateOf(SupabaseConfigStore.load(context)) }
    var serverUrl by remember { mutableStateOf(cfg.projectUrl) }
    var publishableKey by remember { mutableStateOf(cfg.anonKey) }
    var showServerFields by remember { mutableStateOf(!cfg.hasServerConfig) }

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

    var loading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showActivity by remember { mutableStateOf(false) }

    val pendingOutbox by roomDb.syncOutboxDao().observePendingCount().collectAsState(initial = 0)
    val activityLogs by remember(cfg.activeFamilyId) {
        roomDb.medKeepDao().observeActivityLogs(cfg.activeFamilyId.ifBlank { "local-family" }, 40)
    }.collectAsState(initial = emptyList())

    val timeFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    LaunchedEffect(cfg.isSignedIn, cfg.activeFamilyId) {
        if (cfg.isSignedIn) {
            runCatching { workspaces = CloudSyncService.listMyWorkspaces(context) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cloud Sync & Family Workspace") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!cfg.isSignedIn) {
                    Text(
                        "Sign in to sync encrypted medicines, BP readings, records, and alerts across family devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { isSignUp = false; errorText = null }, modifier = Modifier.weight(1f)) {
                            Text("Sign In", fontWeight = if (!isSignUp) FontWeight.Bold else FontWeight.Normal)
                        }
                        OutlinedButton(onClick = { isSignUp = true; errorText = null }, modifier = Modifier.weight(1f)) {
                            Text("Sign Up", fontWeight = if (isSignUp) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    OutlinedTextField(email, { email = it; errorText = null }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it; errorText = null }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { showServerFields = !showServerFields }) {
                        Text(if (showServerFields) "Hide server config" else "Edit server config")
                    }
                    if (showServerFields) {
                        OutlinedTextField(serverUrl, { serverUrl = it }, label = { Text("Supabase Project URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(publishableKey, { publishableKey = it }, label = { Text("Publishable / Anon Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    if (errorText != null) Text(errorText!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
                    Button(
                        enabled = !loading && email.isNotBlank() && password.length >= 6 && serverUrl.startsWith("https://") && publishableKey.isNotBlank(),
                        onClick = {
                            loading = true; errorText = null
                            scope.launch {
                                runCatching {
                                    if (isSignUp) {
                                        val (next, needsConfirm) = CloudSyncService.signUp(context, serverUrl, publishableKey, email, password)
                                        if (needsConfirm) {
                                            onMessage("Check your email to confirm your account, then sign in.")
                                            isSignUp = false
                                        } else {
                                            cfg = next
                                            onMessage("Account created!")
                                        }
                                    } else {
                                        cfg = CloudSyncService.signIn(context, serverUrl, publishableKey, email, password)
                                        onMessage("Signed in as ${cfg.userEmail}")
                                    }
                                }.onFailure { err -> errorText = err.message ?: "Authentication failed" }
                                loading = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (loading) CircularProgressIndicator(strokeWidth = 2.dp) else Text(if (isSignUp) "Create Account" else "Sign In")
                    }
                } else if (cfg.activeFamilyId.isBlank()) {
                    Text("Signed in as ${cfg.userEmail}", style = MaterialTheme.typography.labelMedium, color = TealDark)
                    OutlinedTextField(displayName, { displayName = it }, label = { Text("Your display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    HorizontalDivider()
                    Text("Create a New Family Workspace", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                    OutlinedTextField(familyName, { familyName = it }, label = { Text("Family name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = !loading && familyName.isNotBlank() && displayName.isNotBlank(),
                        onClick = {
                            loading = true; errorText = null
                            scope.launch {
                                runCatching {
                                    cfg = CloudSyncService.createFamilyWorkspace(context, familyName, displayName)
                                    onMessage("Family workspace created & local data queued for sync!")
                                }.onFailure { errorText = it.message }
                                loading = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Create Workspace") }
                    HorizontalDivider()
                    Text("Or Join with Invite Code", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                    OutlinedTextField(inviteCodeInput, { inviteCodeInput = it.uppercase() }, label = { Text("8-character invite code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        enabled = !loading && inviteCodeInput.trim().length >= 6 && displayName.isNotBlank(),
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
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Join Workspace") }
                    if (errorText != null) Text(errorText!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        scope.launch { CloudSyncService.signOut(context); cfg = SupabaseConfigStore.load(context) }
                    }) { Text("Sign Out", color = RedAlert) }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GreenBg,
                        border = BorderStroke(1.dp, GreenOk.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(cfg.activeFamilyName.ifBlank { "Family Workspace" }, style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            Text("${cfg.userEmail}  |  ${cfg.userRole.ifBlank { "MEMBER" }}", style = MaterialTheme.typography.bodySmall, color = GreenOk)
                            val lastSync = if (cfg.lastSyncedAtMs > 0L) timeFmt.format(Date(cfg.lastSyncedAtMs)) else "Not synced yet"
                            Text("Last synced: $lastSync  |  Pending: $pendingOutbox", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                    }

                    if (workspaces.size > 1) {
                        Text("Switch Workspace", style = MaterialTheme.typography.labelMedium, color = SlateInk)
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
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isActive) "${ws.familyName} (Active)" else "${ws.familyName} (${ws.role})")
                            }
                        }
                    }

                    val localFp = remember { LocalVaultKeyStore.getFingerprint(context) }
                    val remoteFp = workspaces.firstOrNull { it.familyId == cfg.activeFamilyId }?.vaultFingerprint.orEmpty()
                    if (remoteFp.isNotBlank() && !LocalVaultKeyStore.verifyFingerprint(context, remoteFp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Vault key fingerprint mismatch! Import the family recovery bundle in Settings → Encryption. Local: ${localFp.take(9)}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = RedAlert,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            enabled = !loading,
                            onClick = {
                                loading = true; errorText = null
                                scope.launch {
                                    runCatching {
                                        cfg = CloudSyncService.syncNow(context)
                                        onMessage("Synced with family cloud")
                                    }.onFailure { errorText = it.message }
                                    loading = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (loading) "Syncing..." else "Sync Now") }
                        OutlinedButton(onClick = { showActivity = !showActivity }, modifier = Modifier.weight(1f)) {
                            Text(if (showActivity) "Hide Activity" else "Activity Log")
                        }
                    }

                    if (cfg.userRole == "OWNER") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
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
                                modifier = Modifier.weight(1f)
                            ) { Text("New Invite") }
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
                                modifier = Modifier.weight(1f)
                            ) { Text(if (showInvites) "Hide Invites" else "Manage Invites") }
                        }
                        generatedCode?.let { code ->
                            Surface(shape = RoundedCornerShape(10.dp), color = TealSoft, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Invite Code (valid 72h)", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                                        Text(code, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TealDark)
                                    }
                                    TextButton(onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Join our MedKeep family workspace (${cfg.activeFamilyName}) with invite code: $code")
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Invite Code"))
                                    }) { Text("Share") }
                                }
                            }
                        }
                        if (showInvites) {
                            if (invitations.isEmpty()) {
                                Text("No invitations created yet.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                            } else {
                                invitations.take(8).forEach { inv ->
                                    val status = when {
                                        inv.acceptedAt != null -> "Accepted"
                                        inv.revokedAt != null -> "Revoked"
                                        else -> "Active"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${inv.id.take(8)}…  •  $status", style = MaterialTheme.typography.bodySmall, color = SlateInk)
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

                    if (showActivity) {
                        HorizontalDivider()
                        Text("Recent Family Activity", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                        if (activityLogs.isEmpty()) {
                            Text("No cloud activity yet.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        } else {
                            activityLogs.take(15).forEach { log ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, BorderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(log.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = SlateInk)
                                        Text("${log.actorName.ifBlank { "Member" }}  |  ${timeFmt.format(Date(log.createdAtMs))}", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                                    }
                                }
                            }
                        }
                    }

                    if (errorText != null) Text(errorText!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        scope.launch { CloudSyncService.signOut(context); cfg = SupabaseConfigStore.load(context); generatedCode = null }
                    }) { Text("Sign Out", color = RedAlert) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

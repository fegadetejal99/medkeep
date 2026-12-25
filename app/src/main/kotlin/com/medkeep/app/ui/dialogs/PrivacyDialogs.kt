package com.medkeep.app.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.security.ErasureReceipt
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.security.PrivacyErasureManager
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.RedBg
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.launch

@Composable
fun EncryptionVaultDialog(
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var e2eeEnabled by remember { mutableStateOf(LocalVaultKeyStore.isEncryptionEnabled(context)) }
    var fingerprint by remember { mutableStateOf(LocalVaultKeyStore.getFingerprint(context)) }
    var passphrase by remember { mutableStateOf("") }
    var importBundle by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Zero-Knowledge Encryption") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Encrypt Cloud Data (AES-256-GCM)", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                        Text(
                            "Clinical text & uploaded files are encrypted on this device before leaving it. Nobody on the server can read them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }
                    Switch(
                        checked = e2eeEnabled,
                        onCheckedChange = {
                            e2eeEnabled = it
                            LocalVaultKeyStore.setEncryptionEnabled(context, it)
                        }
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TealSoft,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("SHA-256 Key Fingerprint", style = MaterialTheme.typography.labelSmall, color = SlateMuted)
                        Text(
                            text = fingerprint,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall,
                            color = TealDark
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("MedKeep Key Fingerprint", fingerprint))
                                onMessage("Fingerprint copied")
                            }) { Text("Copy Fingerprint") }
                        }
                    }
                }

                Text(
                    "Note: Internal UUIDs, stock numbers, and slot timestamps remain non-encrypted structural metadata so atomic dose conflict checks continue to work.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted
                )

                HorizontalDivider()

                Text("Share Key With Another Family Device", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it; error = null },
                    label = { Text("Vault passphrase (min 8 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = passphrase.length >= 8,
                    onClick = {
                        runCatching {
                            val bundle = LocalVaultKeyStore.exportKeyBundle(context, passphrase)
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "MedKeep Encrypted Vault Key")
                                putExtra(Intent.EXTRA_TEXT, bundle)
                            }
                            context.startActivity(Intent.createChooser(share, "Share Encrypted Recovery Key"))
                        }.onFailure { error = it.message }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Export Recovery Bundle") }

                TextButton(onClick = { showImport = !showImport }) {
                    Text(if (showImport) "Hide Import" else "Import Recovery Bundle on This Device")
                }
                if (showImport) {
                    OutlinedTextField(
                        value = importBundle,
                        onValueChange = { importBundle = it; error = null },
                        label = { Text("Paste Recovery Bundle JSON") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        enabled = passphrase.length >= 8 && importBundle.isNotBlank(),
                        onClick = {
                            runCatching {
                                val nextFp = LocalVaultKeyStore.importKeyBundle(context, importBundle, passphrase)
                                fingerprint = nextFp
                                showImport = false
                                importBundle = ""
                                onMessage("Vault key imported & fingerprint verified!")
                            }.onFailure { error = it.message }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Verify Fingerprint & Import Key") }
                }
                if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun DataErasureDialog(
    onDismiss: () -> Unit,
    onDataErased: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cfg = remember { SupabaseConfigStore.load(context) }
    val offlineOnly = remember { LocalVaultKeyStore.isOfflineOnlyMode(context) }

    var eraseCloud by remember { mutableStateOf(cfg.isSignedIn && !offlineOnly) }
    var eraseOwnedFamily by remember { mutableStateOf(true) }
    var confirmInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var receipt by remember { mutableStateOf<ErasureReceipt?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Data Erasure Request") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (receipt != null) {
                    val r = receipt!!
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GreenBg,
                        border = BorderStroke(1.dp, GreenOk.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Erasure Completed", style = MaterialTheme.typography.titleSmall, color = GreenOk)
                            Text("Request ID: ${r.requestId}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            Text("Scope: ${r.scope}", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                            Text(r.summary, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "MedKeep Data Erasure Receipt")
                                putExtra(Intent.EXTRA_TEXT, r.toShareableText())
                            }
                            context.startActivity(Intent.createChooser(send, "Share Erasure Receipt"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Share / Save Compliance Receipt") }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RedBg,
                        border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Permanent compliance action (GDPR / DPDP). Local databases, cached medical files, session tokens, and your encryption key will be cryptographically shredded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RedAlert,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    if (cfg.isSignedIn && !offlineOnly) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = eraseCloud, onCheckedChange = { eraseCloud = it })
                            Text("Also submit cloud data erasure request", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                        }
                        if (eraseCloud) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = eraseOwnedFamily, onCheckedChange = { eraseOwnedFamily = it })
                                Text("Delete family workspace(s) I own", style = MaterialTheme.typography.bodySmall, color = SlateInk)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = confirmInput,
                        onValueChange = { confirmInput = it.uppercase(); error = null },
                        label = { Text("Type DELETE to confirm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) Text(error!!, color = RedAlert, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        dismissButton = {
            if (receipt == null) {
                TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
            }
        },
        confirmButton = {
            if (receipt != null) {
                Button(onClick = { onDataErased(); onDismiss() }) { Text("Close") }
            } else {
                Button(
                    enabled = !busy && confirmInput.trim() == "DELETE",
                    colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                    onClick = {
                        busy = true; error = null
                        scope.launch {
                            runCatching {
                                if (eraseCloud && cfg.isSignedIn && !offlineOnly) {
                                    PrivacyErasureManager.requestCloudAndLocalErasure(context, eraseOwnedFamily)
                                } else {
                                    PrivacyErasureManager.eraseAllLocalData(context)
                                }
                            }.onSuccess { done ->
                                receipt = done
                                onDataErased()
                                onMessage("Data erasure completed")
                            }.onFailure { err ->
                                error = err.message ?: "Erasure failed"
                            }
                            busy = false
                        }
                    }
                ) { Text(if (busy) "Erasing..." else "Permanently Erase") }
            }
        }
    )
}

package com.captaintorch.vault.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.captaintorch.vault.R
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

sealed interface Gate {
    data object Locked : Gate
    data object Unlocked : Gate
    data object NoScreenLock : Gate
    data class Broken(val reason: String) : Gate
}

@Composable
fun GateScreen(gate: Gate, onUnlock: () -> Unit, onEraseVault: () -> Unit) {
    val ctx = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (gate) {
                Gate.Locked -> {
                    LaunchedEffect(Unit) { onUnlock() }
                    Image(
                        painterResource(R.drawable.ic_launcher_foreground), contentDescription = "TorchKeep logo",
                        modifier = Modifier.size(120.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF2E4A7A)),
                    )
                    Spacer(Modifier.height(20.dp))
                    Text("TorchKeep is locked", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Cards are encrypted with a key in your phone's secure hardware. It opens only with your fingerprint or screen lock.",
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(28.dp))
                    Button(onClick = onUnlock) {
                        Icon(Icons.Default.Fingerprint, null); Text("  Unlock")
                    }
                }

                Gate.NoScreenLock -> {
                    Icon(Icons.Default.Lock, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(16.dp))
                    Text("Set a screen lock first", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "TorchKeep only works on a phone with a PIN, pattern or password. Your cards are tied to it, so nobody holding your unlocked-looking phone can open them.",
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(28.dp))
                    Button(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Open security settings") }
                }

                is Gate.Broken -> BrokenContent(gate.reason, onUnlock, onEraseVault)

                Gate.Unlocked -> Unit
            }
        }
    }
}

@Composable
private fun BrokenContent(reason: String, onRetry: () -> Unit, onEraseVault: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Icon(Icons.Default.GppBad, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.error)
    Spacer(Modifier.height(16.dp))
    Text("Vault can't be opened", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(8.dp))
    Text(reason, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    Text(
        "If you have an encrypted backup file, erase the vault, set it up again, then use Import backup.",
        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(28.dp))
    // A one-off error (e.g. the phone was still locking/unlocking) must never leave Erase as the only way out.
    Button(onClick = onRetry) {
        Icon(Icons.Default.Fingerprint, null); Text("  Try again")
    }
    Spacer(Modifier.height(12.dp))
    Button(
        onClick = { confirm = true },
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
    ) { Text("Erase vault and start fresh") }

    if (confirm) {
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Erase everything?") },
            text = {
                Column {
                    Text("All saved cards on this phone are deleted for good. Type ERASE to confirm.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(typed, { typed = it }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = { confirm = false; onEraseVault() }, enabled = typed.trim() == "ERASE") { Text("Erase") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

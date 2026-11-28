package com.kn.explorer.ui.tools

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kn.explorer.R
import com.kn.explorer.data.Vault
import com.kn.explorer.data.VaultEntry
import com.kn.explorer.ui.common.Help
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VaultScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var unlocked by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf(Vault.list()) }
    // Locks again and wipes the viewing cache when you leave
    DisposableEffect(Unit) { onDispose { Vault.clearCache() } }

    Column(Modifier.fillMaxSize()) {
        ToolHeader(stringResource(R.string.vault_title), Help.VAULT, onBack)
        if (!unlocked) {
            PinGate(onUnlocked = { unlocked = true; items = Vault.list() })
        } else if (items.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.Lock, null, tint = KnColors.Muted)
                Text(stringResource(R.string.vault_empty), color = KnColors.Muted, modifier = Modifier.padding(top = 12.dp))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(items, key = { it.id }) { e ->
                    Row(Modifier.fillMaxWidth().clickable {
                        scope.launch {
                            val f = withContext(Dispatchers.IO) { runCatching { Vault.open(e) }.getOrNull() }
                            if (f != null) FileOpener.open(context, f) else Toast.makeText(context, R.string.vault_error, Toast.LENGTH_SHORT).show()
                        }
                    }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, null, tint = KnColors.Turquoise)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Formatter.formatShortFileSize(context, e.size), color = KnColors.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { runCatching { Vault.restore(e) } }
                                items = Vault.list()
                                Toast.makeText(context, R.string.vault_restored, Toast.LENGTH_SHORT).show()
                            }
                        }) { Icon(Icons.Outlined.Restore, stringResource(R.string.vault_restore), tint = KnColors.Muted) }
                        IconButton(onClick = { Vault.remove(e); items = Vault.list() }) { Icon(Icons.Outlined.Delete, null, tint = KnColors.Danger) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinGate(onUnlocked: () -> Unit) {
    val creating = remember { !Vault.hasPin() }
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableIntStateOf(0) }
    val kb = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text(stringResource(if (creating) R.string.vault_create_pin else R.string.vault_enter_pin), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8); error = 0 }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = kb, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        if (creating) OutlinedTextField(again, { again = it.filter(Char::isDigit).take(8); error = 0 }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = kb, placeholder = { Text(stringResource(R.string.vault_repeat_pin)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        if (error != 0) Text(stringResource(error), color = KnColors.Danger, modifier = Modifier.padding(top = 8.dp))
        Button(
            onClick = {
                if (creating) {
                    if (pin.length < 4) error = R.string.vault_pin_short
                    else if (pin != again) error = R.string.vault_pin_mismatch
                    else { Vault.setPin(pin); onUnlocked() }
                } else if (Vault.checkPin(pin)) onUnlocked() else error = R.string.vault_pin_wrong
            },
            colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = KnColors.Background),
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        ) { Text(stringResource(R.string.vault_unlock)) }
    }
}

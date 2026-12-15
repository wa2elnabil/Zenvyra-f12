package com.zenvyra.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.zenvyra.app.data.model.DetectedImport
import com.zenvyra.app.data.model.ImportRequests

/**
 * One dialog for everything: paste a server link (or several), or a subscription URL.
 * The kind is detected as you type; subscription-only options appear only when needed.
 */
@Composable
fun ImportDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    /** text, subscription name, custom headers */
    onImport: (String, String, String) -> Unit,
    onScanQr: (() -> Unit)? = null
) {
    var text by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var headers by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val detected = remember(text) { ImportRequests.detect(text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Server link or subscription URL") },
                    placeholder = { Text("vless://…  vmess://…  or  https://…") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(
                    onClick = { clipboard.getText()?.text?.let { text = it } }
                ) { Text("Paste from clipboard") }
                if (onScanQr != null) {
                    TextButton(onClick = onScanQr) { Text("Scan QR code") }
                }

                val (message, isError) = when (detected) {
                    is DetectedImport.Links -> {
                        val kinds = detected.links
                            .groupingBy { it.substringBefore("://").lowercase() }
                            .eachCount()
                            .entries
                            .joinToString(", ") { "${it.value} × ${it.key}" }
                        "Server link${if (detected.links.size == 1) "" else "s"} detected ($kinds)" to false
                    }
                    is DetectedImport.SubscriptionUrl ->
                        "Subscription URL detected. Every server in it will be imported." to false
                    DetectedImport.Unknown -> if (text.isBlank()) {
                        "Supports share links, subscription URLs, Clash YAML, SIP008 JSON, or Xray outbound JSON." to false
                    } else {
                        "Not recognized: paste a vless://, vmess://, trojan://, ss://, hysteria2:// link or an https:// subscription URL." to true
                    }
                }
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (detected is DetectedImport.SubscriptionUrl) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = headers,
                        onValueChange = { headers = it },
                        label = { Text("Custom headers (optional)") },
                        placeholder = { Text("X-Device-Id: my-phone") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "One Name: Value per line, or JSON. Example: User-Agent: {ua}  and  X-HWID: {hwid}. Stored on this phone and included in backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onImport(text, name, headers) },
                enabled = detected !is DetectedImport.Unknown && !busy
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (detected is DetectedImport.SubscriptionUrl) "Add subscription" else "Import")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

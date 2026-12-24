package com.sojibhuiya.jarves.ui.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sojibhuiya.jarves.noor.NoorLinkClient
import com.sojibhuiya.jarves.noor.NoorLinkException
import com.sojibhuiya.jarves.noor.NoorMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

@Composable
internal fun NoorLinkCard() {
    val context = LocalContext.current.applicationContext
    val client = remember { NoorLinkClient(context) }
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Not connected") }
    var error by remember { mutableStateOf("") }
    var lastSync by remember { mutableStateOf("Never") }
    var messages by remember { mutableStateOf<List<NoorMessage>>(emptyList()) }

    LaunchedEffect(Unit) {
        token = client.savedToken()
        if (token != null) status = "Connected · checking sync"
    }

    LaunchedEffect(token) {
        val activeToken = token ?: return@LaunchedEffect
        while (true) {
            try {
                client.heartbeat(activeToken)
                status = "Online · v0.0.99"
                error = ""
                try {
                    messages = client.inbox(activeToken)
                    lastSync = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date())
                } catch (syncError: Exception) {
                    error = "Online, but inbox sync failed: " + (syncError.message ?: "Unknown error")
                }
            } catch (e: Exception) {
                status = "Offline"
                error = e.message ?: "Could not reach Noor."
            }
            delay(45_000)
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Noor Link", style = MaterialTheme.typography.titleLarge)
            Text("Connect this app to Noor MCP and receive messages.", style = MaterialTheme.typography.bodyMedium)
            Text(status, style = MaterialTheme.typography.titleSmall)
            if (token == null) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isLetterOrDigit).take(8).uppercase() },
                    label = { Text("8-character pairing code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = code.length == 8 && !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            error = ""
                            try {
                                token = client.pair(code)
                                code = ""
                                status = "Paired — syncing"
                            } catch (e: Exception) {
                                status = "Not connected"
                                error = e.message ?: "Pairing failed. Check the code and try again."
                            } finally { busy = false }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (busy) "Pairing…" else "Pair with Noor") }
            } else {
                Text("Last sync: $lastSync", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    scope.launch {
                        client.clearToken()
                        token = null
                        messages = emptyList()
                        status = "Not connected"
                        lastSync = "Never"
                    }
                }) { Text("Disconnect") }
            }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            if (messages.isNotEmpty()) {
                Text("Messages from Noor", style = MaterialTheme.typography.titleMedium)
                messages.forEach { message ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(message.text, style = MaterialTheme.typography.bodyMedium)
                            if (message.id.isNotBlank()) {
                                TextButton(onClick = {
                                    val activeToken = token ?: return@TextButton
                                    scope.launch {
                                        try {
                                            client.report(activeToken, listOf(
                                                JSONObject().put("kind", "ack")
                                                    .put("message_id", message.id)
                                                    .put("status", "received")
                                            ))
                                        } catch (e: Exception) {
                                            error = e.message ?: "Could not acknowledge the message."
                                        }
                                    }
                                }) { Text("Acknowledge") }
                            }
                        }
                    }
                }
            } else if (token != null) {
                Text("No new Noor messages.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}


/** Compact Home overlay: Noor messages remain visible without opening Plugins. */
@Composable
fun NoorHomeInbox() {
    val context = LocalContext.current.applicationContext
    val client = remember { NoorLinkClient(context) }
    var messages by remember { mutableStateOf<List<NoorMessage>>(emptyList()) }
    var syncError by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val saved = client.savedToken() ?: return@LaunchedEffect
        while (true) {
            try {
                client.heartbeat(saved)
                messages = client.inbox(saved)
                syncError = ""
            } catch (e: Exception) {
                syncError = e.message ?: "Noor sync failed."
            }
            delay(45_000)
        }
    }
    if (messages.isNotEmpty() || syncError.isNotBlank()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Noor", style = MaterialTheme.typography.titleSmall)
                if (syncError.isNotBlank()) {
                    Text("Sync issue: $syncError", color = MaterialTheme.colorScheme.error)
                }
                messages.take(3).forEach { message ->
                    Text(message.text, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.sojibhuiya.jarves.noor.NoorLinkConnection
import com.sojibhuiya.jarves.noor.NoorLinkException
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
    var tokenLoaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val connection by NoorLinkConnection.status.collectAsState()
    var status by remember { mutableStateOf("Checking Noor connection…") }
    var error by remember { mutableStateOf("") }
    var lastSync by remember { mutableStateOf("Never") }

    LaunchedEffect(Unit) {
        token = client.savedToken()
        tokenLoaded = true
        if (token != null) {
            status = if (connection.online) "Online · v0.0.101" else "Checking Noor connection…"
            val lastSuccessMillis = connection.lastSuccessMillis
            if (lastSuccessMillis != null) {
                lastSync = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                    .format(Date(lastSuccessMillis))
            }
        } else status = "Not connected"
    }

    LaunchedEffect(token) {
        val activeToken = token ?: return@LaunchedEffect
        while (true) {
            runCatching { client.heartbeat(activeToken) }
            delay(45_000)
        }
    }

    LaunchedEffect(token, connection) {
        status = when {
            token == null -> "Not connected"
            connection.online && connection.lastInboxMillis != null -> "Online · v0.0.101"
            connection.online -> "Online · waiting for inbox sync"
            connection.lastSuccessMillis != null -> "Recently online · checking"
            else -> "Checking Noor connection…"
        }
        error = connection.error.orEmpty()
        connection.lastSuccessMillis?.let { successMillis ->
            lastSync = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                .format(Date(successMillis))
        }
        connection.lastInboxMillis?.let { inboxMillis ->
            lastSync = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                .format(Date(inboxMillis))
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
            if (!tokenLoaded) {
                Text("Checking saved pairing…", style = MaterialTheme.typography.bodySmall)
            } else if (token == null) {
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
                        status = "Not connected"
                        lastSync = "Never"
                    }
                }) { Text("Disconnect") }
            }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)

        }
    }
}


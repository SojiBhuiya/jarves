package com.sojibhuiya.jarves.ui.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sojibhuiya.jarves.noor.NoorLinkClient
import com.sojibhuiya.jarves.noor.NoorLinkConnection
import com.sojibhuiya.jarves.ui.components.MuseAlertDialog
import com.sojibhuiya.jarves.ui.components.MusePrimaryButton
import com.sojibhuiya.jarves.ui.components.MuseSecondaryButton
import com.sojibhuiya.jarves.ui.components.MuseTextField
import com.sojibhuiya.jarves.ui.theme.MuseColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Noor Link details, reached from its connector row.
 *
 * The old pairing card is intentionally retained as a dialog rather than as a separate card on
 * the Plugins page. The token stays in memory only for the existing heartbeat operation; it is
 * never put into a Text composable, a log statement, or an error message.
 */
@Composable
internal fun NoorLinkDetailsDialog(
    client: NoorLinkClient,
    connected: Boolean,
    onDismiss: () -> Unit,
    onConnectionChanged: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    val connection by NoorLinkConnection.status.collectAsState()
    var code by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<String?>(null) }
    var tokenLoaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var lastSync by remember { mutableStateOf("Never") }

    LaunchedEffect(client) {
        val saved = runCatching { client.savedToken() }.getOrNull()
        token = saved
        tokenLoaded = true
        if (saved == null) onConnectionChanged(false)
        connection.lastSuccessMillis?.let { successMillis ->
            lastSync = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                .format(Date(successMillis))
        }
    }

    // Preserve the pairing card's heartbeat while its details are open. The app-level Noor
    // inbox/heartbeat loop remains independent and continues when this dialog is closed.
    LaunchedEffect(token) {
        val activeToken = token ?: return@LaunchedEffect
        while (true) {
            runCatching { client.heartbeat(activeToken) }
            delay(45_000)
        }
    }

    LaunchedEffect(tokenLoaded, token, connection) {
        lastSync = when {
            connection.lastInboxMillis != null -> DateFormat.getDateTimeInstance(
                DateFormat.SHORT,
                DateFormat.MEDIUM
            ).format(Date(connection.lastInboxMillis!!))
            connection.lastSuccessMillis != null -> DateFormat.getDateTimeInstance(
                DateFormat.SHORT,
                DateFormat.MEDIUM
            ).format(Date(connection.lastSuccessMillis!!))
            else -> "Never"
        }
        error = connection.error.orEmpty()
    }

    val status = when {
        !tokenLoaded -> "Checking saved pairing…"
        token == null -> "Not connected"
        connection.online && connection.lastInboxMillis != null -> "Online · receiving messages"
        connection.online -> "Online · waiting for inbox sync"
        connection.lastSuccessMillis != null -> "Recently online · checking"
        else -> "Checking Noor connection…"
    }

    MuseAlertDialog(
        onDismissRequest = onDismiss,
        title = "Noor Link",
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Connect this app to Noor MCP and receive messages.",
                    color = MuseColors.TextSecondary,
                    fontSize = 14.sp
                )
                Text(
                    text = status,
                    color = if (token != null && connection.online) MuseColors.Success else MuseColors.TextMuted,
                    fontSize = 13.sp
                )
                if (!tokenLoaded) {
                    Text(
                        text = "Checking saved pairing…",
                        color = MuseColors.TextMuted,
                        fontSize = 12.sp
                    )
                } else if (token == null) {
                    MuseTextField(
                        value = code,
                        onValueChange = { code = it.filter(Char::isLetterOrDigit).take(8).uppercase() },
                        placeholder = "8-character pairing code",
                        modifier = Modifier.fillMaxWidth()
                    )
                    MusePrimaryButton(
                        text = if (busy) "Pairing…" else "Pair with Noor",
                        enabled = code.length == 8 && !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                error = ""
                                try {
                                    token = client.pair(code)
                                    code = ""
                                    onConnectionChanged(true)
                                } catch (e: Exception) {
                                    error = e.message ?: "Pairing failed. Check the code and try again."
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Enter the code shown in Noor. Your pairing token is never displayed.",
                        color = MuseColors.TextMuted,
                        fontSize = 12.sp
                    )
                } else {
                    Text(
                        text = "Last sync: $lastSync",
                        color = MuseColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    MuseSecondaryButton(
                        text = "Disconnect",
                        onClick = {
                            scope.launch {
                                client.clearToken()
                                token = null
                                lastSync = "Never"
                                onConnectionChanged(false)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (error.isNotBlank()) {
                    Text(text = error, color = MuseColors.Danger, fontSize = 12.sp)
                }
                if (connected && token == null && tokenLoaded) {
                    // The parent will receive the honest disconnected state from the load above.
                    Spacer(Modifier.height(1.dp))
                }
            }
        }
    )
}

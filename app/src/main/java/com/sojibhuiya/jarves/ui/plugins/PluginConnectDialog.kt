package com.sojibhuiya.jarves.ui.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import com.sojibhuiya.jarves.plugins.PluginConnect
import com.sojibhuiya.jarves.plugins.PluginRegistry
import com.sojibhuiya.jarves.storage.ApiProvidersModule
import com.sojibhuiya.jarves.storage.PrefKeys
import com.sojibhuiya.jarves.storage.jarvesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 0.2.42 — the Connect flow, opened from a plugin card.
 *
 * Tap Connect, sign in to the service itself, come back Connected. The
 * dialog walks the steps and says honestly where it stops:
 *
 * Facebook / Messenger — one shared Page connection. Needs a Meta app ID
 * (nobody has created a Meta app for Jarves yet). Once the app ID is saved,
 * the Facebook sign-in page opens, the Page is picked, and the Page token
 * is saved encrypted. Facebook and Messenger then both show Connected.
 *
 * Shopify — needs a store, a paid plan and a card, plus a Shopify Partner
 * app. Even after the sign-in page sends its code back, the last step —
 * turning the code into a token — needs the Jarves server, which is not
 * set up yet. So Shopify stops honestly there: nothing is saved, and it
 * stays Blocked.
 *
 * Closing the dialog cancels the sign-in: nothing is saved, nothing is
 * marked connected. No token is ever pasted by hand, and no connection is
 * ever claimed that the provider did not grant.
 */
@Composable
fun PluginConnectDialog(
    pluginId: String,
    onDismiss: () -> Unit,
    onConnected: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by context.jarvesDataStore.data.collectAsState(initial = null)
    val cipher = remember { ApiProvidersModule.credentialCipher() }

    val isShopify = pluginId == PluginRegistry.ID_SHOPIFY
    val isWhatsApp = pluginId == PluginRegistry.ID_WHATSAPP
    val isMessenger = pluginId == PluginRegistry.ID_MESSENGER
    val displayName = when (pluginId) {
        PluginRegistry.ID_FACEBOOK -> "Facebook Page"
        PluginRegistry.ID_MESSENGER -> "Messenger"
        PluginRegistry.ID_SHOPIFY -> "Shopify"
        PluginRegistry.ID_WHATSAPP -> "WhatsApp"
        else -> pluginId
    }

    var step by remember { mutableStateOf(ConnectStep.Setup) }
    var appIdInput by remember { mutableStateOf("") }
    var storeInput by remember { mutableStateOf("") }
    var clientIdInput by remember { mutableStateOf("") }
    var inputsLoaded by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var authUrl by remember { mutableStateOf<String?>(null) }
    var authState by remember { mutableStateOf("") }
    var pageList by remember { mutableStateOf<List<PluginConnect.FacebookPage>>(emptyList()) }
    var connectedPageName by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var codeCopied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var voiceIdInput by remember { mutableStateOf("") }
    val whatsAppClient = remember { com.sojibhuiya.jarves.whatsapp.WhatsAppClient(context) }

    val savedAppId = prefs?.get(PrefKeys.FACEBOOK_APP_ID).orEmpty()
    val savedStore = prefs?.get(PrefKeys.SHOPIFY_STORE_URL).orEmpty()
    val savedClientId = prefs?.get(PrefKeys.SHOPIFY_CLIENT_ID).orEmpty()

    LaunchedEffect(prefs) {
        if (prefs != null && !inputsLoaded) {
            appIdInput = savedAppId
            storeInput = savedStore
            clientIdInput = savedClientId
            phoneInput = prefs?.get(PrefKeys.WHATSAPP_PHONE).orEmpty()
            voiceIdInput = prefs?.get(PrefKeys.CARTESIA_VOICE_ID).orEmpty()
            inputsLoaded = true
        }
    }

    fun fail(reason: String) {
        failure = reason
        step = ConnectStep.Failed
    }

    fun choosePage(page: PluginConnect.FacebookPage) {
        step = ConnectStep.Working
        scope.launch(Dispatchers.IO) {
            val saved = runCatching {
                val encrypted = cipher.encrypt(page.accessToken)
                context.jarvesDataStore.edit { it[PrefKeys.FACEBOOK_PAGE_TOKEN_ENCRYPTED] = encrypted }
            }
            withContext(Dispatchers.Main) {
                if (saved.isSuccess) {
                    connectedPageName = page.name
                    onConnected(setOf(PluginRegistry.ID_FACEBOOK, PluginRegistry.ID_MESSENGER))
                    step = ConnectStep.Done
                } else {
                    fail("The token could not be saved securely. Nothing was connected.")
                }
            }
        }
    }

    fun handleFacebookRedirect(url: String) {
        when (val result = PluginConnect.parseFacebookRedirect(url, authState)) {
            is PluginConnect.FacebookRedirect.AccessToken -> {
                step = ConnectStep.Working
                scope.launch(Dispatchers.IO) {
                    val json = PluginConnect.fetchPagesJson(result.token)
                    val pages = json?.let { PluginConnect.parsePagesResponse(it) }.orEmpty()
                    withContext(Dispatchers.Main) {
                        when {
                            json == null -> fail("Could not reach Facebook. Check the connection and try again.")
                            pages.isEmpty() -> fail("No Facebook Page was found on this account. Connect a Page first, then try again.")
                            pages.size == 1 -> choosePage(pages[0])
                            else -> {
                                pageList = pages
                                step = ConnectStep.PickPage
                            }
                        }
                    }
                }
            }
            is PluginConnect.FacebookRedirect.Error -> fail(result.reason)
            PluginConnect.FacebookRedirect.NotRedirect -> step = ConnectStep.Setup
        }
    }

    fun handleShopifyRedirect(url: String) {
        when (val result = PluginConnect.parseShopifyRedirect(url, authState)) {
            is PluginConnect.ShopifyRedirect.Code -> fail(
                "Shopify sent a sign-in code, but the last step — turning the code into " +
                    "a token — needs the Jarves server, and that is not set up yet. " +
                    "Nothing was saved, and Shopify stays Blocked."
            )
            is PluginConnect.ShopifyRedirect.Error -> fail(result.reason)
            PluginConnect.ShopifyRedirect.NotRedirect -> step = ConnectStep.Setup
        }
    }

    if (step == ConnectStep.SigningIn && authUrl != null) {
        ConnectAuthWebView(
            title = if (isShopify) "Sign in to Shopify" else "Sign in with Facebook",
            authorizeUrl = authUrl!!,
            redirectPrefix = if (isShopify) PluginConnect.SHOPIFY_REDIRECT_URI else PluginConnect.FACEBOOK_REDIRECT_URI,
            onRedirect = { url ->
                if (isShopify) handleShopifyRedirect(url) else handleFacebookRedirect(url)
            },
            onClose = { step = ConnectStep.Setup }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = "Close") }
        },
        title = { Text(text = "Connect $displayName") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (step) {
                    ConnectStep.Setup -> {
                        if (isWhatsApp) {
                            Text(
                                text = "Your own WhatsApp, linked with an 8-digit code — no QR scan. " +
                                    "Maya sends only when you tell her to. The server may take " +
                                    "about a minute to wake the first time.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                label = { Text(text = "WhatsApp number with country code, e.g. 8801...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = voiceIdInput,
                                onValueChange = { voiceIdInput = it },
                                label = { Text(text = "Cartesia voice ID (optional, voice notes)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (pairingCode.isBlank()) {
                                Button(
                                    onClick = {
                                        step = ConnectStep.Working
                                        scope.launch {
                                            runCatching {
                                                if (voiceIdInput.isNotBlank()) {
                                                    context.jarvesDataStore.edit {
                                                        it[PrefKeys.CARTESIA_VOICE_ID] = voiceIdInput.trim()
                                                    }
                                                }
                                                whatsAppClient.pair(phoneInput)
                                            }.onSuccess { code ->
                                                if (code.isBlank()) {
                                                    scope.launch {
                                                        whatsAppClient.markConnected(phoneInput)
                                                        onConnected(setOf(PluginRegistry.ID_WHATSAPP))
                                                        step = ConnectStep.Done
                                                        connectedPageName = "WhatsApp"
                                                    }
                                                } else {
                                                    pairingCode = code
                                                    codeCopied = false
                                                    step = ConnectStep.Setup
                                                }
                                            }.onFailure {
                                                fail(plainWhatsAppError(it.message))
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(text = "Get pairing code") }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = pairingCode,
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                    TextButton(
                                        onClick = {
                                            // 0.0.133: copy only the 8 characters, no hyphen.
                                            clipboard.setText(
                                                AnnotatedString(pairingCode.replace("-", ""))
                                            )
                                            codeCopied = true
                                        },
                                        modifier = Modifier.padding(start = 8.dp)
                                    ) { Text(text = if (codeCopied) "Copied" else "Copy") }
                                }
                                Text(
                                    text = "Open WhatsApp → Settings → Linked Devices → " +
                                        "Link a device → Link with phone number instead, " +
                                        "and type this code. Then come back and tap Check.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Button(
                                    onClick = {
                                        step = ConnectStep.Working
                                        scope.launch {
                                            runCatching { whatsAppClient.status() }
                                                .onSuccess { status ->
                                                    if (status["connected"] == true) {
                                                        whatsAppClient.markConnected(phoneInput)
                                                        onConnected(setOf(PluginRegistry.ID_WHATSAPP))
                                                        connectedPageName = "WhatsApp"
                                                        step = ConnectStep.Done
                                                    } else {
                                                        pairingCode = ""
                                                        fail("Not connected yet. Enter the code in WhatsApp first, then get a fresh code and try again.")
                                                    }
                                                }
                                                .onFailure {
                                                    fail(plainWhatsAppError(it.message))
                                                }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(text = "I entered the code — Check") }
                            }
                            Text(
                                text = "Voice notes also need a Cartesia key saved in API Keys " +
                                    "under the name Cartesia. Messages work without it.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else if (isShopify) {
                            Text(
                                text = "Shopify needs a store, a paid Shopify plan and a card. " +
                                    "Without them this stays Blocked. The last step also needs " +
                                    "the Jarves server, which is not set up yet — so this version " +
                                    "will not finish connecting.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedTextField(
                                value = storeInput,
                                onValueChange = { storeInput = it },
                                label = { Text(text = "Store address, e.g. myshop") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = clientIdInput,
                                onValueChange = { clientIdInput = it },
                                label = { Text(text = "Shopify app client ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        context.jarvesDataStore.edit {
                                            it[PrefKeys.SHOPIFY_STORE_URL] = storeInput.trim()
                                            it[PrefKeys.SHOPIFY_CLIENT_ID] = clientIdInput.trim()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(text = "Save") }
                            if (savedStore.isNotBlank() && savedClientId.isNotBlank()) {
                                Button(
                                    onClick = {
                                        val domain = PluginConnect.normalizeShopDomain(savedStore)
                                        if (domain == null) {
                                            fail("That store address does not look right.")
                                        } else {
                                            authState = PluginConnect.randomState()
                                            authUrl = PluginConnect.shopifyAuthorizeUrl(domain, savedClientId, authState)
                                            step = ConnectStep.SigningIn
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(text = "Continue to Shopify sign-in") }
                            } else {
                                Text(
                                    text = "No Shopify app is set up yet. Create one in the Shopify " +
                                        "Partner Dashboard, then save its client ID here.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        } else {
                            Text(
                                text = "Sign in with Facebook and grant access to your Page. " +
                                    "Jarves only asks for Page access." +
                                    if (isMessenger) " Facebook and Messenger share this one connection."
                                    else "",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (savedAppId.isBlank()) {
                                Text(
                                    text = "First, Jarves needs a Meta app. Create one at " +
                                        "developers.facebook.com, turn on Facebook Login, and " +
                                        "paste its app ID here. No card is needed, and no secret " +
                                        "goes in the app.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                OutlinedTextField(
                                    value = appIdInput,
                                    onValueChange = { appIdInput = it },
                                    label = { Text(text = "Meta app ID") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            context.jarvesDataStore.edit {
                                                it[PrefKeys.FACEBOOK_APP_ID] = appIdInput.trim()
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(text = "Save app ID") }
                            } else {
                                Button(
                                    onClick = {
                                        authState = PluginConnect.randomState()
                                        authUrl = PluginConnect.facebookAuthorizeUrl(savedAppId, authState)
                                        step = ConnectStep.SigningIn
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(text = "Sign in with Facebook") }
                            }
                        }
                    }
                    ConnectStep.Working -> {
                        CircularProgressIndicator()
                        Text(text = "Working…", style = MaterialTheme.typography.bodyMedium)
                    }
                    ConnectStep.PickPage -> {
                        Text(
                            text = "Choose the Page to connect:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        for (page in pageList) {
                            Button(
                                onClick = { choosePage(page) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(text = page.name) }
                        }
                    }
                    ConnectStep.Done -> {
                        Text(
                            text = if (isWhatsApp) {
                                "Connected — WhatsApp is connected. Tell Maya to send a message or voice note."
                            } else {
                                "Connected — $connectedPageName is connected. " +
                                    "Facebook and Messenger can now act on this Page."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    ConnectStep.Failed -> {
                        Text(
                            text = failure ?: "The sign-in did not work.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = { step = ConnectStep.Setup },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(text = "Try again") }
                    }
                    ConnectStep.SigningIn -> Unit
                }
            }
        }
    )
}

private enum class ConnectStep {
    Setup, SigningIn, Working, PickPage, Done, Failed
}


private fun plainWhatsAppError(raw: String?): String {
    val msg = raw.orEmpty()
    return when {
        msg.isBlank() -> "Pairing code could not be made. Try again."
        msg.contains("unexpected end of stream", true) ||
            msg.contains("okhttp", true) ||
            msg.contains("timed out", true) ||
            msg.contains("timeout", true) ->
            "WhatsApp did not respond. Wait a few minutes and try again."
        msg.contains("too many pairing", true) ->
            "Too many tries. Wait a while and try again."
        else -> msg
    }
}

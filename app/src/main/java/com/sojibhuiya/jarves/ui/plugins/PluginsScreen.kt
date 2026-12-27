package com.sojibhuiya.jarves.ui.plugins

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sojibhuiya.jarves.noor.NoorLinkClient
import com.sojibhuiya.jarves.noor.NoorLinkConnection
import com.sojibhuiya.jarves.plugins.PluginDisplay
import com.sojibhuiya.jarves.plugins.PluginManifest
import com.sojibhuiya.jarves.plugins.PluginStatus
import com.sojibhuiya.jarves.plugins.iconResForPlugin
import com.sojibhuiya.jarves.plugins.pluginDisplay
import com.sojibhuiya.jarves.ui.components.MuseAlertDialog
import com.sojibhuiya.jarves.ui.components.MuseCard
import com.sojibhuiya.jarves.ui.components.MuseRow
import com.sojibhuiya.jarves.ui.components.MuseSectionLabel
import com.sojibhuiya.jarves.ui.components.MuseSearchField
import com.sojibhuiya.jarves.ui.components.MuseSegmentedControl
import com.sojibhuiya.jarves.ui.components.MuseSwitch
import com.sojibhuiya.jarves.ui.components.MuseTopBar
import com.sojibhuiya.jarves.ui.icons.JarvesIcons
import com.sojibhuiya.jarves.ui.theme.MuseColors

/**
 * Connector-style Plugins page. Skills deliberately live on their own [SkillsScreen].
 *
 * The list keeps the existing enable switches and detail dialogs. A Connect action opens the
 * real [PluginConnectDialog]; it never marks a plugin connected by itself. Blocked plugins open
 * their details instead of offering a connection action that cannot complete.
 */
@Composable
fun PluginsScreen(
    plugins: List<PluginManifest>,
    enabledIds: Set<String>,
    onTogglePlugin: (String, Boolean) -> Unit,
    connectedIds: Set<String> = emptySet(),
    onConnected: (Set<String>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val noorClient = remember { NoorLinkClient(context) }
    val noorConnection by NoorLinkConnection.status.collectAsState()
    var noorConnected by remember { mutableStateOf(false) }
    var noorLoaded by remember { mutableStateOf(false) }
    var noorDetailsOpen by remember { mutableStateOf(false) }
    var selectedPlugin by remember { mutableStateOf<PluginManifest?>(null) }
    var connectPlugin by remember { mutableStateOf<PluginManifest?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(0) }

    LaunchedEffect(noorClient) {
        val token = runCatching { noorClient.savedToken() }.getOrNull()
        noorConnected = token != null
        noorLoaded = true
    }

    val query = searchQuery.trim().lowercase()
    val connectedOnly = selectedTab == 1
    val visiblePlugins = plugins.filter { plugin ->
        val display = pluginDisplay(plugin)
        val matchesQuery = query.isEmpty() ||
            display.name.lowercase().contains(query) ||
            display.tagline.lowercase().contains(query)
        matchesQuery && (!connectedOnly || isPluginConnected(plugin, connectedIds))
    }
    val noorMatchesQuery = query.isEmpty() ||
        "noor link".contains(query) ||
        "connect this app to noor mcp and receive messages".contains(query)
    val showNoor = noorMatchesQuery && (!connectedOnly || noorConnected)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MuseColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        MuseTopBar(title = "Plugins", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 20.dp)
        ) {
            Text(
                text = "Only enabled plugins can act.",
                color = MuseColors.TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            MuseSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            MuseSegmentedControl(
                options = listOf("Available", "Connected"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )
            Spacer(Modifier.height(22.dp))
            MuseSectionLabel("CONNECTIONS")
            MuseCard {
                if (showNoor) {
                    NoorLinkPluginRow(
                        connected = noorConnected,
                        loaded = noorLoaded,
                        connection = noorConnection,
                        onOpen = { noorDetailsOpen = true },
                        divider = visiblePlugins.isNotEmpty()
                    )
                }
                visiblePlugins.forEachIndexed { index, plugin ->
                    val display = pluginDisplay(plugin)
                    val connected = isPluginConnected(plugin, connectedIds)
                    val blocked = plugin.status == PluginStatus.BLOCKED
                    val action = if (connected || blocked) "View" else "Connect"
                    val statusPrefix = when {
                        connected -> "Connected · "
                        blocked -> "Blocked · "
                        else -> ""
                    }
                    PluginRow(
                        plugin = plugin,
                        display = display,
                        subtitle = statusPrefix + display.tagline,
                        action = action,
                        enabled = plugin.id in enabledIds,
                        onToggle = { checked -> onTogglePlugin(plugin.id, checked) },
                        onOpen = { selectedPlugin = plugin },
                        onAction = {
                            if (action == "Connect") connectPlugin = plugin
                            else selectedPlugin = plugin
                        },
                        divider = index < visiblePlugins.lastIndex
                    )
                }
                if (!showNoor && visiblePlugins.isEmpty()) {
                    Text(
                        text = "No connectors found",
                        color = MuseColors.TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (noorDetailsOpen) {
        NoorLinkDetailsDialog(
            client = noorClient,
            connected = noorConnected,
            onDismiss = { noorDetailsOpen = false },
            onConnectionChanged = {
                noorConnected = it
                noorLoaded = true
            }
        )
    }
    selectedPlugin?.let { plugin ->
        PluginDetailDialog(
            plugin = plugin,
            connected = isPluginConnected(plugin, connectedIds),
            enabled = plugin.id in enabledIds,
            onToggle = { checked -> onTogglePlugin(plugin.id, checked) },
            onConnect = {
                selectedPlugin = null
                connectPlugin = plugin
            },
            onDismiss = { selectedPlugin = null }
        )
    }
    connectPlugin?.let { plugin ->
        PluginConnectDialog(
            pluginId = plugin.id,
            onDismiss = { connectPlugin = null },
            onConnected = { ids ->
                onConnected(ids)
                connectPlugin = null
            }
        )
    }
}

/** Noor Link is a connector row; its details contain the real pairing and disconnect controls. */
@Composable
private fun NoorLinkPluginRow(
    connected: Boolean,
    loaded: Boolean,
    connection: com.sojibhuiya.jarves.noor.NoorConnectionStatus,
    onOpen: () -> Unit,
    divider: Boolean
) {
    val subtitle = when {
        !loaded -> "Checking saved pairing…"
        !connected -> "Connect this app to Noor MCP and receive messages."
        connection.online -> "Connected · receiving messages"
        else -> "Paired · waiting for connection"
    }
    MuseRow(
        title = "Noor Link",
        subtitle = subtitle,
        icon = JarvesIcons.Link,
        onClick = onOpen,
        trailing = if (connected) "View" else "Connect",
        onTrailingClick = onOpen,
        showChevron = false,
        divider = divider
    )
}

/** One connector row with the existing enable switch and a real View/Connect action. */
@Composable
private fun PluginRow(
    plugin: PluginManifest,
    display: PluginDisplay,
    subtitle: String,
    action: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onAction: () -> Unit,
    divider: Boolean
) {
    MuseRow(
        title = display.name,
        subtitle = subtitle,
        iconRes = iconResForPlugin(plugin.id),
        onClick = onOpen,
        trailing = action,
        onTrailingClick = onAction,
        showChevron = false,
        divider = divider,
        trailingContent = {
            MuseSwitch(
                checked = enabled,
                onCheckedChange = onToggle,
                contentDescription = if (enabled) "Disable ${display.name}" else "Enable ${display.name}"
            )
        }
    )
}

private fun isPluginConnected(plugin: PluginManifest, connectedIds: Set<String>): Boolean =
    plugin.status == PluginStatus.CONNECTED || plugin.id in connectedIds

/** Small brand tile retained for the plugin detail dialog. */
@Composable
private fun IconTile(
    @DrawableRes iconRes: Int,
    label: String,
    size: androidx.compose.ui.unit.Dp = 56.dp
) {
    Surface(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(12.dp),
        color = Color.White
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = label,
            tint = Color.Unspecified,
            modifier = Modifier.padding(9.dp)
        )
    }
}

/** Detail view for a plugin, including its real enable and connect controls. */
@Composable
private fun PluginDetailDialog(
    plugin: PluginManifest,
    connected: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onConnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val display: PluginDisplay = pluginDisplay(plugin)
    val blocked = plugin.status == PluginStatus.BLOCKED
    MuseAlertDialog(
        onDismissRequest = onDismiss,
        title = display.name,
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(
                        iconRes = iconResForPlugin(plugin.id),
                        label = display.name
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = display.tagline,
                        color = MuseColors.TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(text = display.overview, color = MuseColors.TextSecondary, fontSize = 14.sp)
                Text(
                    text = "Status: " + when {
                        connected -> "Connected"
                        blocked -> "Blocked"
                        else -> "Not connected"
                    },
                    color = if (connected) MuseColors.Success else MuseColors.TextMuted,
                    fontSize = 13.sp
                )
                display.demoNote?.let { note ->
                    Text(text = note, color = MuseColors.TextSecondary, fontSize = 13.sp)
                }
                if (display.permissions.isNotEmpty()) {
                    DetailSection(heading = "Permissions", lines = display.permissions)
                }
                if (display.needs.isNotEmpty()) {
                    DetailSection(heading = "What you need", lines = display.needs)
                }
                if (plugin.tools.isNotEmpty()) {
                    DetailSection(
                        heading = "Tools",
                        lines = listOf(plugin.tools.joinToString(", ") { it.name })
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Enabled",
                        color = MuseColors.TextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    MuseSwitch(
                        checked = enabled,
                        onCheckedChange = onToggle,
                        contentDescription = if (enabled) "Disable ${display.name}" else "Enable ${display.name}"
                    )
                }
                if (!connected && !blocked) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(2.dp))
                    com.sojibhuiya.jarves.ui.components.MusePrimaryButton(
                        text = "Connect",
                        onClick = onConnect,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Sign in to the service itself — no token to paste by hand.",
                        color = MuseColors.TextMuted,
                        fontSize = 12.sp
                    )
                } else if (blocked) {
                    Text(
                        text = display.statusReason,
                        color = MuseColors.TextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }
    )
}

@Composable
private fun DetailSection(heading: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = heading, color = MuseColors.TextPrimary, fontSize = 14.sp)
        for (line in lines) {
            Text(
                text = "• $line",
                color = MuseColors.TextSecondary,
                fontSize = 13.sp
            )
        }
    }
}


package com.sojibhuiya.jarves.ui.plugins

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sojibhuiya.jarves.plugins.PluginDisplay
import com.sojibhuiya.jarves.plugins.PluginManifest
import com.sojibhuiya.jarves.plugins.PluginStatus
import com.sojibhuiya.jarves.plugins.SkillDefinition
import com.sojibhuiya.jarves.plugins.SkillDisplay
import com.sojibhuiya.jarves.plugins.pluginDisplay
import com.sojibhuiya.jarves.plugins.skillDisplay
import com.sojibhuiya.jarves.ui.icons.JarvesIcons

/**
 * 0.2.41 — Plugins screen, clean English store-style list.
 *
 * The list shows one short line per plugin or skill: an icon, the name,
 * one line, a status chip and a toggle. The full overview lives in the
 * detail view, opened by tapping a card. All text on this screen is
 * English. The Saree Seller skill itself still talks to customers in
 * Bengali — that is the skill wording, not this screen.
 *
 * A SEPARATE screen, opened from the main screen — NOT inside Settings.
 * The blocked Settings redesign (0.2.20) is not touched.
 *
 * The screen itself holds no state except which detail is open: the
 * caller passes the plugins, the skills and the enabled sets, and gets
 * the toggles back. Secrets (tokens) are never typed or shown here in
 * plain text — connecting a plugin is a separate step that stores
 * ciphertext only. The Connect button is disabled until that step
 * exists; it never claims a connection.
 */
@Composable
fun PluginsScreen(
    plugins: List<PluginManifest>,
    enabledIds: Set<String>,
    onTogglePlugin: (String, Boolean) -> Unit,
    skills: List<SkillDefinition>,
    enabledSkillIds: Set<String>,
    onToggleSkill: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    var selectedPlugin by remember { mutableStateOf<PluginManifest?>(null) }
    var selectedSkill by remember { mutableStateOf<SkillDefinition?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Plugins",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Only enabled plugins can act.",
            style = MaterialTheme.typography.bodyMedium
        )
        for (plugin in plugins) {
            PluginRow(
                plugin = plugin,
                enabled = plugin.id in enabledIds,
                onToggle = { checked -> onTogglePlugin(plugin.id, checked) },
                onOpen = { selectedPlugin = plugin }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Skills",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Skills are instructions. No account needed.",
            style = MaterialTheme.typography.bodyMedium
        )
        for (skill in skills) {
            SkillRow(
                skill = skill,
                enabled = skill.id in enabledSkillIds,
                onToggle = { checked -> onToggleSkill(skill.id, checked) },
                onOpen = { selectedSkill = skill }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(text = "Back")
        }
    }
    selectedPlugin?.let { plugin ->
        PluginDetailDialog(
            plugin = plugin,
            enabled = plugin.id in enabledIds,
            onToggle = { checked -> onTogglePlugin(plugin.id, checked) },
            onDismiss = { selectedPlugin = null }
        )
    }
    selectedSkill?.let { skill ->
        SkillDetailDialog(
            skill = skill,
            enabled = skill.id in enabledSkillIds,
            onToggle = { checked -> onToggleSkill(skill.id, checked) },
            onDismiss = { selectedSkill = null }
        )
    }
}

/** One clean list card: icon, name, one line, status chip, toggle. */
@Composable
private fun PluginRow(
    plugin: PluginManifest,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit
) {
    val display = pluginDisplay(plugin)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(icon = iconForPlugin(plugin.id), label = display.name)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = display.name, style = MaterialTheme.typography.titleMedium)
                Text(text = display.tagline, style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(6.dp))
                StatusChip(status = plugin.status)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

/** One clean list card for a skill: icon, name, one line, toggle. */
@Composable
private fun SkillRow(
    skill: SkillDefinition,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit
) {
    val display = skillDisplay(skill)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTile(icon = JarvesIcons.Bot, label = display.name)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = display.name, style = MaterialTheme.typography.titleMedium)
                Text(text = display.tagline, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = enabled, onCheckedChange = onToggle)
        }
    }
}

/** Small rounded tile holding one monochrome icon — no brand logos. */
@Composable
private fun IconTile(icon: ImageVector, label: String) {
    Surface(
        modifier = Modifier.size(48.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
}

/** Small status chip: Connected / Not connected / Blocked. */
@Composable
private fun StatusChip(status: PluginStatus) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (status) {
        PluginStatus.CONNECTED -> colors.primaryContainer to colors.onPrimaryContainer
        PluginStatus.NOT_CONNECTED -> colors.surfaceVariant to colors.onSurfaceVariant
        PluginStatus.BLOCKED -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = background
    ) {
        Text(
            text = when (status) {
                PluginStatus.CONNECTED -> "Connected"
                PluginStatus.NOT_CONNECTED -> "Not connected"
                PluginStatus.BLOCKED -> "Blocked"
            },
            color = foreground,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** Detail view for a plugin: overview, status, permissions, what it needs. */
@Composable
private fun PluginDetailDialog(
    plugin: PluginManifest,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val display: PluginDisplay = pluginDisplay(plugin)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = "Close") }
        },
        title = { Text(text = display.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = display.overview, style = MaterialTheme.typography.bodyMedium)
                DetailSection(
                    heading = "Status",
                    lines = listOf(display.statusLabel + " — " + display.statusReason)
                )
                display.demoNote?.let { note ->
                    Text(text = note, style = MaterialTheme.typography.bodyMedium)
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
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = enabled, onCheckedChange = onToggle)
                }
                if (plugin.status != PluginStatus.CONNECTED) {
                    Button(onClick = {}, enabled = false) {
                        Text(text = "Connect")
                    }
                    Text(
                        text = when (plugin.status) {
                            PluginStatus.BLOCKED -> "Connect is blocked until the store and card are ready."
                            else -> "Add a token to connect."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    )
}

/** Detail view for a skill: overview and its toggle. */
@Composable
private fun SkillDetailDialog(
    skill: SkillDefinition,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val display: SkillDisplay = skillDisplay(skill)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = "Close") }
        },
        title = { Text(text = display.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = display.overview, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Talks to customers in Bengali.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Enabled",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = enabled, onCheckedChange = onToggle)
                }
            }
        }
    )
}

/** One labelled block inside a detail view. */
@Composable
private fun DetailSection(heading: String, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = heading, style = MaterialTheme.typography.titleSmall)
        for (line in lines) {
            Text(text = "• " + line, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Icon per plugin, from the app own monochrome icon set — no brand logos. */
private fun iconForPlugin(id: String): ImageVector = when (id) {
    "builtin" -> JarvesIcons.Blocks
    "facebook" -> JarvesIcons.User
    "messenger" -> JarvesIcons.MessageCircle
    "shopify" -> JarvesIcons.Folder
    else -> JarvesIcons.Puzzle
}

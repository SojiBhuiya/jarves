package com.sojibhuiya.jarves.ui.plugins

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sojibhuiya.jarves.plugins.PluginManifest
import com.sojibhuiya.jarves.plugins.PluginRegistry
import com.sojibhuiya.jarves.plugins.PluginStatus
import com.sojibhuiya.jarves.plugins.SkillDefinition

/**
 * 0.2.40 — Plugins screen.
 *
 * A SEPARATE screen, opened from the main screen — NOT inside Settings.
 * The blocked Settings redesign (0.2.20) is not touched.
 *
 * The screen itself holds no state: the caller passes the plugins, the
 * skills and the enabled sets, and gets the toggles back. Secrets (tokens)
 * are never typed or shown here in plain text — connecting a plugin is a
 * separate step that stores ciphertext only.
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "প্লাগইন",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "চালু থাকা প্লাগইনের কাজই শুধু Jarves করতে পারবে। বন্ধ করলে সেই কাজ বন্ধ। সংযুক্ত নয় লেখা থাকলে এখনো অ্যাকাউন্ট জোড়া দেওয়া হয়নি — ভুয়া সংযোগ দেখানো হয় না।",
            style = MaterialTheme.typography.bodyMedium
        )
        for (plugin in plugins) {
            PluginCard(
                plugin = plugin,
                enabled = plugin.id in enabledIds,
                onToggle = { checked -> onTogglePlugin(plugin.id, checked) }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "স্কিল",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "স্কিল মানে নির্দেশ — কোনো অ্যাকাউন্ট লাগে না। চালু থাকলে Jarves সেই নিয়মে কথা বলবে।",
            style = MaterialTheme.typography.bodyMedium
        )
        for (skill in skills) {
            SkillCard(
                skill = skill,
                enabled = skill.id in enabledSkillIds,
                onToggle = { checked -> onToggleSkill(skill.id, checked) }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(text = "ফিরে যাও")
        }
    }
}

@Composable
private fun PluginCard(
    plugin: PluginManifest,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = plugin.nameBn, style = MaterialTheme.typography.titleLarge)
                    Text(text = plugin.descriptionBn, style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when (plugin.status) {
                    PluginStatus.CONNECTED -> "অবস্থা: সংযুক্ত"
                    PluginStatus.NOT_CONNECTED -> "অবস্থা: সংযুক্ত নয়"
                    PluginStatus.BLOCKED -> "অবস্থা: বন্ধ আছে"
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Text(text = plugin.statusReasonBn, style = MaterialTheme.typography.bodyMedium)
            if (plugin.id == PluginRegistry.ID_MESSENGER) {
                Text(
                    text = "কাস্টমারের মেসেজের ২৪ ঘণ্টার ভেতরে উত্তর ফ্রি, কার্ড লাগে না। জানালার বাইরে গেলে Utility Template লাগে; অফার নিজে থেকে পাঠানো যাবে না।",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (plugin.demoMode) {
                Text(
                    text = PluginRegistry.DEMO_LABEL,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (plugin.permissionsBn.isNotEmpty()) {
                Text(
                    text = "অনুমতি: " + plugin.permissionsBn.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (plugin.secretsNeededBn.isNotEmpty()) {
                Text(
                    text = "যা লাগবে: " + plugin.secretsNeededBn.joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (plugin.tools.isNotEmpty()) {
                Text(
                    text = "টুল: " + plugin.tools.joinToString(", ") { it.name },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun SkillCard(
    skill: SkillDefinition,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = skill.nameBn, style = MaterialTheme.typography.titleLarge)
                    Text(text = skill.descriptionBn, style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
        }
    }
}

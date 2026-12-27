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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sojibhuiya.jarves.plugins.SkillDefinition
import com.sojibhuiya.jarves.plugins.SkillDisplay
import com.sojibhuiya.jarves.plugins.iconResForSkill
import com.sojibhuiya.jarves.plugins.skillDisplay
import com.sojibhuiya.jarves.ui.components.MuseAlertDialog
import com.sojibhuiya.jarves.ui.components.MuseCard
import com.sojibhuiya.jarves.ui.components.MuseRow
import com.sojibhuiya.jarves.ui.components.MuseSectionLabel
import com.sojibhuiya.jarves.ui.components.MuseSwitch
import com.sojibhuiya.jarves.ui.components.MuseTopBar
import com.sojibhuiya.jarves.ui.theme.MuseColors

/** Dedicated Skills page. Skills are instructions, not plugin connections. */
@Composable
fun SkillsScreen(
    skills: List<SkillDefinition>,
    enabledSkillIds: Set<String>,
    onToggleSkill: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    var selectedSkill by remember { mutableStateOf<SkillDefinition?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MuseColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        MuseTopBar(title = "Skills", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 20.dp)
        ) {
            Text(
                text = "Custom instructions and capabilities.",
                color = MuseColors.TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 22.dp)
            )
            MuseSectionLabel("AVAILABLE SKILLS")
            MuseCard {
                if (skills.isEmpty()) {
                    Text(
                        text = "No skills available",
                        color = MuseColors.TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                } else {
                    skills.forEachIndexed { index, skill ->
                        val display = skillDisplay(skill)
                        val enabled = skill.id in enabledSkillIds
                        MuseRow(
                            title = display.name,
                            subtitle = display.tagline,
                            iconRes = iconResForSkill(skill.id),
                            onClick = { selectedSkill = skill },
                            divider = index < skills.lastIndex,
                            trailingContent = {
                                MuseSwitch(
                                    checked = enabled,
                                    onCheckedChange = { checked ->
                                        onToggleSkill(skill.id, checked)
                                    },
                                    contentDescription = if (enabled) {
                                        "Disable ${display.name}"
                                    } else {
                                        "Enable ${display.name}"
                                    }
                                )
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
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

@Composable
private fun SkillDetailDialog(
    skill: SkillDefinition,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val display: SkillDisplay = skillDisplay(skill)
    MuseAlertDialog(
        onDismissRequest = onDismiss,
        title = display.name,
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkillIconTile(
                        iconRes = iconResForSkill(skill.id),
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
                    text = "Talks to customers in Bengali.",
                    color = MuseColors.TextSecondary,
                    fontSize = 14.sp
                )
                Text(
                    text = "Source: ${skill.source}",
                    color = MuseColors.TextMuted,
                    fontSize = 12.sp
                )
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
                        contentDescription = if (enabled) {
                            "Disable ${display.name}"
                        } else {
                            "Enable ${display.name}"
                        }
                    )
                }
            }
        }
    )
}

@Composable
private fun SkillIconTile(
    @DrawableRes iconRes: Int,
    label: String,
    size: Dp = 56.dp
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

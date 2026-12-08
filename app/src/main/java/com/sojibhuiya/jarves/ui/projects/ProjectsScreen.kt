package com.sojibhuiya.jarves.ui.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sojibhuiya.jarves.chat.Conversation
import com.sojibhuiya.jarves.chat.ConversationTitles
import com.sojibhuiya.jarves.chat.Project
import com.sojibhuiya.jarves.ui.components.CompactActionButton
import com.sojibhuiya.jarves.ui.components.JarvesBackRow
import com.sojibhuiya.jarves.ui.components.JarvesCard
import com.sojibhuiya.jarves.ui.components.JarvesIcon
import com.sojibhuiya.jarves.ui.components.JarvesPrimaryButton
import com.sojibhuiya.jarves.ui.components.JarvesTextAction
import com.sojibhuiya.jarves.ui.components.JarvesTextField
import com.sojibhuiya.jarves.ui.icons.JarvesIcons
import com.sojibhuiya.jarves.ui.theme.JarvesColors
import com.sojibhuiya.jarves.ui.theme.JarvesDimens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Projects: named groups of conversations, like Claude / ChatGPT projects.
 *
 * New Project is a full-width button at the top of the list screen and the
 * projects sit in a clean list below it, newest first — creating one adds it
 * to that list, never beside the button. Opening a project shows its chats,
 * where "New Chat" starts a conversation already filed in that project.
 * Deleting a project removes only the group; its chats stay in Chats.
 */

@Composable
fun ProjectsScreen(
    projects: List<Project>,
    selectedProjectId: String?,
    conversations: List<Conversation>,
    onSelectProject: (String) -> Unit,
    onNewProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onNewChatInProject: () -> Unit,
    onBack: () -> Unit,
    createDialogOpen: Boolean,
    onCreateDialogChange: (Boolean) -> Unit
) {

    val selected = projects.firstOrNull { it.id == selectedProjectId }

    Box(
        Modifier
            .fillMaxSize()
            .background(JarvesColors.Background)
            .navigationBarsPadding()
    ) {

        if (selected == null) {
            ProjectList(
                projects = projects,
                onSelectProject = onSelectProject,
                onBack = onBack,
                onCreateClick = { onCreateDialogChange(true) }
            )

        } else {
            ProjectDetail(
                project = selected,
                conversations = conversations.filter { it.id in selected.conversationIds },
                onOpenChat = onOpenChat,
                onNewChatInProject = onNewChatInProject,
                onDeleteProject = { onDeleteProject(selected.id) },
                onBack = onBack
            )

        }

    }

    if (createDialogOpen) {
        NewProjectDialog(
            onDismiss = { onCreateDialogChange(false) },
            onSave = { name ->
                onNewProject(name)
                onCreateDialogChange(false)
            }
        )

    }

}


@Composable
private fun ProjectsHeader(
    title: String,
    onBack: () -> Unit,
    onNewChat: (() -> Unit)? = null
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = JarvesDimens.ScreenPadding, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        JarvesBackRow(onBack = onBack)

        Text(
            text = title,
            color = JarvesColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 2.dp)
        )

        Spacer(Modifier.width(8.dp))

        if (onNewChat != null) {
            CompactActionButton(icon = JarvesIcons.SquarePen, label = "New Chat", onClick = onNewChat)
        }

    }

}


@Composable
private fun ProjectList(
    projects: List<Project>,
    onSelectProject: (String) -> Unit,
    onBack: () -> Unit,
    onCreateClick: () -> Unit
) {

    Column(Modifier.fillMaxSize()) {

        ProjectsHeader(title = "Projects", onBack = onBack)

        // 0.2.45: New Project is a full-width button at the top of the screen
        // and the projects sit in a clean list below it — like Claude / ChatGPT.
        // Creating a project adds it to that list, never beside the button.
        JarvesPrimaryButton(
            text = "New Project",
            onClick = onCreateClick,
            modifier = Modifier.fillMaxWidth().padding(
                start = JarvesDimens.ScreenPadding,
                end = JarvesDimens.ScreenPadding,
                top = 8.dp,
                bottom = 4.dp
            )
        )

        if (projects.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(JarvesDimens.ScreenPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {

                JarvesIcon(JarvesIcons.Folder, contentDescription = null, tint = JarvesColors.IconMuted, size = JarvesDimens.IconLarge)

                Spacer(Modifier.height(10.dp))

                Text("No projects yet", color = JarvesColors.TextSecondary, fontSize = 13.5.sp)

                Spacer(Modifier.height(4.dp))

                Text(
                    "Group related chats together — for example one project per shop or topic.",
                    color = JarvesColors.TextMuted,
                    fontSize = 11.5.sp
                )

            }

        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = JarvesDimens.ScreenPadding,
                    end = JarvesDimens.ScreenPadding,
                    top = 4.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(JarvesDimens.ItemGap)
            ) {

                items(projects, key = { it.id }) { project ->
                    ProjectRow(project = project, onClick = { onSelectProject(project.id) })
                }

            }

        }

    }

}


@Composable
private fun ProjectRow(project: Project, onClick: () -> Unit) {

    val subtitle = when (project.chatCount) {
        0 -> "No chats yet"
        1 -> "1 chat"
        else -> "${project.chatCount} chats"
    }

    JarvesCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = project.name, onClick = onClick)
                .heightIn(min = 60.dp)
                .padding(horizontal = JarvesDimens.CardPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            JarvesIcon(JarvesIcons.Folder, contentDescription = null, size = JarvesDimens.IconSmall)

            Spacer(Modifier.width(10.dp))

            Column(Modifier.weight(1f)) {

                Text(
                    text = project.name,
                    color = JarvesColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(2.dp))

                Text(text = subtitle, color = JarvesColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            }

            Spacer(Modifier.width(8.dp))

            JarvesIcon(JarvesIcons.ChevronRight, contentDescription = null, tint = JarvesColors.IconMuted, size = 16.dp)

        }

    }

}


@Composable
private fun ProjectDetail(
    project: Project,
    conversations: List<Conversation>,
    onOpenChat: (String) -> Unit,
    onNewChatInProject: () -> Unit,
    onDeleteProject: () -> Unit,
    onBack: () -> Unit
) {

    var deleteConfirmOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {

        ProjectsHeader(title = project.name, onBack = onBack, onNewChat = onNewChatInProject)

        if (conversations.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(JarvesDimens.ScreenPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {

                JarvesIcon(JarvesIcons.MessageCircle, contentDescription = null, tint = JarvesColors.IconMuted, size = JarvesDimens.IconLarge)

                Spacer(Modifier.height(10.dp))

                Text("No chats in this project yet", color = JarvesColors.TextSecondary, fontSize = 13.5.sp)

                Spacer(Modifier.height(4.dp))

                Text(
                    "Start a new chat here and it is filed in this project.",
                    color = JarvesColors.TextMuted,
                    fontSize = 11.5.sp
                )

                Spacer(Modifier.height(14.dp))

                CompactActionButton(icon = JarvesIcons.SquarePen, label = "New Chat", onClick = onNewChatInProject)

            }

        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = JarvesDimens.ScreenPadding,
                    end = JarvesDimens.ScreenPadding,
                    top = 4.dp,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(JarvesDimens.ItemGap)
            ) {

                items(conversations, key = { it.id }) { conversation ->
                    ProjectChatRow(conversation = conversation, onClick = { onOpenChat(conversation.id) })
                }

            }

        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = JarvesDimens.ScreenPadding, vertical = 12.dp),
            horizontalArrangement = Arrangement.End
        ) {

            JarvesTextAction(
                text = "Delete project",
                color = JarvesColors.Danger,
                onClick = { deleteConfirmOpen = true }
            )

        }

    }

    if (deleteConfirmOpen) {
        AlertDialog(
            onDismissRequest = { deleteConfirmOpen = false },
            title = { Text("Delete this project?", color = JarvesColors.TextPrimary) },
            text = {
                Text(
                    "Only the project is deleted — its chats stay in Chats.",
                    color = JarvesColors.TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { deleteConfirmOpen = false; onDeleteProject() }) {
                    Text("Delete", color = JarvesColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmOpen = false }) {
                    Text("Cancel", color = JarvesColors.TextSecondary)
                }
            }
        )

    }

}


@Composable
private fun ProjectChatRow(conversation: Conversation, onClick: () -> Unit) {

    val subtitle = when {
        conversation.isEmpty -> "No messages yet"
        conversation.messageCount == 1 -> "1 message · ${formatTime(conversation.updatedAt)}"
        else -> "${conversation.messageCount} messages · ${formatTime(conversation.updatedAt)}"
    }

    JarvesCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = conversation.title, onClick = onClick)
                .heightIn(min = 60.dp)
                .padding(horizontal = JarvesDimens.CardPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            JarvesIcon(JarvesIcons.MessageCircle, contentDescription = null, size = JarvesDimens.IconSmall)

            Spacer(Modifier.width(10.dp))

            Column(Modifier.weight(1f)) {

                Text(
                    text = conversation.title.ifBlank { ConversationTitles.FALLBACK_TITLE },
                    color = JarvesColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(2.dp))

                Text(text = subtitle, color = JarvesColors.TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

            }

            Spacer(Modifier.width(8.dp))

            JarvesIcon(JarvesIcons.ChevronRight, contentDescription = null, tint = JarvesColors.IconMuted, size = 16.dp)

        }

    }

}


@Composable
private fun NewProjectDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {

    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Project", color = JarvesColors.TextPrimary) },
        text = {
            Column {
                Text(
                    "Give the project a name — for example a shop or a topic.",
                    color = JarvesColors.TextSecondary,
                    fontSize = 13.sp
                )

                Spacer(Modifier.height(12.dp))

                JarvesTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "Project name"
                )

            }

        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name) }
            ) {
                Text("Create", color = if (name.isNotBlank()) JarvesColors.Accent else JarvesColors.TextMuted)
            }

        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = JarvesColors.TextSecondary)
            }

        }
    )

}


private fun formatTime(timestamp: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(timestamp))

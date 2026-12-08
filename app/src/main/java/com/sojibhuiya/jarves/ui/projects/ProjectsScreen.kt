package com.sojibhuiya.jarves.ui.projects

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import com.sojibhuiya.jarves.ui.components.DeleteItemConfirmDialog
import com.sojibhuiya.jarves.ui.components.ItemLongPressMenu
import com.sojibhuiya.jarves.ui.components.JarvesBackRow
import com.sojibhuiya.jarves.ui.components.JarvesCard
import com.sojibhuiya.jarves.ui.components.JarvesIcon
import com.sojibhuiya.jarves.ui.components.JarvesPrimaryButton
import com.sojibhuiya.jarves.ui.components.JarvesTextAction
import com.sojibhuiya.jarves.ui.components.JarvesTextField
import com.sojibhuiya.jarves.ui.components.RenameItemDialog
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
 * Deleting a project deletes the project and all chats inside it — a project
 * chat only exists inside its project. Long-press a project for Edit (rename)
 * and Delete.
 */

@Composable
fun ProjectsScreen(
    projects: List<Project>,
    selectedProjectId: String?,
    conversations: List<Conversation>,
    onSelectProject: (String) -> Unit,
    onNewProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    // 0.2.45: long-press Edit (rename) on the list rows.
    onRenameProject: ((String, String) -> Unit)? = null,
    // 0.2.46: long-press Edit / Delete on the chats inside a project — the same
    // menu as general chats, not a bare tap-only row.
    onRenameConversation: ((String, String) -> Unit)? = null,
    onDeleteConversation: ((String) -> Unit)? = null,
    onOpenChat: (String) -> Unit,
    onNewChatInProject: () -> Unit,
    onBack: () -> Unit,
    createDialogOpen: Boolean,
    onCreateDialogChange: (Boolean) -> Unit
) {

    val selected = projects.firstOrNull { it.id == selectedProjectId }

    // 0.2.45: deleting a project deletes the project AND all chats inside it,
    // so Delete always asks first — from the list long-press or the detail screen.
    var deleteConfirmProject by remember { mutableStateOf<Project?>(null) }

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
                onRenameProject = onRenameProject,
                onDeleteProject = { deleteConfirmProject = it },
                onBack = onBack,
                onCreateClick = { onCreateDialogChange(true) }
            )

        } else {
            ProjectDetail(
                project = selected,
                conversations = conversations.filter { it.projectId == selected.id },
                onOpenChat = onOpenChat,
                onRenameConversation = onRenameConversation,
                onDeleteConversation = onDeleteConversation,
                onNewChatInProject = onNewChatInProject,
                onDeleteProject = { deleteConfirmProject = selected },
                onBack = onBack
            )

        }

    }

    deleteConfirmProject?.let { project ->
        val chatsLine = when (project.chatCount) {
            0 -> "This project has no chats."
            1 -> "This project has 1 chat."
            else -> "This project has ${project.chatCount} chats."
        }
        DeleteItemConfirmDialog(
            dialogTitle = "Delete this project?",
            message = "$chatsLine The project and all its chats will be deleted. This cannot be undone.",
            onDismiss = { deleteConfirmProject = null },
            onConfirm = { onDeleteProject(project.id); deleteConfirmProject = null }
        )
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
    onRenameProject: ((String, String) -> Unit)? = null,
    onDeleteProject: ((Project) -> Unit)? = null,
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
                    ProjectRow(
                        project = project,
                        onClick = { onSelectProject(project.id) },
                        onRename = onRenameProject,
                        onDelete = onDeleteProject?.let { delete -> { delete(project) } }
                    )
                }

            }

        }

    }

}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectRow(
    project: Project,
    onClick: () -> Unit,
    onRename: ((String, String) -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {

    val subtitle = when (project.chatCount) {
        0 -> "No chats yet"
        1 -> "1 chat"
        else -> "${project.chatCount} chats"
    }

    // 0.2.45: long-press opens the Edit / Delete menu. Delete asks first (the
    // confirm dialog at the ProjectsScreen level) and removes the project and
    // all chats inside it.
    var menuExpanded by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    val hasMenu = onRename != null || onDelete != null

    Box(Modifier.fillMaxWidth()) {
        JarvesCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = if (hasMenu) ({ menuExpanded = true }) else null,
                        onClickLabel = project.name
                    )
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
        if (hasMenu) {
            ItemLongPressMenu(
                expanded = menuExpanded,
                onDismiss = { menuExpanded = false },
                onEdit = { menuExpanded = false; renameOpen = true },
                onDelete = { menuExpanded = false; onDelete?.invoke() }
            )
        }
    }
    if (renameOpen && onRename != null) {
        RenameItemDialog(
            dialogTitle = "Rename project",
            currentName = project.name,
            onDismiss = { renameOpen = false },
            onSave = { name -> renameOpen = false; onRename(project.id, name) }
        )
    }

}


@Composable
private fun ProjectDetail(
    project: Project,
    conversations: List<Conversation>,
    onOpenChat: (String) -> Unit,
    onRenameConversation: ((String, String) -> Unit)? = null,
    onDeleteConversation: ((String) -> Unit)? = null,
    onNewChatInProject: () -> Unit,
    onDeleteProject: () -> Unit,
    onBack: () -> Unit
) {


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
                    ProjectChatRow(
                        conversation = conversation,
                        onClick = { onOpenChat(conversation.id) },
                        onRename = onRenameConversation,
                        onDelete = onDeleteConversation
                    )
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
                onClick = onDeleteProject
            )

        }

    }

}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectChatRow(
    conversation: Conversation,
    onClick: () -> Unit,
    onRename: ((String, String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null
) {

    val subtitle = when {
        conversation.isEmpty -> "No messages yet"
        conversation.messageCount == 1 -> "1 message · ${formatTime(conversation.updatedAt)}"
        else -> "${conversation.messageCount} messages · ${formatTime(conversation.updatedAt)}"
    }

    // 0.2.46: long-press opens the Edit / Delete menu, exactly like the general
    // chat rows — before this the row was tap-only, so a chat inside a project
    // could not be renamed or deleted at all. Delete asks first and removes
    // only this chat; the project and its other chats are untouched.
    var menuExpanded by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    val hasMenu = onRename != null || onDelete != null

    Box(Modifier.fillMaxWidth()) {
        JarvesCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = if (hasMenu) ({ menuExpanded = true }) else null,
                        onClickLabel = conversation.title
                    )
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
        if (hasMenu) {
            ItemLongPressMenu(
                expanded = menuExpanded,
                onDismiss = { menuExpanded = false },
                onEdit = { menuExpanded = false; renameOpen = true },
                onDelete = { menuExpanded = false; deleteOpen = true }
            )
        }
    }
    if (renameOpen && onRename != null) {
        RenameItemDialog(
            dialogTitle = "Rename chat",
            currentName = conversation.title.ifBlank { ConversationTitles.FALLBACK_TITLE },
            onDismiss = { renameOpen = false },
            onSave = { name -> renameOpen = false; onRename(conversation.id, name) }
        )
    }
    if (deleteOpen && onDelete != null) {
        DeleteItemConfirmDialog(
            dialogTitle = "Delete this chat?",
            message = "This chat and its messages will be deleted.",
            onDismiss = { deleteOpen = false },
            onConfirm = { deleteOpen = false; onDelete(conversation.id) }
        )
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

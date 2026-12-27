package com.sojibhuiya.jarves.ui.components


import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background

import androidx.compose.foundation.text.selection.SelectionContainer

import androidx.compose.foundation.border

import androidx.compose.foundation.clickable

import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.layout.Arrangement

import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.ColumnScope

import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.layout.Spacer

import androidx.compose.foundation.layout.fillMaxHeight

import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.heightIn

import androidx.compose.foundation.layout.navigationBarsPadding

import androidx.compose.foundation.layout.padding

import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.statusBarsPadding

import androidx.compose.foundation.layout.width

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.LocalIndication

import androidx.compose.foundation.interaction.MutableInteractionSource

import androidx.compose.foundation.interaction.collectIsPressedAsState

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.verticalScroll

import androidx.compose.material3.AlertDialog

import androidx.compose.material3.DropdownMenu

import androidx.compose.material3.DropdownMenuItem

import androidx.compose.material3.Icon

import androidx.compose.material3.ModalDrawerSheet

import androidx.compose.material3.OutlinedTextField

import androidx.compose.material3.OutlinedTextFieldDefaults

import androidx.compose.material3.Switch

import androidx.compose.material3.SwitchDefaults

import androidx.compose.material3.Text

import androidx.compose.material3.TextButton

import androidx.compose.runtime.Composable

import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.remember

import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.draw.clip

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.ui.semantics.contentDescription

import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.text.input.VisualTransformation

import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp

import com.sojibhuiya.jarves.chat.Conversation

import com.sojibhuiya.jarves.chat.ConversationTitles

import com.sojibhuiya.jarves.chat.Project

import com.sojibhuiya.jarves.ui.icons.JarvesIcons

import com.sojibhuiya.jarves.ui.theme.JarvesColors

import com.sojibhuiya.jarves.ui.theme.JarvesDimens

import com.sojibhuiya.jarves.ui.theme.JarvesTypography


/**
 * Shared building blocks. Screens compose these instead of restyling primitives, which keeps
 * spacing, radii, type scale and the monochrome icon language identical everywhere.
 */


// ---------------------------------------------------------------------------- icons


/** The only way icons should be drawn: one colour, one size scale, optional description. */
@Composable
fun JarvesIcon(
    imageVector: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = JarvesColors.IconDefault,
    size: androidx.compose.ui.unit.Dp = JarvesDimens.IconSize
) {

    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size)
    )

}


/**
 * Icon-only action: a perfectly circular surface (never a rounded rectangle) with the glyph
 * optically centred, a 44 dp touch target, and a subtle pressed state. Every icon-only control
 * in the app — Back, Menu, Edit, Delete, Close — comes from this one component.
 */
@Composable
fun JarvesIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = JarvesColors.IconDefault,
    size: androidx.compose.ui.unit.Dp = JarvesDimens.IconSize,
    background: Color = JarvesColors.ButtonNeutral,
    borderColor: Color = JarvesColors.ButtonNeutralBorder
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(JarvesDimens.IconButtonSize)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        JarvesIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            size = size
        )
        // Very subtle pressed overlay — no shadow, no bright colour.
        if (pressed) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.10f))
            )
        }
    }
}


/** Icon + short label on one button surface (e.g. Settings' Edit action). */
@Composable
fun JarvesIconTextAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = JarvesColors.Accent
) {
    Row(
        modifier = modifier
            .height(JarvesDimens.CompactButtonHeight)
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .background(JarvesColors.ButtonNeutral)
            .border(1.dp, JarvesColors.ButtonNeutralBorder, RoundedCornerShape(JarvesDimens.ControlRadius))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        JarvesIcon(icon, contentDescription = null, tint = tint, size = JarvesDimens.IconSmall)
        Spacer(Modifier.width(5.dp))
        Text(label, color = tint, fontSize = 12.5.sp)
    }
}


// ---------------------------------------------------------------------------- surfaces


/** Card/row surface: slightly lighter than the background, 1 dp subtle border, no shadow. */
@Composable
fun JarvesCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(JarvesDimens.CardRadius))
            .background(JarvesColors.Surface)
            .border(1.dp, JarvesColors.Border, RoundedCornerShape(JarvesDimens.CardRadius)),
        content = content
    )
}


/** Small uppercase group heading used above each section (the original Settings label). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    JarvesSectionHeader(text = text, modifier = modifier)


/** Small uppercase group heading used above each section. */
@Composable
fun JarvesSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = JarvesTypography.SectionHeader,
        modifier = modifier
    )
}


/** 1 dp divider in the shared border colour. */
@Composable
fun JarvesDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(JarvesColors.Border)
    )
}


// ---------------------------------------------------------------------------- actions


/**
 * Compact back affordance: the arrow glyph alone (no text label) on the same surface as every
 * other icon button, so the control is clearly visible on Settings, API Providers and Chats.
 * Delegates to [JarvesIconButton] — one implementation, one look.
 */
@Composable
fun JarvesBackRow(onBack: () -> Unit, modifier: Modifier = Modifier) {
    JarvesIconButton(
        icon = JarvesIcons.ArrowLeft,
        contentDescription = "Back",
        onClick = onBack,
        modifier = modifier,
        tint = JarvesColors.IconDefault,
        size = JarvesDimens.IconLarge
    )
}


/**
 * Compact header action (e.g. "+ Add"): small icon + short label, outlined, understated.
 * Never full-width, never filled.
 */
@Composable
fun CompactActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(JarvesDimens.HeaderButtonHeight)
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .background(JarvesColors.ButtonNeutral)
            .border(1.dp, JarvesColors.ButtonNeutralBorder, RoundedCornerShape(JarvesDimens.ControlRadius))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        JarvesIcon(icon, contentDescription = null, size = JarvesDimens.IconSmall)
        Spacer(Modifier.width(6.dp))
        Text(label, style = JarvesTypography.ItemTitle, fontSize = 13.sp)
    }
}


/** Compact labelled action on its own small surface (Save, Cancel, Show/Hide, Edit). */
@Composable
fun JarvesTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = JarvesColors.Accent,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .height(JarvesDimens.CompactButtonHeight)
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .background(if (enabled) JarvesColors.ButtonNeutral else JarvesColors.SurfaceMuted)
            .border(
                1.dp,
                if (enabled) JarvesColors.ButtonNeutralBorder else JarvesColors.Border,
                RoundedCornerShape(JarvesDimens.ControlRadius)
            )
            .clickable(enabled = enabled, onClickLabel = text, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) color else JarvesColors.TextMuted,
            fontSize = 12.5.sp
        )
    }
}


/**
 * Primary action: its own subtle surface with a faint accent border and accent label — clearly
 * more prominent than a secondary action, but never a bright filled block.
 */
@Composable
fun JarvesPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .height(JarvesDimens.ButtonHeight)
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .background(if (enabled) JarvesColors.ButtonPrimary else JarvesColors.SurfaceMuted)
            .border(
                1.dp,
                if (enabled) JarvesColors.ButtonPrimaryBorder else JarvesColors.Border,
                RoundedCornerShape(JarvesDimens.ControlRadius)
            )
            .clickable(enabled = enabled, onClickLabel = text, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) JarvesColors.Accent else JarvesColors.TextMuted,
            fontSize = 13.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
        )
    }
}


/** Secondary action: same surface language, neutral border and quieter label. */
@Composable
fun JarvesSecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(JarvesDimens.ButtonHeight)
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .background(JarvesColors.ButtonNeutral)
            .border(1.dp, JarvesColors.ButtonNeutralBorder, RoundedCornerShape(JarvesDimens.ControlRadius))
            .clickable(onClickLabel = text, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = JarvesColors.TextSecondary, fontSize = 13.sp)
    }
}


/** Provider enable/disable control: quiet track, accent thumb only while enabled. */
@Composable
fun CompactSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        colors = SwitchDefaults.colors(
            checkedThumbColor = JarvesColors.Accent,
            checkedTrackColor = JarvesColors.AccentSoft,
            checkedBorderColor = JarvesColors.Accent.copy(alpha = 0.45f),
            uncheckedThumbColor = JarvesColors.IconMuted,
            uncheckedTrackColor = JarvesColors.SurfaceMuted,
            uncheckedBorderColor = JarvesColors.Border
        )
    )
}


// ---------------------------------------------------------------------------- inputs


/** Shared field colours so every input in the app looks identical. */
@Composable
fun jarvesFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = JarvesColors.TextPrimary,
    unfocusedTextColor = JarvesColors.TextPrimary,
    focusedContainerColor = JarvesColors.SurfaceMuted,
    unfocusedContainerColor = JarvesColors.SurfaceMuted,
    errorContainerColor = JarvesColors.SurfaceMuted,
    cursorColor = JarvesColors.Accent,
    focusedBorderColor = JarvesColors.Accent.copy(alpha = 0.65f),
    unfocusedBorderColor = JarvesColors.Border,
    errorBorderColor = JarvesColors.Danger,
    focusedLabelColor = JarvesColors.TextSecondary,
    unfocusedLabelColor = JarvesColors.TextMuted,
    errorLabelColor = JarvesColors.Danger,
    focusedPlaceholderColor = JarvesColors.TextMuted,
    unfocusedPlaceholderColor = JarvesColors.TextMuted,
    focusedSupportingTextColor = JarvesColors.Danger,
    unfocusedSupportingTextColor = JarvesColors.TextMuted,
    errorSupportingTextColor = JarvesColors.Danger
)


/** Compact single-line text field used by every form in the app. */
@Composable
fun JarvesTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true
) {
    Column(modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
            placeholder = { Text(placeholder, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = singleLine,
            isError = isError,
            shape = RoundedCornerShape(JarvesDimens.FieldRadius),
            visualTransformation = visualTransformation,
            trailingIcon = trailing,
            colors = jarvesFieldColors()
        )
        if (supportingText != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = supportingText,
                color = if (isError) JarvesColors.Danger else JarvesColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }
}


/**
 * Inline status/error line.
 *
 * The text is selectable on purpose: the line is where the on-device diagnostic block appears, and
 * a user has to be able to copy it (long-press / drag) and send it on. When [onCopy] is supplied a
 * small copy action is shown as well, so one tap takes the whole line.
 */
@Composable
fun JarvesStatusLine(
    text: String,
    isError: Boolean,
    modifier: Modifier = Modifier,
    onCopy: (() -> Unit)? = null
) {
    if (text.isBlank()) return
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(if (isError) JarvesColors.Danger else JarvesColors.Success)
        )
        Spacer(Modifier.width(8.dp))
        SelectionContainer(Modifier.weight(1f)) {
            Text(
                text = text,
                color = if (isError) JarvesColors.Danger else JarvesColors.TextSecondary,
                fontSize = 11.5.sp
            )
        }
        if (onCopy != null) {
            Spacer(Modifier.width(8.dp))
            JarvesIconTextAction(
                icon = JarvesIcons.Copy,
                label = "Copy",
                onClick = onCopy,
                tint = JarvesColors.Accent
            )
        }
    }
}


// ---------------------------------------------------------------------------- navigation


/**
 * One drawer row. Monochrome icon, label, selected state shown with a soft accent background
 * and accent label — icons themselves never change colour by category.
 *
 * 0.2.43: big and bold, like Muse's sidebar — a 26 dp icon and an 18 sp bold label, so the
 * destinations are clearly visible at a glance.
 */
@Composable
fun NavigationItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = JarvesDimens.DrawerRowHeight)
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .background(if (selected) JarvesColors.AccentSoft else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        JarvesIcon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) JarvesColors.Accent else JarvesColors.IconDefault,
            size = JarvesDimens.DrawerIconSize
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = JarvesTypography.DrawerLabel,
            color = if (selected) JarvesColors.Accent else JarvesColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badge != null) {
            Text(badge, style = JarvesTypography.Caption)
        }
    }
}


/** One recent-chat row in the sidebar: icon + title, selected state like [NavigationItem]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerChatRow(
    conversation: Conversation,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: ((String, String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null
) {
    // 0.2.45: long-press opens the Edit / Delete menu. The menu and dialogs are
    // only offered when the callbacks are supplied.
    var menuExpanded by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    val hasMenu = onRename != null || onDelete != null
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
                .background(if (selected) JarvesColors.AccentSoft else Color.Transparent)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = if (hasMenu) ({ menuExpanded = true }) else null,
                    onClickLabel = conversation.title
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            JarvesIcon(
                imageVector = JarvesIcons.MessageCircle,
                contentDescription = null,
                tint = if (selected) JarvesColors.Accent else JarvesColors.IconMuted,
                size = 20.dp
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = conversation.title.ifBlank { ConversationTitles.FALLBACK_TITLE },
                style = JarvesTypography.ItemTitle,
                fontSize = 15.sp,
                color = if (selected) JarvesColors.Accent else JarvesColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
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


/**
 * The app navigation drawer — the Claude / ChatGPT-style sidebar, in the established Jarves
 * dark theme: brand at the top, a prominent New Chat action, the destinations, then the
 * recent-chats list, with Settings pinned to the very bottom above a
 * subtle divider so it can never scroll away.
 *
 * 0.2.45: projects live INSIDE the Projects screen — the drawer holds a single
 * "Projects" entry that opens it. The project arguments below are kept for the
 * existing caller; the drawer no longer lists projects inline and never creates
 * them, so a new project can never appear beside or below a "New Project" row.
 * Recent Chats lists general chats only — a chat inside a project never appears
 * here (0.2.45 containment).
 *
 * The sidebar extras (New Chat, chats) are optional — older callers that only pass
 * the four navigation arguments keep compiling and get the plain drawer.
 */
@Composable
fun NavigationDrawer(
    assistantName: String,
    currentRoute: String,
    onNavigate: (route: String) -> Unit,
    onClose: () -> Unit,
    onNewChat: (() -> Unit)? = null,
    conversations: List<Conversation> = emptyList(),
    selectedConversationId: String? = null,
    onSelectConversation: ((String) -> Unit)? = null,
    // 0.2.45: long-press Edit / Delete for recent chats.
    onRenameConversation: ((String, String) -> Unit)? = null,
    onDeleteConversation: ((String) -> Unit)? = null,
    projects: List<Project> = emptyList(),
    selectedProjectId: String? = null,
    onSelectProject: ((String) -> Unit)? = null,
    onNewProject: (() -> Unit)? = null
) {

    // 0.2.44: whether the drawer shows every recent chat or only the first few.
    var showAllRecentChats by remember { mutableStateOf(false) }

    ModalDrawerSheet(
        drawerContainerColor = JarvesColors.Background,
        drawerContentColor = JarvesColors.TextPrimary,
        drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
        modifier = Modifier
            .width(JarvesDimens.DrawerWidth)
            .fillMaxHeight()
    ) {

        Column(Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {

            // ---- Header: only the saved Assistant Name (reactive DataStore value)
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = assistantName.ifBlank { "Jarves" },
                    style = JarvesTypography.DrawerTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                JarvesIconButton(
                    icon = JarvesIcons.X,
                    contentDescription = "Close navigation",
                    onClick = onClose,
                    tint = JarvesColors.IconMuted,
                    size = JarvesDimens.IconSmall
                )
            }

            // ---- Main area (scrollable when it grows), Settings stays pinned below
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(JarvesDimens.DrawerRowGap)
            ) {

                // ---- New Chat, first and prominent — like Claude / ChatGPT's sidebar.
                if (onNewChat != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
                            .background(JarvesColors.ButtonPrimary)
                            .border(1.dp, JarvesColors.ButtonPrimaryBorder, RoundedCornerShape(JarvesDimens.ControlRadius))
                            .clickable(onClickLabel = "New Chat", onClick = onNewChat)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        JarvesIcon(
                            imageVector = JarvesIcons.SquarePen,
                            contentDescription = null,
                            tint = JarvesColors.Accent,
                            size = 20.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "New Chat",
                            style = JarvesTypography.DrawerLabel,
                            fontSize = 16.sp,
                            color = JarvesColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // 0.2.45: no "Chats" row — the drawer already has New Chat and
                // Recent Chats, so a separate Chats entry is not needed. The
                // Chats screen itself stays: tapping a recent chat, or a chat
                // inside a project, still opens it.
                NavigationItem(
                    icon = JarvesIcons.Puzzle,
                    label = "Plugins",
                    selected = currentRoute == JarvesNavigation.PLUGINS,
                    onClick = { onNavigate(JarvesNavigation.PLUGINS) }
                )

                // ---- Projects: one entry that opens the dedicated Projects screen.
                // 0.2.45: projects live INSIDE the Projects screen — the New Project
                // button is at the top there and the projects sit in a clean list
                // below it. The drawer never lists projects inline and never
                // creates them, so a new project can never appear beside or
                // below a "New Project" row here.
                NavigationItem(
                    icon = JarvesIcons.Folder,
                    label = "Projects",
                    selected = currentRoute == JarvesNavigation.PROJECTS,
                    onClick = { onNavigate(JarvesNavigation.PROJECTS) }
                )

                // ---- Recent chats: the side list, newest first — tapping one opens it.
                // 0.2.45: only GENERAL chats are listed here. A chat created inside a
                // project lives only inside that project and never appears here.
                val generalChats = conversations.filter { it.projectId == null }
                if (generalChats.isNotEmpty() && onSelectConversation != null) {
                    Spacer(Modifier.height(12.dp))
                    JarvesSectionHeader(
                        text = "Recent chats",
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    // 0.2.44: only the first 5 recent chats, then a "See All" row
                    // that expands the rest in place. The full list stays one tap
                    // away on the Chats screen; the drawer never scrolls forever.
                    visibleRecentChats(generalChats, showAllRecentChats).forEach { conversation ->
                        DrawerChatRow(
                            conversation = conversation,
                            selected = conversation.id == selectedConversationId,
                            onClick = {
                                onSelectConversation(conversation.id)
                                onNavigate(JarvesNavigation.CHATS)
                            },
                            onRename = onRenameConversation,
                            onDelete = onDeleteConversation
                        )
                    }
                    if (generalChats.size > RECENT_CHATS_LIMIT) {
                        DrawerSeeAllRow(
                            expanded = showAllRecentChats,
                            hiddenCount = generalChats.size - RECENT_CHATS_LIMIT,
                            onClick = { showAllRecentChats = !showAllRecentChats }
                        )
                    }
                }

            }

            // ---- Settings, permanently anchored to the bottom
            JarvesDivider(Modifier.padding(horizontal = 14.dp))
            Column(
                Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(JarvesDimens.DrawerRowGap)
            ) {
                NavigationItem(
                    icon = JarvesIcons.Settings,
                    label = "Settings",
                    selected = currentRoute == JarvesNavigation.SETTINGS ||
                        currentRoute == JarvesNavigation.API_PROVIDERS ||
                        currentRoute == JarvesNavigation.SKILLS,
                    onClick = { onNavigate(JarvesNavigation.SETTINGS) }
                )
            }
        }
    }
}


/**
 * 0.2.44: the "See All" row under the first [RECENT_CHATS_LIMIT] recent chats.
 * Collapsed it reads "See All (N more)"; expanded it reads "Show less" and
 * tapping it collapses the list back to the first few. Same row shape as a
 * chat row, so it sits naturally at the end of the list.
 */
@Composable
private fun DrawerSeeAllRow(
    expanded: Boolean,
    hiddenCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .clickable(
                onClickLabel = if (expanded) "Show less" else "See all recent chats",
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (expanded) "Show less" else "See All ($hiddenCount more)",
            style = JarvesTypography.ItemTitle,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = JarvesColors.Accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        JarvesIcon(
            JarvesIcons.ChevronRight,
            contentDescription = null,
            tint = JarvesColors.Accent,
            size = 16.dp
        )
    }
}


// ---------------------------------------------------------------------------- long-press menus
//
// 0.2.45: long-press Edit / Delete, shared by chat rows (drawer, Chats screen)
// and project rows (Projects screen). The menu itself only offers the two
// actions; the dialogs live here too, so every row behaves the same.

/**
 * The small Edit / Delete menu that opens on a long press. Rendered inside a
 * Box wrapping the row, so it anchors to the row that was pressed.
 */
@Composable
fun ItemLongPressMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text("Edit", color = JarvesColors.TextPrimary, fontSize = 13.5.sp) },
            leadingIcon = {
                JarvesIcon(JarvesIcons.Pencil, contentDescription = null, size = JarvesDimens.IconSmall)
            },
            onClick = onEdit
        )
        DropdownMenuItem(
            text = { Text("Delete", color = JarvesColors.Danger, fontSize = 13.5.sp) },
            leadingIcon = {
                JarvesIcon(JarvesIcons.Trash, contentDescription = null, tint = JarvesColors.Danger, size = JarvesDimens.IconSmall)
            },
            onClick = onDelete
        )
    }
}

/**
 * Rename dialog: the current name is pre-filled so the user edits it.
 * Save stays disabled while the field is blank.
 */
@Composable
fun RenameItemDialog(
    dialogTitle: String,
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, color = JarvesColors.TextPrimary) },
        text = {
            JarvesTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Name"
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name) }
            ) {
                Text("Save", color = if (name.isNotBlank()) JarvesColors.Accent else JarvesColors.TextMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = JarvesColors.TextSecondary)
            }
        }
    )
}

/**
 * Delete confirm dialog: plain-English consequence first, Delete in red.
 * Nothing is deleted until Delete is tapped here.
 */
@Composable
fun DeleteItemConfirmDialog(
    dialogTitle: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle, color = JarvesColors.TextPrimary) },
        text = {
            Text(message, color = JarvesColors.TextSecondary)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = JarvesColors.Danger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = JarvesColors.TextSecondary)
            }
        }
    )
}


/** Route constants shared by the drawer and the content host. */
object JarvesNavigation {
    const val HOME = "home"
    const val CHATS = "chats"
    const val SETTINGS = "settings"
    const val API_PROVIDERS = "api_providers"
    // 0.2.40: Plugins is a separate screen, opened from the drawer — NOT inside Settings.
    const val PLUGINS = "plugins"
    /** Skills has its own destination and never depends on the Plugins screen. */
    const val SKILLS = "skills"
    // 0.2.43: Projects is a separate screen, opened from the drawer sidebar.
    const val PROJECTS = "projects"
    // 0.2.47: Memory is a separate screen, opened from the home page's
    // SYSTEM MODULES box — the list of everything Jarves remembers.
    const val MEMORY = "memory"
}


// ---------------------------------------------------------------------------- compatibility


/**
 * Thin aliases kept so screens written against the earlier component names keep compiling.
 * They delegate to [CompactActionButton] / [JarvesIconButton], so there is still exactly one
 * implementation of each visual style.
 */
@Composable
fun CompactAddButton(onClick: () -> Unit, label: String = "Add", modifier: Modifier = Modifier) =
    CompactActionButton(icon = JarvesIcons.Add, label = label, onClick = onClick, modifier = modifier)


@Composable
fun IconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = JarvesColors.IconDefault,
    modifier: Modifier = Modifier,
    background: Color = JarvesColors.ButtonNeutral,
    borderColor: Color = JarvesColors.ButtonNeutralBorder
) = JarvesIconButton(
    icon = icon,
    contentDescription = contentDescription,
    onClick = onClick,
    modifier = modifier,
    tint = tint,
    background = background,
    borderColor = borderColor
)

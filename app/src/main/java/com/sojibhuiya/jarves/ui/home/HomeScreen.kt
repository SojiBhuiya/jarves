package com.sojibhuiya.jarves.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sojibhuiya.jarves.chat.ChatMessage
import com.sojibhuiya.jarves.chat.Conversation
import com.sojibhuiya.jarves.chat.Project
import com.sojibhuiya.jarves.ui.components.JarvesBackRow
import com.sojibhuiya.jarves.ui.components.JarvesNavigation
import com.sojibhuiya.jarves.ui.components.JarvesCard
import com.sojibhuiya.jarves.ui.components.JarvesIcon
import com.sojibhuiya.jarves.ui.components.JarvesIconButton
import com.sojibhuiya.jarves.ui.components.JarvesTextField
import com.sojibhuiya.jarves.ui.icons.JarvesIcons
import com.sojibhuiya.jarves.ui.theme.JarvesColors
import com.sojibhuiya.jarves.ui.theme.JarvesDimens
import com.sojibhuiya.jarves.ui.theme.JarvesTypography

/**
 * 0.2.47: the new home page, built from the approved mockup.
 *
 * - No title text at the top and no drawer any more (0.2.48: the drawer is
 *   gone — Home itself lists where to go, see the nav section below).
 * - The approved avatar fills the upper space. Tapping it starts / stops the
 *   live voice session, like the old voice orb. If the avatar bytes ever fail
 *   to decode, the old orb is shown instead — a bad asset never blanks Home.
 * - Bottom-left: the SYSTEM MODULES box (MEMORY / SKILLS / CHAT / SETTING).
 * - Bottom-right: the small YOUR WORLD bar — tapping it opens the feed popup.
 * - One status line at the very bottom: it is the only place that says
 *   whether Jarves is listening for its name, silent, or live.
 */
@Composable
fun JarvesHomeScreen(
    geminiEnabled: Boolean,
    hasKey: Boolean,
    connected: Boolean,
    connecting: Boolean,
    status: String,
    wakeState: WakeWordState,
    wakeListenerAvailable: Boolean,
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenSkills: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenYourWorld: () -> Unit
) {
    // 0.2.48: gentle idle motion — the avatar is a still picture, so the
    // motion is a slow drift + breathing scale + glow pulse + a tiny sway,
    // all in graphicsLayer (no layout work, cheap on battery). This is a
    // subtle motion effect, not a live 3D character.
    val avatarMotion = rememberInfiniteTransition(label = "avatarMotion")
    val driftY by avatarMotion.animateFloat(
        initialValue = -AvatarMotion.DRIFT_DP,
        targetValue = AvatarMotion.DRIFT_DP,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.DRIFT_MILLIS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "drift"
    )
    val breathe by avatarMotion.animateFloat(
        initialValue = AvatarMotion.BREATHE_MIN,
        targetValue = AvatarMotion.BREATHE_MAX,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.BREATHE_MILLIS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val glow by avatarMotion.animateFloat(
        initialValue = AvatarMotion.GLOW_MIN,
        targetValue = AvatarMotion.GLOW_MAX,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.GLOW_MILLIS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "glow"
    )
    val sway by avatarMotion.animateFloat(
        initialValue = -AvatarMotion.SWAY_DEGREES,
        targetValue = AvatarMotion.SWAY_DEGREES,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.SWAY_MILLIS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "sway"
    )

    Column(Modifier.fillMaxSize()) {
        // The avatar takes the whole upper space.
        val avatarBitmap = remember { JarvesAvatarAsset.loadAvatarBitmap() }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .graphicsLayer {
                    translationY = driftY
                    scaleX = breathe
                    scaleY = breathe
                    rotationZ = sway
                },
            contentAlignment = Alignment.Center
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap.asImageBitmap(),
                    contentDescription = "Jarves — tap to talk",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            1.dp,
                            if (wakeState == WakeWordState.LISTENING || wakeState == WakeWordState.SILENCED) {
                                JarvesColors.Accent.copy(alpha = glow)
                            } else {
                                JarvesColors.Border
                            },
                            RoundedCornerShape(20.dp)
                        )
                        .clickable(onClickLabel = "Talk to Jarves", onClick = onVoiceClick)
                )
            } else {
                // Fallback: the old voice orb, so a bad asset never blanks Home.
                Box(
                    Modifier
                        .size(166.dp)
                        .background(if (connected) Color(0xFF12465A) else Color(0xFF0D2940), CircleShape)
                        .clickable(onClick = onVoiceClick),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (connected) "◉" else if (connecting) "…" else "◎",
                        color = Color(0xFF55D9FF),
                        fontSize = 76.sp
                    )
                }
            }
        }
        // Bottom row: modules box on the left, Your World bar on the right.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            SystemModulesBox(
                onOpenMemory = onOpenMemory,
                onOpenSkills = onOpenSkills,
                onOpenChat = onOpenChat,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.weight(1f)
            )
            YourWorldBar(
                onClick = onOpenYourWorld,
                modifier = Modifier.weight(1f)
            )
        }
        // 0.2.48: the drawer is gone — Home itself lists where to go:
        // Home, then Plugins below it, then Projects below that.
        HomeNavSection(
            currentRoute = currentRoute,
            onNavigate = onNavigate,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp)
        )
        // One-line status: the only place that says what Jarves is doing.
        Text(
            text = homeStatusLine(
                geminiEnabled = geminiEnabled,
                hasKey = hasKey,
                connected = connected,
                connecting = connecting,
                status = status,
                wakeState = wakeState,
                wakeListenerAvailable = wakeListenerAvailable
            ),
            color = if (connected) Color(0xFF66D9A8) else Color(0xFF9FB3C5),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 14.dp)
        )
    }
}

/** The status line: live state first, then setup problems, then the wake state. */
fun homeStatusLine(
    geminiEnabled: Boolean,
    hasKey: Boolean,
    connected: Boolean,
    connecting: Boolean,
    status: String,
    wakeState: WakeWordState,
    wakeListenerAvailable: Boolean
): String = when {
    connected -> "LIVE VOICE CONNECTED"
    connecting -> "CONNECTING TO GEMINI LIVE"
    !geminiEnabled -> "Gemini: OFF — turn it on in API Providers"
    !hasKey -> "Gemini API Key needed — add it in API Providers"
    wakeState == WakeWordState.SILENCED -> "Silent — say \"Jarves\" to wake"
    wakeState == WakeWordState.LISTENING && wakeListenerAvailable -> "Listening for \"Jarves\"…"
    wakeState == WakeWordState.LISTENING -> "Tap the avatar to talk"
    status.isNotBlank() -> status
    else -> "Tap the avatar to talk"
}

/**
 * 0.2.48: Home's own navigation — the drawer is gone. Home is the current
 * page; Plugins and Projects below it open those screens. The rows come
 * from [homeNavDestinations] so the list is the same everywhere.
 */
@Composable
private fun HomeNavSection(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clip(RoundedCornerShape(JarvesDimens.CardRadius))
            .background(JarvesColors.Surface)
            .border(1.dp, JarvesColors.Border, RoundedCornerShape(JarvesDimens.CardRadius))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        homeNavDestinations().forEach { dest ->
            val selected = currentRoute == dest.route
            val icon = when (dest.route) {
                JarvesNavigation.PLUGINS -> JarvesIcons.Puzzle
                JarvesNavigation.PROJECTS -> JarvesIcons.Folder
                else -> JarvesIcons.Bot
            }
            val tint = if (selected) JarvesColors.Accent else JarvesColors.TextSecondary
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
                    .clickable(onClickLabel = dest.label, onClick = { onNavigate(dest.route) })
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                JarvesIcon(icon, contentDescription = null, tint = tint, size = 16.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = dest.label,
                    color = tint,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SystemModulesBox(
    onOpenMemory: () -> Unit,
    onOpenSkills: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .clip(RoundedCornerShape(JarvesDimens.CardRadius))
            .background(JarvesColors.Surface)
            .border(1.dp, JarvesColors.Border, RoundedCornerShape(JarvesDimens.CardRadius))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "SYSTEM MODULES",
            style = JarvesTypography.SectionHeader,
            modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        ModuleRow(
            icon = JarvesIcons.History,
            label = "MEMORY",
            tint = Color(0xFF55D9FF),
            onClick = onOpenMemory
        )
        ModuleRow(
            icon = JarvesIcons.Puzzle,
            label = "SKILLS",
            tint = Color(0xFF66D9A8),
            onClick = onOpenSkills
        )
        ModuleRow(
            icon = JarvesIcons.MessageCircle,
            label = "CHAT",
            tint = JarvesColors.Accent,
            onClick = onOpenChat
        )
        ModuleRow(
            icon = JarvesIcons.Settings,
            label = "SETTING",
            tint = Color(0xFFB39DDB),
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun ModuleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(JarvesDimens.ControlRadius))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        JarvesIcon(icon, contentDescription = null, tint = tint, size = 16.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun YourWorldBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(JarvesColors.ButtonPrimary)
                .border(1.dp, JarvesColors.ButtonPrimaryBorder, RoundedCornerShape(24.dp))
                .clickable(onClickLabel = "Open Your World", onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            JarvesIcon(JarvesIcons.Search, contentDescription = null, tint = JarvesColors.Accent, size = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "YOUR WORLD",
                color = JarvesColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            JarvesIcon(JarvesIcons.ChevronRight, contentDescription = null, tint = JarvesColors.Accent, size = 16.dp)
        }
        Text(
            text = "Tap to view 3 updates",
            color = JarvesColors.TextMuted,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 14.dp, top = 6.dp)
        )
    }
}

// ---------------------------------------------------------------------------- Your World popup

/**
 * The Your World feed popup. The items are demo placeholders for now — every
 * one is labelled DEMO and none opens a browser, because the real feed is not
 * connected yet. Tapping an item does nothing but dismiss; the dialog says so.
 */
@Composable
fun YourWorldDialog(items: List<YourWorldItem>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your World", color = JarvesColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Three things for you today",
                    color = JarvesColors.TextSecondary,
                    fontSize = 13.sp
                )
                items.forEach { item ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(JarvesDimens.CardRadius))
                            .background(JarvesColors.SurfaceMuted)
                            .border(1.dp, JarvesColors.Border, RoundedCornerShape(JarvesDimens.CardRadius))
                            .padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.title,
                                color = JarvesColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (item.demo) {
                                Text(
                                    text = "DEMO",
                                    color = JarvesColors.Accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(item.summary, color = JarvesColors.TextSecondary, fontSize = 12.5.sp)
                    }
                }
                Text(
                    "Demo items — the real daily feed will be connected later.",
                    color = JarvesColors.TextMuted,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = JarvesColors.Accent)
            }
        }
    )
}

// ---------------------------------------------------------------------------- Chat popup

/**
 * The popup chat box, opened from the box's CHAT button. It is a window into
 * the active conversation, not a separate chat: messages shown are the
 * conversation's own turns, and a sent message is saved there.
 *
 * - Typing sends the text into the running live session when one is live
 *   ([onSend] handles that); with no session, the message is saved and the
 *   session starts so Jarves can answer by voice.
 * - The mic button speaks once and puts the recognised text in the input —
 *   it never sends by itself.
 * - A link inside a message gets an "Open link" action that opens it in
 *   Jarves' in-app browser.
 */
@Composable
fun ChatPopupDialog(
    messages: List<ChatMessage>,
    liveConnected: Boolean,
    onSend: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onDismiss: () -> Unit,
    // 0.2.48: New Chat inside the popup (like Claude/ChatGPT) and the mic
    // handover — the wake listener stops before chat speech-to-text starts
    // and resumes when it ends.
    onNewChat: () -> Unit,
    onChatMicStart: () -> Unit,
    onChatMicEnd: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var micError by remember { mutableStateOf<String?>(null) }
    var micRetries by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty()) return
        input = ""
        onSend(text)
    }

    // 0.2.48: the chat mic owns the mic — the wake-word listener is stopped
    // first (onChatMicStart) and resumes when speech-to-text ends
    // (onChatMicEnd). A "nothing heard" error retries once automatically,
    // then shows a friendly Bengali message instead of a raw error code.
    fun startChatStt() {
        micError = null
        listening = true
        onChatMicStart()
        SpeechToText.recognizeOnce(
            context = context,
            onResult = { heard ->
                listening = false
                micRetries = 0
                onChatMicEnd()
                input = if (input.isBlank()) heard else "$input $heard"
            },
            onError = { error ->
                if (error.retryable && micRetries < 1) {
                    micRetries++
                    startChatStt()
                } else {
                    listening = false
                    micRetries = 0
                    onChatMicEnd()
                    micError = error.message
                }
            }
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(560.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(JarvesColors.Surface)
                .border(1.dp, JarvesColors.Border, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                JarvesIcon(JarvesIcons.MessageCircle, contentDescription = null, tint = JarvesColors.Accent, size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Chat with Jarves",
                    color = JarvesColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                // 0.2.48: New Chat is always offered inside the chat box,
                // like Claude/ChatGPT — a fresh conversation, old chats stay
                // saved in MEMORY.
                TextButton(onClick = onNewChat) {
                    Text(
                        "New chat",
                        color = JarvesColors.Accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                JarvesIconButton(
                    icon = JarvesIcons.X,
                    contentDescription = "Close chat",
                    onClick = onDismiss,
                    tint = JarvesColors.TextSecondary
                )
            }
            Spacer(Modifier.height(10.dp))
            if (messages.isEmpty()) {
                Text(
                    "Say hello — type below, or tap the mic and speak.",
                    color = JarvesColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    ChatBubble(message = message, onOpenLink = onOpenLink)
                }
            }
            if (!liveConnected) {
                Text(
                    "Jarves answers by voice — tap Send and the live session starts.",
                    color = JarvesColors.TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            if (listening) {
                Text(
                    "Listening… speak now.",
                    color = JarvesColors.Accent,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            micError?.let { error ->
                Text(
                    error,
                    color = JarvesColors.Danger,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                JarvesTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = "Type a message… | Share link",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                JarvesIconButton(
                    icon = JarvesIcons.Mic,
                    contentDescription = "Speak — speech to text",
                    onClick = { if (!listening) startChatStt() },
                    tint = if (listening) JarvesColors.Accent else JarvesColors.TextSecondary
                )
                Spacer(Modifier.width(8.dp))
                JarvesIconButton(
                    icon = JarvesIcons.ChevronRight,
                    contentDescription = "Send",
                    onClick = { send() },
                    tint = JarvesColors.Accent
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage, onOpenLink: (String) -> Unit) {
    val links = remember(message.text) { extractLinks(message.text) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.fromUser) Alignment.End else Alignment.Start
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.85f)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (message.fromUser) JarvesColors.ButtonPrimary else JarvesColors.SurfaceMuted
                )
                .border(1.dp, JarvesColors.Border, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = message.text,
                color = JarvesColors.TextPrimary,
                fontSize = 13.5.sp
            )
        }
        links.forEach { link ->
            TextButton(onClick = { onOpenLink(link) }) {
                Text("Open link", color = JarvesColors.Accent, fontSize = 12.sp)
            }
        }
    }
}

// ---------------------------------------------------------------------------- Memory screen

/**
 * 0.2.47: the Memory view — what Jarves remembers. Memory is one shared
 * store (0.2.45): every conversation, general and project alike, is listed
 * newest first with its project. Tapping one opens it to continue chatting.
 */
@Composable
fun MemoryScreen(
    conversations: List<Conversation>,
    projects: List<Project>,
    onOpenChat: (String) -> Unit,
    onBack: () -> Unit,
    // 0.2.48: New Chat stays reachable from MEMORY too — a fresh
    // conversation, while every old chat stays listed below.
    onNewChat: () -> Unit = {}
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            JarvesBackRow(onBack = onBack)
            Spacer(Modifier.width(12.dp))
            Text(text = "Memory", style = JarvesTypography.ScreenTitle)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Jarves keeps everything in one shared memory — chats from all projects.",
                color = JarvesColors.TextSecondary,
                fontSize = 13.sp
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(JarvesDimens.CardRadius))
                    .background(JarvesColors.ButtonPrimary)
                    .border(1.dp, JarvesColors.ButtonPrimaryBorder, RoundedCornerShape(JarvesDimens.CardRadius))
                    .clickable(onClickLabel = "New chat", onClick = onNewChat)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                JarvesIcon(JarvesIcons.Add, contentDescription = null, tint = JarvesColors.Accent, size = 16.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "New chat",
                    color = JarvesColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (conversations.isEmpty()) {
                Text(
                    "Nothing remembered yet — talk to Jarves and it will show up here.",
                    color = JarvesColors.TextMuted,
                    fontSize = 13.sp
                )
            }
            // 0.2.48: every saved chat, newest first — popup chats are
            // saved into the same store, so they appear here too.
            historyForMemory(conversations).forEach { conversation ->
                val projectName = conversation.projectId
                    ?.let { id -> projects.firstOrNull { it.id == id }?.name }
                val preview = conversation.messages.lastOrNull()?.text.orEmpty()
                JarvesCard {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = "Open chat", onClick = { onOpenChat(conversation.id) })
                            .padding(12.dp)
                    ) {
                        Text(
                            text = conversation.title,
                            color = JarvesColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${conversation.messageCount} messages" +
                                if (projectName != null) " · $projectName" else " · General",
                            color = JarvesColors.TextMuted,
                            fontSize = 11.5.sp
                        )
                        if (preview.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = preview,
                                color = JarvesColors.TextSecondary,
                                fontSize = 12.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Inside a project Jarves only talks about that project — see Settings for the full rule.",
                color = JarvesColors.TextMuted,
                fontSize = 11.sp
            )
        }
    }
}


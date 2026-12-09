package com.sojibhuiya.jarves.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sojibhuiya.jarves.chat.ChatMessage
import com.sojibhuiya.jarves.chat.Conversation
import com.sojibhuiya.jarves.chat.Project
import com.sojibhuiya.jarves.ui.components.JarvesBackRow
import com.sojibhuiya.jarves.ui.components.JarvesCard
import com.sojibhuiya.jarves.ui.components.JarvesIcon
import com.sojibhuiya.jarves.ui.components.JarvesIconButton
import com.sojibhuiya.jarves.ui.components.JarvesTextField
import com.sojibhuiya.jarves.ui.icons.JarvesIcons
import com.sojibhuiya.jarves.ui.theme.JarvesColors
import com.sojibhuiya.jarves.ui.theme.JarvesDimens
import com.sojibhuiya.jarves.ui.theme.JarvesTypography
import kotlin.math.PI
import kotlin.math.sin

/**
 * 0.2.47: the new home page, built from the approved mockup.
 *
 * - No title text at the top and no drawer any more (0.2.48: the drawer is
 *   gone).
 * - 0.2.50: the avatar is a REAL 3D figure (WebView + plain WebGL — see
 *   Avatar3dView), a glowing holographic woman, head + shoulders, in a
 *   framed panel with sci-fi corner brackets, like Stonic's Soni. The
 *   figure is built into the page: no downloads, so it cannot fail the
 *   way 0.2.49 did (CDN + model fetch dying silently, leaving only the
 *   swaying flat picture). The flat picture shows only as a still poster
 *   while the 3D loads, with a "Loading 3D avatar…" line; if the 3D
 *   cannot start, the panel says so plainly with the reason and a
 *   "Try again" button instead of swaying a picture. Tapping the panel
 *   starts / stops the live voice session, like the old voice orb. If
 *   the avatar bytes ever fail to decode, the old orb is shown instead.
 * - Under the panel, Stonic-style: a status line ("Jarves is speaking"
 *   with audio bars, "Jarves is thinking" with a spinner, listening /
 *   silent), then the Visual Hub / Gesture tabs.
 * - Bottom-left: the SYSTEM MODULES box (MEMORY / SKILLS / PROJECTS / CHAT /
 *   SETTING — 0.2.49: PROJECTS sits directly below SKILLS, no separate nav
 *   box). Bottom-right: the small YOUR WORLD bar — tapping it opens the
 *   feed popup.
 * - One status line at the very bottom: the only place that says whether
 *   Jarves is listening for its name, silent, or live.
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
    // 0.2.49: the 3D avatar — its load state, the WebView controller, the
    // live voice level (0..1) and the derived voice state for the status
    // line, plus the Your World items for the Visual Hub tab.
    // 0.2.50: avatar3dError is the exact failure reason (kept, not thrown
    // away like in 0.2.49) and onRetryAvatar3d restarts the 3D load.
    // 0.2.51: avatarGesture is the last one-shot gesture ("wave" / "nod")
    // from the Gesture tab, so the native 2D fallback figure can do it
    // too when the WebView is dead.
    avatar3dState: Avatar3dLoadState,
    avatar3dController: Avatar3dController,
    onAvatar3dReady: (String) -> Unit,
    onAvatar3dError: (String) -> Unit,
    avatar3dError: String,
    onRetryAvatar3d: () -> Unit,
    avatarGesture: String? = null,
    talkLevel: Float,
    voiceState: AvatarVoiceState,
    yourWorldItems: List<YourWorldItem>,
    onGesture: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenSkills: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenYourWorld: () -> Unit
) {
    // 0.2.50: the swaying flat picture is gone — it was all the user saw
    // in 0.2.49 ("একটি ছবি ঢুলছে"), and a swaying picture is not a 3D
    // avatar. The picture now shows only as a still poster while the 3D
    // figure loads (under a second: no downloads), and if the 3D cannot
    // start the panel says so plainly with the reason and a retry button
    // instead of swaying a picture. The life is in the 3D figure itself
    // (flowing hair, breathing, speaking glow) and in the panel chrome
    // below: the border glow, the light sweep and the side glows.
    val avatarMotion = rememberInfiniteTransition(label = "avatarMotion")
    val glow by avatarMotion.animateFloat(
        initialValue = AvatarMotion.GLOW_MIN,
        targetValue = AvatarMotion.GLOW_MAX,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.GLOW_MILLIS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "glow"
    )
    // 0.2.49: Stonic-style life — a slow light sweep travels across the
    // figure, side glows pulse in opposite phase (the hair shimmer), and
    // the border glow brightens while Jarves is speaking (connected).
    val sweep by avatarMotion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.SWEEP_MILLIS),
            RepeatMode.Restart
        ),
        label = "sweep"
    )
    val sideGlowLeft by avatarMotion.animateFloat(
        initialValue = AvatarMotion.SIDE_GLOW_MIN,
        targetValue = AvatarMotion.SIDE_GLOW_MAX,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.SIDE_GLOW_MILLIS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "sideGlowLeft"
    )
    val sideGlowRight by avatarMotion.animateFloat(
        initialValue = AvatarMotion.SIDE_GLOW_MAX,
        targetValue = AvatarMotion.SIDE_GLOW_MIN,
        animationSpec = infiniteRepeatable(
            tween(AvatarMotion.SIDE_GLOW_MILLIS, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "sideGlowRight"
    )
    // 0.2.49: the border glow follows the LIVE voice level now, not just
    // "connected" — it brightens and pulses with the speech, like Stonic's
    // figure. The level is smoothed here so the glow follows speech instead
    // of jumping with every audio chunk.
    val speakBoost by animateFloatAsState(
        targetValue = talkLevel.coerceIn(0f, 1f),
        animationSpec = tween(150),
        label = "speakBoost"
    )
    val borderAlpha =
        (glow + AvatarMotion.SPEAK_GLOW_BOOST * speakBoost).coerceIn(0.15f, 1f)
    var panelWidthPx by remember { mutableFloatStateOf(0f) }

    // The selected panel tab lives here (Visual Hub / Gesture) — it is
    // only home-page chrome, so MainActivity does not own it.
    var avatarTab by remember { mutableStateOf(AvatarTab.VISUAL_HUB) }

    Column(Modifier.fillMaxSize()) {
        // The avatar takes the whole upper space, inside a Stonic-style
        // framed panel: cut corners, a glowing border and sci-fi corner
        // brackets, like Stonic's character panel — not the plain rounded
        // card of 0.2.47/0.2.48.
        val avatarBitmap = remember { JarvesAvatarAsset.loadAvatarBitmap() }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .clip(StonicPanelShape)
                .background(Color(0xFF06121C))
                .border(1.5.dp, JarvesColors.Accent.copy(alpha = borderAlpha), StonicPanelShape)
                .onSizeChanged { panelWidthPx = it.width.toFloat() },
            contentAlignment = Alignment.Center
        ) {
            // 0.2.50: the 3D figure renders on top of a still poster. The
            // picture shows ONLY while the 3D loads (under a second — the
            // figure is built into the page, no downloads), and it does
            // NOT sway any more: the swaying picture was all the user saw
            // in 0.2.49. Once the figure is READY the poster is removed
            // and the opaque 3D canvas covers the panel. If the 3D
            // cannot start, the panel says so plainly (below) instead of
            // swaying a picture.
            if (avatar3dState != Avatar3dLoadState.FAILED) {
                Avatar3dView(
                    controller = avatar3dController,
                    onReady = onAvatar3dReady,
                    onError = onAvatar3dError,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (avatar3dState == Avatar3dLoadState.LOADING) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "Jarves — tap to talk",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Fallback: the old voice orb, so a bad asset never blanks Home.
                    Box(
                        Modifier
                            .size(166.dp)
                            .background(if (connected) Color(0xFF12465A) else Color(0xFF0D2940), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (connected) "◉" else if (connecting) "…" else "◎",
                            color = Color(0xFF55D9FF),
                            fontSize = 76.sp
                        )
                    }
                }
                Text(
                    text = "Loading 3D avatar…",
                    color = JarvesColors.TextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                )
            }
            // Tap anywhere on the panel to talk — one transparent layer,
            // so it works whether the 3D figure or the flat picture shows.
            // (The WebView swallows touches, so the panel itself must own
            // the tap.)
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(onClickLabel = "Talk to Jarves", onClick = onVoiceClick)
            )
            // 0.2.51: if the 3D cannot start, the avatar still moves — a
            // native Compose Canvas 2D girl (the same figure the page
            // draws, pure Kotlin in HomeState.kt) fills the panel. A dead
            // WebView can no longer leave the panel empty: the 0.2.50
            // phone test showed only the error, and the user still had no
            // avatar at all. This block sits above the tap layer so the
            // button can be tapped.
            // 0.2.52: the figure shows cleanly and the retry sits BELOW
            // it — in 0.2.51 the error text was printed over the dotted
            // figure, which read as a broken panel. The figure area is a
            // plain Canvas, so taps there still reach the tap layer under
            // it; only the button below consumes its own taps.
            if (avatar3dState == Avatar3dLoadState.FAILED) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        GirlFigure2d(
                            talkLevel = talkLevel,
                            gesture = avatarGesture,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "3D avatar could not start",
                            color = Color(0xFFFF9D9D),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = avatar3dError.ifBlank { "Unknown reason" },
                            color = JarvesColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = onRetryAvatar3d) {
                            Text(
                                text = "Try again",
                                color = JarvesColors.Accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            // Light sweep: a bright band travelling across the figure.
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight()
                    .fillMaxWidth(0.45f)
                    .graphicsLayer {
                        translationX = (sweep * 2f - 1f) * panelWidthPx
                    }
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                JarvesColors.Accent.copy(alpha = 0.10f + 0.08f * speakBoost),
                                Color.Transparent
                            )
                        )
                    )
            )
            // Side glows: left and right shimmer in opposite phase.
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(96.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                JarvesColors.Accent.copy(alpha = sideGlowLeft),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(96.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                JarvesColors.Accent.copy(alpha = sideGlowRight)
                            )
                        )
                    )
            )
            // Sci-fi corner brackets, like Stonic's panel frame.
            PanelCornerBrackets(Modifier.fillMaxSize())
        }
        // Status line under the panel, Stonic-style: "Jarves is speaking"
        // with audio bars, "Jarves is thinking" with a spinner, listening
        // or silent otherwise. The figure calms back to idle when quiet.
        AvatarStatusRow(
            voiceState = voiceState,
            wakeState = wakeState,
            talkLevel = talkLevel,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp)
        )
        // The two tabs under the panel: Visual Hub and Gesture.
        AvatarTabsRow(
            selected = avatarTab,
            onSelect = { avatarTab = it },
            yourWorldItems = yourWorldItems,
            onOpenYourWorld = onOpenYourWorld,
            onGesture = onGesture,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp)
        )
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
                onOpenProjects = onOpenProjects,
                onOpenChat = onOpenChat,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.weight(1f)
            )
            YourWorldBar(
                onClick = onOpenYourWorld,
                modifier = Modifier.weight(1f)
            )
        }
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

/**
 * 0.2.49: Stonic-style panel — cut corners like Stonic's character panel,
 * instead of the plain rounded card.
 */
private object StonicPanelShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cut = with(density) { 18.dp.toPx() }
        val path = Path().apply {
            moveTo(cut, 0f)
            lineTo(size.width - cut, 0f)
            lineTo(size.width, cut)
            lineTo(size.width, size.height - cut)
            lineTo(size.width - cut, size.height)
            lineTo(cut, size.height)
            lineTo(0f, size.height - cut)
            lineTo(0f, cut)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * 0.2.49: the status line under the avatar panel, Stonic-style.
 *
 * - SPEAKING: "Jarves is speaking" + animated audio bars (their height
 *   follows the live voice level).
 * - THINKING: "Jarves is thinking" + a spinner.
 * - LISTENING / IDLE: listening for the name, silent, or tap to talk.
 * When told to be quiet the speaking indicator stops and the figure calms
 * back to idle — the state machine makes that automatic (see
 * avatarVoiceState).
 */
@Composable
private fun AvatarStatusRow(
    voiceState: AvatarVoiceState,
    wakeState: WakeWordState,
    talkLevel: Float,
    modifier: Modifier = Modifier
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = avatarVoiceStatusText(voiceState, wakeState),
            color = when (voiceState) {
                AvatarVoiceState.SPEAKING -> Color(0xFF66D9A8)
                AvatarVoiceState.THINKING -> JarvesColors.Accent
                else -> JarvesColors.TextSecondary
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (voiceState == AvatarVoiceState.SPEAKING) {
            Spacer(Modifier.width(10.dp))
            AudioBars(talkLevel = talkLevel)
        }
        if (voiceState == AvatarVoiceState.THINKING) {
            Spacer(Modifier.width(10.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = JarvesColors.Accent,
                strokeWidth = 2.dp
            )
        }
    }
}

/** Five bars that dance with the voice level while Jarves speaks. */
@Composable
private fun AudioBars(talkLevel: Float, modifier: Modifier = Modifier) {
    val bars = rememberInfiniteTransition(label = "audioBars")
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        for (i in 0 until 5) {
            val bounce by bars.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(280 + i * 70, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse
                ),
                label = "bar$i"
            )
            val height = (4 + 12 * bounce * (0.35f + 0.65f * talkLevel.coerceIn(0f, 1f))).dp
            Box(
                Modifier
                    .width(3.dp)
                    .height(height)
                    .clip(RoundedCornerShape(2.dp))
                    .background(JarvesColors.Accent)
            )
        }
    }
}

/**
 * 0.2.49: the two tabs under the avatar panel, like Stonic's Visual Hub /
 * Gesture.
 *
 * - Visual Hub shows the three Your World items as compact chips; tapping
 *   one opens the Your World popup (the feed itself is still demo).
 * - Gesture has two real buttons: Wave and Nod send a one-shot gesture
 *   into the 3D scene. They do nothing while the flat picture is showing
 *   (no figure to move) — the buttons stay, so the layout does not jump.
 */
@Composable
private fun AvatarTabsRow(
    selected: AvatarTab,
    onSelect: (AvatarTab) -> Unit,
    yourWorldItems: List<YourWorldItem>,
    onOpenYourWorld: () -> Unit,
    onGesture: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AvatarTabButton(
                label = "Visual Hub",
                selected = selected == AvatarTab.VISUAL_HUB,
                onClick = { onSelect(AvatarTab.VISUAL_HUB) }
            )
            AvatarTabButton(
                label = "Gesture",
                selected = selected == AvatarTab.GESTURE,
                onClick = { onSelect(AvatarTab.GESTURE) }
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(38.dp), contentAlignment = Alignment.CenterStart) {
            when (selected) {
                AvatarTab.VISUAL_HUB -> Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    yourWorldItems.take(3).forEach { item ->
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(JarvesColors.SurfaceMuted)
                                .border(1.dp, JarvesColors.Border, RoundedCornerShape(16.dp))
                                .clickable(onClickLabel = "Open Your World", onClick = onOpenYourWorld)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = JarvesColors.TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                AvatarTab.GESTURE -> Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GestureButton(label = "Wave", onClick = { onGesture("wave") })
                    GestureButton(label = "Nod", onClick = { onGesture("nod") })
                    Text(
                        text = "Tap to make the avatar move",
                        color = JarvesColors.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AvatarTabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) JarvesColors.ButtonPrimary else JarvesColors.Surface)
            .border(
                1.dp,
                if (selected) JarvesColors.Accent else JarvesColors.Border,
                RoundedCornerShape(16.dp)
            )
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) JarvesColors.TextPrimary else JarvesColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}

@Composable
private fun GestureButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(JarvesColors.ButtonPrimary)
            .border(1.dp, JarvesColors.ButtonPrimaryBorder, RoundedCornerShape(16.dp))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = JarvesColors.TextPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Sci-fi corner brackets for the avatar panel, like Stonic's frame. */
@Composable
private fun PanelCornerBrackets(modifier: Modifier = Modifier) {
    val color = JarvesColors.Accent
    Canvas(modifier.padding(6.dp)) {
        val arm = 22.dp.toPx()
        val sw = 2.dp.toPx()
        val w = size.width
        val h = size.height
        // Top-left.
        drawLine(color, Offset(0f, arm), Offset(0f, 0f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(0f, 0f), Offset(arm, 0f), strokeWidth = sw, cap = StrokeCap.Round)
        // Top-right.
        drawLine(color, Offset(w - arm, 0f), Offset(w, 0f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w, 0f), Offset(w, arm), strokeWidth = sw, cap = StrokeCap.Round)
        // Bottom-left.
        drawLine(color, Offset(0f, h - arm), Offset(0f, h), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(0f, h), Offset(arm, h), strokeWidth = sw, cap = StrokeCap.Round)
        // Bottom-right.
        drawLine(color, Offset(w - arm, h), Offset(w, h), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w, h), Offset(w, h - arm), strokeWidth = sw, cap = StrokeCap.Round)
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

@Composable
private fun SystemModulesBox(
    onOpenMemory: () -> Unit,
    onOpenSkills: () -> Unit,
    onOpenProjects: () -> Unit,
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
        // 0.2.49: PROJECTS sits directly below SKILLS — the order is
        // MEMORY, SKILLS, PROJECTS, CHAT, SETTING (see systemModuleOrder).
        // Plugins lives inside SKILLS; there is no separate nav box.
        systemModuleOrder().forEach { label ->
            when (label) {
                "MEMORY" -> ModuleRow(
                    icon = JarvesIcons.History,
                    label = "MEMORY",
                    tint = Color(0xFF55D9FF),
                    onClick = onOpenMemory
                )
                "SKILLS" -> ModuleRow(
                    icon = JarvesIcons.Puzzle,
                    label = "SKILLS",
                    tint = Color(0xFF66D9A8),
                    onClick = onOpenSkills
                )
                "PROJECTS" -> ModuleRow(
                    icon = JarvesIcons.Folder,
                    label = "PROJECTS",
                    tint = Color(0xFFFFB74D),
                    onClick = onOpenProjects
                )
                "CHAT" -> ModuleRow(
                    icon = JarvesIcons.MessageCircle,
                    label = "CHAT",
                    tint = JarvesColors.Accent,
                    onClick = onOpenChat
                )
                "SETTING" -> ModuleRow(
                    icon = JarvesIcons.Settings,
                    label = "SETTING",
                    tint = Color(0xFFB39DDB),
                    onClick = onOpenSettings
                )
            }
        }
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


/**
 * 0.2.53: the native Canvas 2D girl — the same girl the page draws
 * (pure Kotlin in HomeState.kt: girlFaceFrame), rendered with plain
 * Compose Canvas, no WebView and no WebGL at all. Shown when the 3D
 * WebView failed, so the avatar ALWAYS shows a girl: oval face, real
 * eyes that blink, lips that open with the live voice level, long hair
 * flowing continuously, the chest breathing, the glow pulsing, and Wave /
 * Nod working from the Gesture tab. Figure units map to pixels the same
 * way the page's Canvas 2D backend does (figure spans y -0.55..+0.55,
 * centred). The 0.2.51/0.2.52 dotted hologram is gone — the user
 * rejected it and asked for a girl.
 */
@Composable
private fun GirlFigure2d(
    talkLevel: Float,
    gesture: String?,
    modifier: Modifier = Modifier
) {
    // A continuous clock: 0..1 over 12 s, restarting — the figure's time.
    val clockTransition = rememberInfiniteTransition(label = "girl2dClock")
    val clock by clockTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(12000),
            RepeatMode.Restart
        ),
        label = "clock"
    )
    // Speaking follows the live voice level, smoothed.
    val speakBoost by animateFloatAsState(
        targetValue = talkLevel.coerceIn(0f, 1f),
        animationSpec = tween(150),
        label = "speakBoost2d"
    )
    // One-shot gesture: 0..1 over the gesture's length.
    val gestureAnim = remember { Animatable(0f) }
    LaunchedEffect(gesture) {
        if (gesture != null && isAvatarGesture(gesture)) {
            gestureAnim.snapTo(0f)
            gestureAnim.animateTo(
                1f,
                tween(durationMillis = if (gesture == "nod") 1200 else 1800)
            )
        }
    }
    Canvas(modifier) {
        val tSec = clock * 12f
        val frame = girlFaceFrame(tSec, speakBoost, gesture, gestureAnim.value)
        // Figure units -> pixels: the figure spans y -0.55..+0.55, centred.
        val scale = size.height * 0.77f
        val cx = size.width / 2f
        val cy = size.height * 0.5f
        fun px(x: Float) = cx + x * scale
        fun py(y: Float) = cy - y * scale
        val glowBoost = 1f + speakBoost * 0.9f

        // Halo behind the head: soft glow, pulsing at idle, bright while speaking.
        val haloOpacity = 0.22f + frame.glowPulse * 0.08f + speakBoost * 0.35f
        val haloRadius = 0.45f * (0.9f + frame.glowPulse * 0.05f + speakBoost * 0.15f) * scale
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    Color(0xFF78DCFF).copy(alpha = (0.85f * haloOpacity + 0.2f).coerceIn(0f, 1f)),
                    Color(0xFF55B4FF).copy(alpha = (0.28f * haloOpacity + 0.1f).coerceIn(0f, 1f)),
                    Color.Transparent
                ),
                center = Offset(px(0f), py(0.38f)),
                radius = haloRadius
            ),
            radius = haloRadius,
            center = Offset(px(0f), py(0.38f))
        )

        // Back hair: a solid mass behind the shoulders, falling to the chest.
        val backHair = Path().apply {
            moveTo(px(-0.16f), py(0.34f))
            cubicTo(px(-0.17f), py(0.15f), px(-0.16f), py(-0.25f), px(-0.15f), py(-0.52f))
            lineTo(px(0.15f), py(-0.52f))
            cubicTo(px(0.16f), py(-0.25f), px(0.17f), py(0.15f), px(0.16f), py(0.34f))
            cubicTo(px(0.11f), py(0.56f), px(-0.11f), py(0.56f), px(-0.16f), py(0.34f))
            close()
        }
        drawPath(
            backHair,
            Brush.verticalGradient(
                listOf(Color(0xFF2B8FD0), Color(0xFF0A2F4A)),
                startY = py(0.34f),
                endY = py(-0.52f)
            )
        )
        // Back strands: two long glowing strands over the mass, swaying.
        for (side in listOf(-1f, 1f)) {
            val bx = side * 0.12f
            val sway = sin(tSec * 1.2f + side * 0.6f) * 0.015f * frame.angles.hairBoost
            val strand = Path().apply {
                moveTo(px(bx), py(0.28f))
                quadraticBezierTo(px(bx + sway * 2f), py(-0.10f), px(bx + sway * 3f), py(-0.48f))
            }
            drawPath(strand, Color(0xFF78D2FF).copy(alpha = 0.65f), style = Stroke(width = maxOf(1f, 0.009f * scale), cap = StrokeCap.Round))
            drawPath(strand, Color(0xFFC8F0FF).copy(alpha = 0.8f), style = Stroke(width = maxOf(1f, 0.003f * scale), cap = StrokeCap.Round))
        }

        // Shoulders / chest: a curved shape, rising on the inhale, with a V-neckline.
        val shoulderY = frame.breath * 0.008f
        val shoulderPath = Path().apply {
            moveTo(px(-0.30f), py(-0.16f + shoulderY))
            cubicTo(px(-0.30f), py(0.02f + shoulderY), px(-0.18f), py(0.075f + shoulderY), px(-0.10f), py(0.085f + shoulderY))
            lineTo(px(0.10f), py(0.085f + shoulderY))
            cubicTo(px(0.18f), py(0.075f + shoulderY), px(0.30f), py(0.02f + shoulderY), px(0.30f), py(-0.16f + shoulderY))
            cubicTo(px(0.30f), py(-0.32f), px(0.28f), py(-0.42f), px(0.26f), py(-0.46f))
            lineTo(px(-0.26f), py(-0.46f))
            cubicTo(px(-0.28f), py(-0.42f), px(-0.30f), py(-0.32f), px(-0.30f), py(-0.16f + shoulderY))
            close()
        }
        drawPath(
            shoulderPath,
            Brush.radialGradient(
                listOf(
                    Color(0xFFBEE4FF).copy(alpha = 0.9f),
                    Color(0xFF57B6E8).copy(alpha = 0.8f),
                    Color(0xFF0D3F61).copy(alpha = 0.9f)
                ),
                center = Offset(px(0f), py(0.06f + shoulderY)),
                radius = 0.36f * scale
            )
        )
        // V-neckline glow.
        drawPath(
            Path().apply {
                moveTo(px(-0.075f), py(0.08f + shoulderY))
                lineTo(px(0f), py(-0.02f + shoulderY))
                lineTo(px(0.075f), py(0.08f + shoulderY))
            },
            Color(0xFFBFEAFF).copy(alpha = 0.55f),
            style = Stroke(width = maxOf(1f, 0.003f * scale), cap = StrokeCap.Round)
        )
        // Collarbone glow.
        drawPath(
            Path().apply {
                moveTo(px(-0.09f), py(0.055f + shoulderY))
                quadraticBezierTo(px(0f), py(0.035f + shoulderY), px(0.09f), py(0.055f + shoulderY))
            },
            Color(0xFFBFEAFF).copy(alpha = 0.5f),
            style = Stroke(width = maxOf(1f, 0.003f * scale), cap = StrokeCap.Round)
        )

        // Neck: a soft pillar under the face.
        val neckPath = Path().apply {
            moveTo(px(-0.038f), py(0.085f))
            lineTo(px(0.038f), py(0.085f))
            lineTo(px(0.032f), py(0.24f))
            lineTo(px(-0.032f), py(0.24f))
            close()
        }
        drawPath(
            neckPath,
            Brush.verticalGradient(
                listOf(Color(0xFFD8F2FF), Color(0xFF7CC4EA)),
                startY = py(0.24f),
                endY = py(0.085f)
            )
        )
        // Chin shadow on the neck.
        drawOval(
            Brush.radialGradient(
                listOf(Color(0xFF3A92C8).copy(alpha = 0.35f), Color.Transparent),
                center = Offset(px(0f), py(0.22f)),
                radius = 0.05f * scale
            ),
            topLeft = Offset(px(-0.05f), py(0.25f)),
            size = Size(0.10f * scale, 0.06f * scale)
        )

        // ---- the head group: face, eyes, nose, lips, hairline.
        // Local helpers (like the page's lx()/ly()): x from the face centre,
        // y absolute figure units converted to the pivot frame.
        val neckPx = px(0f)
        val neckPy = py(GirlFigure.NECK_Y)
        withTransform({
            translate(neckPx, neckPy)
            rotate(frame.angles.roll * 180f / PI.toFloat())
            translate(frame.angles.yaw * 0.03f * scale, -frame.angles.pitch * 0.03f * scale)
        }) {
            fun lx(x: Float) = x * scale
            fun ly(y: Float) = -(y - GirlFigure.NECK_Y) * scale

            // Face: oval with a skin-glow radial gradient and a rim light.
            drawOval(
                Brush.radialGradient(
                    listOf(Color(0xFFE8F7FF), Color(0xFF8FD4F5), Color(0xFF3A92C8)),
                    center = Offset(lx(0f), ly(0.40f)),
                    radius = 0.17f * scale
                ),
                topLeft = Offset(lx(-0.115f), ly(0.53f)),
                size = Size(0.23f * scale, 0.295f * scale)
            )
            drawOval(
                Color(0xFFBFEAFF).copy(alpha = 0.7f),
                topLeft = Offset(lx(-0.115f), ly(0.53f)),
                size = Size(0.23f * scale, 0.295f * scale),
                style = Stroke(width = maxOf(1f, 0.0025f * scale))
            )
            // Cheeks.
            for (side in listOf(-1f, 1f)) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFF9EBB).copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(lx(side * 0.065f), ly(0.315f)),
                        radius = 0.03f * scale
                    ),
                    radius = 0.03f * scale,
                    center = Offset(lx(side * 0.065f), ly(0.315f))
                )
            }
            // Eyebrows: two thin arches.
            for (side in listOf(-1f, 1f)) {
                drawPath(
                    Path().apply {
                        moveTo(lx(side * 0.034f), ly(0.445f))
                        quadraticBezierTo(lx(side * 0.052f), ly(0.462f), lx(side * 0.073f), ly(0.446f))
                    },
                    Color(0xFFD2F0FF).copy(alpha = 0.85f),
                    style = Stroke(width = maxOf(1f, 0.0045f * scale), cap = StrokeCap.Round)
                )
            }
            // Eyes: real eyes with iris, pupil and lashes; the vertical
            // scale closes them when she blinks.
            for (side in listOf(-1f, 1f)) {
                withTransform({
                    translate(lx(side * 0.052f), ly(0.405f))
                    scale(1f, 1f - frame.blink * 0.93f)
                }) {
                    fun ex(x: Float) = x * scale
                    fun ey(y: Float) = -y * scale
                    val almond = Path().apply {
                        moveTo(ex(-0.019f), ey(0f))
                        quadraticBezierTo(ex(0f), ey(0.011f), ex(0.019f), ey(0f))
                        quadraticBezierTo(ex(0f), ey(-0.008f), ex(-0.019f), ey(0f))
                        close()
                    }
                    drawPath(almond, Color(0xFFEEFCFF))
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF6FD8FF), Color(0xFF0A5F8F)),
                            center = Offset(ex(0f), ey(0.001f)),
                            radius = 0.0115f * scale
                        ),
                        radius = 0.0115f * scale,
                        center = Offset(ex(0f), ey(0.001f))
                    )
                    drawCircle(Color(0xFF041E2E), 0.0055f * scale, Offset(ex(0f), ey(0.001f)))
                    drawCircle(Color.White, 0.0028f * scale, Offset(ex(-0.004f), ey(0.005f)))
                    drawPath(
                        Path().apply {
                            moveTo(ex(-0.019f), ey(0f))
                            quadraticBezierTo(ex(0f), ey(0.012f), ex(0.019f), ey(0f))
                        },
                        Color(0xFF0B3048),
                        style = Stroke(width = maxOf(1f, 0.0035f * scale), cap = StrokeCap.Round)
                    )
                    // Three lashes flicking up at the outer corner.
                    for (f in 0 until 3) {
                        val fx0 = 0.019f + f * 0.0015f
                        drawLine(
                            Color(0xFF0B3048),
                            Offset(ex(side * fx0), ey(0f)),
                            Offset(ex(side * (fx0 + 0.005f)), ey(0.006f - f * 0.004f)),
                            strokeWidth = maxOf(1f, 0.0018f * scale),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
            // Nose: a small line with two soft dots.
            drawPath(
                Path().apply {
                    moveTo(lx(0.006f), ly(0.385f))
                    quadraticBezierTo(lx(0f), ly(0.355f), lx(-0.003f), ly(0.335f))
                },
                Color(0xFF8FD2F2).copy(alpha = 0.35f),
                style = Stroke(width = maxOf(1f, 0.0025f * scale), cap = StrokeCap.Round)
            )
            for (side in listOf(-1f, 1f)) {
                drawCircle(
                    Color(0xFF8FD2F2).copy(alpha = 0.3f),
                    maxOf(0.5f, 0.0018f * scale),
                    Offset(lx(side * 0.006f), ly(0.33f))
                )
            }
            // Lips: a closed rose mouth that opens with the voice level.
            val open = frame.mouthOpen
            val mouthPath = Path().apply {
                moveTo(lx(-0.030f), ly(0.297f))
                quadraticBezierTo(lx(-0.015f), ly(0.307f), lx(0f), ly(0.300f))
                quadraticBezierTo(lx(0.015f), ly(0.307f), lx(0.030f), ly(0.297f))
                quadraticBezierTo(lx(0.018f), ly(0.286f - open * 0.020f), lx(0f), ly(0.282f - open * 0.022f))
                quadraticBezierTo(lx(-0.018f), ly(0.286f - open * 0.020f), lx(-0.030f), ly(0.297f))
                close()
            }
            drawPath(
                mouthPath,
                Brush.linearGradient(
                    listOf(Color(0xFFFF9EBB), Color(0xFFE85D8A)),
                    start = Offset(lx(0f), ly(0.31f)),
                    end = Offset(lx(0f), ly(0.28f))
                )
            )
            if (open > 0.04f) {
                clipPath(mouthPath) {
                    drawOval(
                        Color(0xFF4D0A24),
                        topLeft = Offset(lx(0f) - 0.024f * scale, ly(0.290f - open * 0.006f) - (0.002f + 0.013f * open) * scale),
                        size = Size(0.048f * scale, (0.004f + 0.026f * open) * scale)
                    )
                }
            }
            drawPath(
                mouthPath,
                Color(0xFFFFB3C6).copy(alpha = 0.7f),
                style = Stroke(width = maxOf(1f, 0.0015f * scale), cap = StrokeCap.Round)
            )
            // Hairline: a bright band of hair over the forehead, with a
            // centre parting line.
            drawPath(
                Path().apply {
                    moveTo(lx(-0.108f), ly(0.42f))
                    quadraticBezierTo(lx(-0.10f), ly(0.52f), lx(0f), ly(0.545f))
                    quadraticBezierTo(lx(0.10f), ly(0.52f), lx(0.108f), ly(0.42f))
                    quadraticBezierTo(lx(0.06f), ly(0.46f), lx(0f), ly(0.465f))
                    quadraticBezierTo(lx(-0.06f), ly(0.46f), lx(-0.108f), ly(0.42f))
                    close()
                },
                Brush.linearGradient(
                    listOf(Color(0xFF55B8F0), Color(0xFF1F7CB8)),
                    start = Offset(lx(0f), ly(0.53f)),
                    end = Offset(lx(0f), ly(0.40f))
                )
            )
            drawLine(
                Color(0xFF06121C).copy(alpha = 0.6f),
                Offset(lx(0f), ly(0.545f)),
                Offset(lx(0f), ly(0.47f)),
                strokeWidth = maxOf(1f, 0.004f * scale)
            )
        }

        // Front hair: six strands framing the face, falling to mid-chest.
        // The polylines are already rotated with the head (girlFaceFrame),
        // so they draw in panel space, not inside the head group.
        for (strand in frame.frontHair) {
            if (strand.size < 2) continue
            val path = Path().apply {
                moveTo(px(strand[0].first), py(strand[0].second))
                for (i in 1 until strand.size) {
                    lineTo(px(strand[i].first), py(strand[i].second))
                }
            }
            drawPath(path, Color(0xFF2F9BE8).copy(alpha = 0.45f), style = Stroke(width = maxOf(1f, 0.016f * scale), cap = StrokeCap.Round), blendMode = BlendMode.Plus)
            drawPath(path, Color(0xFF8FE3FF).copy(alpha = 0.9f), style = Stroke(width = maxOf(1f, 0.007f * scale), cap = StrokeCap.Round), blendMode = BlendMode.Plus)
        }
    }
}

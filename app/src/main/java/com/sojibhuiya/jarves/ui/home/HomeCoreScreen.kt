package com.sojibhuiya.jarves.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Techshutter-inspired HOME surface. Keep this deliberately small: the requested HOME has
 * no drawer, avatar, microphone, settings/power buttons, or default chat box. Those existing
 * composables remain available to the rest of the app and to the avatar path in HomeScreen.kt.
 */
@Composable
fun JarvesCoreHomeScreen(
    visualState: HomeCoreVisualState,
    statusText: String = "",
    onLiveActive: () -> Unit,
    onSleep: () -> Unit,
    onCoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spec = homeCoreVisualSpec(visualState)
    val core = Color(spec.coreColor)
    val glow = Color(spec.glowColor)
    val pill = Color(spec.pillColor)
    val transition = rememberInfiniteTransition(label = "homeCoreMotion")
    val pulse by transition.animateFloat(
        initialValue = if (spec.animatedPulse) 0.94f else 1f,
        targetValue = if (spec.animatedPulse) 1.06f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(spec.pulseMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "homeCorePulse"
    )
    val glowStrength by transition.animateFloat(
        initialValue = if (spec.animatedPulse) 0.34f else 0.20f,
        targetValue = if (spec.animatedPulse) 0.76f else 0.20f,
        animationSpec = infiniteRepeatable(
            animation = tween(spec.pulseMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "homeCoreGlow"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(280.dp)
                .clickable(onClickLabel = "Wake or talk to Jarves", onClick = onCoreClick),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val unit = size.minDimension
                val coreRadius = unit * 0.19f * pulse
                val glowRadius = unit * 0.48f

                // A broad radial halo followed by the bright circular core.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glow.copy(alpha = 0.48f * glowStrength),
                            core.copy(alpha = 0.20f * glowStrength),
                            Color.Transparent
                        ),
                        center = center,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = center
                )
                drawCircle(
                    color = core.copy(alpha = 0.28f),
                    radius = unit * 0.345f,
                    center = center,
                    style = Stroke(width = unit * 0.002f)
                )
                drawCircle(
                    color = core.copy(alpha = 0.16f),
                    radius = unit * 0.405f,
                    center = center,
                    style = Stroke(width = unit * 0.0015f)
                )
                // Fine radial ticks make the core read as a Jarvis instrument rather than a
                // generic button, while remaining entirely black/blue/teal.
                for (index in 0 until 48) {
                    val angle = index * 2.0 * PI / 48.0
                    val inner = unit * 0.295f
                    val outer = unit * 0.335f
                    val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                    drawLine(
                        color = core.copy(alpha = 0.46f),
                        start = center + direction * inner,
                        end = center + direction * outer,
                        strokeWidth = unit * 0.002f
                    )
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.92f),
                            core.copy(alpha = 0.88f),
                            glow.copy(alpha = 0.30f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = coreRadius * 1.65f
                    ),
                    radius = coreRadius * 1.65f,
                    center = center
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, core, glow.copy(alpha = 0.72f)),
                        center = center,
                        radius = coreRadius
                    ),
                    radius = coreRadius,
                    center = center
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Box(
            modifier = Modifier
                .clip(PillShape)
                .background(Color.Black.copy(alpha = 0.72f))
                .border(1.dp, pill.copy(alpha = 0.78f), PillShape)
                .padding(horizontal = 18.dp, vertical = 7.dp)
        ) {
            Text(
                text = spec.pillText,
                color = Color(spec.pillTextColor),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                textAlign = TextAlign.Center
            )
        }

        // 0.0.124: connection/setup problems were invisible on core HOME
        // (status went nowhere), so a dead session looked like silence.
        if (statusText.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = statusText,
                color = Color(0xFF9AA3AD),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeCoreButton(
                label = "Live Active",
                containerColor = core.copy(alpha = 0.22f),
                borderColor = core,
                textColor = core,
                onClick = onLiveActive
            )
            HomeCoreButton(
                label = "Sleep",
                containerColor = Color(0xFF171C21),
                borderColor = Color(0xFF46515B),
                textColor = Color(0xFFB0B7BE),
                onClick = onSleep
            )
        }
    }
}

private val PillShape = RoundedCornerShape(50)

@Composable
private fun HomeCoreButton(
    label: String,
    containerColor: Color,
    borderColor: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .border(1.dp, borderColor.copy(alpha = 0.72f), RoundedCornerShape(50))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

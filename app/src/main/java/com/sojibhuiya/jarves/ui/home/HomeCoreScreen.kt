package com.sojibhuiya.jarves.ui.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** HOME same-to-same as Techshutter Jarvis video. */
@Composable
fun JarvesCoreHomeScreen(
    visualState: HomeCoreVisualState,
    statusText: String = "",
    talkLevel: Float = 0f,
    assistantName: String = "",
    // 0.0.127: true while updating/searching — a light circles the core.
    busy: Boolean = false,
    onLiveActive: () -> Unit,
    onSleep: () -> Unit,
    onCoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spec = homeCoreVisualSpec(visualState, assistantName)
    val core = Color(spec.coreColor)
    val glow = Color(spec.glowColor)
    val pill = Color(spec.pillColor)
    val speaking = visualState == HomeCoreVisualState.SPEAKING
    val transition = rememberInfiniteTransition(label = "homeCoreMotion")
    val pulse by transition.animateFloat(
        initialValue = if (spec.animatedPulse) 0.96f else 1f,
        targetValue = if (spec.animatedPulse) 1.05f else 1f,
        animationSpec = infiniteRepeatable(tween(spec.pulseMillis, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val glowStrength by transition.animateFloat(
        initialValue = if (spec.animatedPulse) 0.45f else 0.18f,
        targetValue = if (spec.animatedPulse) 0.85f else 0.18f,
        animationSpec = infiniteRepeatable(tween(spec.pulseMillis, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow"
    )
    val rotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(60000, easing = LinearEasing), RepeatMode.Restart),
        label = "arcRotation"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(if (speaking) 700 else 2600, easing = LinearEasing), RepeatMode.Restart),
        label = "wave"
    )
    // 0.0.127: fast circling light while busy (update/search), so silent work is visible.
    val busyRotation by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "busyRotation"
    )
    // Real playback RMS is small; normalise so the wave/glow visibly follow the voice.
    val voiceLevel = if (speaking) (talkLevel.coerceIn(0f, 1f) * 2.4f).coerceIn(0f, 1f) else 0f
    Box(modifier = modifier.fillMaxSize().background(Color(0xFF010807)), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height * 0.44f)
            drawRect(brush = Brush.radialGradient(
                colors = listOf(Color(0xFF06332E), Color(0xFF021512), Color(0xFF010807)),
                center = c, radius = size.maxDimension * 0.75f))
            for (i in 1..4) drawCircle(
                color = Color(0xFF0E4A42).copy(alpha = 0.10f),
                radius = size.minDimension * (0.28f + i * 0.16f), center = c, style = Stroke(1f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(modifier = Modifier.size(300.dp).clickable(onClickLabel = "Wake or talk", onClick = onCoreClick),
                contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val unit = size.minDimension
                    val orbR = unit * 0.185f * pulse * (1f + 0.16f * voiceLevel)
                    drawCircle(brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = (0.40f + 0.45f * voiceLevel) * glowStrength), core.copy(alpha = (0.14f + 0.30f * voiceLevel) * glowStrength), Color.Transparent),
                        center = center, radius = unit * 0.50f), radius = unit * 0.50f, center = center)
                    val arcR = unit * 0.455f
                    for (start in listOf(-160f, 20f)) drawArc(
                        color = core.copy(alpha = 0.55f), startAngle = start + rotation, sweepAngle = 140f,
                        useCenter = false, topLeft = Offset(center.x - arcR, center.y - arcR),
                        size = Size(arcR * 2, arcR * 2),
                        style = Stroke(width = unit * 0.0035f, cap = StrokeCap.Round))
                    drawCircle(color = core.copy(alpha = 0.30f), radius = unit * 0.415f, center = center, style = Stroke(unit * 0.002f))
                    for (index in 0 until 90) {
                        val angle = index * 2.0 * PI / 90.0
                        val long = index % 5 == 0
                        val inner = unit * if (long) 0.335f else 0.355f
                        val dir = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                        drawLine(color = core.copy(alpha = if (long) 0.85f else 0.55f),
                            start = center + dir * inner, end = center + dir * (unit * 0.395f),
                            strokeWidth = unit * if (long) 0.004f else 0.0025f)
                    }
                    drawCircle(brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.95f), core.copy(alpha = 0.90f), glow.copy(alpha = 0.45f), Color.Transparent),
                        center = center, radius = orbR * 1.9f), radius = orbR * 1.9f, center = center)
                    drawCircle(brush = Brush.radialGradient(
                        colors = listOf(Color.White, core, glow.copy(alpha = 0.80f)),
                        center = Offset(center.x - orbR * 0.25f, center.y - orbR * 0.25f), radius = orbR * 1.25f),
                        radius = orbR, center = center)
                    drawCircle(color = Color.White.copy(alpha = 0.55f), radius = orbR * 0.68f, center = center, style = Stroke(unit * 0.004f))
                    val amp = if (speaking) orbR * (0.04f + 0.75f * voiceLevel) else orbR * 0.07f
                    val wave = Path(); val steps = 64
                    for (i in 0..steps) {
                        val x = center.x - orbR * 1.15f + (orbR * 2.3f) * i / steps
                        val t = i.toFloat() / steps
                        val y = center.y + sin(wavePhase + t * 4f * PI.toFloat()) * amp * sin(t * PI).toFloat()
                        if (i == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
                    }
                    drawPath(wave, color = Color.White.copy(alpha = if (speaking) 0.85f else 0.45f),
                        style = Stroke(width = unit * 0.0035f, cap = StrokeCap.Round))
                    if (speaking) {
                        // Glow ring blinking with the actual voice level.
                        drawCircle(color = core.copy(alpha = 0.25f + 0.65f * voiceLevel),
                            radius = orbR * (1.08f + 0.22f * voiceLevel), center = center,
                            style = Stroke(width = unit * (0.004f + 0.008f * voiceLevel)))
                    }
                    if (busy) {
                        val busyR = unit * 0.415f
                        drawArc(color = Color(0xFF7DD7FF).copy(alpha = 0.95f),
                            startAngle = busyRotation, sweepAngle = 90f, useCenter = false,
                            topLeft = Offset(center.x - busyR, center.y - busyR),
                            size = Size(busyR * 2, busyR * 2),
                            style = Stroke(width = unit * 0.012f, cap = StrokeCap.Round))
                        drawArc(color = Color(0xFF7DD7FF).copy(alpha = 0.35f),
                            startAngle = busyRotation + 180f, sweepAngle = 60f, useCenter = false,
                            topLeft = Offset(center.x - busyR, center.y - busyR),
                            size = Size(busyR * 2, busyR * 2),
                            style = Stroke(width = unit * 0.012f, cap = StrokeCap.Round))
                    }
                    drawCircle(brush = Brush.radialGradient(
                        colors = listOf(Color.White, core.copy(alpha = 0.0f)),
                        center = Offset(center.x - orbR * 0.18f, center.y - orbR * 0.18f), radius = orbR * 0.42f),
                        radius = orbR * 0.42f, center = Offset(center.x - orbR * 0.10f, center.y - orbR * 0.10f))
                }
            }
            Spacer(Modifier.height(6.dp))
            val searching = busy && visualState != HomeCoreVisualState.SLEEP_OFF
            Box(modifier = Modifier.clip(PillShape).background(Color.Black.copy(alpha = 0.55f))
                .border(1.dp, (if (searching) Color(0xFF7DD7FF) else pill).copy(alpha = 0.85f), PillShape).padding(horizontal = 16.dp, vertical = 5.dp)) {
                Text(if (searching) "SEARCHING" else spec.pillText, color = if (searching) Color(0xFFBFE9FF) else Color(spec.pillTextColor), fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = 2.2.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(8.dp))
            Text(spec.helperText, color = Color(0xFFB9C4C0), fontSize = 11.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
            if (statusText.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(statusText, color = Color(0xFF9AA3AD), fontSize = 11.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // 0.0.129: Live Active shows state only — bright mint while
                // awake, dim grey while asleep, so sleep is clear at a glance.
                val asleep = visualState == HomeCoreVisualState.SLEEP_OFF
                Box(modifier = Modifier.clip(PillShape)
                    .background(if (asleep) Color(0xFF2B3136) else Color(0xFF2EE6C8))
                    .clickable(onClickLabel = "Live Active", onClick = onLiveActive)
                    .padding(horizontal = 22.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape)
                            .background(if (asleep) Color(0xFF6B757D) else Color(0xFF04332B)))
                        Spacer(Modifier.size(7.dp))
                        Text("Live Active", color = if (asleep) Color(0xFF9AA3AD) else Color(0xFF04332B),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Box(modifier = Modifier.clip(PillShape)
                    .background(if (asleep) Color(0xFF4A3517) else Color(0xFF2A2114))
                    .border(1.dp, if (asleep) Color(0xFFFF9A3D) else Color(0xFF6B4E1F), PillShape)
                    .clickable(onClickLabel = "Sleep", onClick = onSleep)
                    .padding(horizontal = 22.dp, vertical = 10.dp)) {
                    Text("Sleep", color = Color(0xFFFF9A3D), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
private val PillShape = RoundedCornerShape(50)

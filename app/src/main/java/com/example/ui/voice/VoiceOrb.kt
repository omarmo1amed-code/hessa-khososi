package com.example.ui.voice

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.VioletGlow

enum class VoiceOrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    PAUSED,
    DISCONNECTED
}

fun voiceOrbStatusLabel(state: VoiceOrbState): String = when (state) {
    VoiceOrbState.IDLE -> "جاهز للاستماع"
    VoiceOrbState.LISTENING -> "أنا بسمعك"
    VoiceOrbState.THINKING -> "بفكر في إجابتك"
    VoiceOrbState.SPEAKING -> "المدرس بيتكلم"
    VoiceOrbState.PAUSED -> "المحادثة متوقفة مؤقتاً"
    VoiceOrbState.DISCONNECTED -> "انقطع الاتصال — أعد المحاولة"
}

@Composable
fun VoiceOrb(
    state: VoiceOrbState,
    inputLevel: Float,
    outputLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 248.dp
) {
    val activeAudioLevel = when (state) {
        VoiceOrbState.LISTENING -> inputLevel.coerceIn(0f, 1f)
        VoiceOrbState.SPEAKING -> outputLevel.coerceIn(0f, 1f)
        else -> 0f
    }

    val smoothLevel by animateFloatAsState(
        targetValue = activeAudioLevel,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "orbAudioLevel"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (state) {
            VoiceOrbState.LISTENING -> CyanBright
            VoiceOrbState.THINKING -> VioletGlow
            VoiceOrbState.SPEAKING -> Color(0xFF38BDF8)
            VoiceOrbState.PAUSED -> Color(0xFF64748B)
            VoiceOrbState.DISCONNECTED -> ErrorCrimson
            VoiceOrbState.IDLE -> IndigoPrimary
        },
        animationSpec = tween(420),
        label = "orbPrimaryGlow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (state) {
            VoiceOrbState.LISTENING -> VioletGlow
            VoiceOrbState.THINKING -> CyanBright
            VoiceOrbState.SPEAKING -> VioletGlow
            VoiceOrbState.PAUSED -> IndigoPrimary.copy(alpha = 0.45f)
            VoiceOrbState.DISCONNECTED -> Color(0xFFF97316)
            VoiceOrbState.IDLE -> CyanBright
        },
        animationSpec = tween(420),
        label = "orbSecondaryGlow"
    )

    val infinite = rememberInfiniteTransition(label = "orbMotion")

    // Slow gentle breathing for idle/paused states (low battery cost)
    val breathe by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbBreathe"
    )

    // Continuous smooth rotation for thinking swirl & subtle orbital ring
    val swirlAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbSwirl"
    )

    val label = voiceOrbStatusLabel(state)

    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "كرة المدرس الصوتي: $label" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val center = Offset(w / 2f, h / 2f)
            val maxR = minOf(w, h) / 2f

            val baseCoreR = maxR * 0.46f
            val breatheDelta = when (state) {
                VoiceOrbState.IDLE -> (breathe - 0.5f) * maxR * 0.045f
                VoiceOrbState.PAUSED -> (breathe - 0.5f) * maxR * 0.018f
                VoiceOrbState.THINKING -> (breathe - 0.5f) * maxR * 0.03f
                else -> 0f
            }
            val reactiveDelta = smoothLevel * maxR * 0.14f
            val coreRadius = baseCoreR + breatheDelta + reactiveDelta

            // 1. Soft atmospheric ambient glow
            val ambientR = (maxR * 0.96f) * (0.86f + smoothLevel * 0.16f + (if (state == VoiceOrbState.IDLE) breathe * 0.05f else 0f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = 0.28f + smoothLevel * 0.18f),
                        secondaryGlow.copy(alpha = 0.10f + smoothLevel * 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = ambientR
                ),
                radius = ambientR,
                center = center
            )

            // 2. Real audio-reactive outer ripples during LISTENING and SPEAKING
            if (state == VoiceOrbState.LISTENING || state == VoiceOrbState.SPEAKING) {
                val ripple1R = coreRadius + maxR * (0.09f + smoothLevel * 0.19f)
                val ripple2R = coreRadius + maxR * (0.18f + smoothLevel * 0.28f)
                drawCircle(
                    color = primaryGlow.copy(alpha = (0.18f + smoothLevel * 0.42f).coerceIn(0f, 0.7f)),
                    radius = ripple1R,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = secondaryGlow.copy(alpha = (0.08f + smoothLevel * 0.30f).coerceIn(0f, 0.5f)),
                    radius = ripple2R,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // 3. Smooth luminous inner orbital swirl when THINKING
            if (state == VoiceOrbState.THINKING) {
                val arcR = coreRadius + maxR * 0.14f
                rotate(degrees = swirlAngle, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                CyanBright,
                                VioletGlow,
                                Color.Transparent
                            ),
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = 220f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcR, center.y - arcR),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                rotate(degrees = -swirlAngle * 0.7f, pivot = center) {
                    val innerArcR = coreRadius + maxR * 0.06f
                    drawArc(
                        color = Color.White.copy(alpha = 0.55f),
                        startAngle = 40f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = Offset(center.x - innerArcR, center.y - innerArcR),
                        size = Size(innerArcR * 2f, innerArcR * 2f),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // 4. Core glassmorphic AI Sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.85f),
                        primaryGlow.copy(alpha = 0.95f),
                        secondaryGlow.copy(alpha = 0.92f),
                        IndigoDeep
                    ),
                    center = Offset(center.x - coreRadius * 0.28f, center.y - coreRadius * 0.30f),
                    radius = coreRadius * 1.48f
                ),
                radius = coreRadius,
                center = center
            )

            // 5. Internal fluid light ring (moves slowly inside the sphere)
            val fluidDeg = if (state == VoiceOrbState.THINKING) swirlAngle * 1.3f else swirlAngle * 0.25f
            rotate(degrees = fluidDeg, pivot = center) {
                val ringR = coreRadius * 0.68f
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.0f),
                            Color.White.copy(alpha = 0.42f + smoothLevel * 0.25f),
                            CyanBright.copy(alpha = 0.35f),
                            Color.White.copy(alpha = 0.0f)
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 175f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringR, center.y - ringR),
                    size = Size(ringR * 2f, ringR * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 6. Crisp glass rim stroke
            drawCircle(
                color = Color.White.copy(alpha = if (state == VoiceOrbState.DISCONNECTED) 0.35f else 0.50f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // 7. Delicate specular highlight near top-left
            drawCircle(
                color = Color.White.copy(alpha = 0.32f),
                radius = coreRadius * 0.22f,
                center = Offset(center.x - coreRadius * 0.32f, center.y - coreRadius * 0.32f)
            )
        }
    }
}

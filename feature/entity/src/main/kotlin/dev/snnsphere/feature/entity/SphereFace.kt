package dev.snnsphere.feature.entity

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Minimal neon face for the neural entity.
 *
 * The face deliberately avoids human anatomy: eyes are simple luminous bars
 * and the mouth is a single expressive neon line. Motion is intentionally
 * restrained so the entity feels present without competing with the SNN data.
 */
@Composable
fun SphereFace(
    activity: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "neon-entity-face")
    val gaze by transition.animateFloat(
        initialValue = -0.035f,
        targetValue = 0.035f,
        animationSpec = infiniteRepeatable(tween(5200), RepeatMode.Reverse),
        label = "face-gaze",
    )
    val glow by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
        label = "neon-glow",
    )
    val blink by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 5600
                0f at 0
                0f at 4550
                1f at 4650
                0f at 4750
                0f at 5600
            },
        ),
        label = "face-blink",
    )

    val blinkAmount = if (blink < 0.02f) {
        0f
    } else {
        (1f - abs(blink - 0.5f) * 2f).coerceIn(0f, 1f)
    }
    val eyeScaleY = 1f - blinkAmount * 0.96f
    val normalizedActivity = activity.coerceIn(0f, 1f)
    val mouthOpenTarget = if (isRunning) {
        0.025f + normalizedActivity * 0.17f
    } else {
        0.025f
    }
    val mouthOpen by animateFloatAsState(
        targetValue = mouthOpenTarget,
        animationSpec = tween(durationMillis = 520),
        label = "mouth-response",
    )

    val neon = Color(0xFF35DFFF)
    val neonHighlight = Color(0xFFB4F6FF)
    val background = Color(0xFF03080F)

    Box(
        modifier = modifier
            .background(background)
            .semantics {
                contentDescription = "Face digital minimalista com olhos e boca azul neon animados"
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = (size.minDimension / 2.35f).coerceAtLeast(1f)
            val center = Offset(size.width * 0.5f, size.height * 0.49f)
            val eyeGap = unit * 0.69f
            val eyeWidth = unit * 0.58f
            val eyeHeight = unit * 0.22f
            val eyeOffset = gaze * unit
            val eyeCenters = listOf(
                Offset(center.x - eyeGap + eyeOffset, center.y - unit * 0.13f),
                Offset(center.x + eyeGap + eyeOffset, center.y - unit * 0.13f),
            )
            val glowAlpha = (glow * (0.78f + normalizedActivity * 0.22f)).coerceIn(0f, 1f)

            eyeCenters.forEach { eyeCenter ->
                val eyeTopLeft = Offset(
                    eyeCenter.x - eyeWidth * 0.5f,
                    eyeCenter.y - eyeHeight * 0.5f,
                )
                val eyeSize = Size(eyeWidth, eyeHeight)
                val eyeRadius = CornerRadius(eyeHeight * 0.5f)

                scale(
                    scaleX = 1f,
                    scaleY = eyeScaleY,
                    pivot = eyeCenter,
                ) {
                    // Soft halo, two restrained bloom layers, then the crisp neon core.
                    drawRoundRect(
                        color = neon.copy(alpha = 0.10f * glowAlpha),
                        topLeft = eyeTopLeft,
                        size = eyeSize,
                        cornerRadius = eyeRadius,
                        style = Stroke(width = 24.dp.toPx()),
                    )
                    drawRoundRect(
                        color = neon.copy(alpha = 0.22f * glowAlpha),
                        topLeft = eyeTopLeft,
                        size = eyeSize,
                        cornerRadius = eyeRadius,
                        style = Stroke(width = 12.dp.toPx()),
                    )
                    drawRoundRect(
                        color = neon.copy(alpha = 0.92f * glowAlpha),
                        topLeft = eyeTopLeft,
                        size = eyeSize,
                        cornerRadius = eyeRadius,
                    )
                    drawRoundRect(
                        color = neonHighlight.copy(alpha = 0.78f * glowAlpha),
                        topLeft = Offset(eyeTopLeft.x + eyeWidth * 0.12f, eyeTopLeft.y + eyeHeight * 0.20f),
                        size = Size(eyeWidth * 0.76f, eyeHeight * 0.22f),
                        cornerRadius = CornerRadius(eyeHeight * 0.11f),
                    )
                }
            }

            val mouthCenter = Offset(center.x, center.y + unit * 0.62f)
            val mouthWidth = unit * 0.55f
            if (mouthOpen > 0.095f) {
                val openingHeight = unit * mouthOpen.coerceIn(0.095f, 0.20f)
                val mouthTopLeft = Offset(
                    mouthCenter.x - mouthWidth * 0.5f,
                    mouthCenter.y - openingHeight * 0.5f,
                )
                val mouthSize = Size(mouthWidth, openingHeight)
                val mouthRadius = CornerRadius(openingHeight * 0.5f)

                drawRoundRect(
                    color = neon.copy(alpha = 0.13f * glowAlpha),
                    topLeft = mouthTopLeft,
                    size = mouthSize,
                    cornerRadius = mouthRadius,
                    style = Stroke(width = 18.dp.toPx()),
                )
                drawRoundRect(
                    color = neon.copy(alpha = 0.30f * glowAlpha),
                    topLeft = mouthTopLeft,
                    size = mouthSize,
                    cornerRadius = mouthRadius,
                    style = Stroke(width = 9.dp.toPx()),
                )
                drawRoundRect(
                    color = background,
                    topLeft = mouthTopLeft,
                    size = mouthSize,
                    cornerRadius = mouthRadius,
                )
                drawRoundRect(
                    color = neon.copy(alpha = glowAlpha),
                    topLeft = mouthTopLeft,
                    size = mouthSize,
                    cornerRadius = mouthRadius,
                    style = Stroke(width = 4.dp.toPx()),
                )
            } else {
                val smile = Path().apply {
                    moveTo(mouthCenter.x - mouthWidth * 0.5f, mouthCenter.y)
                    quadraticTo(
                        mouthCenter.x,
                        mouthCenter.y + unit * (0.15f - normalizedActivity * 0.07f),
                        mouthCenter.x + mouthWidth * 0.5f,
                        mouthCenter.y,
                    )
                }
                drawPath(
                    path = smile,
                    color = neon.copy(alpha = 0.14f * glowAlpha),
                    style = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = smile,
                    color = neon.copy(alpha = 0.34f * glowAlpha),
                    style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = smile,
                    color = neonHighlight.copy(alpha = glowAlpha),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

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

/**
 * Minimal neon face for the neural entity.
 *
 * Expression is intentionally friendly and stable when a session starts.
 * Neural activity modulates light and a very small smile variation; it never
 * forces the mouth open or squashes the eyes.
 */
@Composable
fun SphereFace(
    activity: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "neon-entity-face")
    val gaze by transition.animateFloat(
        initialValue = -0.025f,
        targetValue = 0.025f,
        animationSpec = infiniteRepeatable(tween(6800), RepeatMode.Reverse),
        label = "face-gaze",
    )
    val glow by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100), RepeatMode.Reverse),
        label = "neon-glow",
    )
    val blink by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 7200
                0f at 0
                0f at 6100
                1f at 6200
                0f at 6340
                0f at 7200
            },
        ),
        label = "face-blink",
    )

    val blinkAmount = blink.coerceIn(0f, 1f)
    val eyeScaleY = 1f - blinkAmount * 0.82f
    val normalizedActivity = activity.coerceIn(0f, 1f)
    val runningGlow by animateFloatAsState(
        targetValue = if (isRunning) 1f else 0.92f,
        animationSpec = tween(durationMillis = 1100),
        label = "session-glow",
    )
    val smileDepth by animateFloatAsState(
        targetValue = 0.135f + normalizedActivity * 0.025f,
        animationSpec = tween(durationMillis = 900),
        label = "activity-smile",
    )

    // Saturated cyan core with a stronger halo: the light should read as neon,
    // not as a muted blue shape.
    val neon = Color(0xFF00E5FF)
    val neonCore = Color(0xFFBDFBFF)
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
            val light = (glow * runningGlow * (0.92f + normalizedActivity * 0.08f))
                .coerceIn(0f, 1f)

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
                    // Three visible bloom layers around a bright, solid neon core.
                    drawRoundRect(
                        color = neon.copy(alpha = 0.20f * light),
                        topLeft = eyeTopLeft,
                        size = eyeSize,
                        cornerRadius = eyeRadius,
                        style = Stroke(width = 38.dp.toPx()),
                    )
                    drawRoundRect(
                        color = neon.copy(alpha = 0.34f * light),
                        topLeft = eyeTopLeft,
                        size = eyeSize,
                        cornerRadius = eyeRadius,
                        style = Stroke(width = 22.dp.toPx()),
                    )
                    drawRoundRect(
                        color = neon.copy(alpha = 0.62f * light),
                        topLeft = eyeTopLeft,
                        size = eyeSize,
                        cornerRadius = eyeRadius,
                        style = Stroke(width = 10.dp.toPx()),
                    )
                    drawRoundRect(
                        color = neon.copy(alpha = light),
                        topLeft = eyeTopLeft,
                        size = eyeSize,
                        cornerRadius = eyeRadius,
                    )
                    drawRoundRect(
                        color = neonCore.copy(alpha = 0.92f * light),
                        topLeft = Offset(eyeTopLeft.x + eyeWidth * 0.08f, eyeTopLeft.y + eyeHeight * 0.36f),
                        size = Size(eyeWidth * 0.84f, eyeHeight * 0.28f),
                        cornerRadius = CornerRadius(eyeHeight * 0.14f),
                    )
                }
            }

            // The mouth remains a soft smile. Neural activity only changes its
            // curvature slightly, avoiding the abrupt open-mouth grimace.
            val mouthCenter = Offset(center.x, center.y + unit * 0.62f)
            val mouthWidth = unit * 0.55f
            val smile = Path().apply {
                moveTo(mouthCenter.x - mouthWidth * 0.5f, mouthCenter.y)
                quadraticTo(
                    mouthCenter.x,
                    mouthCenter.y + unit * smileDepth,
                    mouthCenter.x + mouthWidth * 0.5f,
                    mouthCenter.y,
                )
            }
            drawPath(
                path = smile,
                color = neon.copy(alpha = 0.20f * light),
                style = Stroke(width = 34.dp.toPx(), cap = StrokeCap.Round),
            )
            drawPath(
                path = smile,
                color = neon.copy(alpha = 0.38f * light),
                style = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round),
            )
            drawPath(
                path = smile,
                color = neon.copy(alpha = 0.72f * light),
                style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round),
            )
            drawPath(
                path = smile,
                color = neonCore.copy(alpha = light),
                style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

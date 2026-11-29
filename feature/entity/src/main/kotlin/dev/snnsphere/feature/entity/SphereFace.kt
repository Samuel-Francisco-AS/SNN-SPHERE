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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Minimal neural-entity face.
 *
 * The previous procedural Filament network is intentionally removed from this
 * visual pass. Compose draws only the eyes and mouth, keeping the face stable
 * across device sizes while neural activity drives restrained expression.
 */
@Composable
fun SphereFace(
    activity: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "entity-face")
    val gaze by transition.animateFloat(
        initialValue = -0.045f,
        targetValue = 0.045f,
        animationSpec = infiniteRepeatable(tween(4200), RepeatMode.Reverse),
        label = "eye-gaze",
    )
    val glow by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100), RepeatMode.Reverse),
        label = "eye-glow",
    )
    val blink by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 4800
                0f at 0
                0f at 3900
                1f at 3990
                0f at 4080
                0f at 4800
            },
        ),
        label = "eye-blink",
    )
    val blinkAmount = when {
        blink < 0.02f -> 0f
        else -> (1f - kotlin.math.abs(blink - 0.5f) * 2f).coerceIn(0f, 1f)
    }
    val eyeOpen = 1f - blinkAmount * 0.94f
    val normalizedActivity = activity.coerceIn(0f, 1f)
    val mouthOpenTarget = if (isRunning) 0.055f + normalizedActivity * 0.20f else 0.035f
    val mouthOpen by animateFloatAsState(
        targetValue = mouthOpenTarget,
        animationSpec = tween(durationMillis = 420),
        label = "mouth-expression",
    )

    Box(
        modifier = modifier
            .background(Color(0xFF05070B))
            .semantics {
                contentDescription = "Rosto da entidade neural com olhos azuis animados e boca expressiva"
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = (size.minDimension / 2.35f).coerceAtLeast(1f)
            val center = Offset(size.width * 0.5f, size.height * 0.49f)
            val eyeOffset = unit * 0.70f
            val eyeWidth = unit * 0.67f
            val eyeHeight = unit * 0.56f
            val gazeOffset = gaze * unit
            val eyeCenters = listOf(
                Offset(center.x - eyeOffset + gazeOffset, center.y - unit * 0.12f),
                Offset(center.x + eyeOffset + gazeOffset, center.y - unit * 0.12f),
            )

            eyeCenters.forEachIndexed { index, eyeCenter ->
                val eyeAlpha = (glow * (0.88f + normalizedActivity * 0.12f)).coerceIn(0f, 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x6655BFFF).copy(alpha = eyeAlpha),
                            Color(0x2255BFFF).copy(alpha = eyeAlpha),
                            Color.Transparent,
                        ),
                        center = eyeCenter,
                        radius = unit * 0.58f,
                    ),
                    radius = unit * 0.58f,
                    center = eyeCenter,
                )

                scale(
                    scaleX = 1f,
                    scaleY = eyeOpen,
                    pivot = eyeCenter,
                ) {
                    drawOval(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFB8F0FF), Color(0xFF4CB8F2), Color(0xFF1767B5)),
                            start = Offset(eyeCenter.x, eyeCenter.y - eyeHeight * 0.5f),
                            end = Offset(eyeCenter.x, eyeCenter.y + eyeHeight * 0.5f),
                        ),
                        topLeft = Offset(eyeCenter.x - eyeWidth * 0.5f, eyeCenter.y - eyeHeight * 0.5f),
                        size = Size(eyeWidth, eyeHeight),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF071A31), Color(0xFF0B3157), Color(0xFF164F7D)),
                            center = Offset(eyeCenter.x - unit * 0.035f, eyeCenter.y),
                            radius = unit * 0.25f,
                        ),
                        radius = unit * 0.235f,
                        center = Offset(eyeCenter.x - unit * 0.025f, eyeCenter.y),
                    )
                    drawCircle(
                        color = Color(0xFF020914),
                        radius = unit * 0.105f,
                        center = Offset(eyeCenter.x - unit * 0.025f, eyeCenter.y + unit * 0.005f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f),
                        radius = unit * 0.052f,
                        center = Offset(eyeCenter.x - unit * 0.095f, eyeCenter.y - unit * 0.095f),
                    )
                    drawCircle(
                        color = Color(0xFFBDEEFF).copy(alpha = 0.72f),
                        radius = unit * 0.022f,
                        center = Offset(eyeCenter.x + unit * 0.075f, eyeCenter.y + unit * 0.085f),
                    )
                }
            }

            val mouthCenter = Offset(center.x, center.y + unit * 0.72f)
            val mouthWidth = unit * 0.48f
            if (mouthOpen > 0.075f) {
                val openingHeight = unit * mouthOpen.coerceIn(0.075f, 0.255f)
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF061321), Color(0xFF123B5B), Color(0xFF2B8BC5)),
                        center = mouthCenter,
                        radius = mouthWidth * 0.9f,
                    ),
                    topLeft = Offset(mouthCenter.x - mouthWidth * 0.5f, mouthCenter.y - openingHeight * 0.5f),
                    size = Size(mouthWidth, openingHeight),
                )
                drawOval(
                    color = Color(0xFF020811),
                    topLeft = Offset(
                        mouthCenter.x - mouthWidth * 0.34f,
                        mouthCenter.y - openingHeight * 0.29f,
                    ),
                    size = Size(mouthWidth * 0.68f, openingHeight * 0.58f),
                )
            } else {
                val smile = Path().apply {
                    moveTo(mouthCenter.x - mouthWidth * 0.5f, mouthCenter.y - unit * 0.025f)
                    quadraticTo(
                        mouthCenter.x,
                        mouthCenter.y + unit * 0.16f,
                        mouthCenter.x + mouthWidth * 0.5f,
                        mouthCenter.y - unit * 0.025f,
                    )
                }
                drawPath(
                    path = smile,
                    color = Color(0xFF58BDF4),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

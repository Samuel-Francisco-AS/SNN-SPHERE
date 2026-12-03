package dev.snnsphere.feature.entity

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.snnsphere.domain.MotorState

/**
 * Initial visual habitat for Sphere.
 *
 * The rounded geometric body and its face are a visual projection only.
 * Position is supplied by the domain motor state; the small vertical bob
 * remains a decorative idle effect and is not part of the physical model.
 */
@Composable
fun SphereHabitat(
    activity: Float,
    isRunning: Boolean,
    motorState: MotorState = MotorState(),
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "sphere-habitat")
    val idleFloat by transition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sphere-idle-float",
    )

    BoxWithConstraints(
        modifier = modifier
            .background(Color(0xFF03080F))
            .semantics {
                contentDescription = "Habitat visual da Sphere, com corpo geométrico arredondado e face neon"
            },
        contentAlignment = Alignment.TopStart,
    ) {
        val bodySize = minOf(maxWidth * 0.76f, maxHeight * 0.82f)

        Box(
            modifier = Modifier
                .offset(
                    x = maxWidth * motorState.positionX.toFloat() - bodySize / 2,
                    y = maxHeight * motorState.positionY.toFloat() - bodySize / 2,
                )
                .size(bodySize)
                .graphicsLayer {
                    // Preserve the original on-screen Sphere size while the habitat expands.
                    scaleX = 0.5f
                    scaleY = 0.5f
                    translationY = idleFloat.dp.toPx()
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val bodyLeft = size.width * 0.04f
                val bodyTop = size.height * 0.02f
                val bodyWidth = size.width * 0.92f
                val bodyHeight = size.height * 0.90f
                val corner = bodyHeight * 0.24f
                val bodyTopLeft = androidx.compose.ui.geometry.Offset(bodyLeft, bodyTop)
                val bodySizePx = androidx.compose.ui.geometry.Size(bodyWidth, bodyHeight)
                val cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner)

                drawOval(
                    color = Color(0xFF00CFEF).copy(alpha = 0.13f),
                    topLeft = androidx.compose.ui.geometry.Offset(
                        size.width * 0.18f,
                        size.height * 0.86f,
                    ),
                    size = androidx.compose.ui.geometry.Size(
                        size.width * 0.64f,
                        size.height * 0.12f,
                    ),
                )
                drawRoundRect(
                    color = Color(0xFF000000).copy(alpha = 0.52f),
                    topLeft = androidx.compose.ui.geometry.Offset(bodyLeft, bodyTop + 7.dp.toPx()),
                    size = bodySizePx,
                    cornerRadius = cornerRadius,
                )
                drawRoundRect(
                    color = Color(0xFF00DFFF).copy(alpha = 0.12f),
                    topLeft = bodyTopLeft,
                    size = bodySizePx,
                    cornerRadius = cornerRadius,
                    style = Stroke(width = 18.dp.toPx()),
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF172C40),
                            Color(0xFF0B1928),
                            Color(0xFF07111D),
                        ),
                        start = androidx.compose.ui.geometry.Offset(bodyLeft, bodyTop),
                        end = androidx.compose.ui.geometry.Offset(
                            bodyLeft + bodyWidth,
                            bodyTop + bodyHeight,
                        ),
                    ),
                    topLeft = bodyTopLeft,
                    size = bodySizePx,
                    cornerRadius = cornerRadius,
                )
                drawRoundRect(
                    color = Color(0xFF36DDF5).copy(alpha = 0.34f),
                    topLeft = bodyTopLeft,
                    size = bodySizePx,
                    cornerRadius = cornerRadius,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.045f),
                    topLeft = androidx.compose.ui.geometry.Offset(
                        bodyLeft + 5.dp.toPx(),
                        bodyTop + 5.dp.toPx(),
                    ),
                    size = androidx.compose.ui.geometry.Size(
                        bodyWidth - 10.dp.toPx(),
                        bodyHeight - 10.dp.toPx(),
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                        (corner - 5.dp.toPx()).coerceAtLeast(0f),
                    ),
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawLine(
                    color = Color(0xFFBDFBFF).copy(alpha = 0.075f),
                    start = androidx.compose.ui.geometry.Offset(
                        bodyLeft + corner,
                        bodyTop + 10.dp.toPx(),
                    ),
                    end = androidx.compose.ui.geometry.Offset(
                        bodyLeft + bodyWidth - corner,
                        bodyTop + 10.dp.toPx(),
                    ),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            SphereFace(
                activity = activity,
                isRunning = isRunning,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

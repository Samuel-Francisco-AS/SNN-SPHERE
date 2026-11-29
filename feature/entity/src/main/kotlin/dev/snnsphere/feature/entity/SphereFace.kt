package dev.snnsphere.feature.entity

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min

/** A lightweight volumetric illustration; a true GPU-backed 3D renderer remains a separate ADR gate. */
@Composable
fun SphereFace(
    activity: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "sphere-motion")
    val breathe by transition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.015f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isRunning) 2600 else 4200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sphere-breathe",
    )
    val gaze by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sphere-gaze",
    )

    Canvas(modifier = modifier) {
        val radius = min(size.width, size.height) * 0.365f * breathe
        val center = Offset(size.width / 2f, size.height / 2f)
        val glowAlpha = (0.10f + activity * 0.16f).coerceIn(0.10f, 0.26f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF174B7B).copy(alpha = glowAlpha), Color.Transparent),
                center = center,
                radius = radius * 1.55f,
            ),
            radius = radius * 1.55f,
            center = center,
        )
        drawCircle(
            color = Color(0xFF6EBBFF).copy(alpha = 0.10f + activity * 0.10f),
            radius = radius * 1.13f,
            center = center,
            style = Stroke(width = 1.1.dpToPx()),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF354A61),
                    Color(0xFF172433),
                    Color(0xFF080D15),
                    Color(0xFF030509),
                ),
                center = Offset(center.x - radius * 0.34f, center.y - radius * 0.43f),
                radius = radius * 1.55f,
            ),
            radius = radius,
            center = center,
        )
        drawCircle(
            color = Color(0xFF8CCBFF).copy(alpha = 0.18f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.2.dpToPx()),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                center = Offset(center.x - radius * 0.36f, center.y - radius * 0.52f),
                radius = radius * 0.75f,
            ),
            radius = radius * 0.92f,
            center = center,
        )

        val eyeY = center.y - radius * 0.10f
        val eyeSpacing = radius * 0.34f
        val eyeRadius = radius * 0.115f
        listOf(-1f, 1f).forEach { side ->
            val eyeCenter = Offset(
                center.x + side * eyeSpacing + gaze * radius * 0.018f,
                eyeY,
            )
            drawCircle(Color(0xFF07111E), eyeRadius * 1.22f, eyeCenter)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFE0F4FF), Color(0xFF83C9FF), Color(0xFF2785D8)),
                    center = Offset(eyeCenter.x - eyeRadius * 0.15f, eyeCenter.y - eyeRadius * 0.20f),
                    radius = eyeRadius * 1.25f,
                ),
                radius = eyeRadius,
                center = eyeCenter,
            )
            drawCircle(
                Color.White.copy(alpha = 0.92f),
                eyeRadius * 0.25f,
                Offset(eyeCenter.x - eyeRadius * 0.27f, eyeCenter.y - eyeRadius * 0.30f),
            )
        }

        val mouth = Path().apply {
            moveTo(center.x - radius * 0.16f, center.y + radius * 0.27f)
            quadraticTo(
                center.x,
                center.y + radius * (0.31f + activity * 0.035f),
                center.x + radius * 0.16f,
                center.y + radius * 0.27f,
            )
        }
        drawPath(
            path = mouth,
            color = Color(0xFF8CCBFF).copy(alpha = 0.72f),
            style = Stroke(width = radius * 0.018f, cap = StrokeCap.Round),
        )

        // Small reflected glints give the surface depth without a heavy 3D dependency.
        drawCircle(
            Color(0xFFB8E3FF).copy(alpha = 0.20f),
            radius * 0.018f,
            Offset(center.x - radius * 0.57f, center.y + radius * 0.28f),
        )
        drawCircle(
            Color(0xFF6BADE6).copy(alpha = 0.18f),
            radius * 0.012f,
            Offset(center.x + radius * 0.58f, center.y - radius * 0.38f),
        )
    }
}

private fun Float.dpToPx(): Float = this * 1f

package dev.snnsphere.feature.entity

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.google.android.filament.MaterialInstance
import io.github.sceneview.SceneView
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberMaterialLoader
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural neural-entity renderer.
 *
 * This first visual pass uses a stable abstract topology. Pulses are currently
 * driven by aggregate network activity; exact neuron-to-synapse event mapping
 * is intentionally kept for the next domain-observability increment.
 */
@Composable
fun SphereFace(
    activity: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val engine = rememberEngine()
    val cameraNode = rememberCameraNode(engine).apply {
        position = Position(0f, 0f, 3.0f)
        lookAt(Position(0f, 0f, 0f), smooth = false)
    }
    val materialLoader = rememberMaterialLoader(engine)
    val nodeMaterial = rememberPbrMaterial(
        materialLoader, Color(0xFF17283A), metallic = 0.52f, roughness = 0.34f,
    )
    val linkMaterial = rememberPbrMaterial(
        materialLoader, Color(0xFF29445E), metallic = 0.38f, roughness = 0.42f,
    )
    val eyeMaterial = rememberUnlitMaterial(materialLoader, Color(0xFF55B8FF))
    val pulseMaterial = rememberUnlitMaterial(materialLoader, Color(0xFF8BE2FF))
    val mouthMaterial = rememberUnlitMaterial(materialLoader, Color(0xFF4A9DDA))

    val points = remember { fibonacciSphere(NODE_COUNT, NETWORK_RADIUS) }
    val edges = remember(points) { buildEdges(points) }
    val transition = rememberInfiniteTransition(label = "neural-entity")
    val pulsePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100), RepeatMode.Restart),
        label = "synaptic-pulse",
    )
    val gaze by transition.animateFloat(
        initialValue = -0.025f,
        targetValue = 0.025f,
        animationSpec = infiniteRepeatable(tween(5200), RepeatMode.Reverse),
        label = "eye-gaze",
    )
    val blink by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3600), RepeatMode.Restart),
        label = "eye-blink",
    )
    val blinkScale = if (blink > 0.94f) 0.10f else 1f
    val pulseCount = if (isRunning) (2 + (activity * 6f).toInt()).coerceIn(2, 8) else 0

    Box(
        modifier = modifier
            .background(Color(0xFF05070B))
            .semantics {
                contentDescription =
                    "Entidade neural tridimensional formada por nódulos e conexões, com olhos azuis animados"
            },
    ) {
        SceneView(
            modifier = Modifier.fillMaxSize(),
            engine = engine,
            materialLoader = materialLoader,
            cameraNode = cameraNode,
            cameraManipulator = null,
        ) {
            // Organic but deterministic spherical topology: every node is a
            // real Filament sphere and every edge is a real Filament cylinder.
            edges.forEach { edge ->
                val from = points[edge.first]
                val to = points[edge.second]
                val dx = to.x - from.x
                val dy = to.y - from.y
                val dz = to.z - from.z
                val length = sqrt(dx * dx + dy * dy + dz * dz)
                val horizontal = sqrt(dx * dx + dz * dz)
                val rotationX = Math.toDegrees(atan2(dz.toDouble(), dy.toDouble())).toFloat()
                val rotationZ = -Math.toDegrees(atan2(dx.toDouble(), horizontal.toDouble())).toFloat()
                CylinderNode(
                    radius = 0.0085f,
                    height = length,
                    sideCount = 7,
                    materialInstance = linkMaterial,
                    position = Position(
                        x = (from.x + to.x) * 0.5f,
                        y = (from.y + to.y) * 0.5f,
                        z = (from.z + to.z) * 0.5f,
                    ),
                    rotation = Rotation(x = rotationX, z = rotationZ),
                )
            }

            points.forEachIndexed { index, point ->
                val radius = if (index % 7 == 0) 0.047f else 0.034f
                SphereNode(
                    radius = radius,
                    stacks = 8,
                    slices = 10,
                    materialInstance = nodeMaterial,
                    position = Position(point.x, point.y, point.z),
                )
            }

            // Face sits just in front of the network's front hemisphere.
            listOf(-1f, 1f).forEach { side ->
                SphereNode(
                    radius = 0.078f,
                    stacks = 12,
                    slices = 16,
                    materialInstance = eyeMaterial,
                    position = Position(side * 0.19f + gaze, 0.105f, 0.79f),
                    scale = Scale(x = 1f, y = blinkScale, z = 0.48f),
                )
            }
            // A restrained curved mouth made from tiny luminous nodes.
            listOf(-2, -1, 0, 1, 2).forEach { step ->
                val x = step * 0.027f
                val y = -0.145f - (2 - kotlin.math.abs(step)) * 0.006f
                SphereNode(
                    radius = 0.012f,
                    stacks = 6,
                    slices = 8,
                    materialInstance = mouthMaterial,
                    position = Position(x, y, 0.795f),
                )
            }

            // A bounded number of moving bright unlit particles keeps the scene
            // lightweight. Their speed and density respond to observed activity.
            repeat(pulseCount) { pulseIndex ->
                val edgeIndex = (pulseIndex * 11 + 3) % edges.size
                val edge = edges[edgeIndex]
                val from = points[edge.first]
                val to = points[edge.second]
                val phase = (pulsePhase + pulseIndex.toFloat() / pulseCount.coerceAtLeast(1)) % 1f
                val eased = phase * phase * (3f - 2f * phase)
                SphereNode(
                    radius = 0.018f + activity.coerceIn(0f, 1f) * 0.008f,
                    stacks = 6,
                    slices = 8,
                    materialInstance = pulseMaterial,
                    position = Position(
                        x = from.x + (to.x - from.x) * eased,
                        y = from.y + (to.y - from.y) * eased,
                        z = from.z + (to.z - from.z) * eased,
                    ),
                )
            }
        }
    }
}

private data class Point3(val x: Float, val y: Float, val z: Float)

private fun fibonacciSphere(count: Int, radius: Float): List<Point3> {
    val goldenAngle = Math.PI * (3.0 - sqrt(5.0))
    return List(count) { index ->
        val y = 1.0 - (index.toDouble() / (count - 1)) * 2.0
        val ringRadius = sqrt(1.0 - y * y)
        val theta = goldenAngle * index
        Point3(
            x = (cos(theta) * ringRadius * radius).toFloat(),
            y = (y * radius).toFloat(),
            z = (sin(theta) * ringRadius * radius).toFloat(),
        )
    }
}

private fun buildEdges(points: List<Point3>): List<Pair<Int, Int>> {
    val edges = LinkedHashSet<Pair<Int, Int>>()
    points.indices.forEach { index ->
        listOf((index + 1) % points.size, (index + 5) % points.size).forEach { next ->
            edges += minOf(index, next) to maxOf(index, next)
        }
    }
    return edges.toList()
}

@Composable
private fun rememberPbrMaterial(
    loader: MaterialLoader,
    color: Color,
    metallic: Float,
    roughness: Float,
): MaterialInstance {
    val instance = remember(loader, color, metallic, roughness) {
        loader.createColorInstance(color, metallic, roughness)
    }
    DisposableEffect(loader, instance) {
        onDispose { loader.destroyMaterialInstance(instance) }
    }
    return instance
}

@Composable
private fun rememberUnlitMaterial(
    loader: MaterialLoader,
    color: Color,
): MaterialInstance {
    val instance = remember(loader, color) { loader.createUnlitColorInstance(color) }
    DisposableEffect(loader, instance) {
        onDispose { loader.destroyMaterialInstance(instance) }
    }
    return instance
}

private const val NODE_COUNT = 42
private const val NETWORK_RADIUS = 0.78f

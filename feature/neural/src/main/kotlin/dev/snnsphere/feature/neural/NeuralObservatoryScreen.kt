package dev.snnsphere.feature.neural

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.snnsphere.domain.NeuralPolarity
import dev.snnsphere.domain.NeuralActivitySnapshot
import dev.snnsphere.domain.NeuralStructureSnapshot
import dev.snnsphere.domain.NeuralTemporalRecording
import dev.snnsphere.domain.NeuralTemporalSynapseStatistic
import dev.snnsphere.domain.synapticWeightsAt
import dev.snnsphere.domain.latestSynapticWeightEventsAt
import kotlin.math.hypot
import kotlin.math.ln

private val ExcitatoryColor = Color(0xFF55C8E8)
private val InhibitoryColor = Color(0xFFFFA078)
private val CanvasBackground = Color(0xFF07111E)
private val StrengthenedWeightColor = Color(0xFF75E0A3)
private val WeakenedWeightColor = Color(0xFFE69AE8)


private fun segmentBoundsIntersectViewport(
    start: Offset,
    end: Offset,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    margin: Float,
): Boolean {
    val minX = minOf(start.x, end.x)
    val maxX = maxOf(start.x, end.x)
    val minY = minOf(start.y, end.y)
    val maxY = maxOf(start.y, end.y)
    return maxX >= left - margin && minX <= right + margin &&
        maxY >= top - margin && minY <= bottom + margin
}

private data class NeuralNodePosition(
    val id: String,
    val population: String,
    val polarity: NeuralPolarity,
    val point: Offset,
)

private data class RenderSynapse(
    val synapseId: String,
    val sourceId: String,
    val targetId: String,
    val source: Offset,
    val target: Offset,
    val polarity: NeuralPolarity,
    val initialWeightNanoAmps: Double,
    val delaySteps: Int,
)

private data class PopulationLinkKey(
    val source: String,
    val target: String,
    val polarity: NeuralPolarity,
)

private data class PopulationLink(
    val key: PopulationLinkKey,
    val source: Offset,
    val target: Offset,
    val polarity: NeuralPolarity,
    val count: Int,
)

private fun formatCurrentNanoAmps(value: Double): String =
    if (kotlin.math.abs(value) < 0.00001) "%.3e".format(value) else "%.5f".format(value)

/**
 * Subtle directional activity marker anchored to a real synaptic segment.
 * Its short travel is an allegorical encoding of the selected playback window,
 * not a reconstruction of an individual current event.
 */
private fun DrawScope.drawSynapticPulse(
    start: Offset,
    end: Offset,
    color: Color,
    progress: Float,
    intensity: Float,
    zoom: Float,
) {
    val normalizedProgress = progress.coerceIn(0f, 1f)
    val travelProgress = 0.12f + normalizedProgress * 0.76f
    val dx = end.x - start.x
    val dy = end.y - start.y
    val pulsePosition = Offset(
        x = start.x + dx * travelProgress,
        y = start.y + dy * travelProgress,
    )
    val tailProgress = (travelProgress - 0.045f).coerceAtLeast(0.04f)
    val tailPosition = Offset(
        x = start.x + dx * tailProgress,
        y = start.y + dy * tailProgress,
    )
    val strength = intensity.coerceIn(0.2f, 1f)

    drawLine(
        color = color.copy(alpha = 0.48f + strength * 0.22f),
        start = tailPosition,
        end = pulsePosition,
        strokeWidth = 1.15f / zoom,
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = color.copy(alpha = 0.14f + strength * 0.12f),
        radius = 3.1f / zoom,
        center = pulsePosition,
    )
    drawCircle(
        color = color.copy(alpha = 0.88f),
        radius = 1.75f / zoom,
        center = pulsePosition,
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.68f),
        radius = 0.72f / zoom,
        center = pulsePosition,
    )
}

private data class NeuralScene(
    val nodes: List<NeuralNodePosition>,
    val nodesById: Map<String, NeuralNodePosition>,
    val synapses: List<RenderSynapse>,
    val overviewLinks: List<PopulationLink>,
    val sampledSynapses: List<RenderSynapse>,
    val synapsesByNeuronId: Map<String, List<RenderSynapse>>,
    val synapsesById: Map<String, RenderSynapse>,
    val connectedNodeIdsByNeuronId: Map<String, Set<String>>,
    val populationNames: List<String>,
)


private fun distanceToSegment(point: Offset, start: Offset, end: Offset): Float {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    if (lengthSquared <= 1e-9f) return hypot(point.x - start.x, point.y - start.y)
    val projection = (((point.x - start.x) * dx + (point.y - start.y) * dy) / lengthSquared)
        .coerceIn(0f, 1f)
    val closest = Offset(start.x + projection * dx, start.y + projection * dy)
    return hypot(point.x - closest.x, point.y - closest.y)
}

@Composable
fun NeuralObservatoryScreen(
    structure: NeuralStructureSnapshot,
    activity: NeuralActivitySnapshot,
    recording: NeuralTemporalRecording,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var zoom by remember { mutableFloatStateOf(0.72f) }
    var pan by remember { mutableStateOf(Offset(48f, 48f)) }
    var selectedNeuronId by remember { mutableStateOf<String?>(null) }
    var selectedSynapseId by remember { mutableStateOf<String?>(null) }
    var playbackActivity by remember(recording) {
        mutableStateOf<NeuralActivitySnapshot?>(null)
    }
    var playbackWindowStatistics by remember(recording) {
        mutableStateOf<List<NeuralTemporalSynapseStatistic>>(emptyList())
    }
    var playbackWindowStartMs by remember(recording) { mutableFloatStateOf(0f) }
    var playbackWindowEndMs by remember(recording) { mutableFloatStateOf(0f) }
    var playbackPositionMs by remember(recording) { mutableFloatStateOf(0f) }
    var playbackDirection by remember(recording) { mutableIntStateOf(1) }
    val displayedActivity = playbackActivity ?: activity
    val windowStatisticsBySynapse = remember(playbackWindowStatistics) {
        playbackWindowStatistics.associateBy { it.synapseId }
    }
    // Weight reconstruction is sampled at 20 Hz; the rest of the Observatory
    // keeps its full frame cadence while the bounded event history stays cheap.
    val weightTimelineStartMs = recording.synapticWeightBaseline?.simulationTimeMs ?: 0.0
    val elapsedWeightTimeMs = (playbackPositionMs.toDouble() - weightTimelineStartMs).coerceAtLeast(0.0)
    val weightCursorMs = weightTimelineStartMs +
        kotlin.math.floor(elapsedWeightTimeMs / 50.0) * 50.0
    val synapticWeightsAtCursor = remember(recording, weightCursorMs) {
        recording.synapticWeightsAt(weightCursorMs)
    }
    val baselineWeightsBySynapse = remember(recording) {
        recording.synapticWeightBaseline?.entries?.associateBy { it.synapseId }.orEmpty()
    }
    val weightDeltasAtCursor = remember(recording.isFrozen, synapticWeightsAtCursor, baselineWeightsBySynapse) {
        if (!recording.isFrozen) emptyMap() else synapticWeightsAtCursor.mapNotNull { (synapseId, weight) ->
            val baselineWeight = baselineWeightsBySynapse[synapseId]?.weightNanoAmps ?: return@mapNotNull null
            (synapseId to (weight - baselineWeight)).takeIf { kotlin.math.abs(it.second) > 1e-9 }
        }.toMap()
    }
    val latestWeightEventsAtCursor = remember(recording, weightCursorMs) {
        recording.latestSynapticWeightEventsAt(weightCursorMs)
    }
    val windowPhase = if (playbackWindowEndMs > playbackWindowStartMs) {
        ((playbackPositionMs - playbackWindowStartMs) /
            (playbackWindowEndMs - playbackWindowStartMs)).coerceIn(0f, 1f)
    } else 0.5f

    // Resolve IDs, coordinates and overview aggregation once per structural snapshot,
    // never inside Canvas draw or during camera gestures.
    val scene = remember(structure) {
        val groups = structure.neurons.groupBy { it.population ?: "UNASSIGNED" }
        val populationNames = groups.keys.toList()
        val nodes = buildList {
            populationNames.forEachIndexed { groupIndex, population ->
                groups.getValue(population).forEachIndexed { neuronIndex, neuron ->
                    add(
                        NeuralNodePosition(
                            id = neuron.id,
                            population = population,
                            polarity = neuron.polarity,
                            point = Offset(
                                x = 180f + groupIndex * 300f,
                                y = 150f + neuronIndex * 38f,
                            ),
                        ),
                    )
                }
            }
        }
        val nodesById = nodes.associateBy { it.id }
        val synapses = structure.synapses.mapNotNull { synapse ->
            val source = nodesById[synapse.sourceNeuronId] ?: return@mapNotNull null
            val target = nodesById[synapse.targetNeuronId] ?: return@mapNotNull null
            RenderSynapse(
                synapseId = synapse.id,
                sourceId = synapse.sourceNeuronId,
                targetId = synapse.targetNeuronId,
                source = source.point,
                target = target.point,
                polarity = synapse.polarity,
                initialWeightNanoAmps = synapse.initialWeightNanoAmps,
                delaySteps = synapse.delaySteps,
            )
        }
        val populationCenters = nodes.groupBy { it.population }.mapValues { (_, members) ->
            Offset(
                x = members.map { it.point.x }.average().toFloat(),
                y = members.map { it.point.y }.average().toFloat(),
            )
        }
        val overviewLinks = synapses
            .groupBy { edge ->
                PopulationLinkKey(
                    source = nodesById.getValue(edge.sourceId).population,
                    target = nodesById.getValue(edge.targetId).population,
                    polarity = edge.polarity,
                )
            }
            .map { (key, edges) ->
                PopulationLink(
                    key = key,
                    source = populationCenters.getValue(key.source),
                    target = populationCenters.getValue(key.target),
                    polarity = key.polarity,
                    count = edges.size,
                )
            }
        val stride = (synapses.size / 2200).coerceAtLeast(1)
        val sampledSynapses = if (synapses.size <= 2200) synapses else {
            synapses.filterIndexed { index, _ -> index % stride == 0 }.take(2200)
        }
        val synapsesByNeuronId = buildMap<String, MutableList<RenderSynapse>> {
            synapses.forEach { edge ->
                getOrPut(edge.sourceId) { mutableListOf() }.add(edge)
                getOrPut(edge.targetId) { mutableListOf() }.add(edge)
            }
        }.mapValues { (_, edges) -> edges.toList() }
        val connectedNodeIdsByNeuronId = synapsesByNeuronId.mapValues { (neuronId, edges) ->
            edges.mapTo(HashSet()) { edge ->
                if (edge.sourceId == neuronId) edge.targetId else edge.sourceId
            }
        }
        NeuralScene(
            nodes = nodes,
            nodesById = nodesById,
            synapses = synapses,
            overviewLinks = overviewLinks,
            sampledSynapses = sampledSynapses,
            synapsesByNeuronId = synapsesByNeuronId,
            synapsesById = synapses.associateBy { it.synapseId },
            connectedNodeIdsByNeuronId = connectedNodeIdsByNeuronId,
            populationNames = populationNames,
        )
    }
    val prioritizedWeightChanges = remember(weightDeltasAtCursor, selectedSynapseId, scene) {
        val ranked = weightDeltasAtCursor.entries
            .filter { scene.synapsesById.containsKey(it.key) }
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { kotlin.math.abs(it.value) }.thenBy { it.key })
        val selected = ranked.firstOrNull { it.key == selectedSynapseId }
        if (selected == null) ranked.take(128) else listOf(selected) + ranked.filter { it.key != selectedSynapseId }.take(127)
    }

    // A hard visual budget keeps dense topologies responsive. Rank by actual
    // contribution count in the represented window; the inspected synapse is
    // always retained even when it falls outside the top 128.
    val prioritizedWindowStatistics = remember(
        playbackWindowStatistics, selectedSynapseId, structure
    ) {
        val ranked = playbackWindowStatistics.filter { statistic ->
            scene.synapsesById.containsKey(statistic.synapseId)
        }.sortedWith(
            compareByDescending<NeuralTemporalSynapseStatistic> { it.contributionCount }
                .thenBy { it.synapseId }
        )
        val selected = ranked.firstOrNull { it.synapseId == selectedSynapseId }
        if (selected == null) {
            ranked.take(128)
        } else {
            listOf(selected) + ranked.asSequence()
                .filter { it.synapseId != selectedSynapseId }
                .take(127)
                .toList()
        }
    }

    val peakWindowContributionCount = remember(prioritizedWindowStatistics) {
        prioritizedWindowStatistics.maxOfOrNull { it.contributionCount } ?: 0L
    }

    val populationLinksByKey = remember(scene) { scene.overviewLinks.associateBy { it.key } }
    val isOverviewScale = zoom < 0.58f
    val populationWindowActivity = remember(scene, playbackWindowStatistics, isOverviewScale) {
        if (!isOverviewScale) emptyList() else playbackWindowStatistics.mapNotNull { statistic ->
            val edge = scene.synapsesById[statistic.synapseId] ?: return@mapNotNull null
            val sourcePopulation = scene.nodesById[edge.sourceId]?.population ?: return@mapNotNull null
            val targetPopulation = scene.nodesById[edge.targetId]?.population ?: return@mapNotNull null
            val key = PopulationLinkKey(sourcePopulation, targetPopulation, edge.polarity)
            key to statistic.contributionCount
        }.groupBy({ it.first }, { it.second }).map { (key, counts) ->
            key to counts.sum()
        }
    }
    val peakPopulationContributions = remember(populationWindowActivity) {
        populationWindowActivity.maxOfOrNull { it.second } ?: 0L
    }
    val selected = scene.nodesById[selectedNeuronId]
    // Rebuild this small lookup only when a scheduler observation arrives, never during pan/zoom.
    val activityByNeuronId = remember(displayedActivity) { displayedActivity.neurons.associateBy { it.neuronId } }
    val potentialBounds = remember(activity) {
        val minimum = displayedActivity.neurons.minOfOrNull { it.membranePotentialMv } ?: 0.0
        val maximum = displayedActivity.neurons.maxOfOrNull { it.membranePotentialMv } ?: minimum
        minimum to maximum
    }
    val detailMode = zoom >= 1.25f
    val overviewMode = zoom < 0.58f

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050A12))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "NEURAL OBSERVATORY",
                    color = Color(0xFFE7F2FF),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    structure.topologyProfileId ?: "Topologia sem perfil nomeado",
                    color = Color(0xFF7F9BB8),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Button(onClick = onBack) { Text("Voltar") }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${structure.neuronCount} neurônios  •  ${structure.synapseCount} sinapses",
                color = Color(0xFFB5C8DC),
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                when (displayedActivity.status) {
                    dev.snnsphere.domain.SessionStatus.RUNNING -> "AO VIVO"
                    dev.snnsphere.domain.SessionStatus.PAUSED -> "PAUSADA"
                    dev.snnsphere.domain.SessionStatus.STOPPED -> "ENCERRADA"
                    dev.snnsphere.domain.SessionStatus.FAILED -> "FALHA"
                    dev.snnsphere.domain.SessionStatus.IDLE -> "AGUARDANDO"
                } + " • tick ${displayedActivity.tick}",
                color = if (displayedActivity.status == dev.snnsphere.domain.SessionStatus.RUNNING) Color(0xFF83E6AE) else Color(0xFF9DB2C9),
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                "Zoom ${(zoom * 100).toInt()}%",
                color = Color(0xFF9DB2C9),
                style = MaterialTheme.typography.labelMedium,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "${displayedActivity.spikeEventsInWindow} spikes • ${displayedActivity.uniqueSpikingNeuronCount} neurônios",
                color = Color(0xFF75CBE6),
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                if (playbackActivity == null) {
                    "${"%.1f".format(displayedActivity.spikesPerSecond)}/s • ${"%.1f".format(displayedActivity.simulationTimeMs)} ms"
                } else {
                    "REPRODUÇÃO • ${"%.1f".format(displayedActivity.simulationTimeMs)} ms"
                },
                color = Color(0xFF9DB2C9),
                style = MaterialTheme.typography.labelSmall,
            )
        }

        NeuralTemporalPlaybackControls(
            recording = recording,
            status = activity.status,
            onFrameSelected = { frame, statistics, windowStartMs, windowEndMs, positionMs, direction ->
                playbackActivity = frame
                playbackWindowStatistics = statistics
                playbackWindowStartMs = windowStartMs.toFloat()
                playbackWindowEndMs = windowEndMs.toFloat()
                playbackPositionMs = positionMs.toFloat()
                playbackDirection = direction
            },
            modifier = Modifier.padding(bottom = 8.dp),
        )

        val displayedWeightBaseline = recording.synapticWeightBaseline
        if (recording.isFrozen && displayedWeightBaseline != null) {
            val changedCount = weightDeltasAtCursor.size
            Surface(
                modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp),
                color = Color(0xFF10251F),
            ) {
                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Text(
                        "PLASTICIDADE • ${synapticWeightsAtCursor.size}/${displayedWeightBaseline.entries.size} pesos reconstruídos • $changedCount alterados desde o início",
                        color = Color(0xFF9DE7B8),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        "Cursor ${playbackPositionMs.toLong()} ms • ${latestWeightEventsAtCursor.size} sinapses com eventos até este ponto",
                        color = Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        "Pesos: ${recording.observedSynapticWeightEvents} produzidos • ${recording.retainedSynapticWeightEvents} retidos • ${recording.droppedSynapticWeightEvents} descartados",
                        color = if (recording.droppedSynapticWeightEvents > 0L) Color(0xFFFFC078) else Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        "Correntes amostradas: ${recording.observedSynapticCurrentEntries} entradas em ${recording.observedSynapticCurrentBatches} lotes • ${recording.retainedSynapticCurrentEntries} retidas • ${recording.capacityDroppedSynapticCurrentEntries} por capacidade • ${recording.expiredSynapticCurrentEntries} expiradas",
                        color = if (recording.capacityDroppedSynapticCurrentEntries > 0L) Color(0xFFFFC078) else Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CanvasBackground)
                    // Stable pointer-input keys: camera movement must not restart gesture detectors.
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, panChange, zoomChange, _ ->
                            // Keep the world point under the gesture centroid stationary
                            // while scaling, then apply the user's translation.
                            val oldZoom = zoom
                            val newZoom = (oldZoom * zoomChange).coerceIn(0.25f, 3.5f)
                            val worldPoint = (centroid - pan) / oldZoom
                            pan = centroid - worldPoint * newZoom + panChange
                            zoom = newZoom
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            val worldPoint = Offset(
                                x = (tap.x - pan.x) / zoom,
                                y = (tap.y - pan.y) / zoom,
                            )
                            val nearestNode = scene.nodes.minByOrNull { node ->
                                hypot(node.point.x - worldPoint.x, node.point.y - worldPoint.y)
                            }
                            val nodeDistance = nearestNode?.let { node ->
                                hypot(node.point.x - worldPoint.x, node.point.y - worldPoint.y)
                            } ?: Float.MAX_VALUE
                            val selectableSynapses = when {
                                detailMode -> scene.synapses
                                overviewMode -> emptyList()
                                else -> scene.sampledSynapses
                            }
                            val nearestSynapse = selectableSynapses.minByOrNull { edge ->
                                distanceToSegment(worldPoint, edge.source, edge.target)
                            }
                            val synapseDistance = nearestSynapse?.let { edge ->
                                distanceToSegment(worldPoint, edge.source, edge.target)
                            } ?: Float.MAX_VALUE
                            when {
                                nodeDistance <= 12f / zoom -> {
                                    selectedNeuronId = nearestNode?.id
                                    selectedSynapseId = null
                                }
                                nearestSynapse != null && synapseDistance <= 8f / zoom -> {
                                    selectedSynapseId = nearestSynapse.synapseId
                                    selectedNeuronId = null
                                }
                                else -> {
                                    selectedSynapseId = null
                                    selectedNeuronId = nearestNode?.takeIf {
                                        nodeDistance <= (28f / zoom).coerceIn(18f, 48f)
                                    }?.id
                                }
                            }
                        }
                    },
            ) {
                val left = -pan.x / zoom
                val top = -pan.y / zoom
                val right = (size.width - pan.x) / zoom
                val bottom = (size.height - pan.y) / zoom
                // Keep a generous off-screen neighborhood alive so connected nodes
                // enter the viewport progressively while the user follows selected edges.
                // Keep the overscan constant in screen pixels, not world units.
                // A fixed world-space margin explodes the candidate set at high zoom.
                val margin = (if (selectedNeuronId != null) 96f else 32f) / zoom
                val visibleNodes = scene.nodes.filter { node ->
                    node.point.x >= left - margin && node.point.x <= right + margin &&
                        node.point.y >= top - margin && node.point.y <= bottom + margin
                }
                val visibleIds = visibleNodes.mapTo(HashSet(visibleNodes.size)) { it.id }

                withTransform({
                    translate(pan.x, pan.y)
                    scale(zoom, zoom, pivot = Offset.Zero)
                }) {
                    // Subtle world grid gives spatial orientation without implying neural data.
                    val gridStep = 120f
                    var gridX = (left / gridStep).toInt() * gridStep
                    while (gridX <= right) {
                        drawLine(
                            color = Color(0xFF142638),
                            start = Offset(gridX, top),
                            end = Offset(gridX, bottom),
                            strokeWidth = 0.7f / zoom,
                        )
                        gridX += gridStep
                    }
                    var gridY = (top / gridStep).toInt() * gridStep
                    while (gridY <= bottom) {
                        drawLine(
                            color = Color(0xFF142638),
                            start = Offset(left, gridY),
                            end = Offset(right, gridY),
                            strokeWidth = 0.7f / zoom,
                        )
                        gridY += gridStep
                    }

                    if (overviewMode) {
                        // Every overview chord is an aggregate computed from real synapses.
                        scene.overviewLinks.forEach { link ->
                            val color = if (link.polarity == NeuralPolarity.EXCITATORY) {
                                ExcitatoryColor
                            } else {
                                InhibitoryColor
                            }
                            val alpha = (0.12f + ln(link.count.toFloat() + 1f) * 0.055f)
                                .coerceIn(0.14f, 0.48f)
                            drawLine(
                                color = color.copy(alpha = alpha),
                                start = link.source,
                                end = link.target,
                                strokeWidth = (0.8f + ln(link.count.toFloat() + 1f) * 0.28f) / zoom,
                            )
                        }
                        // Allegorical population activity derived from the selected one-second statistics.
                        populationWindowActivity.forEach { (key, count) ->
                            val link = populationLinksByKey[key] ?: return@forEach
                            val intensity = if (peakPopulationContributions > 0L) {
                                (count.toDouble() / peakPopulationContributions).toFloat().coerceIn(0.25f, 1f)
                            } else 0.25f
                            val phaseOffset = (key.hashCode().ushr(1) % 1000) / 1000f
                            val progress = (windowPhase + phaseOffset).rem(1f)
                            val color = if (key.polarity == NeuralPolarity.EXCITATORY) ExcitatoryColor else InhibitoryColor
                            drawSynapticPulse(link.source, link.target, color, progress, intensity, zoom)
                        }
                        // Even in overview mode, a selected neuron exposes its actual
                        // incident synapses instead of hiding them behind population bundles.
                        selectedNeuronId?.let { selectedId ->
                            scene.synapsesByNeuronId[selectedId].orEmpty().forEach { edge ->
                                val color = if (edge.polarity == NeuralPolarity.EXCITATORY) {
                                    ExcitatoryColor
                                } else {
                                    InhibitoryColor
                                }
                                drawLine(
                                    color = color.copy(alpha = 0.95f),
                                    start = edge.source,
                                    end = edge.target,
                                    strokeWidth = 1.8f / zoom,
                                )
                            }
                        }
                    } else {
                        // At close zoom, visit only adjacency lists of visible nodes.
                        // This avoids scanning all 10k+ synapses on every camera frame.
                        val selectedEdges = selectedNeuronId
                            ?.let { scene.synapsesByNeuronId[it].orEmpty() }
                            .orEmpty()
                        if (detailMode) {
                            visibleNodes.forEach { visibleNode ->
                                scene.synapsesByNeuronId[visibleNode.id].orEmpty().forEach edgeLoop@{ edge ->
                                    // If both endpoints are visible, render from the source node only.
                                    // If the source is off-screen, render from the visible target.
                                    if (edge.sourceId != visibleNode.id &&
                                        edge.sourceId in visibleIds
                                    ) return@edgeLoop
                                    if (!segmentBoundsIntersectViewport(
                                            edge.source,
                                            edge.target,
                                            left,
                                            top,
                                            right,
                                            bottom,
                                            12f / zoom,
                                        )
                                    ) return@edgeLoop
                                    val incidentToSelection = edge.sourceId == selectedNeuronId ||
                                        edge.targetId == selectedNeuronId
                                    val color = if (edge.polarity == NeuralPolarity.EXCITATORY) {
                                        ExcitatoryColor
                                    } else {
                                        InhibitoryColor
                                    }
                                    drawLine(
                                        color = color.copy(alpha = if (incidentToSelection) 0.9f else 0.24f),
                                        start = edge.source,
                                        end = edge.target,
                                        strokeWidth = (if (incidentToSelection) 1.8f else 0.85f) / zoom,
                                    )
                                }
                            }
                            // Selected edges whose endpoints are both outside the viewport
                            // remain traceable, without forcing a full-network traversal.
                            selectedEdges.forEach { edge ->
                                if ((edge.sourceId in visibleIds || edge.targetId in visibleIds) ||
                                    !segmentBoundsIntersectViewport(
                                        edge.source, edge.target, left, top, right, bottom, 12f / zoom
                                    )
                                ) return@forEach
                                val color = if (edge.polarity == NeuralPolarity.EXCITATORY) {
                                    ExcitatoryColor
                                } else {
                                    InhibitoryColor
                                }
                                drawLine(
                                    color = color.copy(alpha = 0.9f),
                                    start = edge.source,
                                    end = edge.target,
                                    strokeWidth = 1.8f / zoom,
                                )
                            }
                        } else {
                            // Mid zoom keeps the deterministic sample and overlays selected edges.
                            scene.sampledSynapses.forEach { edge ->
                                val incidentToSelection = edge.sourceId == selectedNeuronId ||
                                    edge.targetId == selectedNeuronId
                                if (!incidentToSelection &&
                                    edge.sourceId !in visibleIds && edge.targetId !in visibleIds
                                ) return@forEach
                                val color = if (edge.polarity == NeuralPolarity.EXCITATORY) {
                                    ExcitatoryColor
                                } else {
                                    InhibitoryColor
                                }
                                drawLine(
                                    color = color.copy(alpha = if (incidentToSelection) 0.9f else 0.13f),
                                    start = edge.source,
                                    end = edge.target,
                                    strokeWidth = (if (incidentToSelection) 1.8f else 0.85f) / zoom,
                                )
                            }
                            selectedEdges.forEach { edge ->
                                val color = if (edge.polarity == NeuralPolarity.EXCITATORY) {
                                    ExcitatoryColor
                                } else {
                                    InhibitoryColor
                                }
                                drawLine(
                                    color = color.copy(alpha = 0.9f),
                                    start = edge.source,
                                    end = edge.target,
                                    strokeWidth = 1.8f / zoom,
                                )
                            }
                        }
                    }

                    // Up to 128 synapses are represented from real one-second aggregates.
                    // The moving marker is allegorical: it encodes window activity, not a reconstructed current.
                    if (!overviewMode) prioritizedWindowStatistics.forEach { statistic ->
                        val edge = scene.synapsesById[statistic.synapseId] ?: return@forEach
                        // Never show a pulse whose endpoints are both outside the visible
                        // node set: that would look like a free-floating current fragment.
                        val relevant = statistic.synapseId == selectedSynapseId ||
                            edge.sourceId in visibleIds || edge.targetId in visibleIds ||
                            edge.sourceId == selectedNeuronId || edge.targetId == selectedNeuronId
                        if (!relevant) return@forEach
                        val intensity = if (peakWindowContributionCount > 0L) {
                            (statistic.contributionCount.toDouble() / peakWindowContributionCount)
                                .toFloat().coerceIn(0.2f, 1f)
                        } else 0.2f
                        val phaseOffset = (statistic.synapseId.hashCode().ushr(1) % 1000) / 1000f
                        val rawProgress = (windowPhase + phaseOffset).rem(1f)
                        val progress = if (playbackDirection >= 0) rawProgress else 1f - rawProgress
                        val color = if (edge.polarity == NeuralPolarity.EXCITATORY) ExcitatoryColor else InhibitoryColor
                        // A quiet structural trace guarantees that the activity marker is
                        // visibly attached to the actual source→target synapse.
                        drawLine(
                            color = color.copy(alpha = 0.13f),
                            start = edge.source,
                            end = edge.target,
                            strokeWidth = 0.62f / zoom,
                        )
                        drawSynapticPulse(edge.source, edge.target, color, progress, intensity, zoom)
                    }
                    // Signed weight delta is a separate visual channel from synapse polarity.
                    if (!overviewMode) prioritizedWeightChanges.forEach { change ->
                        val edge = scene.synapsesById[change.key] ?: return@forEach
                        val relevant = change.key == selectedSynapseId ||
                            edge.sourceId in visibleIds || edge.targetId in visibleIds ||
                            edge.sourceId == selectedNeuronId || edge.targetId == selectedNeuronId
                        if (!relevant) return@forEach
                        val peakDelta = prioritizedWeightChanges.maxOfOrNull { kotlin.math.abs(it.value) } ?: 0.0
                        val intensity = if (peakDelta > 1e-12) {
                            (kotlin.math.abs(change.value) / peakDelta).toFloat().coerceIn(0.2f, 1f)
                        } else 0.2f
                        val deltaColor = if (change.value > 0.0) StrengthenedWeightColor else WeakenedWeightColor
                        drawLine(
                            color = deltaColor.copy(alpha = 0.38f + intensity * 0.42f),
                            start = edge.source,
                            end = edge.target,
                            strokeWidth = (1.1f + intensity * 1.4f) / zoom,
                            cap = StrokeCap.Round,
                        )
                    }
                    selectedSynapseId?.let { synapseId ->
                        val edge = scene.synapsesById[synapseId]
                        if (edge != null && windowStatisticsBySynapse[synapseId] == null) {
                            val color = if (edge.polarity == NeuralPolarity.EXCITATORY) ExcitatoryColor else InhibitoryColor
                            drawLine(
                                color = color.copy(alpha = 0.95f),
                                start = edge.source,
                                end = edge.target,
                                strokeWidth = 3.2f / zoom,
                            )
                        }
                    }

                    val connectedNodeIds = selectedNeuronId
                        ?.let { scene.connectedNodeIdsByNeuronId[it] }
                        .orEmpty();
                    visibleNodes.forEach { node ->
                        val baseColor = if (node.polarity == NeuralPolarity.EXCITATORY) {
                            ExcitatoryColor
                        } else {
                            InhibitoryColor
                        }
                        val neuronActivity = activityByNeuronId[node.id]
                        val potentialRange = potentialBounds.second - potentialBounds.first
                        val potentialLevel = if (potentialRange > 1e-9 && neuronActivity != null) {
                            ((neuronActivity.membranePotentialMv - potentialBounds.first) /
                                potentialRange).toFloat().coerceIn(0f, 1f)
                        } else 0f
                        val color = baseColor.copy(alpha = 0.55f + potentialLevel * 0.45f)
                        if (neuronActivity?.emittedSpikeInWindow == true) {
                            drawCircle(
                                color = Color(0xFFB9F5FF).copy(alpha = 0.72f),
                                radius = 12f / zoom,
                                center = node.point,
                            )
                        }
                        if (neuronActivity?.isRefractory == true) {
                            drawCircle(
                                color = Color(0xFFFFD08A).copy(alpha = 0.8f),
                                radius = 8f / zoom,
                                center = node.point,
                                style = Stroke(width = 1.2f / zoom),
                            )
                        }
                        if (node.id == selectedNeuronId) {
                            drawCircle(
                                color = color.copy(alpha = 0.18f),
                                radius = 17f / zoom,
                                center = node.point,
                            )
                        }
                        drawCircle(
                            color = color.copy(
                                alpha = when {
                                    overviewMode -> 0.7f
                                    selectedNeuronId != null && node.id in connectedNodeIds -> 1f
                                    else -> 0.92f
                                },
                            ),
                            radius = (if (overviewMode) 3.2f else 4.6f) / zoom,
                            center = node.point,
                        )
                        if (node.id == selectedNeuronId) {
                            drawCircle(
                                color = Color.White,
                                radius = 10f / zoom,
                                center = node.point,
                                style = Stroke(width = 2f / zoom),
                            )
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                color = Color(0xE6152638),
            ) {
                Text(
                    when {
                        overviewMode -> "Visão geral • conexões agregadas por população e polaridade"
                        detailMode -> "Detalhe • sinapses individuais • arraste para explorar"
                        else -> "Visão intermediária • amostra determinística de sinapses"
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    color = Color(0xFFD1E2F2),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            color = Color(0xFF101D2B),
        ) {
            Column(Modifier.padding(12.dp)) {
                val selectedSynapse = selectedSynapseId?.let { scene.synapsesById[it] }
                if (selectedSynapse != null) {
                    val windowStatistic = windowStatisticsBySynapse[selectedSynapse.synapseId]
                    Text(
                        "SINAPSE • ${selectedSynapse.synapseId}",
                        color = Color(0xFFE7F2FF),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "${selectedSynapse.sourceId} → ${selectedSynapse.targetId} • ${selectedSynapse.polarity.name}",
                        color = Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Peso estrutural inicial: ${"%.4f".format(selectedSynapse.initialWeightNanoAmps)} nA • atraso: ${selectedSynapse.delaySteps} passos",
                        color = Color(0xFF829AB2),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    val recordedBaselineWeight = baselineWeightsBySynapse[selectedSynapse.synapseId]?.weightNanoAmps
                    val cursorWeight = if (recording.isFrozen) synapticWeightsAtCursor[selectedSynapse.synapseId] else null
                    val weightDelta = if (recordedBaselineWeight != null && cursorWeight != null) {
                        cursorWeight - recordedBaselineWeight
                    } else null
                    val latestWeightEvent = latestWeightEventsAtCursor[selectedSynapse.synapseId]
                    Text(
                        when {
                            !recording.isFrozen -> "Reprodução de pesos disponível após congelar a gravação"
                            recording.synapticWeightBaseline == null -> "Histórico de pesos indisponível nesta gravação"
                            recording.droppedSynapticWeightEvents > 0L -> "Histórico de pesos indisponível: ${recording.droppedSynapticWeightEvents} eventos descartados"
                            cursorWeight == null -> "Peso no cursor indisponível: cadeia de eventos descontínua ou sinapse ausente no baseline"
                            else -> "Peso no início da gravação: ${"%.4f".format(recordedBaselineWeight)} nA • peso reconstruído até ${weightCursorMs.toLong()} ms: ${"%.4f".format(cursorWeight)} nA"
                        },
                        color = Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (weightDelta != null) {
                        Text(
                            "Δ desde o início: ${if (weightDelta > 0) "+" else ""}${"%.4f".format(weightDelta)} nA" +
                                (latestWeightEvent?.let { " • último mecanismo: ${it.mechanism.name}" } ?: ""),
                            color = when {
                                weightDelta > 1e-9 -> StrengthenedWeightColor
                                weightDelta < -1e-9 -> WeakenedWeightColor
                                else -> Color(0xFF9DB2C9)
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    val eligibilityAtCursor = if (recording.isFrozen) recording.eligibilitySnapshots.lastOrNull {
                        it.synapseId == selectedSynapse.synapseId && it.endTimeMs <= weightCursorMs
                    } else null
                    Text(
                        eligibilityAtCursor?.let {
                            "Elegibilidade transitória: ${"%.5f".format(it.eligibility)} • janela ${it.startTimeMs.toLong()}–${it.endTimeMs.toLong()} ms"
                        } ?: if (!recording.isFrozen) {
                            "Elegibilidade: inspeção disponível após congelar a gravação"
                        } else if (recording.eligibilitySnapshots.isEmpty()) {
                            "Elegibilidade: sem amostras nesta gravação"
                        } else {
                            "Elegibilidade: sem amostra para esta sinapse neste instante"
                        },
                        color = Color(0xFFB9A5E8),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        if (windowStatistic == null) {
                            "Sem contribuição efetiva nesta janela agregada"
                        } else {
                            "Janela ${playbackWindowStartMs.toLong()}–${playbackWindowEndMs.toLong()} ms • ${windowStatistic.contributionCount} contribuições"
                        },
                        color = if (windowStatistic == null) Color(0xFF829AB2) else Color(0xFF75CBE6),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (windowStatistic != null) {
                        Text(
                            "Excitatórias: ${windowStatistic.excitatoryCount} • Inibitórias: ${windowStatistic.inhibitoryCount}",
                            color = Color(0xFFB5C8DC),
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            "Magnitude média: ${formatCurrentNanoAmps(windowStatistic.meanAbsoluteCurrentNanoAmps)} nA • mínima: ${formatCurrentNanoAmps(windowStatistic.minimumAbsoluteCurrentNanoAmps)} nA • máxima: ${formatCurrentNanoAmps(windowStatistic.maximumAbsoluteCurrentNanoAmps)} nA",
                            color = Color(0xFF75CBE6),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                } else if (selected == null) {
                    Text(
                        "ANATOMIA ESTRUTURAL",
                        color = Color(0xFF75CBE6),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        "Ciano: excitatório  •  Âmbar: inibitório  •  Pulso luminoso: representação alegórica da atividade agregada por janela",
                        color = Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Halo claro: spike • anel âmbar: refratário • brilho do nó: potencial relativo. A atividade sináptica é agregada em janelas de 1.000 ms.",
                        color = Color(0xFF829AB2),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (recording.synapticWeightBaseline != null) {
                        Text(
                            "Plasticidade: verde = peso fortalecido • rosa = peso enfraquecido • elegibilidade é exibida separadamente ao selecionar uma sinapse.",
                            color = Color(0xFFB9C6D6),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                } else {
                    Text(
                        selected.id,
                        color = Color(0xFFE7F2FF),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "População: ${selected.population}  •  Polaridade: ${selected.polarity.name}",
                        color = Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val neuronActivity = activityByNeuronId[selected.id]
                    Text(
                        if (neuronActivity == null) "Atividade indisponível para este neurônio"
                        else "Potencial: ${"%.2f".format(neuronActivity.membranePotentialMv)} mV • Refratário: ${"%.2f".format(neuronActivity.refractoryRemainingMs)} ms",
                        color = Color(0xFF829AB2),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        "Spikes nesta janela: ${neuronActivity?.spikeCountInWindow ?: 0}",
                        color = Color(0xFF75CBE6),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    val selectedNeuronStatistics = playbackWindowStatistics.filter { statistic ->
                        val edge = scene.synapsesById[statistic.synapseId]
                        edge?.sourceId == selected.id || edge?.targetId == selected.id
                    }
                    val selectedNeuronContributions = selectedNeuronStatistics.sumOf { it.contributionCount }
                    val selectedNeuronPeak = selectedNeuronStatistics.maxOfOrNull {
                        it.maximumAbsoluteCurrentNanoAmps
                    } ?: 0.0
                    Text(
                        "Atividade sináptica incidente: $selectedNeuronContributions contribuições • maior magnitude: ${formatCurrentNanoAmps(selectedNeuronPeak)} nA",
                        color = Color(0xFFB5C8DC),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

package dev.snnsphere.feature.neural

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.snnsphere.domain.NeuralActivitySnapshot
import dev.snnsphere.domain.NeuralNeuronActivity
import dev.snnsphere.domain.NeuralTemporalRecording
import dev.snnsphere.domain.NeuralTemporalPlaybackClock
import dev.snnsphere.domain.NeuralTemporalSample
import dev.snnsphere.domain.NeuralTemporalSpikeEvent
import dev.snnsphere.domain.NeuralTemporalSynapticCurrentEvent
import dev.snnsphere.domain.NeuralTemporalSynapseStatistic
import dev.snnsphere.domain.SessionStatus

/**
 * Read-only playback controls for a frozen recording. The frame clock advances only
 * the presentation cursor; no simulation controller or scheduler command is available here.
 */
@Composable
internal fun NeuralTemporalPlaybackControls(
    recording: NeuralTemporalRecording,
    status: SessionStatus,
    onFrameSelected: (NeuralActivitySnapshot?, List<NeuralTemporalSynapticCurrentEvent>, List<NeuralTemporalSynapseStatistic>, Double, Double, Double, Double, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val start = recording.startTimeMs
    val end = recording.endTimeMs
    val enabled = recording.isFrozen && start != null && end != null &&
        recording.samples.isNotEmpty() && status != SessionStatus.RUNNING
    val timelineStartMs = start ?: 0.0
    val timelineEndMs = end ?: timelineStartMs
    val playbackClock = remember(recording) {
        if (recording.isFrozen) NeuralTemporalPlaybackClock(recording) else null
    }
    var positionMs by remember(recording) {
        mutableFloatStateOf((playbackClock?.positionMs ?: start ?: 0.0).toFloat())
    }
    var isPlaying by remember(recording) { mutableStateOf(false) }
    var direction by remember(recording) { mutableStateOf(1) }
    var speedIndex by remember(recording) { mutableStateOf(5) }
    val speeds = remember { listOf(0.025, 0.05, 0.1, 0.25, 0.5, 1.0) }
    val selectedSample = remember(recording, positionMs) {
        recording.samples.lastOrNull { it.simulationTimeMs <= positionMs.toDouble() }
            ?: recording.samples.firstOrNull()
    }
    val selectedSpikeEvents = remember(recording, selectedSample, positionMs) {
        if (selectedSample == null) emptyList() else {
            val events = recording.spikeEvents
            val first = events.lowerBound(selectedSample.simulationTimeMs)
            val last = events.upperBound(positionMs.toDouble())
            if (last <= first) emptyList() else events.subList(first, last)
        }
    }
    val selectedSampleIndexForPulse = selectedSample?.let { recording.samples.indexOf(it) } ?: -1
    val selectedSampleTimeMs = selectedSample?.simulationTimeMs
    // At an exact sample boundary, show the real contributions from the interval
    // that just ended. This makes discrete sample stepping observable instead of
    // selecting an empty (sampleTime, cursor] interval.
    val isOnSampleBoundary = selectedSampleTimeMs != null &&
        kotlin.math.abs(positionMs.toDouble() - selectedSampleTimeMs) < 0.001
    val pulseDurationMs = remember(recording, selectedSampleIndexForPulse, isOnSampleBoundary, speedIndex) {
        val currentTime = recording.samples.getOrNull(selectedSampleIndexForPulse)?.simulationTimeMs
        val nextTime = recording.samples.getOrNull(selectedSampleIndexForPulse + 1)?.simulationTimeMs
        val previousTime = recording.samples.getOrNull(selectedSampleIndexForPulse - 1)?.simulationTimeMs
        val sampleIntervalMs = when {
            isOnSampleBoundary && currentTime != null && previousTime != null ->
                (currentTime - previousTime).coerceAtLeast(1.0)
            currentTime != null && nextTime != null -> (nextTime - currentTime).coerceAtLeast(1.0)
            currentTime != null && previousTime != null -> (currentTime - previousTime).coerceAtLeast(1.0)
            else -> 20.0
        }
        // Minimum 240 ms of wall-clock visibility at the selected playback speed.
        sampleIntervalMs.coerceAtLeast(240.0 * speeds[speedIndex])
    }
    val selectedCurrentWindowStartMs = if (direction >= 0) {
        (positionMs.toDouble() - pulseDurationMs).coerceAtLeast(timelineStartMs)
    } else {
        positionMs.toDouble()
    }
    val selectedCurrentWindowEndMs = if (direction >= 0) {
        positionMs.toDouble()
    } else {
        (positionMs.toDouble() + pulseDurationMs).coerceAtMost(timelineEndMs)
    }
    // Keep real events visible for the full presentation lifetime. Reverse playback
    // selects future events and moves their pulse back toward the source.
    val selectedSynapticCurrentEvents = remember(
        recording, selectedCurrentWindowStartMs, selectedCurrentWindowEndMs
    ) {
        val events = recording.synapticCurrentEvents
        val first = events.lowerBoundCurrent(selectedCurrentWindowStartMs)
        val last = events.upperBoundCurrent(selectedCurrentWindowEndMs)
        if (last <= first) emptyList() else events.subList(first, last)
    }
    // The cursor selects the completed one-second aggregate that contains it.
    // At the recording's final boundary, retain the last completed window.
    val selectedSynapticWindow = remember(recording, positionMs) {
        val cursor = positionMs.toDouble()
        recording.synapticWindowStatistics.lastOrNull {
            cursor >= it.startTimeMs && cursor < it.endTimeMs
        } ?: if (kotlin.math.abs(cursor - timelineEndMs) < 0.001) {
            recording.synapticWindowStatistics.lastOrNull { kotlin.math.abs(it.endTimeMs - cursor) < 0.001 }
        } else null
    }

    // Diagnostic histogram distinguishes missing capture from playback-window/rendering bugs.
    val currentTimelineDistribution = remember(recording) {
        val duration = (timelineEndMs - timelineStartMs).coerceAtLeast(1.0)
        val firstBoundary = timelineStartMs + duration / 3.0
        val secondBoundary = timelineStartMs + duration * 2.0 / 3.0
        val events = recording.synapticCurrentEvents
        intArrayOf(
            events.count { it.simulationTimeMs < firstBoundary },
            events.count { it.simulationTimeMs >= firstBoundary && it.simulationTimeMs < secondBoundary },
            events.count { it.simulationTimeMs >= secondBoundary },
        )
    }

    LaunchedEffect(enabled, selectedSample, selectedSpikeEvents, selectedSynapticCurrentEvents, selectedSynapticWindow, status, positionMs, pulseDurationMs, direction) {
        onFrameSelected(
            if (enabled && selectedSample != null) {
                selectedSample.toActivity(status, selectedSpikeEvents)
            } else null,
            if (enabled) selectedSynapticCurrentEvents else emptyList(),
            if (enabled) selectedSynapticWindow?.synapses.orEmpty() else emptyList(),
            selectedSynapticWindow?.startTimeMs ?: positionMs.toDouble(),
            selectedSynapticWindow?.endTimeMs ?: positionMs.toDouble(),
            positionMs.toDouble(),
            pulseDurationMs,
            direction,
        )
    }

    LaunchedEffect(enabled, isPlaying, direction, speedIndex, recording) {
        if (enabled && isPlaying) {
            val clock = playbackClock ?: return@LaunchedEffect
            clock.setSpeed(speeds[speedIndex])
            clock.setDirection(direction)
            var previousFrameNanos = 0L
            while (true) {
                val frameNanos = withFrameNanos { it }
                if (previousFrameNanos != 0L) {
                    val elapsedMs = (frameNanos - previousFrameNanos) / 1_000_000.0
                    val nextPosition = clock.advance(elapsedMs)
                    positionMs = nextPosition.toFloat()
                    if (nextPosition <= timelineStartMs || nextPosition >= timelineEndMs) {
                        isPlaying = false
                        break
                    }
                }
                previousFrameNanos = frameNanos
            }
        }
    }

    if (!enabled) return

    val selectedSampleIndex = selectedSample?.let { sample ->
        recording.samples.indexOf(sample)
    } ?: -1
    val canStepBackward = selectedSampleIndex > 0 || positionMs > timelineStartMs.toFloat()
    val canStepForward = selectedSampleIndex in 0 until recording.samples.lastIndex

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "GRAVAÇÃO • ${recording.samples.size} amostras • ${recording.spikeEvents.size} spikes • ${recording.synapticWindowStatistics.size} janelas sinápticas",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                "${positionMs.toLong()} / ${timelineEndMs.toLong()} ms",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        val currentsReachedAtCursor = recording.synapticCurrentEvents
            .upperBoundCurrent(positionMs.toDouble())
        Text(
            selectedSynapticWindow?.let { window ->
                "Janela sináptica: ${window.startTimeMs.toLong()}–${window.endTimeMs.toLong()} ms • ${window.synapses.size} sinapses ativas"
            } ?: "Janela sináptica: sem atividade agregada neste instante",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelSmall,
        )
        Slider(
            value = positionMs.coerceIn(timelineStartMs.toFloat(), timelineEndMs.toFloat()),
            onValueChange = {
                isPlaying = false
                playbackClock?.seek(it.toDouble())
                positionMs = it
            },
            valueRange = timelineStartMs.toFloat()..timelineEndMs.toFloat().coerceAtLeast(timelineStartMs.toFloat() + 0.001f),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(onClick = { isPlaying = !isPlaying }) {
                Text(if (isPlaying) "Pausar" else "Reproduzir")
            }
            Button(onClick = {
                direction = -direction
                isPlaying = false
                val nextPosition = if (direction < 0 && positionMs <= timelineStartMs.toFloat()) {
                    timelineEndMs
                } else if (direction > 0 && positionMs >= timelineEndMs.toFloat()) {
                    timelineStartMs
                } else positionMs.toDouble()
                playbackClock?.setDirection(direction)
                playbackClock?.seek(nextPosition)
                positionMs = nextPosition.toFloat()
            }) {
                Text(if (direction > 0) "→" else "←")
            }
            Button(onClick = {
                speedIndex = (speedIndex + 1) % speeds.size
                playbackClock?.setSpeed(speeds[speedIndex])
            }) {
                Text("${speeds[speedIndex]}x")
            }
            Button(onClick = {
                isPlaying = false
                val nextPosition = if (direction > 0) timelineStartMs else timelineEndMs
                playbackClock?.seek(nextPosition)
                positionMs = nextPosition.toFloat()
            }) {
                Text("Início")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = {
                    isPlaying = false
                    positionMs = playbackClock?.stepSample(-1)?.toFloat() ?: positionMs
                },
                enabled = canStepBackward,
            ) {
                Text("− Amostra")
            }
            Button(
                onClick = {
                    isPlaying = false
                    positionMs = playbackClock?.stepSample(1)?.toFloat() ?: positionMs
                },
                enabled = canStepForward,
            ) {
                Text("+ Amostra")
            }
        }
        if (recording.droppedStateSamples > 0L || recording.droppedSpikeEvents > 0L || recording.droppedSynapticCurrentEvents > 0L) {
            Text(
                "Limites do buffer: ${recording.droppedStateSamples} amostras, ${recording.droppedSpikeEvents} spikes e ${recording.droppedSynapticCurrentEvents} correntes descartados",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun NeuralTemporalSample.toActivity(
    status: SessionStatus,
    spikeEvents: List<NeuralTemporalSpikeEvent>,
): NeuralActivitySnapshot {
    val spikeCounts = spikeEvents.groupingBy { it.neuronId }.eachCount()
    val neuronActivities = neurons.map { neuron ->
        NeuralNeuronActivity(
            neuronId = neuron.neuronId,
            membranePotentialMv = neuron.membranePotentialMv,
            refractoryRemainingMs = neuron.refractoryRemainingMs,
            spikeCountInWindow = spikeCounts[neuron.neuronId] ?: 0,
        )
    }
    return NeuralActivitySnapshot(
        tick = tick,
        simulationTimeMs = simulationTimeMs,
        status = status,
        neurons = neuronActivities,
        spikeEventsInWindow = spikeEvents.size,
        uniqueSpikingNeuronCount = spikeCounts.size,
        spikesPerSecond = 0.0,
    )
}

/** First event whose timestamp is greater than or equal to the requested time. */
private fun List<NeuralTemporalSpikeEvent>.lowerBound(timeMs: Double): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle].simulationTimeMs < timeMs) low = middle + 1 else high = middle
    }
    return low
}

/** First event whose timestamp is strictly greater than the requested time. */
private fun List<NeuralTemporalSpikeEvent>.upperBound(timeMs: Double): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle].simulationTimeMs <= timeMs) low = middle + 1 else high = middle
    }
    return low
}

/** First current event whose timestamp is greater than or equal to the requested time. */
private fun List<NeuralTemporalSynapticCurrentEvent>.lowerBoundCurrent(timeMs: Double): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle].simulationTimeMs < timeMs) low = middle + 1 else high = middle
    }
    return low
}

/** First current event whose timestamp is strictly greater than the requested time. */
private fun List<NeuralTemporalSynapticCurrentEvent>.upperBoundCurrent(timeMs: Double): Int {
    var low = 0
    var high = size
    while (low < high) {
        val middle = (low + high) ushr 1
        if (this[middle].simulationTimeMs <= timeMs) low = middle + 1 else high = middle
    }
    return low
}

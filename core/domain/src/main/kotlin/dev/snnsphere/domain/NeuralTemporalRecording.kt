package dev.snnsphere.domain

/**
 * Immutable, read-only temporal recording exposed to presentation layers.
 *
 * This domain projection deliberately avoids leaking core-neural implementation types
 * across the application boundary while preserving original simulation ticks and times.
 */
data class NeuralTemporalRecording(
    val samples: List<NeuralTemporalSample> = emptyList(),
    val spikeEvents: List<NeuralTemporalSpikeEvent> = emptyList(),
    val recordedThroughTimeMs: Double? = null,
    val isFrozen: Boolean = true,
    val droppedStateSamples: Long = 0L,
    val droppedSpikeEvents: Long = 0L,
) {
    val startTimeMs: Double? get() = samples.firstOrNull()?.simulationTimeMs
    val endTimeMs: Double? get() = recordedThroughTimeMs ?: samples.lastOrNull()?.simulationTimeMs
    val durationMs: Double
        get() = if (startTimeMs != null && endTimeMs != null) endTimeMs!! - startTimeMs!! else 0.0

    init {
        require(droppedStateSamples >= 0L && droppedSpikeEvents >= 0L)
        require(recordedThroughTimeMs == null || recordedThroughTimeMs.isFinite())
        require(samples.zipWithNext().all { (a, b) ->
            b.tick > a.tick && b.simulationTimeMs >= a.simulationTimeMs
        }) { "Temporal samples must preserve strictly increasing ticks and monotonic time." }
        require(spikeEvents.zipWithNext().all { (a, b) ->
            b.tick >= a.tick && b.simulationTimeMs >= a.simulationTimeMs
        }) { "Temporal spike events must preserve chronological order." }
    }

    companion object {
        val EMPTY = NeuralTemporalRecording()
    }
}

/** One sampled neural state, retaining the exact scheduler tick and simulation time. */
data class NeuralTemporalSample(
    val tick: Long,
    val simulationTimeMs: Double,
    val neurons: List<NeuralNeuronState>,
    /** Spikes emitted on this exact network step, not inferred from nearby samples. */
    val spikesThisStep: List<NeuralTemporalSpikeEvent> = emptyList(),
) {
    init {
        require(tick >= 0L)
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(neurons.map { it.neuronId }.toSet().size == neurons.size)
        require(spikesThisStep.all { it.tick == tick && it.simulationTimeMs <= simulationTimeMs })
    }
}

/** Membrane state captured at one temporal sample. */
data class NeuralNeuronState(
    val neuronId: String,
    val membranePotentialMv: Double,
    val refractoryRemainingMs: Double,
) {
    init {
        require(neuronId.isNotBlank())
        require(membranePotentialMv.isFinite())
        require(refractoryRemainingMs.isFinite() && refractoryRemainingMs >= 0.0)
    }

    val isRefractory: Boolean get() = refractoryRemainingMs > 0.0
}

/** Discrete spike event with its original network identity and timestamp. */
data class NeuralTemporalSpikeEvent(
    val neuronId: String,
    val simulationTimeMs: Double,
    val tick: Long,
) {
    init {
        require(neuronId.isNotBlank())
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        require(tick >= 0L)
    }
}

package dev.snnsphere.domain

/**
 * Read-only activity projection for one scheduler observation window.
 * Values are observations from the real network; this model does not infer activity.
 */
data class NeuralActivitySnapshot(
    val tick: Long,
    val simulationTimeMs: Double,
    val status: SessionStatus,
    val neurons: List<NeuralNeuronActivity>,
    val spikeEventsInWindow: Int,
    val uniqueSpikingNeuronCount: Int,
    val spikesPerSecond: Double,
) {
    val neuronCount: Int get() = neurons.size

    init {
        require(tick >= 0L) { "Activity tick cannot be negative." }
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0) {
            "Simulation time must be finite and non-negative."
        }
        require(spikeEventsInWindow >= 0) { "Spike event count cannot be negative." }
        require(uniqueSpikingNeuronCount in 0..neurons.size) {
            "Unique spiking neuron count must fit the activity population."
        }
        require(spikesPerSecond.isFinite() && spikesPerSecond >= 0.0) {
            "Spike rate must be finite and non-negative."
        }
        require(neurons.map { it.neuronId }.toSet().size == neurons.size) {
            "Neuron activity identities must be unique."
        }
        require(neurons.sumOf { it.spikeCountInWindow } == spikeEventsInWindow) {
            "Per-neuron spike counts must equal the window event count."
        }
        require(neurons.count { it.spikeCountInWindow > 0 } == uniqueSpikingNeuronCount) {
            "Unique spiking count must match neurons with events in the window."
        }
    }

    companion object {
        val EMPTY = NeuralActivitySnapshot(
            tick = 0L,
            simulationTimeMs = 0.0,
            status = SessionStatus.IDLE,
            neurons = emptyList(),
            spikeEventsInWindow = 0,
            uniqueSpikingNeuronCount = 0,
            spikesPerSecond = 0.0,
        )
    }
}

/** Latest measured membrane state and event count for one real neuron. */
data class NeuralNeuronActivity(
    val neuronId: String,
    val membranePotentialMv: Double,
    val refractoryRemainingMs: Double,
    val spikeCountInWindow: Int,
) {
    init {
        require(neuronId.isNotBlank()) { "Neuron identity cannot be blank." }
        require(membranePotentialMv.isFinite()) { "Membrane potential must be finite." }
        require(refractoryRemainingMs.isFinite() && refractoryRemainingMs >= 0.0) {
            "Refractory time must be finite and non-negative."
        }
        require(spikeCountInWindow >= 0) { "Spike count cannot be negative." }
    }

    val isRefractory: Boolean get() = refractoryRemainingMs > 0.0
    val emittedSpikeInWindow: Boolean get() = spikeCountInWindow > 0
}

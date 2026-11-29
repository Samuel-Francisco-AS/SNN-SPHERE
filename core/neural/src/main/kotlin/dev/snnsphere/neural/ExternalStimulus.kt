package dev.snnsphere.neural

/** A scheduled external current stimulus applied to a set of neurons. */
data class ExternalStimulus(
    val id: String,
    val targetNeuronIds: Set<String>,
    val currentNanoAmps: Double,
    val startTick: Long,
    val durationSteps: Int = 1,
) {
    init {
        require(id.isNotBlank()) { "Stimulus id must not be blank." }
        require(targetNeuronIds.isNotEmpty() && targetNeuronIds.all { it.isNotBlank() }) {
            "A stimulus must target at least one neuron with a non-blank id."
        }
        require(currentNanoAmps.isFinite()) { "Stimulus current must be finite." }
        require(startTick >= 0L) { "Stimulus start tick must be non-negative." }
        require(durationSteps >= 1) { "Stimulus duration must be at least one step." }
        require(startTick <= Long.MAX_VALUE - durationSteps) {
            "Stimulus end tick exceeds the supported simulation clock range."
        }
    }

    val endTickExclusive: Long
        get() = startTick + durationSteps
}

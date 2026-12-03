package dev.snnsphere.neural

/**
 * Internal, opt-in event tap for controlled STDP audits.
 *
 * Event ticks use the network's physical simulation clock: presynaptic arrivals
 * are timestamped when delivered; postsynaptic events use SpikeEvent.tick.
 * Production networks leave the observer unset, so no event objects are allocated.
 */
internal enum class StdpObservedEventKind {
    PRESYNAPTIC_ARRIVAL,
    POSTSYNAPTIC_SPIKE,
}

internal data class StdpObservedEvent(
    val synapseId: String,
    val kind: StdpObservedEventKind,
    val tick: Long,
    val simulationTimeMs: Double,
)

internal interface StdpEventObserver {
    fun observes(synapseId: String): Boolean
    fun onEvent(event: StdpObservedEvent)
}

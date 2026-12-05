package dev.snnsphere.neural

/**
 * Origin of an effective synaptic-weight mutation. Polarity is deliberately separate.
 */
enum class PlasticityMechanism {
    STDP,
    HOMEOSTASIS,
    REWARD_MODULATION,
}

/** Immutable effective-weight reference captured at the beginning of a recording. */
data class SynapticWeightBaselineEntry(
    val synapseId: String,
    val weightNanoAmps: Double,
    val polarity: SynapseType,
)

/** Immutable baseline tied to one stable topology fingerprint. */
data class SynapticWeightBaseline(
    val topologyFingerprint: String,
    val simulationTimeMs: Double,
    val tick: Long,
    val entries: List<SynapticWeightBaselineEntry>,
)

/** One confirmed, non-zero effective-weight mutation. Delta is new minus previous. */
data class SynapticWeightChangeEvent(
    val tick: Long,
    val simulationTimeMs: Double,
    val synapseId: String,
    val previousWeightNanoAmps: Double,
    val newWeightNanoAmps: Double,
    val deltaNanoAmps: Double,
    val mechanism: PlasticityMechanism,
)

/** Compact observation of a transient eligibility trace; it is not a consolidated weight. */
data class EligibilityWindowSnapshot(
    val startTimeMs: Double,
    val endTimeMs: Double,
    val synapseId: String,
    val eligibility: Double,
)

/** Read-only sink. Primitive arguments avoid allocating an event on the mutation hot path. */
internal interface SynapticPlasticityObserver {
    fun onWeightChanged(
        tick: Long,
        simulationTimeMs: Double,
        synapseIndex: Int,
        previousWeightNanoAmps: Double,
        newWeightNanoAmps: Double,
        mechanismOrdinal: Int,
    )
}

/**
 * Bounded primitive event buffer. DTOs are materialized only when snapshot() is requested.
 * Capacity loss is explicit; the caller supplies stable synapse descriptors.
 */
internal class SynapticPlasticityEventBuffer(
    private val capacity: Int,
) : SynapticPlasticityObserver {
    init { require(capacity > 0) }

    private val ticks = LongArray(capacity)
    private val timesMs = DoubleArray(capacity)
    private val synapseIndices = IntArray(capacity)
    private val previousWeights = DoubleArray(capacity)
    private val newWeights = DoubleArray(capacity)
    private val mechanisms = IntArray(capacity)
    private var size = 0
    private var next = 0
    private var dropped = 0L
    private var observed = 0L

    override fun onWeightChanged(
        tick: Long,
        simulationTimeMs: Double,
        synapseIndex: Int,
        previousWeightNanoAmps: Double,
        newWeightNanoAmps: Double,
        mechanismOrdinal: Int,
    ) {
        if (previousWeightNanoAmps == newWeightNanoAmps) return
        observed++
        val slot = next
        if (size == capacity) dropped++ else size++
        ticks[slot] = tick
        timesMs[slot] = simulationTimeMs
        synapseIndices[slot] = synapseIndex
        previousWeights[slot] = previousWeightNanoAmps
        newWeights[slot] = newWeightNanoAmps
        mechanisms[slot] = mechanismOrdinal
        next = (slot + 1) % capacity
    }

    fun observedEvents(): Long = observed
    fun retainedEvents(): Long = size.toLong()
    fun droppedEvents(): Long = dropped

    fun snapshot(synapses: List<Synapse>): List<SynapticWeightChangeEvent> {
        val result = ArrayList<SynapticWeightChangeEvent>(size)
        val first = if (size == capacity) next else 0
        repeat(size) { offset ->
            val slot = (first + offset) % capacity
            val synapse = synapses.getOrNull(synapseIndices[slot]) ?: return@repeat
            val previous = previousWeights[slot]
            val updated = newWeights[slot]
            result += SynapticWeightChangeEvent(
                tick = ticks[slot],
                simulationTimeMs = timesMs[slot],
                synapseId = synapse.id,
                previousWeightNanoAmps = previous,
                newWeightNanoAmps = updated,
                deltaNanoAmps = updated - previous,
                mechanism = PlasticityMechanism.entries[mechanisms[slot]],
            )
        }
        return result
    }
}

/** Reconstructs a synapse's effective magnitude from a baseline and ordered mutations. */
fun reconstructSynapticWeight(
    baseline: SynapticWeightBaseline,
    events: List<SynapticWeightChangeEvent>,
    synapseId: String,
    positionMs: Double,
): Double? {
    require(positionMs.isFinite())
    var weight = baseline.entries.firstOrNull { it.synapseId == synapseId }?.weightNanoAmps
        ?: return null
    events.asSequence()
        .filter { it.synapseId == synapseId && it.simulationTimeMs <= positionMs }
        .forEach { event ->
            // Reject a discontinuous history instead of silently fabricating a state.
            require(event.previousWeightNanoAmps == weight) {
                "Discontinuous plasticity history for synapse '$synapseId'."
            }
            weight = event.newWeightNanoAmps
        }
    return weight
}


/**
 * Lifecycle handle for one recording. Closing detaches the observer; snapshots are immutable.
 * The network owns the single active capture and must be accessed on its simulation thread.
 */
class SynapticPlasticityCapture internal constructor(
    val baseline: SynapticWeightBaseline,
    private val synapses: List<Synapse>,
    private val buffer: SynapticPlasticityEventBuffer,
    private val detach: () -> Unit,
) : AutoCloseable {
    fun snapshotEvents(): List<SynapticWeightChangeEvent> = buffer.snapshot(synapses)
    fun observedEventCount(): Long = buffer.observedEvents()
    fun retainedEventCount(): Long = buffer.retainedEvents()
    fun droppedEventCount(): Long = buffer.droppedEvents()
    override fun close() = detach()
}

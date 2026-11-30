package dev.snnsphere.domain

/** Stable identifiers for the twelve spatial sensory populations. */
enum class SpatialSensoryChannel {
    POSITION_LEFT, POSITION_RIGHT, POSITION_TOP, POSITION_BOTTOM,
    VELOCITY_LEFT, VELOCITY_RIGHT, VELOCITY_UP, VELOCITY_DOWN,
    BOUNDARY_LEFT, BOUNDARY_RIGHT, BOUNDARY_TOP, BOUNDARY_BOTTOM,
}

data class SpatialSensoryEncoding(
    val recruitedNeuronIds: Set<String>,
    val recruitedPerChannel: Map<SpatialSensoryChannel, Int>,
    /** Unquantized normalized signal in [0, 1], retained for diagnostics and analysis. */
    val signalIntensityPerChannel: Map<SpatialSensoryChannel, Double> = emptyMap(),
) {
    val totalRecruited: Int get() = recruitedNeuronIds.size
}

/**
 * Encodes the Sphere's body state into dedicated sensory-neuron populations.
 *
 * Fractional population recruitment is carried across calls (pulse-density/error
 * diffusion coding). This preserves low-amplitude signals that would otherwise be
 * truncated to zero by an integer population readout. Each channel has an independent
 * accumulator, so activity in one modality cannot consume another channel's budget.
 *
 * The encoder reports recruitment without choosing actions or depending on Android/SNN.
 */
class SpatialPerceptionEncoder(
    neuronIds: List<String>,
    private val config: SpatialPerceptionConfig = SpatialPerceptionConfig(),
) {
    private val populations: Map<SpatialSensoryChannel, List<String>>
    private val fractionalRecruitment = SpatialSensoryChannel.entries.associateWith { 0.0 }.toMutableMap()
    private val recruitmentCursor = SpatialSensoryChannel.entries.associateWith { 0 }.toMutableMap()
    val sensoryNeuronIds: Set<String>

    init {
        val required = SpatialSensoryChannel.entries.size * config.neuronsPerChannel
        require(neuronIds.size >= required + 4) {
            "At least $required sensory neurons and four motor neurons are required."
        }
        require(neuronIds.toSet().size == neuronIds.size) { "Neuron IDs must be unique." }
        val sensoryIds = neuronIds.take(required)
        populations = SpatialSensoryChannel.entries.mapIndexed { index, channel ->
            channel to sensoryIds
                .drop(index * config.neuronsPerChannel)
                .take(config.neuronsPerChannel)
        }.toMap()
        sensoryNeuronIds = sensoryIds.toSet()
    }

    /** Returns the sensory neurons recruited for this sample. */
    fun encode(state: MotorState): Set<String> = encodeDetailed(state).recruitedNeuronIds

    /**
     * Returns recruitment plus the original continuous channel intensities.
     * Fractional recruitment is temporally distributed across successive calls.
     */
    fun encodeDetailed(state: MotorState): SpatialSensoryEncoding {
        val signals = signalsFor(state)
        val recruitedCounts = LinkedHashMap<SpatialSensoryChannel, Int>(SpatialSensoryChannel.entries.size)
        val recruitedIds = buildSet {
            SpatialSensoryChannel.entries.forEach { channel ->
                val desired = signals.getValue(channel) * config.neuronsPerChannel
                val accumulated = fractionalRecruitment.getValue(channel) + desired
                val recruited = accumulated.toInt().coerceIn(0, config.neuronsPerChannel)
                fractionalRecruitment[channel] = (accumulated - recruited).coerceIn(0.0, 1.0)
                recruitedCounts[channel] = recruited
                val population = populations.getValue(channel)
                val cursor = recruitmentCursor.getValue(channel)
                repeat(recruited) { offset -> add(population[(cursor + offset) % population.size]) }
                recruitmentCursor[channel] = (cursor + recruited) % population.size
            }
        }
        return SpatialSensoryEncoding(
            recruitedNeuronIds = recruitedIds,
            recruitedPerChannel = recruitedCounts,
            signalIntensityPerChannel = signals,
        )
    }

    /** Clears temporal coding history, e.g. when starting a fresh sensor session. */
    fun reset() {
        fractionalRecruitment.keys.forEach {
            fractionalRecruitment[it] = 0.0
            recruitmentCursor[it] = 0
        }
    }

    private fun signalsFor(state: MotorState): Map<SpatialSensoryChannel, Double> {
        val margin = config.boundaryMarginFraction
        val range = config.boundarySensingRange
        val maxSpeed = config.maximumSpeed
        return mapOf(
            SpatialSensoryChannel.POSITION_LEFT to ((0.5 - state.positionX) * 2.0).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.POSITION_RIGHT to ((state.positionX - 0.5) * 2.0).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.POSITION_TOP to ((0.5 - state.positionY) * 2.0).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.POSITION_BOTTOM to ((state.positionY - 0.5) * 2.0).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.VELOCITY_LEFT to (-state.velocityX / maxSpeed).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.VELOCITY_RIGHT to (state.velocityX / maxSpeed).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.VELOCITY_UP to (-state.velocityY / maxSpeed).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.VELOCITY_DOWN to (state.velocityY / maxSpeed).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.BOUNDARY_LEFT to (1.0 - (state.positionX - margin) / range).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.BOUNDARY_RIGHT to (1.0 - (1.0 - margin - state.positionX) / range).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.BOUNDARY_TOP to (1.0 - (state.positionY - margin) / range).coerceIn(0.0, 1.0),
            SpatialSensoryChannel.BOUNDARY_BOTTOM to (1.0 - (1.0 - margin - state.positionY) / range).coerceIn(0.0, 1.0),
        )
    }
}

/** Calibration shared with the physical habitat's normalized coordinate system. */
data class SpatialPerceptionConfig(
    val neuronsPerChannel: Int = 8,
    val maximumSpeed: Double = 0.42,
    val boundaryMarginFraction: Double = 0.205,
    val boundarySensingRange: Double = 0.25,
) {
    init {
        require(neuronsPerChannel >= 1)
        require(maximumSpeed.isFinite() && maximumSpeed > 0.0)
        require(boundaryMarginFraction.isFinite() && boundaryMarginFraction in 0.0..0.45)
        require(boundarySensingRange.isFinite() && boundarySensingRange > 0.0)
        require(boundaryMarginFraction + boundarySensingRange <= 1.0)
    }
}

package dev.snnsphere.domain

/**
 * Encodes the Sphere's current body state into dedicated sensory-neuron populations.
 *
 * Twelve channels represent horizontal/vertical position, horizontal/vertical velocity,
 * and proximity to each habitat boundary. Each channel uses a small population code:
 * stronger signals recruit more neurons in that channel. The encoder does not choose
 * actions and has no dependency on Android or the neural engine.
 */
enum class SpatialSensoryChannel {
    POSITION_LEFT, POSITION_RIGHT, POSITION_TOP, POSITION_BOTTOM,
    VELOCITY_LEFT, VELOCITY_RIGHT, VELOCITY_UP, VELOCITY_DOWN,
    BOUNDARY_LEFT, BOUNDARY_RIGHT, BOUNDARY_TOP, BOUNDARY_BOTTOM,
}

data class SpatialSensoryEncoding(
    val recruitedNeuronIds: Set<String>,
    val recruitedPerChannel: Map<SpatialSensoryChannel, Int>,
) {
    val totalRecruited: Int get() = recruitedNeuronIds.size
}

class SpatialPerceptionEncoder(
    neuronIds: List<String>,
    private val config: SpatialPerceptionConfig = SpatialPerceptionConfig(),
) {
    private val populations: Map<SpatialSensoryChannel, List<String>>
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

    /**
     * Returns the sensory neurons recruited by the current state.
     * An empty set represents neutral input; each recruited neuron receives the
     * same bounded current from the service's single scheduled sensory event.
     */
    fun encode(state: MotorState): Set<String> = encodeDetailed(state).recruitedNeuronIds

    /** Returns the population recruitment breakdown used for low-rate diagnostics. */
    fun encodeDetailed(state: MotorState): SpatialSensoryEncoding {
        val margin = config.boundaryMarginFraction
        val range = config.boundarySensingRange
        val maxSpeed = config.maximumSpeed
        val signals = mapOf(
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

        val recruitedCounts = LinkedHashMap<SpatialSensoryChannel, Int>(SpatialSensoryChannel.entries.size)
        val recruitedIds = buildSet {
            SpatialSensoryChannel.entries.forEach { channel ->
                val intensity = signals.getValue(channel)
                val recruited = (intensity * config.neuronsPerChannel)
                    .toInt()
                    .coerceIn(0, config.neuronsPerChannel)
                recruitedCounts[channel] = recruited
                populations.getValue(channel).take(recruited).forEach(::add)
            }
        }
        return SpatialSensoryEncoding(recruitedIds, recruitedCounts)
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

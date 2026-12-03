package dev.snnsphere.domain

/**
 * Target-relative state channels presented to the experimental V2 sensorimotor actor.
 * The first four groups align with V2's direction-preserving sensory pathways;
 * velocity groups use the remaining broad sensory allocation as contextual input.
 */
enum class SensorimotorStateChannel {
    TARGET_LEFT, TARGET_RIGHT, TARGET_UP, TARGET_DOWN,
    VELOCITY_LEFT, VELOCITY_RIGHT, VELOCITY_UP, VELOCITY_DOWN,
}

data class SensorimotorStateEncoding(
    val recruitedNeuronIds: Set<String>,
    val intensityPerChannel: Map<SensorimotorStateChannel, Double>,
    val recruitedPerChannel: Map<SensorimotorStateChannel, Int>,
)

/**
 * Encodes target-relative position error and current body velocity using independent
 * pulse-density accumulators. It does not choose actions and has no SNN dependency.
 *
 * V2 routes the first four eight-neuron groups to matched directional pathways.
 * The four velocity groups are deliberately contextual/broad in V2; they provide
 * state information but are not claimed to have dedicated directional projections.
 */
class SensorimotorStateEncoder(
    sensoryNeuronIds: List<String>,
    private val neuronsPerChannel: Int = 8,
    private val maximumSpeed: Double = 0.42,
    private val minimumActiveTargetIntensity: Double = 1.0 / 8.0,
) {
    private val populations: List<List<String>>
    private val accumulators = DoubleArray(SensorimotorStateChannel.entries.size)
    private val cursors = IntArray(SensorimotorStateChannel.entries.size)

    init {
        require(neuronsPerChannel > 0)
        require(sensoryNeuronIds.size >= neuronsPerChannel * SensorimotorStateChannel.entries.size)
        require(sensoryNeuronIds.toSet().size == sensoryNeuronIds.size)
        require(maximumSpeed.isFinite() && maximumSpeed > 0.0)
        require(minimumActiveTargetIntensity.isFinite() && minimumActiveTargetIntensity in 0.0..1.0)
        populations = SensorimotorStateChannel.entries.indices.map { channel ->
            sensoryNeuronIds.subList(channel * neuronsPerChannel, (channel + 1) * neuronsPerChannel)
        }
    }

    fun encode(state: MotorState, target: HabitatPoint): SensorimotorStateEncoding {
        val dx = target.x - state.positionX
        val dy = target.y - state.positionY
        val raw = doubleArrayOf(
            (-dx).coerceAtLeast(0.0) / MAX_TARGET_OFFSET,
            dx.coerceAtLeast(0.0) / MAX_TARGET_OFFSET,
            (-dy).coerceAtLeast(0.0) / MAX_TARGET_OFFSET,
            dy.coerceAtLeast(0.0) / MAX_TARGET_OFFSET,
            (-state.velocityX).coerceAtLeast(0.0) / maximumSpeed,
            state.velocityX.coerceAtLeast(0.0) / maximumSpeed,
            (-state.velocityY).coerceAtLeast(0.0) / maximumSpeed,
            state.velocityY.coerceAtLeast(0.0) / maximumSpeed,
        )
        val intensities = raw.mapIndexed { index, value ->
            val bounded = value.coerceIn(0.0, 1.0)
            if (index < TARGET_CHANNEL_COUNT && bounded > 0.0) {
                maxOf(bounded, minimumActiveTargetIntensity)
            } else {
                bounded
            }
        }

        val recruitedCounts = LinkedHashMap<SensorimotorStateChannel, Int>()
        val recruitedIds = buildSet {
            SensorimotorStateChannel.entries.forEachIndexed { index, channel ->
                val accumulated = accumulators[index] + intensities[index] * neuronsPerChannel
                val count = accumulated.toInt().coerceIn(0, neuronsPerChannel)
                accumulators[index] = (accumulated - count).coerceIn(0.0, 1.0)
                recruitedCounts[channel] = count
                val population = populations[index]
                repeat(count) { offset ->
                    add(population[(cursors[index] + offset) % population.size])
                }
                cursors[index] = (cursors[index] + count) % population.size
            }
        }
        return SensorimotorStateEncoding(
            recruitedNeuronIds = recruitedIds,
            intensityPerChannel = SensorimotorStateChannel.entries
                .mapIndexed { index, channel -> channel to intensities[index] }.toMap(),
            recruitedPerChannel = recruitedCounts,
        )
    }

    fun reset() {
        accumulators.fill(0.0)
        cursors.fill(0)
    }

    private companion object {
        const val TARGET_CHANNEL_COUNT = 4
        const val MAX_TARGET_OFFSET = 1.0 - 2.0 * 0.205
    }
}

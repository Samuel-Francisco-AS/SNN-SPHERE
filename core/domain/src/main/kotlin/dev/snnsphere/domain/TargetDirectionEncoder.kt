package dev.snnsphere.domain

/**
 * Four target-relative sensory channels mapped onto the first four eight-neuron
 * groups of the existing Sphere sensory allocation. This adapter is benchmark-only:
 * it does not alter the production SpatialPerceptionEncoder or population layout.
 */
class TargetDirectionEncoder(
    sensoryNeuronIds: List<String>,
    private val neuronsPerDirection: Int = 8,
    private val minimumActiveIntensity: Double = 0.0,
) {
    private val directionPopulations: List<List<String>>
    private val accumulators = DoubleArray(4)
    private val cursors = IntArray(4)

    init {
        require(neuronsPerDirection > 0)
        require(minimumActiveIntensity.isFinite() && minimumActiveIntensity in 0.0..1.0)
        require(sensoryNeuronIds.size >= neuronsPerDirection * 4)
        require(sensoryNeuronIds.toSet().size == sensoryNeuronIds.size)
        directionPopulations = (0 until 4).map { channel ->
            sensoryNeuronIds.subList(
                channel * neuronsPerDirection,
                (channel + 1) * neuronsPerDirection,
            )
        }
    }

    /** Encodes target offset from the Sphere center; positive X is right, positive Y is down. */
    fun encode(sphere: HabitatPoint, target: HabitatPoint): Set<String> {
        val dx = target.x - sphere.x
        val dy = target.y - sphere.y
        val signals = doubleArrayOf(
            (-dx).coerceAtLeast(0.0),
            dx.coerceAtLeast(0.0),
            (-dy).coerceAtLeast(0.0),
            dy.coerceAtLeast(0.0),
        ).map { offset ->
            val intensity = (offset / MAX_OFFSET).coerceIn(0.0, 1.0)
            if (intensity == 0.0) 0.0 else maxOf(intensity, minimumActiveIntensity)
        }

        return buildSet {
            signals.forEachIndexed { channel, intensity ->
                val accumulated = accumulators[channel] + intensity * neuronsPerDirection
                val count = accumulated.toInt().coerceIn(0, neuronsPerDirection)
                accumulators[channel] = (accumulated - count).coerceIn(0.0, 1.0)
                val population = directionPopulations[channel]
                repeat(count) { offset ->
                    add(population[(cursors[channel] + offset) % population.size])
                }
                cursors[channel] = (cursors[channel] + count) % population.size
            }
        }
    }

    fun reset() {
        accumulators.fill(0.0)
        cursors.fill(0)
    }

    private companion object {
        const val MAX_OFFSET = 1.0 - 2.0 * 0.205
    }
}

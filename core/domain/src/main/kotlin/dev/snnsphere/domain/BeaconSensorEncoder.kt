package dev.snnsphere.domain

/**
 * Encodes only relative bearing to each Beacon. Valence, intensity and reward
 * are intentionally excluded so the agent cannot read the desired answer.
 *
 * Two Beacons × four directional channels × four neurons = 32 sensory neurons.
 * This uses the sensory allocation after the existing eight 8-neuron channels.
 */
class BeaconSensorEncoder(
    sensoryNeuronIds: List<String>,
    private val neuronsPerDirection: Int = 4,
    private val maximumDistance: Double = 0.70,
) {
    private val populations: List<List<String>>
    private val accumulators: DoubleArray
    private val cursors: IntArray

    init {
        require(neuronsPerDirection > 0)
        require(sensoryNeuronIds.size >= neuronsPerDirection * 8) {
            "Beacon encoding requires 32 dedicated sensory neurons."
        }
        require(maximumDistance.isFinite() && maximumDistance > 0.0)
        populations = (0 until 8).map { channel ->
            sensoryNeuronIds.subList(channel * neuronsPerDirection, (channel + 1) * neuronsPerDirection)
        }
        accumulators = DoubleArray(8)
        cursors = IntArray(8)
    }

    fun encode(agent: MotorState, beacons: List<StimulusBeacon>): Set<String> = buildSet {
        beacons.filter { it.isActive }.sortedBy { it.id }.take(2).forEachIndexed { beaconIndex, beacon ->
            val dx = beacon.position.x - agent.positionX
            val dy = beacon.position.y - agent.positionY
            val strengths = doubleArrayOf(
                (-dx).coerceAtLeast(0.0) / maximumDistance,
                dx.coerceAtLeast(0.0) / maximumDistance,
                (-dy).coerceAtLeast(0.0) / maximumDistance,
                dy.coerceAtLeast(0.0) / maximumDistance,
            )
            strengths.forEachIndexed { direction, raw ->
                val channel = beaconIndex * 4 + direction
                val intensity = raw.coerceIn(0.0, 1.0)
                val accumulated = accumulators[channel] + intensity * neuronsPerDirection
                val count = accumulated.toInt().coerceIn(0, neuronsPerDirection)
                accumulators[channel] = (accumulated - count).coerceIn(0.0, 1.0)
                repeat(count) { offset ->
                    add(populations[channel][(cursors[channel] + offset) % neuronsPerDirection])
                }
                cursors[channel] = (cursors[channel] + count) % neuronsPerDirection
            }
        }
    }

    fun reset() {
        accumulators.fill(0.0)
        cursors.fill(0)
    }
}

package dev.snnsphere.domain

import kotlin.math.hypot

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
) {
    private val populations: List<List<String>>
    private val accumulators: DoubleArray
    private val cursors: IntArray

    init {
        require(neuronsPerDirection > 0)
        require(sensoryNeuronIds.size >= neuronsPerDirection * 8) {
            "Beacon encoding requires 32 dedicated sensory neurons."
        }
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
            // Encode bearing, not distance: normalize the vector so directional
            // recruitment does not collapse as the agent approaches the Beacon.
            val distance = hypot(dx, dy)
            val unitX = if (distance > MINIMUM_DISTANCE) dx / distance else 0.0
            val unitY = if (distance > MINIMUM_DISTANCE) dy / distance else 0.0
            val strengths = doubleArrayOf(
                (-unitX).coerceAtLeast(0.0),
                unitX.coerceAtLeast(0.0),
                (-unitY).coerceAtLeast(0.0),
                unitY.coerceAtLeast(0.0),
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

    private companion object {
        const val MINIMUM_DISTANCE = 1e-9
    }

    fun reset() {
        accumulators.fill(0.0)
        cursors.fill(0)
    }
}

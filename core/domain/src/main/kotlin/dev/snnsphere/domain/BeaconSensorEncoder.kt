package dev.snnsphere.domain

import kotlin.math.hypot

/**
 * Encodes Beacon bearing and valence as separate sensory features.
 *
 * Per Beacon: four 3-neuron directional channels plus two positive-valence and
 * two negative-valence context neurons. Both bearing and valence recruitment
 * scale with a smooth distance gradient and Beacon intensity. Valence never
 * maps directly to a motor command.
 *
 * Fractional recruitment is accumulated across calls so the gradient remains
 * continuous in expectation without introducing random sampling.
 */
class BeaconSensorEncoder(sensoryNeuronIds: List<String>) {
    private val directionPopulations: List<List<String>>
    private val valencePopulations: List<List<String>>
    private val directionAccumulators = DoubleArray(DIRECTION_CHANNEL_COUNT)
    private val directionCursors = IntArray(DIRECTION_CHANNEL_COUNT)
    private val valenceAccumulators = DoubleArray(BEACON_COUNT)
    private val valenceCursors = IntArray(BEACON_COUNT)
    private var lastActiveBeaconSignature: List<Pair<String, BeaconValence>> = emptyList()

    init {
        require(sensoryNeuronIds.size >= REQUIRED_NEURON_COUNT) {
            "Beacon encoding requires 32 dedicated sensory neurons."
        }
        require(sensoryNeuronIds.toSet().size == sensoryNeuronIds.size)
        directionPopulations = (0 until DIRECTION_CHANNEL_COUNT).map { channel ->
            val beaconIndex = channel / DIRECTIONS_PER_BEACON
            val direction = channel % DIRECTIONS_PER_BEACON
            val start = beaconIndex * NEURONS_PER_BEACON + direction * NEURONS_PER_DIRECTION
            sensoryNeuronIds.subList(start, start + NEURONS_PER_DIRECTION)
        }
        valencePopulations = (0 until BEACON_COUNT).map { beaconIndex ->
            val start = beaconIndex * NEURONS_PER_BEACON + DIRECTIONS_PER_BEACON * NEURONS_PER_DIRECTION
            sensoryNeuronIds.subList(start, start + VALENCE_NEURON_COUNT)
        }
    }

    fun encode(agent: MotorState, beacons: List<StimulusBeacon>): Set<String> {
        val activeBeacons = beacons.filter { it.isActive }.sortedBy { it.id }.take(BEACON_COUNT)
        val signature = activeBeacons.map { it.id to it.valence }
        if (signature != lastActiveBeaconSignature) {
            resetAccumulators()
            lastActiveBeaconSignature = signature
        }
        return buildSet {
            activeBeacons.forEachIndexed { beaconIndex, beacon ->
                val dx = beacon.position.x - agent.positionX
                val dy = beacon.position.y - agent.positionY
                val distance = hypot(dx, dy)
                val unitX = if (distance > MINIMUM_DISTANCE) dx / distance else 0.0
                val unitY = if (distance > MINIMUM_DISTANCE) dy / distance else 0.0
                val gain = proximityGain(distance, beacon.influenceRadius) * beacon.intensity
                val strengths = doubleArrayOf(
                    (-unitX).coerceAtLeast(0.0),
                    unitX.coerceAtLeast(0.0),
                    (-unitY).coerceAtLeast(0.0),
                    unitY.coerceAtLeast(0.0),
                )

                strengths.forEachIndexed { direction, bearing ->
                    val channel = beaconIndex * DIRECTIONS_PER_BEACON + direction
                    val count = accumulate(
                        accumulator = directionAccumulators,
                        cursor = directionCursors,
                        channel = channel,
                        amount = bearing * gain * NEURONS_PER_DIRECTION,
                        capacity = NEURONS_PER_DIRECTION,
                    )
                    repeat(count) { offset ->
                        add(directionPopulations[channel][(directionCursors[channel] - count + offset + NEURONS_PER_DIRECTION) % NEURONS_PER_DIRECTION])
                    }
                }

                val valenceCount = accumulate(
                    accumulator = valenceAccumulators,
                    cursor = valenceCursors,
                    channel = beaconIndex,
                    amount = gain * VALENCE_NEURONS_PER_SIGN,
                    capacity = VALENCE_NEURONS_PER_SIGN,
                )
                val valenceNeurons = valencePopulations[beaconIndex]
                val selected = when (beacon.valence) {
                    BeaconValence.POSITIVE -> valenceNeurons.take(VALENCE_NEURONS_PER_SIGN)
                    BeaconValence.NEGATIVE -> valenceNeurons.drop(VALENCE_NEURONS_PER_SIGN)
                }
                repeat(valenceCount) { offset ->
                    add(selected[(valenceCursors[beaconIndex] - valenceCount + offset + VALENCE_NEURONS_PER_SIGN) % VALENCE_NEURONS_PER_SIGN])
                }
            }
        }
    }

    fun reset() {
        resetAccumulators()
        lastActiveBeaconSignature = emptyList()
    }

    private fun resetAccumulators() {
        directionAccumulators.fill(0.0)
        directionCursors.fill(0)
        valenceAccumulators.fill(0.0)
        valenceCursors.fill(0)
    }

    private fun accumulate(
        accumulator: DoubleArray,
        cursor: IntArray,
        channel: Int,
        amount: Double,
        capacity: Int,
    ): Int {
        val total = accumulator[channel] + amount.coerceIn(0.0, capacity.toDouble())
        val count = total.toInt().coerceIn(0, capacity)
        accumulator[channel] = (total - count).coerceIn(0.0, 1.0)
        cursor[channel] = (cursor[channel] + count) % capacity
        return count
    }

    private fun proximityGain(distance: Double, influenceRadius: Double): Double {
        if (distance >= influenceRadius) return 0.0
        val proximity = (1.0 - distance / influenceRadius).coerceIn(0.0, 1.0)
        // Cubic smoothstep: zero slope at the edge and at the Beacon center.
        return proximity * proximity * (3.0 - 2.0 * proximity)
    }

    private companion object {
        const val BEACON_COUNT = 2
        const val DIRECTIONS_PER_BEACON = 4
        const val NEURONS_PER_DIRECTION = 3
        const val VALENCE_NEURON_COUNT = 4
        const val VALENCE_NEURONS_PER_SIGN = 2
        const val NEURONS_PER_BEACON = DIRECTIONS_PER_BEACON * NEURONS_PER_DIRECTION + VALENCE_NEURON_COUNT
        const val DIRECTION_CHANNEL_COUNT = BEACON_COUNT * DIRECTIONS_PER_BEACON
        const val REQUIRED_NEURON_COUNT = BEACON_COUNT * NEURONS_PER_BEACON
        const val MINIMUM_DISTANCE = 1e-9
    }
}

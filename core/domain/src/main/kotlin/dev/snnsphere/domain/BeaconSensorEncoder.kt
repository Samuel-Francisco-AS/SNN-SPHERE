package dev.snnsphere.domain

import kotlin.math.hypot

/**
 * Encodes Beacon bearing and valence as separate sensory features.
 *
 * Per Beacon: four 3-neuron directional channels plus two positive-valence and
 * two negative-valence context neurons. Valence never maps directly to a motor
 * command; its context channel is routed broadly through the associative circuit.
 */
class BeaconSensorEncoder(sensoryNeuronIds: List<String>) {
    private val directionPopulations: List<List<String>>
    private val valencePopulations: List<List<String>>
    private val accumulators = DoubleArray(DIRECTION_CHANNEL_COUNT)
    private val cursors = IntArray(DIRECTION_CHANNEL_COUNT)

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

    fun encode(agent: MotorState, beacons: List<StimulusBeacon>): Set<String> = buildSet {
        beacons.filter { it.isActive }.sortedBy { it.id }.take(BEACON_COUNT)
            .forEachIndexed { beaconIndex, beacon ->
                val dx = beacon.position.x - agent.positionX
                val dy = beacon.position.y - agent.positionY
                // Normalize the vector: bearing recruitment must not collapse as
                // distance decreases. Proximity is represented separately by the Critic.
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
                    val channel = beaconIndex * DIRECTIONS_PER_BEACON + direction
                    val accumulated = accumulators[channel] + raw.coerceIn(0.0, 1.0) * NEURONS_PER_DIRECTION
                    val count = accumulated.toInt().coerceIn(0, NEURONS_PER_DIRECTION)
                    accumulators[channel] = (accumulated - count).coerceIn(0.0, 1.0)
                    repeat(count) { offset ->
                        add(directionPopulations[channel][(cursors[channel] + offset) % NEURONS_PER_DIRECTION])
                    }
                    cursors[channel] = (cursors[channel] + count) % NEURONS_PER_DIRECTION
                }

                // Two disjoint context neurons identify positive vs negative valence.
                // This is sensory context, not a prescribed motor response.
                val valenceNeurons = valencePopulations[beaconIndex]
                when (beacon.valence) {
                    BeaconValence.POSITIVE -> addAll(valenceNeurons.take(VALENCE_NEURONS_PER_SIGN))
                    BeaconValence.NEGATIVE -> addAll(valenceNeurons.drop(VALENCE_NEURONS_PER_SIGN))
                }
            }
    }

    fun reset() {
        accumulators.fill(0.0)
        cursors.fill(0)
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

package dev.snnsphere.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/** Thread-safe owner of the small, user-controlled Beacon experiment. */
class BeaconExperimentController(
    private val maximumBeacons: Int = 2,
) {
    private val sequence = AtomicLong(0L)
    private companion object { const val MOTOR_BOUNDARY_MARGIN = 0.205 }
    private val mutableBeacons = MutableStateFlow<List<StimulusBeacon>>(emptyList())
    val beacons: StateFlow<List<StimulusBeacon>> = mutableBeacons.asStateFlow()

    init {
        require(maximumBeacons > 0)
    }

    @Synchronized
    fun create(position: HabitatPoint, valence: BeaconValence, intensity: Double): StimulusBeacon {
        require(mutableBeacons.value.size < maximumBeacons) {
            "No máximo $maximumBeacons Beacons podem ficar ativos no habitat."
        }
        val beacon = StimulusBeacon(
            id = "beacon-${sequence.incrementAndGet()}",
            position = constrainToReachableArea(position),
            valence = valence,
            intensity = intensity,
        )
        mutableBeacons.value = mutableBeacons.value + beacon
        return beacon
    }

    @Synchronized
    fun update(beacon: StimulusBeacon) {
        require(mutableBeacons.value.any { it.id == beacon.id }) { "Beacon não encontrado." }
        mutableBeacons.value = mutableBeacons.value.map {
            if (it.id == beacon.id) beacon.copy(position = constrainToReachableArea(beacon.position)) else it
        }
    }

    private fun constrainToReachableArea(point: HabitatPoint) = point.copy(
        x = point.x.coerceIn(MOTOR_BOUNDARY_MARGIN, 1.0 - MOTOR_BOUNDARY_MARGIN),
        y = point.y.coerceIn(MOTOR_BOUNDARY_MARGIN, 1.0 - MOTOR_BOUNDARY_MARGIN),
    )

    /**
     * Positive contact is a one-shot outcome and consumes that Beacon.
     * Negative contact leaves the Beacon available for later, deduplicated encounters.
     *
     * @return IDs of positive Beacons actually consumed.
     */
    @Synchronized
    fun consumePositiveContacts(interactions: List<BeaconInteraction>): List<String> {
        val positiveIds = interactions.asSequence()
            .filter { it.valence == BeaconValence.POSITIVE }
            .map { it.beaconId }
            .toSet()
        if (positiveIds.isEmpty()) return emptyList()

        val consumed = mutableBeacons.value.filter {
            it.id in positiveIds && it.isActive && it.valence == BeaconValence.POSITIVE
        }.map { it.id }
        if (consumed.isNotEmpty()) {
            val consumedIds = consumed.toSet()
            mutableBeacons.value = mutableBeacons.value.filterNot { it.id in consumedIds }
        }
        return consumed
    }

    @Synchronized
    fun remove(id: String) {
        mutableBeacons.value = mutableBeacons.value.filterNot { it.id == id }
    }
}

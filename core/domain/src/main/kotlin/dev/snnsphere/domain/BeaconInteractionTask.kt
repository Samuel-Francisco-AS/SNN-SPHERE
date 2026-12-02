package dev.snnsphere.domain

import kotlin.math.hypot

data class BeaconInteraction(
    val beaconId: String,
    val valence: BeaconValence,
    val reward: Double,
    val distance: Double,
    /** Actual Sphere position when the interaction began. */
    val position: HabitatPoint,
    /** Simulation clock at the interaction boundary, in milliseconds. */
    val simulationTimeMs: Double,
) {
    init {
        require(reward.isFinite() && reward in -1.0..1.0)
        require(distance.isFinite() && distance >= 0.0)
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
    }
}

/** Emits one reward on entry; remaining inside a Beacon cannot farm repeated reward. */
class BeaconInteractionTask {
    private val occupiedBeaconIds = mutableSetOf<String>()

    @Synchronized
    fun observe(
        position: HabitatPoint,
        beacons: List<StimulusBeacon>,
        simulationTimeMs: Double = 0.0,
    ): List<BeaconInteraction> {
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        val activeIds = beacons.filter { it.isActive }.mapTo(mutableSetOf()) { it.id }
        occupiedBeaconIds.retainAll(activeIds)
        val events = mutableListOf<BeaconInteraction>()
        beacons.filter { it.isActive }.forEach { beacon ->
            val distance = hypot(position.x - beacon.position.x, position.y - beacon.position.y)
            val inside = distance <= beacon.interactionRadius
            if (inside && occupiedBeaconIds.add(beacon.id)) {
                val sign = if (beacon.valence == BeaconValence.POSITIVE) 1.0 else -1.0
                events += BeaconInteraction(
                    beaconId = beacon.id,
                    valence = beacon.valence,
                    reward = sign * beacon.intensity,
                    distance = distance,
                    position = position,
                    simulationTimeMs = simulationTimeMs,
                )
            } else if (!inside) {
                occupiedBeaconIds.remove(beacon.id)
            }
        }
        return events
    }

    @Synchronized
    fun reset() = occupiedBeaconIds.clear()
}

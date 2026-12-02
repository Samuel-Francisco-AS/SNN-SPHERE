package dev.snnsphere.domain

import kotlin.math.hypot

data class BeaconInteraction(
    val beaconId: String,
    val valence: BeaconValence,
    val reward: Double,
    /** Distance from the Sphere center to the Beacon center. */
    val distance: Double,
    /** Distance from the approximate Sphere body surface to the Beacon center. */
    val surfaceDistance: Double,
    val bodyRadius: Double,
    val beaconIntensity: Double = kotlin.math.abs(reward),
    val interactionRadius: Double = 0.055,
    /** Actual Sphere center position when contact began. */
    val position: HabitatPoint,
    /** Simulation clock at the contact boundary, in milliseconds. */
    val simulationTimeMs: Double,
) {
    init {
        require(reward.isFinite() && reward in -1.0..1.0)
        require(distance.isFinite() && distance >= 0.0)
        require(surfaceDistance.isFinite() && surfaceDistance >= 0.0)
        require(bodyRadius.isFinite() && bodyRadius >= 0.0)
        require(beaconIntensity.isFinite() && beaconIntensity in 0.0..1.0)
        require(interactionRadius.isFinite() && interactionRadius >= 0.0)
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
    }
}

enum class BeaconContactExitReason { LEFT_CONTACT, BEACON_UNAVAILABLE }

data class BeaconContactExit(
    val beaconId: String,
    val reason: BeaconContactExitReason,
    val distance: Double?,
    val surfaceDistance: Double?,
    val minimumCenterDistance: Double? = distance,
    val minimumSurfaceDistance: Double? = surfaceDistance,
    val position: HabitatPoint,
    val simulationTimeMs: Double,
)

data class BeaconInteractionObservation(
    val entries: List<BeaconInteraction>,
    val exits: List<BeaconContactExit>,
)

/**
 * Emits one event on body contact; continuous occupancy cannot farm reward.
 *
 * The current visual body is approximated by a circle in normalized habitat
 * coordinates. The radius is deliberately configurable so device calibration
 * can replace the approximation without changing the interaction contract.
 */
class BeaconInteractionTask(
    private val sphereBodyRadius: Double = DEFAULT_SPHERE_BODY_RADIUS,
) {
    private val occupiedBeaconIds = mutableSetOf<String>()
    private val minimumCenterDistanceByBeaconId = mutableMapOf<String, Double>()

    init {
        require(sphereBodyRadius.isFinite() && sphereBodyRadius in 0.0..0.5)
    }

    @Synchronized
    fun observe(
        position: HabitatPoint,
        beacons: List<StimulusBeacon>,
        simulationTimeMs: Double = 0.0,
    ): List<BeaconInteraction> =
        observeTransitions(position, beacons, simulationTimeMs).entries

    @Synchronized
    fun observeTransitions(
        position: HabitatPoint,
        beacons: List<StimulusBeacon>,
        simulationTimeMs: Double = 0.0,
    ): BeaconInteractionObservation {
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        val beaconsById = beacons.associateBy { it.id }
        val activeById = beacons.filter { it.isActive }.associateBy { it.id }
        val exits = mutableListOf<BeaconContactExit>()

        occupiedBeaconIds.toList().forEach { occupiedId ->
            val beacon = activeById[occupiedId]
            val allState = beaconsById[occupiedId]
            val centerDistance = allState?.let {
                hypot(position.x - it.position.x, position.y - it.position.y)
            }
            val surfaceDistance = centerDistance?.let { (it - sphereBodyRadius).coerceAtLeast(0.0) }
            val stillInside = beacon != null &&
                surfaceDistance != null &&
                surfaceDistance <= beacon.interactionRadius

            if (stillInside && centerDistance != null) {
                minimumCenterDistanceByBeaconId[occupiedId] = minOf(
                    minimumCenterDistanceByBeaconId[occupiedId] ?: centerDistance,
                    centerDistance,
                )
            }

            if (!stillInside) {
                val minimumCenterDistance = minimumCenterDistanceByBeaconId.remove(occupiedId)
                    ?: centerDistance
                val minimumSurfaceDistance = minimumCenterDistance?.let {
                    (it - sphereBodyRadius).coerceAtLeast(0.0)
                }
                exits += BeaconContactExit(
                    beaconId = occupiedId,
                    reason = if (beacon == null) {
                        BeaconContactExitReason.BEACON_UNAVAILABLE
                    } else {
                        BeaconContactExitReason.LEFT_CONTACT
                    },
                    distance = centerDistance,
                    surfaceDistance = surfaceDistance,
                    minimumCenterDistance = minimumCenterDistance,
                    minimumSurfaceDistance = minimumSurfaceDistance,
                    position = position,
                    simulationTimeMs = simulationTimeMs,
                )
                occupiedBeaconIds.remove(occupiedId)
            }
        }

        val entries = mutableListOf<BeaconInteraction>()
        activeById.values.forEach { beacon ->
            val distance = hypot(position.x - beacon.position.x, position.y - beacon.position.y)
            val surfaceDistance = (distance - sphereBodyRadius).coerceAtLeast(0.0)
            val inside = surfaceDistance <= beacon.interactionRadius
            if (inside && occupiedBeaconIds.add(beacon.id)) {
                val sign = if (beacon.valence == BeaconValence.POSITIVE) 1.0 else -1.0
                minimumCenterDistanceByBeaconId[beacon.id] = distance
                entries += BeaconInteraction(
                    beaconId = beacon.id,
                    valence = beacon.valence,
                    reward = sign * beacon.intensity,
                    distance = distance,
                    surfaceDistance = surfaceDistance,
                    bodyRadius = sphereBodyRadius,
                    beaconIntensity = beacon.intensity,
                    interactionRadius = beacon.interactionRadius,
                    position = position,
                    simulationTimeMs = simulationTimeMs,
                )
            }
        }
        return BeaconInteractionObservation(entries = entries, exits = exits)
    }

    @Synchronized
    fun reset() {
        occupiedBeaconIds.clear()
        minimumCenterDistanceByBeaconId.clear()
    }

    companion object {
        /** Approximation from the current rendered Sphere footprint in normalized habitat coordinates. */
        const val DEFAULT_SPHERE_BODY_RADIUS = 0.17
    }
}

package dev.snnsphere.domain

/** Reward polarity is deliberately not part of the sensory encoding. */
enum class BeaconValence { POSITIVE, NEGATIVE }

data class StimulusBeacon(
    val id: String,
    val position: HabitatPoint,
    val valence: BeaconValence,
    /** Reward magnitude, normalized to [0, 1]. */
    val intensity: Double = 0.5,
    /** Clearance from the Sphere body surface required for contact, in normalized habitat coordinates. */
    val interactionRadius: Double = 0.055,
    /** Outer radius of the continuous sensory influence gradient, in normalized habitat coordinates. */
    val influenceRadius: Double = 0.84,
    val isActive: Boolean = true,
) {
    init {
        require(id.isNotBlank())
        require(position.x in 0.0..1.0 && position.y in 0.0..1.0)
        require(intensity.isFinite() && intensity in 0.0..1.0)
        require(interactionRadius.isFinite() && interactionRadius in 0.005..0.25)
        require(influenceRadius.isFinite() && influenceRadius >= interactionRadius && influenceRadius <= 1.5)
    }
}

package dev.snnsphere.domain

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * A single consequence-bearing contact experienced by the Sphere.
 *
 * Sequence numbers are unique and strictly increasing within a session. The
 * simulation clock is session-local; experiences from different sessions are
 * deliberately not mixed until persistence/restoration semantics are designed.
 */
data class SpatialExperience(
    val sessionId: String,
    val sequence: Long,
    val beaconId: String,
    val valence: BeaconValence,
    val reward: Double,
    val position: HabitatPoint,
    val simulationTimeMs: Double,
) {
    init {
        require(sessionId.isNotBlank())
        require(sequence > 0L)
        require(beaconId.isNotBlank())
        require(reward.isFinite() && reward in -1.0..1.0)
        require(
            (valence == BeaconValence.POSITIVE && reward >= 0.0) ||
                (valence == BeaconValence.NEGATIVE && reward <= 0.0)
        ) { "Reward sign must agree with experience valence; zero-magnitude contact is valid." }
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
    }
}

/**
 * First-pass, auditable spatial memory.
 *
 * Events remain in an append-only in-memory ledger. Queries use a continuous
 * Gaussian spatial kernel and exponential temporal half-life; these are
 * deliberately simple, inspectable hypotheses, not calibrated biological
 * parameters. Positive and negative evidence are retained separately.
 *
 * This class does not select motor actions, persist across sessions, infer
 * experience from Beacon visibility, or alter the SNN.
 */
class SpatialExperienceMemory(
    private val config: SpatialExperienceMemoryConfig = SpatialExperienceMemoryConfig(),
) {
    private val events = mutableListOf<SpatialExperience>()
    private val eventKeys = mutableSetOf<Pair<String, Long>>()
    private val lastSequenceBySession = mutableMapOf<String, Long>()
    private val lastTimeBySession = mutableMapOf<String, Double>()

    @Synchronized
    fun record(experience: SpatialExperience): Boolean {
        val key = experience.sessionId to experience.sequence
        if (key in eventKeys) return false

        val previousSequence = lastSequenceBySession[experience.sessionId]
        require(previousSequence == null || experience.sequence > previousSequence) {
            "Experience sequence must increase within a session."
        }
        val previousTime = lastTimeBySession[experience.sessionId]
        require(previousTime == null || experience.simulationTimeMs >= previousTime) {
            "Experience simulation time cannot move backwards within a session."
        }

        events += experience
        eventKeys += key
        lastSequenceBySession[experience.sessionId] = experience.sequence
        lastTimeBySession[experience.sessionId] = experience.simulationTimeMs
        return true
    }

    /** Returns an immutable snapshot of the complete event history for one session. */
    @Synchronized
    fun history(sessionId: String): List<SpatialExperience> =
        events.filter { it.sessionId == sessionId }.toList()

    /**
     * Evaluates contextual evidence at an arbitrary habitat position and time.
     * Nearby events contribute continuously; older events lose influence but
     * remain available in [history].
     */
    @Synchronized
    fun evaluate(
        sessionId: String,
        position: HabitatPoint,
        simulationTimeMs: Double,
    ): SpatialMemoryEstimate {
        require(sessionId.isNotBlank())
        require(simulationTimeMs.isFinite() && simulationTimeMs >= 0.0)
        val relevant = events.filter { it.sessionId == sessionId }
        require(relevant.all { it.simulationTimeMs <= simulationTimeMs }) {
            "Query time cannot precede an experience in the same session."
        }

        var positive = 0.0
        var negative = 0.0
        var positiveCount = 0
        var negativeCount = 0

        relevant.forEach { event ->
            val dx = position.x - event.position.x
            val dy = position.y - event.position.y
            val normalizedDistanceSquared =
                (dx * dx + dy * dy) / config.spatialSigma.pow(2.0)
            val spatialWeight = exp(-0.5 * normalizedDistanceSquared)
            val ageMs = simulationTimeMs - event.simulationTimeMs
            val temporalWeight = exp(-ln(2.0) * ageMs / config.temporalHalfLifeMs)
            val evidence = spatialWeight * temporalWeight * kotlin.math.abs(event.reward)

            if (event.valence == BeaconValence.POSITIVE) {
                positive += evidence
                positiveCount++
            } else {
                negative += evidence
                negativeCount++
            }
        }

        val total = positive + negative
        // Preserve evidence strength: a distant trace with almost no support must not
        // produce the same saturated preference as a strongly experienced location.
        val preference = (positive - negative) / (1.0 + total)
        return SpatialMemoryEstimate(
            positiveEvidence = positive,
            negativeEvidence = negative,
            preference = preference.coerceIn(-1.0, 1.0),
            positiveExperienceCount = positiveCount,
            negativeExperienceCount = negativeCount,
        )
    }

    @Synchronized
    fun clear() {
        events.clear()
        eventKeys.clear()
        lastSequenceBySession.clear()
        lastTimeBySession.clear()
    }
}

data class SpatialExperienceMemoryConfig(
    /** Gaussian spatial scale in normalized habitat coordinates; provisional, not calibrated. */
    val spatialSigma: Double = 0.18,
    /** Temporal half-life in simulation milliseconds; provisional, not calibrated. */
    val temporalHalfLifeMs: Double = 300_000.0,
) {
    init {
        require(spatialSigma.isFinite() && spatialSigma > 0.0)
        require(temporalHalfLifeMs.isFinite() && temporalHalfLifeMs > 0.0)
    }
}

/** Current influence is separate from the event ledger and its raw counts. */
data class SpatialMemoryEstimate(
    val positiveEvidence: Double,
    val negativeEvidence: Double,
    /** Signed normalized tendency in [-1, 1]; zero means balanced or no evidence. */
    val preference: Double,
    val positiveExperienceCount: Int,
    val negativeExperienceCount: Int,
) {
    val totalEvidence: Double get() = positiveEvidence + negativeEvidence
    val hasExperience: Boolean get() = positiveExperienceCount + negativeExperienceCount > 0
}

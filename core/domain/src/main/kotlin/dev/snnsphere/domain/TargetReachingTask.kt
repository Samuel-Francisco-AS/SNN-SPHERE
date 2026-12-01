package dev.snnsphere.domain

import kotlin.math.hypot

/** Normalized point in the habitat coordinate system. */
data class HabitatPoint(val x: Double, val y: Double) {
    init {
        require(x.isFinite() && x in 0.0..1.0)
        require(y.isFinite() && y in 0.0..1.0)
    }
}

/** Outcome of one environment transition. Reward is evaluative and never a neural current. */
data class TargetReachingStep(
    val step: Int,
    val distance: Double,
    val progressReward: Double,
    val terminalReward: Double,
    val reachedTarget: Boolean,
    val timedOut: Boolean,
) {
    val reward: Double get() = (progressReward + terminalReward).coerceIn(-1.0, 1.0)
    val isTerminal: Boolean get() = reachedTarget || timedOut
}

/**
 * Deterministic, headless target-reaching task used by controlled neural experiments.
 *
 * The environment does not choose actions or inspect neural activity. The caller
 * advances SphereMotor, then submits the resulting body position here. Reward is
 * derived only from change in Euclidean distance and terminal task outcome.
 */
class TargetReachingTask(
    private val config: TargetReachingTaskConfig = TargetReachingTaskConfig(),
) {
    private var target: HabitatPoint? = null
    private var previousDistance: Double? = null
    private var stepCount: Int = 0
    private var terminal: Boolean = false

    fun reset(start: HabitatPoint, target: HabitatPoint) {
        require(start.x in config.boundaryMargin..(1.0 - config.boundaryMargin))
        require(start.y in config.boundaryMargin..(1.0 - config.boundaryMargin))
        require(target.x in config.boundaryMargin..(1.0 - config.boundaryMargin))
        require(target.y in config.boundaryMargin..(1.0 - config.boundaryMargin))
        require(distance(start, target) > config.targetRadius) {
            "Start must be outside the target region."
        }
        this.target = target
        previousDistance = distance(start, target)
        stepCount = 0
        terminal = false
    }

    /** Evaluate the actual post-action body position and return an outcome-derived reward. */
    fun observe(position: HabitatPoint): TargetReachingStep {
        check(!terminal) { "A terminal episode must be reset before another observation." }
        val activeTarget = checkNotNull(target) { "Call reset() before observing an episode." }
        require(position.x in config.boundaryMargin..(1.0 - config.boundaryMargin))
        require(position.y in config.boundaryMargin..(1.0 - config.boundaryMargin))

        stepCount += 1
        val currentDistance = distance(position, activeTarget)
        val progress = ((checkNotNull(previousDistance) - currentDistance) *
            config.progressRewardScale / MAX_NORMALIZED_DISTANCE).coerceIn(-1.0, 1.0)
        val reached = currentDistance <= config.targetRadius
        val timedOut = !reached && stepCount >= config.maximumSteps
        val terminalReward = when {
            reached -> config.successReward
            timedOut -> config.timeoutPenalty
            else -> 0.0
        }
        terminal = reached || timedOut
        previousDistance = currentDistance
        return TargetReachingStep(
            step = stepCount,
            distance = currentDistance,
            progressReward = progress,
            terminalReward = terminalReward,
            reachedTarget = reached,
            timedOut = timedOut,
        )
    }

    private fun distance(a: HabitatPoint, b: HabitatPoint): Double = hypot(a.x - b.x, a.y - b.y)

    private companion object {
        const val MAX_NORMALIZED_DISTANCE = 2.0 * 0.7071067811865476
    }
}

data class TargetReachingTaskConfig(
    val targetRadius: Double = 0.04,
    val maximumSteps: Int = 1_000,
    val progressRewardScale: Double = 2.0,
    val successReward: Double = 1.0,
    val timeoutPenalty: Double = -0.25,
    val boundaryMargin: Double = 0.205,
) {
    init {
        require(targetRadius.isFinite() && targetRadius > 0.0 && targetRadius < 0.5)
        require(maximumSteps > 0)
        require(progressRewardScale.isFinite() && progressRewardScale >= 0.0)
        require(successReward.isFinite() && successReward in 0.0..1.0)
        require(timeoutPenalty.isFinite() && timeoutPenalty in -1.0..0.0)
        require(boundaryMargin.isFinite() && boundaryMargin in 0.0..0.45)
        require(targetRadius < (1.0 - 2.0 * boundaryMargin))
    }
}

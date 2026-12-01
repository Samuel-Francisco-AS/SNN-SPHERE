package dev.snnsphere.domain

import kotlin.math.tanh

/** The four discrete actions competing for the next motor-control interval. */
enum class MotorAction(val horizontal: Double, val vertical: Double) {
    LEFT(-1.0, 0.0),
    RIGHT(1.0, 0.0),
    UP(0.0, -1.0),
    DOWN(0.0, 1.0),
}

data class CompetitiveMotorPolicyOutput(
    val command: MotorCommand,
    val selectedAction: MotorAction?,
    /** Centered population evidence after velocity-conditioned competition, in Hz. */
    val actionScoresHz: Map<MotorAction, Double>,
    val populationActivity: MotorPopulationActivity,
)

/**
 * Converts spiking motor-population activity into one discrete winning action.
 *
 * Unlike the legacy opponent-difference decoder, only one action can win per update.
 * Common-mode activity is removed before competition, a minimum evidence/margin is
 * required, and body velocity suppresses actions that would continue existing motion.
 * This is an explicit policy/readout scaffold, not learned behavior.
 */
class CompetitiveMotorDecoder(
    motorNeurons: MotorNeuronPopulations,
    private val config: CompetitiveMotorDecoderConfig = CompetitiveMotorDecoderConfig(),
) {
    private val rateDecoder = NeuralMotorDecoder(
        motorNeurons = motorNeurons,
        config = NeuralMotorDecoderConfig(
            smoothingTimeConstantSeconds = config.smoothingTimeConstantSeconds,
            outputGain = 0.01,
            collectPopulationActivity = true,
        ),
    )

    val lastActivity: MotorPopulationActivity
        get() = rateDecoder.lastActivity

    fun update(
        spikingNeuronIds: Iterable<String>,
        elapsedSimulationSeconds: Double,
        bodyVelocityX: Double,
        bodyVelocityY: Double,
    ): CompetitiveMotorPolicyOutput {
        require(bodyVelocityX.isFinite() && bodyVelocityY.isFinite())
        rateDecoder.update(spikingNeuronIds, elapsedSimulationSeconds)
        val activity = rateDecoder.lastActivity
        val rates = mapOf(
            MotorAction.LEFT to activity.leftRateHz,
            MotorAction.RIGHT to activity.rightRateHz,
            MotorAction.UP to activity.upRateHz,
            MotorAction.DOWN to activity.downRateHz,
        )
        val meanRate = rates.values.average()
        val velocityProjection = mapOf(
            MotorAction.LEFT to -bodyVelocityX,
            MotorAction.RIGHT to bodyVelocityX,
            MotorAction.UP to -bodyVelocityY,
            MotorAction.DOWN to bodyVelocityY,
        )
        val scores = MotorAction.entries.associateWith { action ->
            rates.getValue(action) - meanRate -
                velocityProjection.getValue(action).coerceAtLeast(0.0) *
                config.velocityInhibitionHzPerUnitSpeed
        }
        val ranked = scores.entries.sortedByDescending { it.value }
        val winner = ranked.first()
        val runnerUpScore = ranked.getOrNull(1)?.value ?: Double.NEGATIVE_INFINITY
        val advantage = winner.value - runnerUpScore
        val action = if (
            winner.value >= config.minimumEvidenceHz &&
            advantage >= config.minimumAdvantageHz
        ) winner.key else null

        val command = if (action == null) {
            MotorCommand.NEUTRAL
        } else {
            val magnitude = tanh(
                ((winner.value - runnerUpScore - config.minimumAdvantageHz) *
                    config.commandGainPerHz).coerceAtLeast(0.0),
            )
            MotorCommand(action.horizontal * magnitude, action.vertical * magnitude)
        }
        return CompetitiveMotorPolicyOutput(command, action, scores, activity)
    }

    fun reset() = rateDecoder.reset()
}

data class CompetitiveMotorDecoderConfig(
    val smoothingTimeConstantSeconds: Double = 0.05,
    val minimumEvidenceHz: Double = 0.5,
    val minimumAdvantageHz: Double = 1.0,
    val velocityInhibitionHzPerUnitSpeed: Double = 30.0,
    val commandGainPerHz: Double = 0.025,
) {
    init {
        require(smoothingTimeConstantSeconds.isFinite() && smoothingTimeConstantSeconds > 0.0)
        require(minimumEvidenceHz.isFinite() && minimumEvidenceHz >= 0.0)
        require(minimumAdvantageHz.isFinite() && minimumAdvantageHz >= 0.0)
        require(velocityInhibitionHzPerUnitSpeed.isFinite() && velocityInhibitionHzPerUnitSpeed >= 0.0)
        require(commandGainPerHz.isFinite() && commandGainPerHz > 0.0)
    }
}

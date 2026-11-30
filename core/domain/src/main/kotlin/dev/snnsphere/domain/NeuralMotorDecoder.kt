package dev.snnsphere.domain

import kotlin.math.exp
import kotlin.math.tanh

data class MotorPopulationActivity(
    val leftSpikeCount: Int,
    val rightSpikeCount: Int,
    val upSpikeCount: Int,
    val downSpikeCount: Int,
    val leftRateHz: Double,
    val rightRateHz: Double,
    val upRateHz: Double,
    val downRateHz: Double,
)

/**
 * Decodes population firing-rate differences into a continuous 2D motor command.
 *
 * Neurons are assigned round-robin to four opponent populations: left, right, up and
 * down. Rates are normalized by each population size and smoothed in simulation time,
 * so short spike bursts do not produce abrupt actuator changes.
 */
class NeuralMotorDecoder(
    neuronIds: List<String>,
    private val config: NeuralMotorDecoderConfig = NeuralMotorDecoderConfig(),
) {
    private enum class Channel { LEFT, RIGHT, UP, DOWN }

    private val channelByNeuron = HashMap<String, Channel>(neuronIds.size)
    private val populationSizes = IntArray(4)
    private val firingRatesHz = DoubleArray(4)
    var lastActivity: MotorPopulationActivity = MotorPopulationActivity(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0)
        private set

    init {
        require(neuronIds.size >= 4) { "At least four neurons are required for motor decoding." }
        require(neuronIds.toSet().size == neuronIds.size) { "Neuron IDs must be unique." }
        neuronIds.forEachIndexed { index, id ->
            val channel = Channel.entries[index % Channel.entries.size]
            channelByNeuron[id] = channel
            populationSizes[channel.ordinal]++
        }
    }

    /** Consumes one observation window and returns the latest smoothed motor command. */
    fun update(spikingNeuronIds: Iterable<String>, elapsedSimulationSeconds: Double): MotorCommand {
        require(elapsedSimulationSeconds.isFinite() && elapsedSimulationSeconds > 0.0) {
            "Elapsed simulation time must be finite and positive."
        }
        val spikeCounts = IntArray(Channel.entries.size)
        spikingNeuronIds.forEach { neuronId ->
            channelByNeuron[neuronId]?.let { spikeCounts[it.ordinal]++ }
        }

        val alpha = 1.0 - exp(-elapsedSimulationSeconds / config.smoothingTimeConstantSeconds)
        for (channel in Channel.entries) {
            val index = channel.ordinal
            val observedRate = spikeCounts[index].toDouble() /
                (populationSizes[index] * elapsedSimulationSeconds)
            firingRatesHz[index] += alpha * (observedRate - firingRatesHz[index])
        }

        if (config.collectPopulationActivity) lastActivity = MotorPopulationActivity(
            leftSpikeCount = spikeCounts[Channel.LEFT.ordinal],
            rightSpikeCount = spikeCounts[Channel.RIGHT.ordinal],
            upSpikeCount = spikeCounts[Channel.UP.ordinal],
            downSpikeCount = spikeCounts[Channel.DOWN.ordinal],
            leftRateHz = firingRatesHz[Channel.LEFT.ordinal],
            rightRateHz = firingRatesHz[Channel.RIGHT.ordinal],
            upRateHz = firingRatesHz[Channel.UP.ordinal],
            downRateHz = firingRatesHz[Channel.DOWN.ordinal],
        )
        val horizontal = tanh(
            (firingRatesHz[Channel.RIGHT.ordinal] - firingRatesHz[Channel.LEFT.ordinal]) *
                config.outputGain,
        )
        val vertical = tanh(
            (firingRatesHz[Channel.DOWN.ordinal] - firingRatesHz[Channel.UP.ordinal]) *
                config.outputGain,
        )
        return MotorCommand(horizontal, vertical)
    }

    fun reset() {
        firingRatesHz.fill(0.0)
        lastActivity = MotorPopulationActivity(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0)
    }
}

/** Tuning parameters for the first population-rate motor decoder. */
data class NeuralMotorDecoderConfig(
    val smoothingTimeConstantSeconds: Double = 0.5,
    val outputGain: Double = 0.01,
    val collectPopulationActivity: Boolean = false,
) {
    init {
        require(smoothingTimeConstantSeconds.isFinite() && smoothingTimeConstantSeconds > 0.0)
        require(outputGain.isFinite() && outputGain > 0.0)
    }
}

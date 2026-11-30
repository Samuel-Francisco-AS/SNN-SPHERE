package dev.snnsphere.domain

import kotlin.math.exp
import kotlin.math.tanh

/**
 * Explicit IDs belonging to the four opponent motor-output populations.
 *
 * IDs outside these lists (sensory, associative, inhibitory interneurons, or
 * unknown IDs) are intentionally not part of the motor readout.
 */
data class MotorNeuronPopulations(
    val left: List<String>,
    val right: List<String>,
    val up: List<String>,
    val down: List<String>,
) {
    init {
        val groups = listOf(left, right, up, down)
        require(groups.all { it.isNotEmpty() }) {
            "Each motor-output population must contain at least one neuron."
        }
        val allIds = groups.flatten()
        require(allIds.all { it.isNotBlank() }) { "Motor neuron IDs must not be blank." }
        require(allIds.toSet().size == allIds.size) {
            "Motor neuron IDs must be unique across all four populations."
        }
    }
}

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
 * Decodes explicit motor-output populations into a continuous 2D motor command.
 *
 * The caller must provide the four motor groups. The decoder never infers neuron
 * roles from list order or includes all non-sensory neurons by default. Rates are
 * normalized by each population size and smoothed in simulation time.
 */
class NeuralMotorDecoder(
    motorNeurons: MotorNeuronPopulations,
    private val config: NeuralMotorDecoderConfig = NeuralMotorDecoderConfig(),
) {
    private enum class Channel { LEFT, RIGHT, UP, DOWN }

    private val channelByNeuron = HashMap<String, Channel>()
    private val populationSizes = IntArray(4)
    private val firingRatesHz = DoubleArray(4)
    var lastActivity: MotorPopulationActivity =
        MotorPopulationActivity(0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0)
        private set

    init {
        register(Channel.LEFT, motorNeurons.left)
        register(Channel.RIGHT, motorNeurons.right)
        register(Channel.UP, motorNeurons.up)
        register(Channel.DOWN, motorNeurons.down)
    }

    private fun register(channel: Channel, neuronIds: List<String>) {
        populationSizes[channel.ordinal] = neuronIds.size
        neuronIds.forEach { neuronId -> channelByNeuron[neuronId] = channel }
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

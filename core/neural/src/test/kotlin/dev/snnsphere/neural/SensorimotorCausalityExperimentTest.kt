package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Paired causal probe for the current sensory-to-motor recurrent architecture.
 *
 * Every condition for a seed starts from a freshly constructed, identically seeded
 * COMBINED_DAMPING network. The spontaneous drive and topology are therefore matched.
 * This experiment measures evoked changes; it does not assume that a directional
 * response exists and deliberately does not fail when the hypothesis is unsupported.
 */
class SensorimotorCausalityExperimentTest {
    private enum class Condition {
        CONTROL,
        POSITION_RIGHT,
        POSITION_LEFT,
        NON_DIRECTIONAL,
    }

    private data class Observation(
        val seed: Long,
        val condition: Condition,
        val sensoryTargets: Int,
        val targetSpikesOnPulseStep: Int,
        val preMotorRateHz: Double,
        val postMotorRateHz: Double,
        val preHorizontalHz: Double,
        val postHorizontalHz: Double,
        val preVerticalHz: Double,
        val postVerticalHz: Double,
        val postSensoryRateHz: Double,
        val postNetworkRateHz: Double,
    ) {
        val deltaMotorRateHz: Double get() = postMotorRateHz - preMotorRateHz
        val deltaHorizontalHz: Double get() = postHorizontalHz - preHorizontalHz
        val deltaVerticalHz: Double get() = postVerticalHz - preVerticalHz
    }

    private data class MotorWindow(
        val totalRateHz: Double,
        val horizontalHz: Double,
        val verticalHz: Double,
        val sensoryRateHz: Double,
        val networkRateHz: Double,
    )

    private data class Contrast(
        val name: String,
        val values: List<Double>,
    ) {
        val mean: Double get() = values.average()
        val standardDeviation: Double
            get() = if (values.size < 2) 0.0 else {
                sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
            }
        val confidenceMargin: Double
            get() = if (values.size < 2) 0.0 else 2.045 * standardDeviation / sqrt(values.size.toDouble())
        val lower95: Double get() = mean - confidenceMargin
        val upper95: Double get() = mean + confidenceMargin
    }

    @Test
    fun pairedSpatialInputsProduceAutomatedSensorimotorCausalityReport() {
        val observations = SEEDS.flatMap { seed ->
            Condition.entries.map { condition -> runCondition(seed, condition) }
        }

        assertEquals(SEEDS.size * Condition.entries.size, observations.size)
        assertTrue(observations.all {
            it.preMotorRateHz.isFinite() &&
                it.postMotorRateHz.isFinite() &&
                it.deltaHorizontalHz.isFinite() &&
                it.deltaVerticalHz.isFinite() &&
                it.postSensoryRateHz.isFinite() &&
                it.postNetworkRateHz.isFinite()
        })

        val bySeed = observations.groupBy { it.seed }
        val contrasts = buildList {
            add(pairedContrast("RIGHT_MINUS_CONTROL", bySeed) { rows ->
                rows.getValue(Condition.POSITION_RIGHT).deltaHorizontalHz -
                    rows.getValue(Condition.CONTROL).deltaHorizontalHz
            })
            add(pairedContrast("LEFT_MINUS_CONTROL", bySeed) { rows ->
                rows.getValue(Condition.POSITION_LEFT).deltaHorizontalHz -
                    rows.getValue(Condition.CONTROL).deltaHorizontalHz
            })
            add(pairedContrast("RIGHT_MINUS_LEFT", bySeed) { rows ->
                rows.getValue(Condition.POSITION_RIGHT).deltaHorizontalHz -
                    rows.getValue(Condition.POSITION_LEFT).deltaHorizontalHz
            })
            add(pairedContrast("NON_DIRECTIONAL_MINUS_CONTROL", bySeed) { rows ->
                rows.getValue(Condition.NON_DIRECTIONAL).deltaMotorRateHz -
                    rows.getValue(Condition.CONTROL).deltaMotorRateHz
            })
        }

        val reportPath = writeReport(observations, contrasts)
        println("SNN_SENSORIMOTOR_CAUSALITY_REPORT=" + reportPath.toAbsolutePath())
        println("SNN_SENSORIMOTOR_CAUSALITY_SEEDS=" + SEEDS.size)
        contrasts.forEach { contrast ->
            println(
                "SNN_SENSORIMOTOR_CAUSALITY_CONTRAST name=${contrast.name}" +
                    " n=${contrast.values.size} mean_hz=${contrast.mean}" +
                    " ci95=[${contrast.lower95},${contrast.upper95}]",
            )
        }
    }

    private fun runCondition(seed: Long, condition: Condition): Observation {
        val reference = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
        )
        // Match AndroidSimulationService: sensory allocation follows the shuffled
        // polarity-map key order, and the remaining neurons feed the motor decoder.
        val orderedNeuronIds = reference.neuronPolarities.keys.toList()
        val sensoryIds = orderedNeuronIds.take(SENSORY_NEURON_COUNT)
        val motorIds = orderedNeuronIds.filterNot { it in sensoryIds }
        val motorIndexById = motorIds.withIndex().associate { it.value to it.index }
        val sensoryIdSet = sensoryIds.toHashSet()

        repeat(WARMUP_STEPS) { reference.network.advanceStep() }
        val preSpikes = collectWindow(reference.network, PRE_WINDOW_STEPS)
        val pre = measureWindow(preSpikes, motorIds.size, motorIndexById, sensoryIdSet)

        val targets = when (condition) {
            Condition.CONTROL -> emptySet()
            Condition.POSITION_RIGHT -> sensoryIds.drop(8).take(8).toSet()
            Condition.POSITION_LEFT -> sensoryIds.take(8).toSet()
            Condition.NON_DIRECTIONAL -> (0 until 8).map { index ->
                sensoryIds[index * 12]
            }.toSet()
        }

        var targetSpikesOnPulseStep = 0
        val postSpikes = if (targets.isEmpty()) {
            collectWindow(reference.network, POST_WINDOW_STEPS)
        } else {
            reference.network.scheduleStimulus(
                ExternalStimulus(
                    id = "sensorimotor-causality-$seed-${condition.name}",
                    targetNeuronIds = targets,
                    currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                    startTick = reference.network.tick,
                    durationSteps = STIMULUS_DURATION_STEPS,
                ),
            )
            val first = reference.network.advanceStep()
            targetSpikesOnPulseStep = first.count { it.neuronId in targets }
            first + collectWindow(reference.network, POST_WINDOW_STEPS - 1)
        }
        val post = measureWindow(postSpikes, motorIds.size, motorIndexById, sensoryIdSet)

        return Observation(
            seed = seed,
            condition = condition,
            sensoryTargets = targets.size,
            targetSpikesOnPulseStep = targetSpikesOnPulseStep,
            preMotorRateHz = pre.totalRateHz,
            postMotorRateHz = post.totalRateHz,
            preHorizontalHz = pre.horizontalHz,
            postHorizontalHz = post.horizontalHz,
            preVerticalHz = pre.verticalHz,
            postVerticalHz = post.verticalHz,
            postSensoryRateHz = post.sensoryRateHz,
            postNetworkRateHz = post.networkRateHz,
        )
    }

    private fun collectWindow(network: SpikingNeuralNetwork, steps: Int): List<SpikeEvent> {
        val spikes = ArrayList<SpikeEvent>()
        repeat(steps) { spikes += network.advanceStep() }
        return spikes
    }

    private fun measureWindow(
        spikes: List<SpikeEvent>,
        motorNeuronCount: Int,
        motorIndexById: Map<String, Int>,
        sensoryIds: Set<String>,
    ): MotorWindow {
        val durationSeconds = WINDOW_STEPS * DELTA_TIME_MS / 1_000.0
        val motorCounts = IntArray(MOTOR_CHANNEL_COUNT)
        var motorSpikes = 0
        var sensorySpikes = 0
        for (spike in spikes) {
            val motorIndex = motorIndexById[spike.neuronId]
            if (motorIndex != null) {
                motorCounts[motorIndex % MOTOR_CHANNEL_COUNT]++
                motorSpikes++
            }
            if (spike.neuronId in sensoryIds) sensorySpikes++
        }
        val populationSize = motorNeuronCount / MOTOR_CHANNEL_COUNT
        val leftRate = motorCounts[0] / (populationSize * durationSeconds)
        val rightRate = motorCounts[1] / (populationSize * durationSeconds)
        val upRate = motorCounts[2] / (populationSize * durationSeconds)
        val downRate = motorCounts[3] / (populationSize * durationSeconds)
        return MotorWindow(
            totalRateHz = motorSpikes / (motorNeuronCount * durationSeconds),
            horizontalHz = rightRate - leftRate,
            verticalHz = downRate - upRate,
            sensoryRateHz = sensorySpikes / (SENSORY_NEURON_COUNT * durationSeconds),
            networkRateHz = spikes.size / (NEURON_COUNT * durationSeconds),
        )
    }

    private fun pairedContrast(
        name: String,
        rowsBySeed: Map<Long, List<Observation>>,
        value: (Map<Condition, Observation>) -> Double,
    ): Contrast {
        val values = rowsBySeed.values.map { rows ->
            value(rows.associateBy { it.condition })
        }
        return Contrast(name, values)
    }

    private fun writeReport(
        observations: List<Observation>,
        contrasts: List<Contrast>,
    ): Path {
        val report = buildString {
            appendLine(
                "row_type,seed,condition,sensory_targets,target_spikes_on_pulse_step," +
                    "pre_motor_rate_hz,post_motor_rate_hz,delta_motor_rate_hz," +
                    "pre_horizontal_hz,post_horizontal_hz,delta_horizontal_hz," +
                    "pre_vertical_hz,post_vertical_hz,delta_vertical_hz," +
                    "post_sensory_rate_hz,post_network_rate_hz,mean_hz,ci95_lower_hz,ci95_upper_hz,n",
            )
            observations.forEach { row ->
                appendLine(
                    listOf(
                        "OBSERVATION", row.seed, row.condition.name, row.sensoryTargets,
                        row.targetSpikesOnPulseStep, row.preMotorRateHz, row.postMotorRateHz,
                        row.deltaMotorRateHz, row.preHorizontalHz, row.postHorizontalHz,
                        row.deltaHorizontalHz, row.preVerticalHz, row.postVerticalHz,
                        row.deltaVerticalHz, row.postSensoryRateHz, row.postNetworkRateHz,
                        "", "", "", "",
                    ).joinToString(","),
                )
            }
            contrasts.forEach { contrast ->
                appendLine(
                    listOf(
                        "PAIRED_CONTRAST", "", contrast.name, "", "", "", "", "", "", "", "", "",
                        "", "", "", "", contrast.mean, contrast.lower95, contrast.upper95,
                        contrast.values.size,
                    ).joinToString(","),
                )
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE_NAME).also { Files.writeString(it, report) }
    }

    private companion object {
        const val NEURON_COUNT = Network200Factory.LARGE_NETWORK_NEURON_COUNT
        const val SENSORY_NEURON_COUNT = 96
        const val MOTOR_CHANNEL_COUNT = 4
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val STIMULUS_DURATION_STEPS = 1
        const val DELTA_TIME_MS = 1.0
        const val WARMUP_STEPS = 250
        const val PRE_WINDOW_STEPS = 250
        const val POST_WINDOW_STEPS = 250
        const val WINDOW_STEPS = 250
        const val REPORT_FILE_NAME = "sensorimotor-causality.csv"
        val SEEDS = listOf(
            91_201L, 91_202L, 91_203L, 91_204L, 91_205L,
            91_206L, 91_207L, 91_208L, 91_209L, 91_210L,
            91_211L, 91_212L, 91_213L, 91_214L, 91_215L,
            91_216L, 91_217L, 91_218L, 91_219L, 91_220L,
            91_221L, 91_222L, 91_223L, 91_224L, 91_225L,
            91_226L, 91_227L, 91_228L, 91_229L, 91_230L,
        )
    }
}

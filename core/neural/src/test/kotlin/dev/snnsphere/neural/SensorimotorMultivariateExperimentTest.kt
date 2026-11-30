package dev.snnsphere.neural

import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.SpatialPerceptionEncoder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Population-resolved replay of the production encoder through the explicit Sphere-500 network. */
class SensorimotorMultivariateExperimentTest {
    private enum class Condition(val velocityX: Double) {
        QUIET_CENTER(0.0), SLOW_RIGHT(0.006), SLOW_LEFT(-0.006), FAST_RIGHT(0.21), FAST_LEFT(-0.21),
    }

    private data class Observation(
        val seed: Long, val condition: Condition, val recruitedNeuronSamples: Int, val targetSpikesOnStimulusSteps: Int,
        val spikesByNeuron: IntArray, val populationRates: Map<String, Double>,
        val horizontalRateHz: Double, val verticalRateHz: Double, val populationRateHz: Double,
        val maxNeuronRateHz: Double, val saturatedNeuronFraction: Double,
    )

    private data class ClassifierResult(val population: String, val correct: Int, val total: Int) {
        val accuracy: Double get() = correct.toDouble() / total
    }

    @Test
    fun productionSensoryEncodingProducesPopulationResolvedMultivariateReport() {
        val observations = SEEDS.flatMap { seed -> Condition.entries.map { runCondition(seed, it) } }
        assertEquals(SEEDS.size * Condition.entries.size, observations.size)
        assertTrue(observations.all { row ->
            row.populationRates.values.all(Double::isFinite) &&
                row.horizontalRateHz.isFinite() && row.verticalRateHz.isFinite() &&
                row.maxNeuronRateHz.isFinite()
        })
        assertTrue(observations.filter { it.condition == Condition.QUIET_CENTER }
            .all { it.recruitedNeuronSamples == 0 })
        assertTrue(
            observations.filter {
                it.condition == Condition.SLOW_RIGHT || it.condition == Condition.SLOW_LEFT
            }.all { it.recruitedNeuronSamples > 0 },
            "Pulse-density encoding must preserve low-speed sensory targets over the recording window.",
        )

        val classifiers = FEATURE_GROUPS.keys.map { classifyLeaveOneSeedOut(observations, it) }
        val summary = writeSummary(observations, classifiers)
        val neurons = writeNeuronActivity(observations)
        println("SNN_SENSORIMOTOR_MULTIVARIATE_SUMMARY=" + summary.toAbsolutePath())
        println("SNN_SENSORIMOTOR_MULTIVARIATE_NEURONS=" + neurons.toAbsolutePath())
        println("SNN_SENSORIMOTOR_MULTIVARIATE_SEEDS=" + SEEDS.size)
        classifiers.forEach { row ->
            println("SNN_SENSORIMOTOR_CLASSIFIER population=${row.population} accuracy=${row.accuracy} " +
                "correct=${row.correct}/${row.total} chance=${1.0 / Condition.entries.size}")
        }
    }

    private fun runCondition(seed: Long, condition: Condition): Observation {
        val bundle = Network200Factory.create(
            seed = seed, profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
            populationLayout = NetworkPopulationLayout.sphere500(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
        )
        val network = bundle.network
        val encoder = SpatialPerceptionEncoder(bundle.neuronIds)
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY).toSet()
        val counts = IntArray(bundle.neuronCount)
        repeat(WARMUP_STEPS) { network.advanceStep() }

        var recruitedNeuronSamples = 0
        var targetSpikesOnStimulusSteps = 0
        repeat(RECORDING_STEPS) { sample ->
            val targets = encoder.encode(
                MotorState(positionX = 0.5, positionY = 0.5, velocityX = condition.velocityX),
            )
            recruitedNeuronSamples += targets.size
            if (targets.isNotEmpty()) network.scheduleStimulus(
                ExternalStimulus(
                    id = "multivariate-$seed-${condition.name}-$sample",
                    targetNeuronIds = targets, currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                    startTick = network.tick, durationSteps = 1,
                ),
            )
            network.advanceStep().forEach { spike ->
                indexById[spike.neuronId]?.let { counts[it]++ }
                if (spike.neuronId in targets) targetSpikesOnStimulusSteps++
            }
        }

        val seconds = RECORDING_STEPS * DELTA_TIME_MS / 1_000.0
        val rates = FEATURE_GROUPS.mapValues { (_, indices) ->
            indices.sumOf { counts[it] }.toDouble() / (indices.size * seconds)
        }
        check(encoder.sensoryNeuronIds == sensoryIds)
        val individualRates = counts.map { it / seconds }
        val saturated = individualRates.count { it >= SATURATION_RATE_HZ }
        return Observation(
            seed, condition, recruitedNeuronSamples, targetSpikesOnStimulusSteps, counts, rates,
            rates.getValue("MOTOR_RIGHT") - rates.getValue("MOTOR_LEFT"),
            rates.getValue("MOTOR_DOWN") - rates.getValue("MOTOR_UP"),
            counts.sum() / (bundle.neuronCount * seconds),
            individualRates.maxOrNull() ?: 0.0, saturated.toDouble() / bundle.neuronCount,
        )
    }

    /** Leave-one-seed-out nearest-centroid classifier; the held-out seed never trains its own prediction. */
    private fun classifyLeaveOneSeedOut(rows: List<Observation>, population: String): ClassifierResult {
        val indices = FEATURE_GROUPS.getValue(population)
        var correct = 0
        var total = 0
        SEEDS.forEach { heldOut ->
            val training = rows.filter { it.seed != heldOut }
            val testing = rows.filter { it.seed == heldOut }
            val centroids = Condition.entries.associateWith { condition ->
                val classRows = training.filter { it.condition == condition }
                DoubleArray(indices.size) { feature ->
                    classRows.map { it.spikesByNeuron[indices[feature]].toDouble() }.average()
                }
            }
            testing.forEach { sample ->
                val predicted = Condition.entries.minBy { candidate ->
                    val centroid = centroids.getValue(candidate)
                    indices.indices.sumOf { feature ->
                        (sample.spikesByNeuron[indices[feature]] - centroid[feature]).toDouble().pow(2)
                    }
                }
                if (predicted == sample.condition) correct++
                total++
            }
        }
        return ClassifierResult(population, correct, total)
    }

    private fun writeSummary(rows: List<Observation>, classifiers: List<ClassifierResult>): Path {
        val csv = buildString {
            appendLine("row_type,seed,condition,recruited_neuron_samples,target_spikes_on_stimulus_steps,sensory_rate_hz,associative_rate_hz," +
                "associative_e_rate_hz,associative_i_rate_hz,motor_left_hz,motor_right_hz,motor_up_hz,motor_down_hz," +
                "horizontal_balance_hz,vertical_balance_hz,population_rate_hz,max_neuron_rate_hz," +
                "saturated_neuron_fraction,accuracy,correct,total,chance")
            rows.forEach { row ->
                val r = row.populationRates
                appendLine(listOf(
                    "OBSERVATION", row.seed, row.condition.name, row.recruitedNeuronSamples, row.targetSpikesOnStimulusSteps,
                    r.getValue("SENSORY"), r.getValue("ASSOCIATIVE"), r.getValue("ASSOCIATIVE_E"),
                    r.getValue("ASSOCIATIVE_I"), r.getValue("MOTOR_LEFT"), r.getValue("MOTOR_RIGHT"),
                    r.getValue("MOTOR_UP"), r.getValue("MOTOR_DOWN"), row.horizontalRateHz,
                    row.verticalRateHz, row.populationRateHz, row.maxNeuronRateHz,
                    row.saturatedNeuronFraction, "", "", "", "",
                ).joinToString(","))
            }
            classifiers.forEach { result ->
                appendLine(listOf(
                    "LOSO_CLASSIFIER", "", result.population, "", "", "", "", "", "", "", "", "", "",
                    "", "", "", "", "", result.accuracy, result.correct, result.total,
                    1.0 / Condition.entries.size,
                ).joinToString(","))
            }
        }
        val dir = Path.of("build", "reports", "experiments")
        Files.createDirectories(dir)
        return dir.resolve(SUMMARY_FILE).also { Files.writeString(it, csv) }
    }

    private fun writeNeuronActivity(rows: List<Observation>): Path {
        val csv = buildString {
            appendLine("seed,condition,neuron_index,population,spikes,rate_hz")
            rows.forEach { row ->
                row.spikesByNeuron.forEachIndexed { index, spikes ->
                    appendLine("${row.seed},${row.condition.name},$index,${populationName(index)},$spikes," +
                        spikes / (RECORDING_STEPS * DELTA_TIME_MS / 1_000.0))
                }
            }
        }
        val dir = Path.of("build", "reports", "experiments")
        Files.createDirectories(dir)
        return dir.resolve(NEURON_FILE).also { Files.writeString(it, csv) }
    }

    private fun populationName(index: Int): String = when (index) {
        in 0 until 96 -> "SENSORY"
        in 96 until 124 -> "MOTOR_LEFT"
        in 124 until 152 -> "MOTOR_RIGHT"
        in 152 until 180 -> "MOTOR_UP"
        in 180 until 208 -> "MOTOR_DOWN"
        in 208 until 350 -> "ASSOCIATIVE_E"
        else -> "ASSOCIATIVE_I"
    }

    private companion object {
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val DELTA_TIME_MS = 1.0
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 400
        const val SATURATION_RATE_HZ = 450.0
        const val SUMMARY_FILE = "sensorimotor-multivariate-summary.csv"
        const val NEURON_FILE = "sensorimotor-neuron-activity.csv"
        val SEEDS = (92_601L..92_612L).toList()
        val FEATURE_GROUPS: Map<String, List<Int>> = buildMap {
            put("SENSORY", (0 until 96).toList())
            put("MOTOR_LEFT", (96 until 124).toList())
            put("MOTOR_RIGHT", (124 until 152).toList())
            put("MOTOR_UP", (152 until 180).toList())
            put("MOTOR_DOWN", (180 until 208).toList())
            put("ASSOCIATIVE_E", (208 until 350).toList())
            put("ASSOCIATIVE_I", (350 until 500).toList())
            put("ASSOCIATIVE", (208 until 500).toList())
            put("MOTOR_ALL", (96 until 208).toList())
        }
    }
}

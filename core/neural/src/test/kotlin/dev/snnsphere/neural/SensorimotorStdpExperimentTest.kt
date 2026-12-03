package dev.snnsphere.neural

import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.SpatialPerceptionEncoder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Paired mechanism probe for excitatory STDP on the current Sphere-500 circuit.
 *
 * This is deliberately not a behavioral-learning claim: reward and homeostasis are
 * disabled, and no task-dependent reward policy is invented. Each seed/condition
 * compares the same deterministic network and sensory sequence with STDP off/on.
 */
class SensorimotorStdpExperimentTest {
    private enum class Condition(val velocityX: Double) {
        QUIET(0.0),
        FAST_RIGHT(0.21),
        FAST_LEFT(-0.21),
    }

    private enum class Mode { BASELINE, STDP }

    private data class Observation(
        val seed: Long,
        val condition: Condition,
        val mode: Mode,
        val ratesHz: Map<NetworkNeuronPopulation, Double>,
        val maxNeuronRateHz: Double,
        val saturatedNeuronFraction: Double,
    )

    private data class WeightObservation(
        val seed: Long,
        val condition: Condition,
        val mode: Mode,
        val synapseType: SynapseType,
        val sourcePopulation: NetworkNeuronPopulation,
        val targetPopulation: NetworkNeuronPopulation,
        val synapseCount: Int,
        val meanInitialWeightNanoAmps: Double,
        val meanFinalWeightNanoAmps: Double,
        val meanDeltaNanoAmps: Double,
        val maxAbsoluteDeltaNanoAmps: Double,
        val changedFraction: Double,
    )

    @Test
    fun pairedSphere500StdpProbeWritesActivityAndWeightReports() {
        val observations = mutableListOf<Observation>()
        val weightObservations = mutableListOf<WeightObservation>()

        SEEDS.forEach { seed ->
            Condition.entries.forEach { condition ->
                Mode.entries.forEach { mode ->
                    val result = runCondition(seed, condition, mode)
                    observations += result.first
                    weightObservations += result.second
                }
            }
        }

        assertEquals(SEEDS.size * Condition.entries.size * Mode.entries.size, observations.size)
        assertTrue(observations.all { row ->
            row.ratesHz.values.all(Double::isFinite) &&
                row.maxNeuronRateHz.isFinite() &&
                row.saturatedNeuronFraction in 0.0..1.0
        })
        assertTrue(weightObservations.all { row ->
            row.meanInitialWeightNanoAmps.isFinite() &&
                row.meanFinalWeightNanoAmps.isFinite() &&
                row.meanDeltaNanoAmps.isFinite() &&
                row.maxAbsoluteDeltaNanoAmps.isFinite() &&
                row.changedFraction in 0.0..1.0
        })

        val baselineRows = weightObservations.filter { it.mode == Mode.BASELINE }
        assertTrue(
            baselineRows.all { it.meanDeltaNanoAmps == 0.0 && it.changedFraction == 0.0 },
            "The no-plasticity control must preserve every initial synaptic weight.",
        )
        val inhibitoryStdpRows = weightObservations.filter {
            it.mode == Mode.STDP && it.synapseType == SynapseType.INHIBITORY
        }
        assertTrue(
            inhibitoryStdpRows.all { it.meanDeltaNanoAmps == 0.0 && it.changedFraction == 0.0 },
            "The current STDP rule must leave inhibitory synapses untouched.",
        )

        val summary = writeSummary(observations)
        val weights = writeWeights(weightObservations)
        println("SNN_SENSORIMOTOR_STDP_SUMMARY=" + summary.toAbsolutePath())
        println("SNN_SENSORIMOTOR_STDP_WEIGHTS=" + weights.toAbsolutePath())
        println("SNN_SENSORIMOTOR_STDP_SEEDS=" + SEEDS.size)
        val changedExcitatoryRows = weightObservations.filter {
            it.mode == Mode.STDP && it.synapseType == SynapseType.EXCITATORY && it.changedFraction > 0.0
        }
        println("SNN_SENSORIMOTOR_STDP_CHANGED_EXCITATORY_PROJECTIONS=${changedExcitatoryRows.size}")
        println("SNN_SENSORIMOTOR_STDP_MAX_ABSOLUTE_DELTA_NA=" +
            (weightObservations.filter { it.mode == Mode.STDP }.maxOfOrNull { it.maxAbsoluteDeltaNanoAmps } ?: 0.0))
    }

    private fun runCondition(
        seed: Long,
        condition: Condition,
        mode: Mode,
    ): Pair<Observation, List<WeightObservation>> {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
            populationLayout = NetworkPopulationLayout.sphere500(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
            stdpConfig = if (mode == Mode.STDP) StdpConfig() else null,
        )
        val network = bundle.network
        val encoder = SpatialPerceptionEncoder(bundle.neuronIds)
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val populationByNeuronId = bundle.neuronIdsByPopulation.flatMap { (population, ids) ->
            ids.map { it to population }
        }.toMap()
        val spikeCounts = IntArray(bundle.neuronCount)
        val initialWeights = bundle.synapses.associate { it.id to it.weightNanoAmps }

        repeat(WARMUP_STEPS) { network.advanceStep() }
        repeat(RECORDING_STEPS) { sample ->
            val targets = encoder.encode(
                MotorState(positionX = 0.5, positionY = 0.5, velocityX = condition.velocityX),
            )
            if (targets.isNotEmpty()) {
                network.scheduleStimulus(
                    ExternalStimulus(
                        id = "stdp-$seed-${condition.name}-${mode.name}-$sample",
                        targetNeuronIds = targets,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            network.advanceStep().forEach { spike ->
                indexById[spike.neuronId]?.let { spikeCounts[it]++ }
            }
        }

        val durationSeconds = RECORDING_STEPS * DELTA_TIME_MS / 1_000.0
        val rates = NetworkNeuronPopulation.entries.associateWith { population ->
            val populationIds = bundle.neuronIdsFor(population)
            if (populationIds.isEmpty()) {
                0.0
            } else {
                populationIds.sumOf { id ->
                    spikeCounts[indexById.getValue(id)]
                }.toDouble() / (populationIds.size * durationSeconds)
            }
        }
        val individualRates = spikeCounts.map { it / durationSeconds }
        val observation = Observation(
            seed = seed,
            condition = condition,
            mode = mode,
            ratesHz = rates,
            maxNeuronRateHz = individualRates.maxOrNull() ?: 0.0,
            saturatedNeuronFraction = individualRates.count { it >= SATURATION_RATE_HZ }.toDouble() /
                bundle.neuronCount,
        )

        val groupedWeights = bundle.synapses.groupBy { synapse ->
            Triple(
                synapse.type,
                populationByNeuronId.getValue(synapse.sourceNeuronId),
                populationByNeuronId.getValue(synapse.targetNeuronId),
            )
        }
        val projectionRows = groupedWeights.map { (projection, synapses) ->
            val finalWeights = synapses.map { network.synapseState(it.id).weightNanoAmps }
            val deltas = synapses.mapIndexed { index, _ -> finalWeights[index] - initialWeights.getValue(synapses[index].id) }
            WeightObservation(
                seed = seed,
                condition = condition,
                mode = mode,
                synapseType = projection.first,
                sourcePopulation = projection.second,
                targetPopulation = projection.third,
                synapseCount = synapses.size,
                meanInitialWeightNanoAmps = synapses.map { initialWeights.getValue(it.id) }.average(),
                meanFinalWeightNanoAmps = finalWeights.average(),
                meanDeltaNanoAmps = deltas.average(),
                maxAbsoluteDeltaNanoAmps = deltas.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0,
                changedFraction = deltas.count { it != 0.0 }.toDouble() / synapses.size,
            )
        }
        return observation to projectionRows
    }

    private fun writeSummary(rows: List<Observation>): Path {
        val csv = buildString {
            appendLine("seed,condition,mode,sensory_hz,associative_hz,motor_left_hz,motor_right_hz,motor_up_hz,motor_down_hz,max_neuron_rate_hz,saturated_neuron_fraction")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed,
                    row.condition.name,
                    row.mode.name,
                    row.ratesHz.getValue(NetworkNeuronPopulation.SENSORY),
                    row.ratesHz.getValue(NetworkNeuronPopulation.ASSOCIATIVE),
                    row.ratesHz.getValue(NetworkNeuronPopulation.MOTOR_LEFT),
                    row.ratesHz.getValue(NetworkNeuronPopulation.MOTOR_RIGHT),
                    row.ratesHz.getValue(NetworkNeuronPopulation.MOTOR_UP),
                    row.ratesHz.getValue(NetworkNeuronPopulation.MOTOR_DOWN),
                    row.maxNeuronRateHz,
                    row.saturatedNeuronFraction,
                ).joinToString(","))
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(SUMMARY_FILE).also { Files.writeString(it, csv) }
    }

    private fun writeWeights(rows: List<WeightObservation>): Path {
        val csv = buildString {
            appendLine("seed,condition,mode,synapse_type,source_population,target_population,synapse_count,mean_initial_weight_nA,mean_final_weight_nA,mean_delta_nA,max_absolute_delta_nA,changed_fraction")
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed,
                    row.condition.name,
                    row.mode.name,
                    row.synapseType.name,
                    row.sourcePopulation.name,
                    row.targetPopulation.name,
                    row.synapseCount,
                    row.meanInitialWeightNanoAmps,
                    row.meanFinalWeightNanoAmps,
                    row.meanDeltaNanoAmps,
                    row.maxAbsoluteDeltaNanoAmps,
                    row.changedFraction,
                ).joinToString(","))
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(WEIGHTS_FILE).also { Files.writeString(it, csv) }
    }

    private companion object {
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val DELTA_TIME_MS = 1.0
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 400
        const val SATURATION_RATE_HZ = 450.0
        const val SUMMARY_FILE = "sensorimotor-stdp-summary.csv"
        const val WEIGHTS_FILE = "sensorimotor-stdp-weights.csv"
        val SEEDS = (93_101L..93_106L).toList()
    }
}

package dev.snnsphere.neural

import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.SpatialPerceptionEncoder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Bounded causal audit for the current Sphere-500 sensorimotor topology.
 *
 * It replays the production encoder with zero spontaneous drive, compares the intact
 * graph with a paired graph in which only associative-to-motor projections are removed,
 * and writes compact population/distribution reports instead of a per-tick trace.
 */
class SensorimotorTransmissionAuditTest {
    private enum class Condition(val velocityX: Double) {
        QUIET(0.0), SLOW_RIGHT(0.006), SLOW_LEFT(-0.006), FAST_RIGHT(0.21), FAST_LEFT(-0.21),
    }

    private enum class ProjectionMode { INTACT, ABLATE_ASSOCIATIVE_TO_MOTOR }

    private data class Observation(
        val seed: Long,
        val condition: Condition,
        val mode: ProjectionMode,
        val synapseCount: Int,
        val recruitedSamples: Int,
        val recruitedUniqueNeurons: Int,
        val recruitedTopNeuronFraction: Double,
        val spikesByNeuron: IntArray,
        val recruitedByNeuron: IntArray,
    )

    private data class Distribution(
        val population: String,
        val activeNeurons: Int,
        val spikeCount: Int,
        val maxRateHz: Double,
        val p95RateHz: Double,
        val topTenPercentSpikeFraction: Double,
    )

    @Test
    fun pairedProjectionAblationLocatesSensorimotorTransmissionBottleneck() {
        val seeds = (93_101L..93_106L).toList()
        val observations = mutableListOf<Observation>()
        val structural = buildStructuralAudit()

        seeds.forEach { seed ->
            val bundle = Network200Factory.create(
                seed = seed,
                profile = NetworkDynamicsProfile.COMBINED_DAMPING,
                neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
                spontaneousEventRateHz = 0.0,
                populationLayout = NetworkPopulationLayout.sphere500(),
                topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
            )
            Condition.entries.forEach { condition ->
                ProjectionMode.entries.forEach { mode ->
                    observations += runCondition(bundle, condition, mode)
                }
            }
        }

        assertEquals(seeds.size * Condition.entries.size * ProjectionMode.entries.size, observations.size)
        assertTrue(observations.filter { it.condition == Condition.QUIET }
            .all { it.recruitedSamples == 0 && it.spikesByNeuron.sum() == 0 })
        assertTrue(observations.filter {
            it.condition == Condition.SLOW_RIGHT || it.condition == Condition.SLOW_LEFT
        }.all { it.recruitedSamples > 0 })
        assertTrue(observations.filter { it.mode == ProjectionMode.ABLATE_ASSOCIATIVE_TO_MOTOR }
            .all { motorSpikeCount(it.spikesByNeuron) == 0 },
            "Motor populations must be silent when their only incoming projection family is ablated.",
        )
        assertEquals(0, structural.sumOf { it.directSensoryEdges })
        assertEquals(1, structural.map { it.excitatoryEdges }.distinct().size)
        assertEquals(1, structural.map { it.inhibitoryEdges }.distinct().size)
        assertEquals(1, structural.map { it.signedWeightSumNanoAmps }.distinct().size)

        val summary = writeSummary(observations)
        val distributions = writeDistributions(observations)
        val structure = writeStructure(structural)
        val directional = writeDirectionalContrasts(observations)
        println("SNN_SENSORIMOTOR_AUDIT_SUMMARY=${summary.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_AUDIT_DISTRIBUTION=${distributions.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_AUDIT_STRUCTURE=${structure.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_AUDIT_OBSERVATIONS=${observations.size}")
        println("SNN_SENSORIMOTOR_AUDIT_STRUCTURAL_MOTOR_INPUT_EDGES_PER_GROUP=${structural.first().excitatoryEdges + structural.first().inhibitoryEdges}")
        println("SNN_SENSORIMOTOR_AUDIT_SIGNED_INPUT_NA_PER_GROUP=${structural.first().signedWeightSumNanoAmps}")
    }

    private fun runCondition(
        bundle: Network200,
        condition: Condition,
        mode: ProjectionMode,
    ): Observation {
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val network = SpikingNeuralNetwork(deltaTimeMs = DELTA_TIME_MS)
        bundle.neuronIds.forEach { network.addNeuron(LifNeuron(it)) }
        val synapses = bundle.synapses.filterNot { synapse ->
            mode == ProjectionMode.ABLATE_ASSOCIATIVE_TO_MOTOR &&
                indexById.getValue(synapse.sourceNeuronId) in ASSOCIATIVE_RANGE &&
                indexById.getValue(synapse.targetNeuronId) in MOTOR_RANGE
        }
        synapses.forEach(network::addSynapse)

        val encoder = SpatialPerceptionEncoder(bundle.neuronIds)
        val spikes = IntArray(bundle.neuronCount)
        val recruited = IntArray(NetworkPopulationLayout.SENSORY_NEURON_COUNT)
        repeat(WARMUP_STEPS) { network.advanceStep() }

        var recruitedSamples = 0
        repeat(RECORDING_STEPS) { sample ->
            val encoding = encoder.encodeDetailed(
                MotorState(positionX = 0.5, positionY = 0.5, velocityX = condition.velocityX),
            )
            recruitedSamples += encoding.totalRecruited
            encoding.recruitedNeuronIds.forEach { id ->
                recruited[indexById.getValue(id)]++
            }
            if (encoding.recruitedNeuronIds.isNotEmpty()) {
                network.scheduleStimulus(
                    ExternalStimulus(
                        id = "transmission-audit-${bundle.topologySeed}-${condition.name}-${mode.name}-$sample",
                        targetNeuronIds = encoding.recruitedNeuronIds,
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            network.advanceStep().forEach { event ->
                indexById[event.neuronId]?.let { spikes[it]++ }
            }
        }
        val recruitedValues = recruited.toList()
        val totalRecruited = recruitedValues.sum()
        return Observation(
            seed = bundle.topologySeed,
            condition = condition,
            mode = mode,
            synapseCount = synapses.size,
            recruitedSamples = recruitedSamples,
            recruitedUniqueNeurons = recruited.count { it > 0 },
            recruitedTopNeuronFraction = if (totalRecruited == 0) 0.0
                else recruited.maxOrNull()!!.toDouble() / totalRecruited,
            spikesByNeuron = spikes,
            recruitedByNeuron = recruited,
        )
    }

    private data class StructuralRow(
        val population: String,
        val excitatoryEdges: Int,
        val inhibitoryEdges: Int,
        val signedWeightSumNanoAmps: Double,
        val directSensoryEdges: Int,
    )

    private fun buildStructuralAudit(): List<StructuralRow> {
        val bundle = Network200Factory.create(
            seed = 93_101L,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = NetworkPopulationLayout.sphere500(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_V1,
        )
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        return MOTOR_GROUPS.map { (name, range) ->
            val incoming = bundle.synapses.filter { indexById.getValue(it.targetNeuronId) in range }
            StructuralRow(
                population = name,
                excitatoryEdges = incoming.count { it.type == SynapseType.EXCITATORY },
                inhibitoryEdges = incoming.count { it.type == SynapseType.INHIBITORY },
                signedWeightSumNanoAmps = incoming.sumOf { it.signedWeightNanoAmps },
                directSensoryEdges = bundle.synapses.count {
                    indexById.getValue(it.sourceNeuronId) in SENSORY_RANGE &&
                        indexById.getValue(it.targetNeuronId) in range
                },
            )
        }
    }

    private fun motorSpikeCount(spikes: IntArray): Int = MOTOR_RANGE.sumOf { spikes[it] }

    private fun distributions(row: Observation): List<Distribution> {
        val seconds = RECORDING_STEPS * DELTA_TIME_MS / 1_000.0
        return POPULATION_GROUPS.map { (name, indices) ->
            val counts = indices.map { row.spikesByNeuron[it] }
            val sortedRates = counts.map { it / seconds }.sorted()
            val total = counts.sum()
            val topCount = counts.sortedDescending().take(ceil(counts.size * 0.10).toInt()).sum()
            Distribution(
                population = name,
                activeNeurons = counts.count { it > 0 },
                spikeCount = total,
                maxRateHz = sortedRates.lastOrNull() ?: 0.0,
                p95RateHz = sortedRates.getOrElse((sortedRates.size * 0.95).toInt().coerceAtMost(sortedRates.lastIndex)) { 0.0 },
                topTenPercentSpikeFraction = if (total == 0) 0.0 else topCount.toDouble() / total,
            )
        }
    }

    private fun writeSummary(rows: List<Observation>): Path {
        val csv = buildString {
            appendLine("seed,condition,projection_mode,synapse_count,recruited_samples,recruited_unique_neurons,recruited_top_neuron_fraction,sensory_rate_hz,associative_e_rate_hz,associative_i_rate_hz,motor_left_rate_hz,motor_right_rate_hz,motor_up_rate_hz,motor_down_rate_hz,horizontal_balance_hz,vertical_balance_hz,motor_spikes")
            rows.forEach { row ->
                val rates = POPULATION_GROUPS.mapValues { (_, indices) ->
                    indices.sumOf { row.spikesByNeuron[it] }.toDouble() /
                        (indices.count() * RECORDING_STEPS * DELTA_TIME_MS / 1_000.0)
                }
                appendLine(listOf(
                    row.seed, row.condition.name, row.mode.name, row.synapseCount,
                    row.recruitedSamples, row.recruitedUniqueNeurons, row.recruitedTopNeuronFraction,
                    rates.getValue("SENSORY"), rates.getValue("ASSOCIATIVE_E"), rates.getValue("ASSOCIATIVE_I"),
                    rates.getValue("MOTOR_LEFT"), rates.getValue("MOTOR_RIGHT"),
                    rates.getValue("MOTOR_UP"), rates.getValue("MOTOR_DOWN"),
                    rates.getValue("MOTOR_RIGHT") - rates.getValue("MOTOR_LEFT"),
                    rates.getValue("MOTOR_DOWN") - rates.getValue("MOTOR_UP"),
                    motorSpikeCount(row.spikesByNeuron),
                ).joinToString(","))
            }
        }
        return writeReport(SUMMARY_FILE, csv)
    }

    private fun writeDistributions(rows: List<Observation>): Path {
        val csv = buildString {
            appendLine("seed,condition,projection_mode,population,active_neurons,spike_count,max_rate_hz,p95_rate_hz,top_ten_percent_spike_fraction")
            rows.forEach { row ->
                distributions(row).forEach { d ->
                    appendLine(listOf(
                        row.seed, row.condition.name, row.mode.name, d.population,
                        d.activeNeurons, d.spikeCount, d.maxRateHz, d.p95RateHz,
                        d.topTenPercentSpikeFraction,
                    ).joinToString(","))
                }
            }
        }
        return writeReport(DISTRIBUTION_FILE, csv)
    }


    private fun writeDirectionalContrasts(rows: List<Observation>): Path {
        val csv = buildString {
            appendLine("seed,projection_mode,speed,leftward_input_motor_left_hz,rightward_input_motor_left_hz,delta_motor_left_hz,leftward_input_motor_right_hz,rightward_input_motor_right_hz,delta_motor_right_hz,leftward_input_motor_up_hz,rightward_input_motor_up_hz,delta_motor_up_hz,leftward_input_motor_down_hz,rightward_input_motor_down_hz,delta_motor_down_hz,delta_horizontal_balance_hz,delta_vertical_balance_hz")
            rows.groupBy { it.seed to it.mode }.forEach { (key, paired) ->
                listOf(
                    "SLOW" to (Condition.SLOW_LEFT to Condition.SLOW_RIGHT),
                    "FAST" to (Condition.FAST_LEFT to Condition.FAST_RIGHT),
                ).forEach { (speed, conditions) ->
                    val leftInput = paired.single { it.condition == conditions.first }
                    val rightInput = paired.single { it.condition == conditions.second }
                    fun rate(row: Observation, population: String): Double {
                        val indices = POPULATION_GROUPS.getValue(population)
                        return indices.sumOf { row.spikesByNeuron[it] }.toDouble() /
                            (indices.count() * RECORDING_STEPS * DELTA_TIME_MS / 1_000.0)
                    }
                    val leftRates = MOTOR_GROUPS.map { (name, _) -> rate(leftInput, name) }
                    val rightRates = MOTOR_GROUPS.map { (name, _) -> rate(rightInput, name) }
                    val deltas = leftRates.zip(rightRates) { left, right -> left - right }
                    val leftHorizontal = leftRates[1] - leftRates[0]
                    val rightHorizontal = rightRates[1] - rightRates[0]
                    val leftVertical = leftRates[3] - leftRates[2]
                    val rightVertical = rightRates[3] - rightRates[2]
                    appendLine(listOf(
                        key.first, key.second.name, speed,
                        leftRates[0], rightRates[0], deltas[0],
                        leftRates[1], rightRates[1], deltas[1],
                        leftRates[2], rightRates[2], deltas[2],
                        leftRates[3], rightRates[3], deltas[3],
                        leftHorizontal - rightHorizontal,
                        leftVertical - rightVertical,
                    ).joinToString(","))
                }
            }
        }
        return writeReport(DIRECTIONAL_FILE, csv)
    }

    private fun writeStructure(rows: List<StructuralRow>): Path {
        val csv = buildString {
            appendLine("motor_population,excitatory_incoming_edges,inhibitory_incoming_edges,signed_input_weight_sum_nA,direct_sensory_edges")
            rows.forEach { row ->
                appendLine(listOf(
                    row.population, row.excitatoryEdges, row.inhibitoryEdges,
                    row.signedWeightSumNanoAmps, row.directSensoryEdges,
                ).joinToString(","))
            }
        }
        return writeReport(STRUCTURE_FILE, csv)
    }

    private fun writeReport(fileName: String, content: String): Path {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(fileName).also { Files.writeString(it, content) }
    }

    private companion object {
        const val DELTA_TIME_MS = 1.0
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 400
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val SUMMARY_FILE = "sensorimotor-transmission-audit-summary.csv"
        const val DISTRIBUTION_FILE = "sensorimotor-transmission-audit-distribution.csv"
        const val STRUCTURE_FILE = "sensorimotor-transmission-audit-structure.csv"
        const val DIRECTIONAL_FILE = "sensorimotor-transmission-audit-directional-contrasts.csv"
        val SENSORY_RANGE = 0 until 96
        val MOTOR_RANGE = 96 until 208
        val ASSOCIATIVE_RANGE = 208 until 500
        val MOTOR_GROUPS = listOf(
            "MOTOR_LEFT" to (96 until 124),
            "MOTOR_RIGHT" to (124 until 152),
            "MOTOR_UP" to (152 until 180),
            "MOTOR_DOWN" to (180 until 208),
        )
        val POPULATION_GROUPS = linkedMapOf(
            "SENSORY" to (0 until 96),
            "ASSOCIATIVE_E" to (208 until 350),
            "ASSOCIATIVE_I" to (350 until 500),
            "MOTOR_LEFT" to (96 until 124),
            "MOTOR_RIGHT" to (124 until 152),
            "MOTOR_UP" to (152 until 180),
            "MOTOR_DOWN" to (180 until 208),
        )
    }
}

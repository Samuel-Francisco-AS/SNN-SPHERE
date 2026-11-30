package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Final topology-only audit of the exact sensory cohorts used by the causal
 * probe and by SpatialPerceptionEncoder's prefix recruitment.
 *
 * No network dynamics, parameters, topology, or plasticity are changed.
 * Structural signed-weight sums are not delivered currents: they assume all
 * listed presynaptic sources spike together and ignore timing/state.
 */
class SensorimotorTargetStructuralAuditTest {
    private data class TargetCohort(
        val name: String,
        val targetIds: Set<String>,
        val channelMix: String,
    )

    private data class PathKey(val firstHopPopulation: String, val hopCount: Int)

    private data class SourcePaths(
        val endpoints: Map<PathKey, Set<String>>,
    )

    private data class CohortRow(
        val seed: Long,
        val cohort: String,
        val targetCount: Int,
        val targetExcitatory: Int,
        val targetInhibitory: Int,
        val targetChannelMix: String,
        val motorPopulation: String,
        val motorNeuronCount: Int,
        val directSynapses: Int,
        val directExcitatorySynapses: Int,
        val directInhibitorySynapses: Int,
        val directExcitatoryWeightNanoAmps: Double,
        val directInhibitoryWeightNanoAmps: Double,
        val directSignedWeightSumNanoAmps: Double,
        val reachableMotorNeuronsOneHop: Int,
        val motorMeanIncomingExcitatory: Double,
        val motorMeanIncomingInhibitory: Double,
        val motorMeanIncomingSignedWeightNanoAmps: Double,
    )

    private data class PathRow(
        val seed: Long,
        val cohort: String,
        val motorPopulation: String,
        val hopCount: Int,
        val firstHopPopulation: String,
        val uniqueMotorEndpoints: Int,
    )

    private data class MotorInputRow(
        val seed: Long,
        val motorPopulation: String,
        val neuronCount: Int,
        val meanExcitatoryInDegree: Double,
        val sdExcitatoryInDegree: Double,
        val minExcitatoryInDegree: Int,
        val maxExcitatoryInDegree: Int,
        val meanInhibitoryInDegree: Double,
        val sdInhibitoryInDegree: Double,
        val minInhibitoryInDegree: Int,
        val maxInhibitoryInDegree: Int,
        val meanTotalInDegree: Double,
        val sdTotalInDegree: Double,
        val meanSignedWeightSumNanoAmps: Double,
        val sdSignedWeightSumNanoAmps: Double,
    )

    @Test
    fun writesExactTargetCompositionDirectOutputPathsAndMotorInputAsymmetry() {
        val cohortRows = ArrayList<CohortRow>()
        val pathRows = ArrayList<PathRow>()
        val motorInputRows = ArrayList<MotorInputRow>()

        SEEDS.forEach { seed ->
            val bundle = Network200Factory.create(
                seed = seed,
                profile = NetworkDynamicsProfile.COMBINED_DAMPING,
                neuronCount = Network200Factory.LARGE_NETWORK_NEURON_COUNT,
                spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
            )
            val orderedIds = bundle.neuronPolarities.keys.toList()
            val sensoryIds = orderedIds.take(SENSORY_NEURON_COUNT)
            val motorIds = orderedIds.drop(SENSORY_NEURON_COUNT)
            val sensoryChannelById = sensoryIds.withIndex().associate { (index, id) ->
                id to SENSORY_CHANNELS[index / NEURONS_PER_CHANNEL]
            }
            val motorPopulationById = motorIds.withIndex().associate { (index, id) ->
                id to MOTOR_POPULATIONS[index % MOTOR_POPULATIONS.size]
            }
            val motorGroups = MOTOR_POPULATIONS.associateWith { population ->
                motorIds.filter { motorPopulationById[it] == population }.toSet()
            }
            val outgoing = bundle.synapses.groupBy { it.sourceNeuronId }
            val incoming = bundle.synapses.groupBy { it.targetNeuronId }

            val cohorts = buildCohorts(sensoryIds, sensoryChannelById)
            val sourcePaths = sensoryIds.associateWith { source ->
                calculateSourcePaths(
                    source = source,
                    outgoing = outgoing,
                    motorPopulationById = motorPopulationById,
                    sensoryChannelById = sensoryChannelById,
                )
            }

            motorGroups.forEach { (population, ids) ->
                val perNeuron = ids.map { targetId ->
                    val synapses = incoming[targetId].orEmpty()
                    val excitatory = synapses.count { it.type == SynapseType.EXCITATORY }
                    val inhibitory = synapses.count { it.type == SynapseType.INHIBITORY }
                    val signedWeight = synapses.sumOf { it.signedWeightNanoAmps }
                    Triple(excitatory, inhibitory, signedWeight)
                }
                val excitatory = perNeuron.map { it.first.toDouble() }
                val inhibitory = perNeuron.map { it.second.toDouble() }
                val total = perNeuron.map { (it.first + it.second).toDouble() }
                val signed = perNeuron.map { it.third }
                motorInputRows += MotorInputRow(
                    seed = seed,
                    motorPopulation = population,
                    neuronCount = ids.size,
                    meanExcitatoryInDegree = excitatory.average(),
                    sdExcitatoryInDegree = sampleSd(excitatory),
                    minExcitatoryInDegree = excitatory.min().toInt(),
                    maxExcitatoryInDegree = excitatory.max().toInt(),
                    meanInhibitoryInDegree = inhibitory.average(),
                    sdInhibitoryInDegree = sampleSd(inhibitory),
                    minInhibitoryInDegree = inhibitory.min().toInt(),
                    maxInhibitoryInDegree = inhibitory.max().toInt(),
                    meanTotalInDegree = total.average(),
                    sdTotalInDegree = sampleSd(total),
                    meanSignedWeightSumNanoAmps = signed.average(),
                    sdSignedWeightSumNanoAmps = sampleSd(signed),
                )
            }

            cohorts.forEach { cohort ->
                val targetExcitatory = cohort.targetIds.count {
                    bundle.neuronPolarities.getValue(it) == NeuronPolarity.EXCITATORY
                }
                val targetInhibitory = cohort.targetIds.size - targetExcitatory
                motorGroups.forEach { (motorPopulation, motorSet) ->
                    val direct = cohort.targetIds.flatMap { outgoing[it].orEmpty() }
                        .filter { it.targetNeuronId in motorSet }
                    val directExcitatory = direct.filter { it.type == SynapseType.EXCITATORY }
                    val directInhibitory = direct.filter { it.type == SynapseType.INHIBITORY }
                    val oneHopTargets = direct.map { it.targetNeuronId }.toSet()
                    cohortRows += CohortRow(
                        seed = seed,
                        cohort = cohort.name,
                        targetCount = cohort.targetIds.size,
                        targetExcitatory = targetExcitatory,
                        targetInhibitory = targetInhibitory,
                        targetChannelMix = cohort.channelMix,
                        motorPopulation = motorPopulation,
                        motorNeuronCount = motorSet.size,
                        directSynapses = direct.size,
                        directExcitatorySynapses = directExcitatory.size,
                        directInhibitorySynapses = directInhibitory.size,
                        directExcitatoryWeightNanoAmps = directExcitatory.sumOf { it.weightNanoAmps },
                        directInhibitoryWeightNanoAmps = directInhibitory.sumOf { it.weightNanoAmps },
                        directSignedWeightSumNanoAmps = direct.sumOf { it.signedWeightNanoAmps },
                        reachableMotorNeuronsOneHop = oneHopTargets.size,
                        motorMeanIncomingExcitatory = motorInputRows.last {
                            it.seed == seed && it.motorPopulation == motorPopulation
                        }.meanExcitatoryInDegree,
                        motorMeanIncomingInhibitory = motorInputRows.last {
                            it.seed == seed && it.motorPopulation == motorPopulation
                        }.meanInhibitoryInDegree,
                        motorMeanIncomingSignedWeightNanoAmps = motorInputRows.last {
                            it.seed == seed && it.motorPopulation == motorPopulation
                        }.meanSignedWeightSumNanoAmps,
                    )

                    for (hopCount in 2..3) {
                        val endpointsByFirstHop = cohort.targetIds
                            .flatMap { sourcePaths.getValue(it).endpoints.entries }
                            .filter { it.key.hopCount == hopCount }
                            .groupBy { it.key.firstHopPopulation }
                        endpointsByFirstHop.forEach { (firstHopPopulation, entries) ->
                            val endpoints = entries.flatMap { it.value }
                                .filter { it in motorSet }
                                .toSet()
                            if (endpoints.isNotEmpty()) {
                                pathRows += PathRow(
                                    seed = seed,
                                    cohort = cohort.name,
                                    motorPopulation = motorPopulation,
                                    hopCount = hopCount,
                                    firstHopPopulation = firstHopPopulation,
                                    uniqueMotorEndpoints = endpoints.size,
                                )
                            }
                        }
                    }
                }
            }
        }

        assertEquals(SEEDS.size * COHORTS_PER_SEED * MOTOR_POPULATIONS.size, cohortRows.size)
        assertEquals(SEEDS.size * MOTOR_POPULATIONS.size, motorInputRows.size)
        assertTrue(cohortRows.all {
            it.targetCount > 0 &&
                it.targetExcitatory + it.targetInhibitory == it.targetCount &&
                it.directSynapses == it.directExcitatorySynapses + it.directInhibitorySynapses &&
                it.directSignedWeightSumNanoAmps.isFinite()
        })
        assertTrue(pathRows.all { it.hopCount in 2..3 && it.uniqueMotorEndpoints > 0 })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val cohortPath = directory.resolve(COHORT_REPORT)
        val pathPath = directory.resolve(PATH_REPORT)
        val motorPath = directory.resolve(MOTOR_REPORT)
        Files.writeString(cohortPath, writeCohortCsv(cohortRows))
        Files.writeString(pathPath, writePathCsv(pathRows))
        Files.writeString(motorPath, writeMotorCsv(motorInputRows))

        println("SNN_SENSORIMOTOR_TARGET_AUDIT_COHORTS=${cohortRows.size}")
        println("SNN_SENSORIMOTOR_TARGET_AUDIT_PATH_ROWS=${pathRows.size}")
        println("SNN_SENSORIMOTOR_TARGET_AUDIT_MOTOR_ROWS=${motorInputRows.size}")
        println("SNN_SENSORIMOTOR_TARGET_AUDIT_COHORT_REPORT=${cohortPath.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_TARGET_AUDIT_PATH_REPORT=${pathPath.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_TARGET_AUDIT_MOTOR_REPORT=${motorPath.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_TARGET_AUDIT_SEEDS=${SEEDS.size}")
        println("SNN_SENSORIMOTOR_TARGET_AUDIT_COHORTS_PER_SEED=$COHORTS_PER_SEED")
    }

    private fun buildCohorts(
        sensoryIds: List<String>,
        channelById: Map<String, String>,
    ): List<TargetCohort> {
        val cohorts = mutableListOf<TargetCohort>()
        SENSORY_CHANNELS.forEachIndexed { channelIndex, channel ->
            val channelIds = sensoryIds.drop(channelIndex * NEURONS_PER_CHANNEL)
                .take(NEURONS_PER_CHANNEL)
            for (prefixSize in 1..NEURONS_PER_CHANNEL) {
                val ids = channelIds.take(prefixSize).toSet()
                cohorts += TargetCohort(
                    name = "ENCODER_${channel}_PREFIX_$prefixSize",
                    targetIds = ids,
                    channelMix = "$channel:$prefixSize",
                )
            }
        }

        // Exact sets used by SensorimotorCausalityExperimentTest.
        cohorts += TargetCohort(
            name = "POSITION_LEFT",
            targetIds = sensoryIds.take(NEURONS_PER_CHANNEL).toSet(),
            channelMix = "POSITION_LEFT:$NEURONS_PER_CHANNEL",
        )
        cohorts += TargetCohort(
            name = "POSITION_RIGHT",
            targetIds = sensoryIds.drop(NEURONS_PER_CHANNEL).take(NEURONS_PER_CHANNEL).toSet(),
            channelMix = "POSITION_RIGHT:$NEURONS_PER_CHANNEL",
        )
        val nonDirectional = (0 until NON_DIRECTIONAL_TARGET_COUNT)
            .map { index -> sensoryIds[index * NON_DIRECTIONAL_INDEX_STRIDE] }
            .toSet()
        val mix = nonDirectional.groupingBy { channelById.getValue(it) }.eachCount()
            .entries.sortedBy { SENSORY_CHANNELS.indexOf(it.key) }
            .joinToString(";") { "${it.key}:${it.value}" }
        cohorts += TargetCohort(
            name = "NON_DIRECTIONAL_EXACT_INDEX_STRIDE_12",
            targetIds = nonDirectional,
            channelMix = mix,
        )
        return cohorts
    }

    /**
     * For each source neuron, records unique motor endpoints reached in exactly
     * two or three directed edges, grouped by the population of the first
     * intermediate neuron. Endpoints can occur in more than one group.
     */
    private fun calculateSourcePaths(
        source: String,
        outgoing: Map<String, List<Synapse>>,
        motorPopulationById: Map<String, String>,
        sensoryChannelById: Map<String, String>,
    ): SourcePaths {
        val endpoints = HashMap<PathKey, MutableSet<String>>()
        outgoing[source].orEmpty().forEach { firstSynapse ->
            val first = firstSynapse.targetNeuronId
            val firstPopulation = sensoryChannelById[first]
                ?: motorPopulationById[first]
                ?: "OTHER"
            outgoing[first].orEmpty().forEach secondLoop@ { secondSynapse ->
                val second = secondSynapse.targetNeuronId
                if (second == source) return@secondLoop
                motorPopulationById[second]?.let { motorPopulation ->
                    endpoints.getOrPut(PathKey(firstPopulation, 2)) { linkedSetOf() } += second
                }
                outgoing[second].orEmpty().forEach { thirdSynapse ->
                    val third = thirdSynapse.targetNeuronId
                    if (third != source && third != first && third in motorPopulationById) {
                        endpoints.getOrPut(PathKey(firstPopulation, 3)) { linkedSetOf() } += third
                    }
                }
            }
        }
        return SourcePaths(endpoints.mapValues { it.value.toSet() })
    }

    private fun sampleSd(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        return sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
    }

    private fun writeCohortCsv(rows: List<CohortRow>): String = buildString {
        appendLine(
            "seed,target_cohort,target_count,target_excitatory,target_inhibitory,target_channel_mix," +
                "motor_population,motor_neurons,direct_synapses,direct_excitatory_synapses," +
                "direct_inhibitory_synapses,direct_excitatory_weight_nA,direct_inhibitory_weight_nA," +
                "direct_signed_weight_sum_nA_all_targets_spike,reachable_motor_neurons_1_hop," +
                "motor_mean_incoming_excitatory_degree,motor_mean_incoming_inhibitory_degree," +
                "motor_mean_incoming_signed_weight_sum_nA",
        )
        rows.forEach { row ->
            appendLine(
                listOf(
                    row.seed, row.cohort, row.targetCount, row.targetExcitatory, row.targetInhibitory,
                    row.targetChannelMix, row.motorPopulation, row.motorNeuronCount, row.directSynapses,
                    row.directExcitatorySynapses, row.directInhibitorySynapses,
                    row.directExcitatoryWeightNanoAmps, row.directInhibitoryWeightNanoAmps,
                    row.directSignedWeightSumNanoAmps, row.reachableMotorNeuronsOneHop,
                    row.motorMeanIncomingExcitatory, row.motorMeanIncomingInhibitory,
                    row.motorMeanIncomingSignedWeightNanoAmps,
                ).joinToString(","),
            )
        }
    }

    private fun writePathCsv(rows: List<PathRow>): String = buildString {
        appendLine(
            "seed,target_cohort,motor_population,path_length_edges,first_intermediate_population," +
                "unique_motor_endpoints",
        )
        rows.forEach { row ->
            appendLine(
                listOf(
                    row.seed, row.cohort, row.motorPopulation, row.hopCount,
                    row.firstHopPopulation, row.uniqueMotorEndpoints,
                ).joinToString(","),
            )
        }
    }

    private fun writeMotorCsv(rows: List<MotorInputRow>): String = buildString {
        appendLine(
            "seed,motor_population,neuron_count,mean_excitatory_in_degree,sd_excitatory_in_degree," +
                "min_excitatory_in_degree,max_excitatory_in_degree,mean_inhibitory_in_degree," +
                "sd_inhibitory_in_degree,min_inhibitory_in_degree,max_inhibitory_in_degree," +
                "mean_total_in_degree,sd_total_in_degree,mean_signed_weight_sum_nA,sd_signed_weight_sum_nA",
        )
        rows.forEach { row ->
            appendLine(
                listOf(
                    row.seed, row.motorPopulation, row.neuronCount, row.meanExcitatoryInDegree,
                    row.sdExcitatoryInDegree, row.minExcitatoryInDegree, row.maxExcitatoryInDegree,
                    row.meanInhibitoryInDegree, row.sdInhibitoryInDegree,
                    row.minInhibitoryInDegree, row.maxInhibitoryInDegree,
                    row.meanTotalInDegree, row.sdTotalInDegree,
                    row.meanSignedWeightSumNanoAmps, row.sdSignedWeightSumNanoAmps,
                ).joinToString(","),
            )
        }
    }

    private companion object {
        const val SENSORY_NEURON_COUNT = 96
        const val NEURONS_PER_CHANNEL = 8
        const val NON_DIRECTIONAL_TARGET_COUNT = 8
        const val NON_DIRECTIONAL_INDEX_STRIDE = 12
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val COHORTS_PER_SEED = 12 * NEURONS_PER_CHANNEL + 3
        const val COHORT_REPORT = "sensorimotor-target-structural-audit.csv"
        const val PATH_REPORT = "sensorimotor-target-path-audit.csv"
        const val MOTOR_REPORT = "sensorimotor-motor-input-asymmetry.csv"
        val SEEDS = (91_201L..91_230L).toList()
        val SENSORY_CHANNELS = listOf(
            "POSITION_LEFT", "POSITION_RIGHT", "POSITION_TOP", "POSITION_BOTTOM",
            "VELOCITY_LEFT", "VELOCITY_RIGHT", "VELOCITY_UP", "VELOCITY_DOWN",
            "BOUNDARY_LEFT", "BOUNDARY_RIGHT", "BOUNDARY_TOP", "BOUNDARY_BOTTOM",
        )
        val MOTOR_POPULATIONS = listOf("LEFT", "RIGHT", "UP", "DOWN")
    }
}

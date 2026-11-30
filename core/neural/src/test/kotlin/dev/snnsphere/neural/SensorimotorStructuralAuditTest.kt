package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Structural audit of the exact sensory and motor allocations used by Android.
 *
 * It reports directed synapses and shortest-path reachability up to three edges.
 * This is a topology-only measurement: it does not claim that a structural path
 * is dynamically effective or that information is transmitted along it.
 */
class SensorimotorStructuralAuditTest {
    private data class Population(
        val name: String,
        val neuronIds: Set<String>,
    )

    private data class AuditRow(
        val seed: Long,
        val sensoryChannel: String,
        val motorPopulation: String,
        val sensoryNeuronCount: Int,
        val sensoryExcitatoryCount: Int,
        val sensoryInhibitoryCount: Int,
        val motorNeuronCount: Int,
        val motorExcitatoryCount: Int,
        val motorInhibitoryCount: Int,
        val directSynapses: Int,
        val directExcitatorySynapses: Int,
        val directInhibitorySynapses: Int,
        val reachableAtOneHop: Int,
        val reachableAtTwoHops: Int,
        val reachableAtThreeHops: Int,
        val reachableWithinThreeHops: Int,
        val meanMotorInDegree: Double,
        val meanMotorExcitatoryInDegree: Double,
        val meanMotorInhibitoryInDegree: Double,
    )

    private data class SummaryRow(
        val sensoryChannel: String,
        val motorPopulation: String,
        val seedCount: Int,
        val meanDirectSynapses: Double,
        val standardDeviationDirectSynapses: Double,
        val meanReachableAtOneHop: Double,
        val meanReachableAtTwoHops: Double,
        val meanReachableAtThreeHops: Double,
        val meanReachableWithinThreeHops: Double,
        val meanMotorReachabilityFraction: Double,
        val meanMotorInDegree: Double,
        val meanMotorExcitatoryInDegree: Double,
        val meanMotorInhibitoryInDegree: Double,
    )

    @Test
    fun writesStructuralConnectivityAndThreeHopReachabilityForThirtySeeds() {
        val rows = SEEDS.flatMap(::auditSeed)
        assertEquals(SEEDS.size * SENSORY_CHANNELS.size * MOTOR_POPULATIONS.size, rows.size)
        assertTrue(rows.all {
            it.directSynapses == it.directExcitatorySynapses + it.directInhibitorySynapses &&
                it.reachableWithinThreeHops in 0..it.motorNeuronCount &&
                it.meanMotorInDegree.isFinite()
        })

        val report = writeReport(rows)
        val summary = summarize(rows)
        assertEquals(SENSORY_CHANNELS.size * MOTOR_POPULATIONS.size, summary.size)
        assertTrue(summary.all { it.seedCount == SEEDS.size })
        val summaryReport = writeSummaryReport(summary)
        println("SNN_SENSORIMOTOR_STRUCTURAL_AUDIT=${report.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_STRUCTURAL_AUDIT_SUMMARY=${summaryReport.toAbsolutePath()}")
        println("SNN_SENSORIMOTOR_STRUCTURAL_AUDIT_SEEDS=${SEEDS.size}")
        println("SNN_SENSORIMOTOR_STRUCTURAL_AUDIT_ROWS=${rows.size}")
        println("SNN_SENSORIMOTOR_STRUCTURAL_AUDIT_DIRECT_SYNAPSES_MEAN=${rows.map { it.directSynapses }.average()}")
        println("SNN_SENSORIMOTOR_STRUCTURAL_AUDIT_MOTOR_REACHABILITY_3_HOPS_MEAN=${rows.map { it.reachableWithinThreeHops.toDouble() / it.motorNeuronCount }.average()}")
    }

    private fun summarize(rows: List<AuditRow>): List<SummaryRow> =
        rows.groupBy { it.sensoryChannel to it.motorPopulation }.map { (key, group) ->
            val direct = group.map { it.directSynapses.toDouble() }
            SummaryRow(
                sensoryChannel = key.first,
                motorPopulation = key.second,
                seedCount = group.size,
                meanDirectSynapses = direct.average(),
                standardDeviationDirectSynapses = standardDeviation(direct),
                meanReachableAtOneHop = group.map { it.reachableAtOneHop.toDouble() }.average(),
                meanReachableAtTwoHops = group.map { it.reachableAtTwoHops.toDouble() }.average(),
                meanReachableAtThreeHops = group.map { it.reachableAtThreeHops.toDouble() }.average(),
                meanReachableWithinThreeHops = group.map { it.reachableWithinThreeHops.toDouble() }.average(),
                meanMotorReachabilityFraction = group.map {
                    it.reachableWithinThreeHops.toDouble() / it.motorNeuronCount
                }.average(),
                meanMotorInDegree = group.map { it.meanMotorInDegree }.average(),
                meanMotorExcitatoryInDegree = group.map { it.meanMotorExcitatoryInDegree }.average(),
                meanMotorInhibitoryInDegree = group.map { it.meanMotorInhibitoryInDegree }.average(),
            )
        }.sortedWith(compareBy<SummaryRow> { SENSORY_CHANNELS.indexOf(it.sensoryChannel) }
            .thenBy { MOTOR_POPULATIONS.indexOf(it.motorPopulation) })

    private fun standardDeviation(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        return kotlin.math.sqrt(values.sumOf { (it - mean) * (it - mean) } / (values.size - 1))
    }

    private fun auditSeed(seed: Long): List<AuditRow> {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = Network200Factory.LARGE_NETWORK_NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
        )

        // Match NeuralSimulationService exactly: shuffled polarity-map key order,
        // first 96 cells sensory, remaining cells assigned round-robin to 4 motor groups.
        val orderedNeuronIds = bundle.neuronPolarities.keys.toList()
        val sensoryIds = orderedNeuronIds.take(SENSORY_NEURON_COUNT)
        val motorIds = orderedNeuronIds.drop(SENSORY_NEURON_COUNT)
        val sensoryPopulations = SENSORY_CHANNELS.mapIndexed { index, name ->
            Population(name, sensoryIds.drop(index * NEURONS_PER_CHANNEL).take(NEURONS_PER_CHANNEL).toSet())
        }
        val motorPopulations = MOTOR_POPULATIONS.mapIndexed { populationIndex, name ->
            Population(
                name,
                motorIds.filterIndexed { index, _ -> index % MOTOR_POPULATIONS.size == populationIndex }.toSet(),
            )
        }

        val outgoing = HashMap<String, MutableList<String>>(bundle.neuronCount)
        bundle.synapses.forEach { synapse ->
            outgoing.getOrPut(synapse.sourceNeuronId) { mutableListOf() } += synapse.targetNeuronId
        }

        val incomingByTarget = bundle.synapses.groupBy { it.targetNeuronId }
        val incomingByMotor = motorPopulations.associate { population ->
            population.name to population.neuronIds.associateWith { targetId ->
                incomingByTarget[targetId].orEmpty()
            }
        }

        return sensoryPopulations.flatMap { sensory ->
            val distances = shortestDistances(sensory.neuronIds, outgoing, bundle.neuronCount)
            motorPopulations.map { motor ->
                val direct = bundle.synapses.filter {
                    it.sourceNeuronId in sensory.neuronIds && it.targetNeuronId in motor.neuronIds
                }
                val motorIncoming = incomingByMotor.getValue(motor.name).values
                val motorExcitatoryCount = motor.neuronIds.count {
                    bundle.neuronPolarities.getValue(it) == NeuronPolarity.EXCITATORY
                }
                val motorInhibitoryCount = motor.neuronIds.size - motorExcitatoryCount
                val sourceExcitatoryCount = sensory.neuronIds.count {
                    bundle.neuronPolarities.getValue(it) == NeuronPolarity.EXCITATORY
                }
                val sourceInhibitoryCount = sensory.neuronIds.size - sourceExcitatoryCount
                val targetDistances = motor.neuronIds.mapNotNull { distances[it] }
                val inDegrees = motorIncoming.values.map { it.size.toDouble() }
                val excitatoryInDegrees = motorIncoming.values.map { synapses ->
                    synapses.count { it.type == SynapseType.EXCITATORY }.toDouble()
                }
                val inhibitoryInDegrees = motorIncoming.values.map { synapses ->
                    synapses.count { it.type == SynapseType.INHIBITORY }.toDouble()
                }

                AuditRow(
                    seed = seed,
                    sensoryChannel = sensory.name,
                    motorPopulation = motor.name,
                    sensoryNeuronCount = sensory.neuronIds.size,
                    sensoryExcitatoryCount = sourceExcitatoryCount,
                    sensoryInhibitoryCount = sourceInhibitoryCount,
                    motorNeuronCount = motor.neuronIds.size,
                    motorExcitatoryCount = motorExcitatoryCount,
                    motorInhibitoryCount = motorInhibitoryCount,
                    directSynapses = direct.size,
                    directExcitatorySynapses = direct.count { it.type == SynapseType.EXCITATORY },
                    directInhibitorySynapses = direct.count { it.type == SynapseType.INHIBITORY },
                    reachableAtOneHop = targetDistances.count { it == 1 },
                    reachableAtTwoHops = targetDistances.count { it == 2 },
                    reachableAtThreeHops = targetDistances.count { it == 3 },
                    reachableWithinThreeHops = targetDistances.count { it in 1..3 },
                    meanMotorInDegree = inDegrees.average(),
                    meanMotorExcitatoryInDegree = excitatoryInDegrees.average(),
                    meanMotorInhibitoryInDegree = inhibitoryInDegrees.average(),
                )
            }
        }
    }

    private fun shortestDistances(
        sources: Set<String>,
        outgoing: Map<String, List<String>>,
        neuronCount: Int,
    ): Map<String, Int> {
        val distances = IntArray(neuronCount) { -1 }
        val queue = IntArray(neuronCount)
        var head = 0
        var tail = 0
        sources.forEach { source ->
            val index = source.removePrefix("neuron-").toInt()
            if (distances[index] == -1) {
                distances[index] = 0
                queue[tail++] = index
            }
        }

        while (head < tail) {
            val sourceIndex = queue[head++]
            val distance = distances[sourceIndex]
            if (distance >= MAX_PATH_LENGTH) continue
            val sourceId = neuronId(sourceIndex)
            outgoing[sourceId].orEmpty().forEach { targetId ->
                val targetIndex = targetId.removePrefix("neuron-").toInt()
                if (distances[targetIndex] == -1) {
                    distances[targetIndex] = distance + 1
                    queue[tail++] = targetIndex
                }
            }
        }

        return distances.indices.asSequence()
            .filter { distances[it] in 1..MAX_PATH_LENGTH }
            .associate { neuronId(it) to distances[it] }
    }

    private fun writeReport(rows: List<AuditRow>): Path {
        val report = buildString {
            appendLine(
                "row_type,seed,sensory_channel,motor_population,sensory_neurons," +
                    "sensory_excitatory_neurons,sensory_inhibitory_neurons,motor_neurons," +
                    "motor_excitatory_neurons,motor_inhibitory_neurons,direct_synapses," +
                    "direct_excitatory_synapses,direct_inhibitory_synapses,reachable_motor_1_hop," +
                    "reachable_motor_2_hops,reachable_motor_3_hops,reachable_motor_within_3_hops," +
                    "mean_motor_in_degree,mean_motor_excitatory_in_degree,mean_motor_inhibitory_in_degree",
            )
            rows.forEach { row ->
                appendLine(
                    listOf(
                        "POPULATION_PAIR", row.seed, row.sensoryChannel, row.motorPopulation,
                        row.sensoryNeuronCount, row.sensoryExcitatoryCount, row.sensoryInhibitoryCount,
                        row.motorNeuronCount, row.motorExcitatoryCount, row.motorInhibitoryCount,
                        row.directSynapses, row.directExcitatorySynapses, row.directInhibitorySynapses,
                        row.reachableAtOneHop, row.reachableAtTwoHops, row.reachableAtThreeHops,
                        row.reachableWithinThreeHops, row.meanMotorInDegree,
                        row.meanMotorExcitatoryInDegree, row.meanMotorInhibitoryInDegree,
                    ).joinToString(","),
                )
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(REPORT_FILE_NAME).also { Files.writeString(it, report) }
    }

    private fun writeSummaryReport(rows: List<SummaryRow>): Path {
        val report = buildString {
            appendLine(
                "sensory_channel,motor_population,seeds,mean_direct_synapses,sd_direct_synapses," +
                    "mean_reachable_1_hop,mean_reachable_2_hops,mean_reachable_3_hops," +
                    "mean_reachable_within_3_hops,mean_motor_reachability_fraction," +
                    "mean_motor_in_degree,mean_motor_excitatory_in_degree,mean_motor_inhibitory_in_degree",
            )
            rows.forEach { row ->
                appendLine(
                    listOf(
                        row.sensoryChannel, row.motorPopulation, row.seedCount,
                        row.meanDirectSynapses, row.standardDeviationDirectSynapses,
                        row.meanReachableAtOneHop, row.meanReachableAtTwoHops,
                        row.meanReachableAtThreeHops, row.meanReachableWithinThreeHops,
                        row.meanMotorReachabilityFraction, row.meanMotorInDegree,
                        row.meanMotorExcitatoryInDegree, row.meanMotorInhibitoryInDegree,
                    ).joinToString(","),
                )
            }
        }
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(SUMMARY_REPORT_FILE_NAME).also { Files.writeString(it, report) }
    }

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')

    private companion object {
        const val SENSORY_NEURON_COUNT = 96
        const val NEURONS_PER_CHANNEL = 8
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val MAX_PATH_LENGTH = 3
        const val REPORT_FILE_NAME = "sensorimotor-structural-audit.csv"
        const val SUMMARY_REPORT_FILE_NAME = "sensorimotor-structural-audit-summary.csv"
        val SENSORY_CHANNELS = listOf(
            "POSITION_LEFT", "POSITION_RIGHT", "POSITION_TOP", "POSITION_BOTTOM",
            "VELOCITY_LEFT", "VELOCITY_RIGHT", "VELOCITY_UP", "VELOCITY_DOWN",
            "BOUNDARY_LEFT", "BOUNDARY_RIGHT", "BOUNDARY_TOP", "BOUNDARY_BOTTOM",
        )
        val MOTOR_POPULATIONS = listOf("LEFT", "RIGHT", "UP", "DOWN")
        val SEEDS = (91_201L..91_230L).toList()
    }
}

package dev.snnsphere.neural

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Bounded recurrent audit of selected excitatory associative-to-motor synapses
 * in the experimental Sphere-500 directional V2 circuit.
 *
 * Event observation is enabled in all three conditions, including the no-plasticity
 * control, so event counts and weight deltas can be compared on the same topology.
 */
class StdpSphere500RecurrentProjectionAuditTest {
    private enum class Mode { PLASTICITY_DISABLED, ALL_TO_ALL, NEAREST_NEIGHBOR }

    private data class SelectedSynapse(
        val id: String,
        val channel: NetworkNeuronPopulation,
        val sourceId: String,
        val targetId: String,
        val initialWeight: Double,
    )

    private data class SynapseRow(
        val seed: Long,
        val mode: Mode,
        val channel: NetworkNeuronPopulation,
        val synapse: SelectedSynapse,
        val preArrivals: Int,
        val postSpikes: Int,
        val finalWeight: Double,
        val weightDelta: Double,
        val sensoryRateHz: Double,
        val associativeRateHz: Double,
        val motorRateHz: Double,
        val totalMotorSpikes: Int,
    )

    private data class ConditionRow(
        val seed: Long,
        val mode: Mode,
        val totalSynapses: Int,
        val sampledSynapses: Int,
        val totalObservedPreArrivals: Int,
        val totalObservedPostSpikes: Int,
        val changedSampledSynapses: Int,
        val meanSampledWeightDelta: Double,
        val meanAbsoluteSampledWeightDelta: Double,
        val sensoryRateHz: Double,
        val associativeRateHz: Double,
        val motorRateHz: Double,
        val motorLeftRateHz: Double,
        val motorRightRateHz: Double,
        val motorUpRateHz: Double,
        val motorDownRateHz: Double,
        val totalMotorSpikes: Int,
    )

    private class RecordingObserver(private val selectedIds: Set<String>) : StdpEventObserver {
        val events = mutableListOf<StdpObservedEvent>()

        override fun observes(synapseId: String): Boolean = synapseId in selectedIds

        override fun onEvent(event: StdpObservedEvent) {
            events += event
        }
    }

    @Test
    fun auditsSelectedAssociativeToMotorSynapsesUnderRecurrentV2Activity() {
        val synapseRows = mutableListOf<SynapseRow>()
        val conditionRows = mutableListOf<ConditionRow>()

        SEEDS.forEach { seed ->
            Mode.entries.forEach { mode ->
                val (synapses, condition) = runCondition(seed, mode)
                synapseRows += synapses
                conditionRows += condition
            }
        }

        assertEquals(SEEDS.size * Mode.entries.size, conditionRows.size)
        assertEquals(
            SEEDS.size * Mode.entries.size * CHANNELS.size * SAMPLED_SYNAPSES_PER_CHANNEL,
            synapseRows.size,
        )
        assertTrue(conditionRows.all {
            it.totalSynapses > 0 && it.sampledSynapses == CHANNELS.size * SAMPLED_SYNAPSES_PER_CHANNEL &&
                it.meanSampledWeightDelta.isFinite() &&
                it.meanAbsoluteSampledWeightDelta.isFinite() &&
                listOf(it.sensoryRateHz, it.associativeRateHz, it.motorRateHz).all(Double::isFinite)
        })
        assertTrue(conditionRows.filter { it.mode == Mode.PLASTICITY_DISABLED }.all {
            it.changedSampledSynapses == 0 && it.meanSampledWeightDelta == 0.0
        }, "The no-plasticity control must preserve every sampled weight.")
        for (seed in SEEDS) {
            val sampledIdsByMode = synapseRows.filter { it.seed == seed }
                .groupBy { it.mode }
                .mapValues { (_, rows) -> rows.map { it.synapse.id }.toSet() }
            assertEquals(1, sampledIdsByMode.values.toSet().size,
                "All modes must audit the same sampled synapses for seed=$seed")
        }
        assertTrue(conditionRows.all {
            it.totalObservedPreArrivals > 0 && it.totalObservedPostSpikes > 0
        }, "The recurrent protocol must produce observed events in the selected projection.")
        assertTrue(synapseRows.all {
            it.preArrivals >= 0 && it.postSpikes >= 0 &&
                it.finalWeight.isFinite() && it.weightDelta.isFinite()
        })

        val synapseReport = writeSynapseReport(synapseRows)
        val conditionReport = writeConditionReport(conditionRows)
        println("SNN_STDP_SPHERE500_SYNAPSE_REPORT=${synapseReport.toAbsolutePath()}")
        println("SNN_STDP_SPHERE500_CONDITION_REPORT=${conditionReport.toAbsolutePath()}")
        println("SNN_STDP_SPHERE500_CONDITIONS=${conditionRows.size}")
        println("SNN_STDP_SPHERE500_SAMPLED_SYNAPSES=${synapseRows.size}")
    }

    private fun runCondition(
        seed: Long,
        mode: Mode,
    ): Pair<List<SynapseRow>, ConditionRow> {
        val stdp = when (mode) {
            Mode.PLASTICITY_DISABLED -> null
            Mode.ALL_TO_ALL -> StdpConfig(pairingMode = StdpPairingMode.ALL_TO_ALL)
            Mode.NEAREST_NEIGHBOR -> StdpConfig(pairingMode = StdpPairingMode.NEAREST_NEIGHBOR)
        }
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            deltaTimeMs = DELTA_TIME_MS,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = SPONTANEOUS_DRIVE_HZ,
            stdpConfig = stdp,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V2,
        )

        val channelToMotor = mapOf(
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT to NetworkNeuronPopulation.MOTOR_LEFT,
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT to NetworkNeuronPopulation.MOTOR_RIGHT,
            NetworkNeuronPopulation.ASSOCIATIVE_UP to NetworkNeuronPopulation.MOTOR_UP,
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN to NetworkNeuronPopulation.MOTOR_DOWN,
        )
        val selected = channelToMotor.map { (channel, motor) ->
            val sourceIds = bundle.neuronIdsFor(channel).toSet()
            val targetIds = bundle.neuronIdsFor(motor).toSet()
            val candidates = bundle.synapses.asSequence()
                .filter { it.type == SynapseType.EXCITATORY }
                .filter { it.sourceNeuronId in sourceIds && it.targetNeuronId in targetIds }
                .sortedBy { it.id }
                .take(SAMPLED_SYNAPSES_PER_CHANNEL)
                .toList()
            assertEquals(
                SAMPLED_SYNAPSES_PER_CHANNEL,
                candidates.size,
                "Insufficient eligible synapses for $channel -> $motor",
            )
            candidates.map {
                SelectedSynapse(
                    id = it.id,
                    channel = channel,
                    sourceId = it.sourceNeuronId,
                    targetId = it.targetNeuronId,
                    initialWeight = it.weightNanoAmps,
                )
            }
        }.flatten()
        val observer = RecordingObserver(selected.map { it.id }.toSet())
        bundle.network.stdpEventObserver = observer

        val populationByNeuron = bundle.neuronIdsByPopulation.flatMap { (population, ids) ->
            ids.map { it to population }
        }.toMap()
        val spikeCounts = NetworkNeuronPopulation.entries.associateWith { 0 }.toMutableMap()
        val spikesByNeuron = mutableMapOf<String, Int>()
        val sensoryChannels = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
            .take(CHANNELS.size * SENSORY_NEURONS_PER_CHANNEL)
            .chunked(SENSORY_NEURONS_PER_CHANNEL)
        assertEquals(CHANNELS.size, sensoryChannels.size)

        repeat(TOTAL_STEPS) { step ->
            val channelIndex = (step % SUPER_CYCLE_STEPS) / CHANNEL_BLOCK_STEPS
            val withinBlock = step % CHANNEL_BLOCK_STEPS
            if (withinBlock % INPUT_PERIOD_STEPS == 0) {
                bundle.network.scheduleStimulus(
                    ExternalStimulus(
                        id = "stdp-sphere500-$seed-${mode.name}-$step",
                        targetNeuronIds = sensoryChannels[channelIndex].toSet(),
                        currentNanoAmps = SENSORY_CURRENT_NANO_AMPS,
                        startTick = bundle.network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            bundle.network.advanceStep().forEach { spike ->
                spikesByNeuron[spike.neuronId] = spikesByNeuron.getOrDefault(spike.neuronId, 0) + 1
                val population = populationByNeuron[spike.neuronId] ?: return@forEach
                spikeCounts[population] = spikeCounts.getValue(population) + 1
            }
        }

        val rows = selected.map { synapse ->
            val events = observer.events.filter { it.synapseId == synapse.id }
            val preCount = events.count { it.kind == StdpObservedEventKind.PRESYNAPTIC_ARRIVAL }
            val postCount = events.count { it.kind == StdpObservedEventKind.POSTSYNAPTIC_SPIKE }
            assertEquals(
                spikesByNeuron.getOrDefault(synapse.targetId, 0),
                postCount,
                "Observed postsynaptic events must match target spikes for ${synapse.id}",
            )
            val finalWeight = bundle.network.synapseState(synapse.id).weightNanoAmps
            SynapseRow(
                seed = seed,
                mode = mode,
                channel = synapse.channel,
                synapse = synapse,
                preArrivals = preCount,
                postSpikes = postCount,
                finalWeight = finalWeight,
                weightDelta = finalWeight - synapse.initialWeight,
                sensoryRateHz = rate(spikeCounts, NetworkNeuronPopulation.SENSORY,
                    bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY).size),
                associativeRateHz = rate(spikeCounts, synapse.channel,
                    bundle.neuronIdsFor(synapse.channel).size),
                motorRateHz = rate(spikeCounts, channelToMotor.getValue(synapse.channel),
                    bundle.neuronIdsFor(channelToMotor.getValue(synapse.channel)).size),
                totalMotorSpikes = NetworkPopulationLayout.MOTOR_POPULATIONS.sumOf {
                    spikeCounts.getValue(it)
                },
            )
        }

        val deltas = rows.map { it.weightDelta }
        val condition = ConditionRow(
            seed = seed,
            mode = mode,
            totalSynapses = bundle.synapseCount,
            sampledSynapses = selected.size,
            totalObservedPreArrivals = rows.sumOf { it.preArrivals },
            totalObservedPostSpikes = rows.sumOf { it.postSpikes },
            changedSampledSynapses = deltas.count { it != 0.0 },
            meanSampledWeightDelta = deltas.average(),
            meanAbsoluteSampledWeightDelta = deltas.map { kotlin.math.abs(it) }.average(),
            sensoryRateHz = rate(spikeCounts, NetworkNeuronPopulation.SENSORY,
                bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY).size),
            associativeRateHz = NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
                .sumOf { spikeCounts.getValue(it) }.toDouble() /
                (NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS.sumOf {
                    bundle.neuronIdsFor(it).size
                } * TOTAL_STEPS * DELTA_TIME_SECONDS),
            motorRateHz = NetworkPopulationLayout.MOTOR_POPULATIONS.sumOf {
                spikeCounts.getValue(it)
            }.toDouble() /
                (NetworkPopulationLayout.MOTOR_POPULATIONS.sumOf {
                    bundle.neuronIdsFor(it).size
                } * TOTAL_STEPS * DELTA_TIME_SECONDS),
            motorLeftRateHz = rate(spikeCounts, NetworkNeuronPopulation.MOTOR_LEFT,
                bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_LEFT).size),
            motorRightRateHz = rate(spikeCounts, NetworkNeuronPopulation.MOTOR_RIGHT,
                bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_RIGHT).size),
            motorUpRateHz = rate(spikeCounts, NetworkNeuronPopulation.MOTOR_UP,
                bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_UP).size),
            motorDownRateHz = rate(spikeCounts, NetworkNeuronPopulation.MOTOR_DOWN,
                bundle.neuronIdsFor(NetworkNeuronPopulation.MOTOR_DOWN).size),
            totalMotorSpikes = NetworkPopulationLayout.MOTOR_POPULATIONS.sumOf {
                spikeCounts.getValue(it)
            },
        )
        return rows to condition
    }

    private fun rate(
        counts: Map<NetworkNeuronPopulation, Int>,
        population: NetworkNeuronPopulation,
        neuronCount: Int,
    ): Double = counts.getValue(population).toDouble() /
        (neuronCount * TOTAL_STEPS * DELTA_TIME_SECONDS)

    private fun writeSynapseReport(rows: List<SynapseRow>): Path {
        val csv = buildString {
            appendLine(
                "seed,mode,channel,synapse_id,source_neuron,target_neuron,initial_weight_nA," +
                    "pre_arrivals,post_spikes,final_weight_nA,weight_delta_nA," +
                    "sensory_rate_hz,channel_associative_rate_hz,matched_motor_rate_hz,total_motor_spikes",
            )
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.mode.name, row.channel.name, row.synapse.id,
                    row.synapse.sourceId, row.synapse.targetId, row.synapse.initialWeight,
                    row.preArrivals, row.postSpikes, row.finalWeight, row.weightDelta,
                    row.sensoryRateHz, row.associativeRateHz, row.motorRateHz, row.totalMotorSpikes,
                ).joinToString(","))
            }
        }
        return writeReport("stdp-sphere500-recurrent-synapses.csv", csv)
    }

    private fun writeConditionReport(rows: List<ConditionRow>): Path {
        val csv = buildString {
            appendLine(
                "seed,mode,total_synapses,sampled_synapses,observed_pre_arrivals,observed_post_spikes," +
                    "changed_sampled_synapses,mean_sampled_weight_delta_nA,mean_absolute_sampled_weight_delta_nA," +
                    "sensory_rate_hz,associative_rate_hz,motor_rate_hz,motor_left_rate_hz," +
                    "motor_right_rate_hz,motor_up_rate_hz,motor_down_rate_hz,total_motor_spikes",
            )
            rows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.mode.name, row.totalSynapses, row.sampledSynapses,
                    row.totalObservedPreArrivals, row.totalObservedPostSpikes,
                    row.changedSampledSynapses, row.meanSampledWeightDelta,
                    row.meanAbsoluteSampledWeightDelta, row.sensoryRateHz,
                    row.associativeRateHz, row.motorRateHz, row.motorLeftRateHz,
                    row.motorRightRateHz, row.motorUpRateHz, row.motorDownRateHz,
                    row.totalMotorSpikes,
                ).joinToString(","))
            }
        }
        return writeReport("stdp-sphere500-recurrent-conditions.csv", csv)
    }

    private fun writeReport(fileName: String, content: String): Path {
        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        return directory.resolve(fileName).also { Files.writeString(it, content) }
    }

    private companion object {
        const val DELTA_TIME_MS = 1.0
        const val DELTA_TIME_SECONDS = DELTA_TIME_MS / 1_000.0
        const val SPONTANEOUS_DRIVE_HZ = 2.0
        const val SENSORY_CURRENT_NANO_AMPS = 32.0
        const val SENSORY_NEURONS_PER_CHANNEL = 8
        const val SAMPLED_SYNAPSES_PER_CHANNEL = 4
        const val TOTAL_STEPS = 5_000
        const val SUPER_CYCLE_STEPS = 80
        const val CHANNEL_BLOCK_STEPS = 20
        const val INPUT_PERIOD_STEPS = 5
        val CHANNELS = listOf(
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT,
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT,
            NetworkNeuronPopulation.ASSOCIATIVE_UP,
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN,
        )
        val SEEDS = listOf(93_101L, 93_102L, 93_103L, 93_104L, 93_105L, 93_106L)
    }
}

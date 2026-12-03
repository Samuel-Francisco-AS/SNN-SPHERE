package dev.snnsphere.neural

import dev.snnsphere.domain.BeaconSensorEncoder
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.StimulusBeacon
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests whether the natural Beacon-driven motor response depends on its matching
 * associative-to-motor projection. Matching and nonmatching structural ablations
 * are compared against an intact topology with paired seeds.
 *
 * No Actor, Critic, decoder, actuator, movement, reward, or plasticity is involved.
 */
class SensorimotorNaturalBeaconAssociativeMotorSelectiveAblationExperimentTest {
    private data class Direction(
        val name: String,
        val beacon: HabitatPoint,
        val associative: NetworkNeuronPopulation,
        val motor: NetworkNeuronPopulation,
        val nonmatchingAblation: NetworkNeuronPopulation,
    )

    private data class Condition(
        val id: String,
        val direction: Direction?,
        val disabledChannel: NetworkNeuronPopulation?,
    )

    private data class Observation(
        val seed: Long,
        val condition: Condition,
        val sensorySpikes: Int,
        val associativeSpikes: Int,
        val motorSpikes: Int,
        val targetAssociativeHz: Double,
        val otherAssociativeHz: Double,
        val targetMotorHz: Double,
        val offTargetMotorHz: Double,
        val firstAssociativeTick: Int?,
        val firstMotorTick: Int?,
        val matchingProjectionCount: Int,
        val offTargetProjectionCount: Int,
        val disabledProjectionCount: Int,
    )

    private data class StepRow(
        val seed: Long,
        val condition: String,
        val step: Int,
        val sensorySpikes: Int,
        val targetAssociativeSpikes: Int,
        val targetMotorSpikes: Int,
        val offTargetMotorSpikes: Int,
    )

    @Test
    fun naturalBeaconMotorRecruitmentDependsOnMatchingAssociativeProjection() {
        val conditions = buildList {
            add(Condition("CONTROL_NO_BEACON", null, null))
            DIRECTIONS.forEach { direction ->
                add(Condition("${direction.name}_INTACT", direction, null))
                add(Condition("${direction.name}_MATCHING_ABLATED", direction, direction.associative))
                add(Condition("${direction.name}_NONMATCHING_ABLATED", direction, direction.nonmatchingAblation))
            }
        }
        val observations = mutableListOf<Observation>()
        val stepRows = mutableListOf<StepRow>()
        SEEDS.forEach { seed ->
            conditions.forEach { condition ->
                val (observation, steps) = runCondition(seed, condition)
                observations += observation
                stepRows += steps
            }
        }

        assertEquals(SEEDS.size * conditions.size, observations.size)
        assertEquals(SEEDS.size * conditions.size * RECORDING_STEPS, stepRows.size)
        observations.filter { it.condition.direction != null }.forEach { row ->
            val direction = requireNotNull(row.condition.direction)
            assertEquals(0, row.offTargetProjectionCount)
            when (row.condition.disabledChannel) {
                null -> assertTrue(row.matchingProjectionCount > 0)
                direction.associative -> assertEquals(0, row.matchingProjectionCount)
                else -> assertTrue(row.matchingProjectionCount > 0)
            }
        }
        observations.filter { it.condition.disabledChannel != null }.forEach { row ->
            assertEquals(0, row.disabledProjectionCount)
        }
        observations.filter { it.condition.direction != null }.forEach { row ->
            assertTrue(
                row.sensorySpikes > 0,
                "No sensory spikes: seed=${row.seed}, " +
                    "condition=${row.condition.id}, " +
                    "sensorySpikes=${row.sensorySpikes}"
            )

            assertTrue(
                row.targetAssociativeHz > 0.0,
                "No target associative activity: seed=${row.seed}, " +
                    "condition=${row.condition.id}, " +
                    "direction=${row.condition.direction?.name}, " +
                    "targetAssociativeHz=${row.targetAssociativeHz}, " +
                    "sensorySpikes=${row.sensorySpikes}, " +
                    "associativeSpikes=${row.associativeSpikes}, " +
                    "firstAssociativeTick=${row.firstAssociativeTick}"
            )
        }
        assertTrue(observations.filter { it.condition.direction == null }.all {
            it.sensorySpikes == 0 && it.associativeSpikes == 0 && it.motorSpikes == 0
        })
        assertTrue(observations.all {
            listOf(it.targetAssociativeHz, it.otherAssociativeHz, it.targetMotorHz, it.offTargetMotorHz)
                .all(Double::isFinite)
        })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val summary = directory.resolve(SUMMARY_FILE)
        Files.writeString(summary, buildString {
            appendLine(
                "seed,condition,direction,disabled_channel,sensory_spikes,associative_spikes,motor_spikes," +
                    "target_associative_hz,other_associative_hz,target_motor_hz,offtarget_motor_hz," +
                    "first_associative_tick,first_motor_tick,matching_projection_count,offtarget_projection_count,disabled_projection_count",
            )
            observations.forEach { row ->
                appendLine(listOf(
                    row.seed, row.condition.id, row.condition.direction?.name ?: "",
                    row.condition.disabledChannel?.name ?: "", row.sensorySpikes,
                    row.associativeSpikes, row.motorSpikes, row.targetAssociativeHz,
                    row.otherAssociativeHz, row.targetMotorHz, row.offTargetMotorHz,
                    row.firstAssociativeTick ?: "", row.firstMotorTick ?: "",
                    row.matchingProjectionCount, row.offTargetProjectionCount, row.disabledProjectionCount,
                ).joinToString(","))
            }
        })
        val temporal = directory.resolve(STEPS_FILE)
        Files.writeString(temporal, buildString {
            appendLine(
                "seed,condition,recording_step,sensory_spikes,target_associative_spikes," +
                    "target_motor_spikes,offtarget_motor_spikes",
            )
            stepRows.forEach { row ->
                appendLine(listOf(
                    row.seed, row.condition, row.step, row.sensorySpikes,
                    row.targetAssociativeSpikes, row.targetMotorSpikes, row.offTargetMotorSpikes,
                ).joinToString(","))
            }
        })

        observations.filter { it.condition.direction != null }
            .groupBy { it.condition.id }
            .forEach { (condition, rows) ->
                println(
                    "SNN_NATURAL_SELECTIVE_ABLATION condition=$condition " +
                        "target_motor_mean_hz=${rows.map { it.targetMotorHz }.average()} " +
                        "off_target_mean_hz=${rows.map { it.offTargetMotorHz }.average()} " +
                        "matching_projection_mean=${rows.map { it.matchingProjectionCount }.average()}",
                )
            }
        println("SNN_NATURAL_SELECTIVE_ABLATION_ROWS=${observations.size}")
        println("SNN_NATURAL_SELECTIVE_ABLATION_SUMMARY=${summary.toAbsolutePath()}")
        println("SNN_NATURAL_SELECTIVE_ABLATION_STEPS=${temporal.toAbsolutePath()}")
        assertTrue(Files.size(summary) > 0)
        assertTrue(Files.size(temporal) > 0)
    }

    private fun runCondition(seed: Long, condition: Condition): Pair<Observation, List<StepRow>> {
        val profile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.copy(
            id = "sphere-500-v3-natural-selective-${condition.id.lowercase()}",
            disabledAssociativeMotorChannels = listOfNotNull(condition.disabledChannel).toSet(),
        )
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            stdpConfig = null,
            homeostasisConfig = null,
            rewardModulationConfig = null,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = profile,
        )
        val network = bundle.network
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val beaconIds = sensoryIds.subList(64, 96)
        val encoder = BeaconSensorEncoder(beaconIds)
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val populationByNeuronId = bundle.neuronIdsByPopulation.flatMap { (population, ids) ->
            ids.map { it to population }
        }.toMap()
        val counts = IntArray(bundle.neuronCount)
        val steps = ArrayList<StepRow>(RECORDING_STEPS)
        var sensorySpikes = 0
        var associativeSpikes = 0
        var motorSpikes = 0
        var firstAssociativeTick: Int? = null
        var firstMotorTick: Int? = null

        val direction = condition.direction
        val sourceIds = direction?.let { bundle.neuronIdsFor(it.associative).toSet() }.orEmpty()
        val targetMotorIds = direction?.let { bundle.neuronIdsFor(it.motor).toSet() }.orEmpty()
        val matchingProjectionCount = bundle.synapses.count {
            it.sourceNeuronId in sourceIds && it.targetNeuronId in targetMotorIds
        }
        val disabledProjectionCount = condition.disabledChannel?.let { disabled ->
            val disabledSources = bundle.neuronIdsFor(disabled).toSet()
            val disabledMotor = when (disabled) {
                NetworkNeuronPopulation.ASSOCIATIVE_LEFT -> NetworkNeuronPopulation.MOTOR_LEFT
                NetworkNeuronPopulation.ASSOCIATIVE_RIGHT -> NetworkNeuronPopulation.MOTOR_RIGHT
                NetworkNeuronPopulation.ASSOCIATIVE_UP -> NetworkNeuronPopulation.MOTOR_UP
                NetworkNeuronPopulation.ASSOCIATIVE_DOWN -> NetworkNeuronPopulation.MOTOR_DOWN
                else -> error("Unsupported selective ablation channel: $disabled")
            }
            val disabledTargets = bundle.neuronIdsFor(disabledMotor).toSet()
            bundle.synapses.count { it.sourceNeuronId in disabledSources && it.targetNeuronId in disabledTargets }
        } ?: 0
        val offTargetProjectionCount = direction?.let { selected ->
            bundle.synapses.count { synapse ->
                synapse.sourceNeuronId in sourceIds &&
                    NetworkPopulationLayout.MOTOR_POPULATIONS
                        .filter { it != selected.motor }
                        .any { synapse.targetNeuronId in bundle.neuronIdsFor(it) }
            }
        } ?: 0

        repeat(WARMUP_STEPS) { network.advanceStep() }
        val beacon = direction?.let {
            StimulusBeacon("natural-${it.name}", it.beacon, BeaconValence.POSITIVE)
        }

        repeat(RECORDING_STEPS) { sample ->
            // BeaconSensorEncoder carries fractional recruitment between calls;
            // evaluate it on every simulation step rather than freezing its first output.
            val encoded = beacon?.let { encoder.encode(AGENT, listOf(it)) }.orEmpty()
            if (encoded.isNotEmpty()) {
                network.scheduleStimulus(
                    ExternalStimulus(
                        id = "natural-selective-$seed-${condition.id}-$sample",
                        targetNeuronIds = encoded,
                        currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                        startTick = network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            val spikes = network.advanceStep()
            val byPopulation = IntArray(NetworkNeuronPopulation.entries.size)
            spikes.forEach { spike ->
                counts[indexById.getValue(spike.neuronId)]++
                if (spike.neuronId in sensoryIds) sensorySpikes++
                populationByNeuronId[spike.neuronId]?.let { byPopulation[it.ordinal]++ }
            }
            val targetAssocNow = direction?.let { byPopulation[it.associative.ordinal] } ?: 0
            val targetMotorNow = direction?.let { byPopulation[it.motor.ordinal] } ?: 0
            val offTargetMotorNow = direction?.let { selected ->
                NetworkPopulationLayout.MOTOR_POPULATIONS
                    .filter { it != selected.motor }
                    .sumOf { byPopulation[it.ordinal] }
            } ?: 0
            associativeSpikes += NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
                .sumOf { byPopulation[it.ordinal] }
            motorSpikes += NetworkPopulationLayout.MOTOR_POPULATIONS.sumOf { byPopulation[it.ordinal] }
            if (firstAssociativeTick == null && targetAssocNow > 0) firstAssociativeTick = sample
            if (firstMotorTick == null && targetMotorNow > 0) firstMotorTick = sample
            steps += StepRow(
                seed, condition.id, sample, spikes.count { it.neuronId in sensoryIds },
                targetAssocNow, targetMotorNow, offTargetMotorNow,
            )
        }

        fun rate(population: NetworkNeuronPopulation): Double {
            val ids = bundle.neuronIdsFor(population)
            return ids.sumOf { counts[indexById.getValue(it)] }.toDouble() / (ids.size * RECORDING_SECONDS)
        }
        val targetAssociativeHz = direction?.let { rate(it.associative) } ?: 0.0
        val otherAssociativeHz = direction?.let { selected ->
            NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
                .filter { it != selected.associative }.map(::rate).average()
        } ?: 0.0
        val targetMotorHz = direction?.let { rate(it.motor) } ?: 0.0
        val offTargetMotorHz = direction?.let { selected ->
            NetworkPopulationLayout.MOTOR_POPULATIONS.filter { it != selected.motor }.map(::rate).average()
        } ?: 0.0

        return Observation(
            seed, condition, sensorySpikes, associativeSpikes, motorSpikes,
            targetAssociativeHz, otherAssociativeHz, targetMotorHz, offTargetMotorHz,
            firstAssociativeTick, firstMotorTick, matchingProjectionCount, offTargetProjectionCount,
            disabledProjectionCount,
        ) to steps
    }

    private companion object {
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 500
        const val RECORDING_SECONDS = RECORDING_STEPS * 0.001
        const val SUMMARY_FILE = "sensorimotor-natural-beacon-associative-motor-selective-ablation.csv"
        const val STEPS_FILE = "sensorimotor-natural-beacon-associative-motor-selective-ablation-steps.csv"
        val AGENT = MotorState(positionX = 0.5, positionY = 0.5)
        val DIRECTIONS = listOf(
            Direction("LEFT", HabitatPoint(0.25, 0.5), NetworkNeuronPopulation.ASSOCIATIVE_LEFT,
                NetworkNeuronPopulation.MOTOR_LEFT, NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
            Direction("RIGHT", HabitatPoint(0.75, 0.5), NetworkNeuronPopulation.ASSOCIATIVE_RIGHT,
                NetworkNeuronPopulation.MOTOR_RIGHT, NetworkNeuronPopulation.ASSOCIATIVE_UP),
            Direction("UP", HabitatPoint(0.5, 0.25), NetworkNeuronPopulation.ASSOCIATIVE_UP,
                NetworkNeuronPopulation.MOTOR_UP, NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
            Direction("DOWN", HabitatPoint(0.5, 0.75), NetworkNeuronPopulation.ASSOCIATIVE_DOWN,
                NetworkNeuronPopulation.MOTOR_DOWN, NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
        )
        val SEEDS = (98_201L..98_208L).toList()
    }
}

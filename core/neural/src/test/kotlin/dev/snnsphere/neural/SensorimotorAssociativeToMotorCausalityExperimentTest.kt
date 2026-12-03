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
 * Isolated causal probe of the V3 associative -> motor projection.
 *
 * Direct conditions stimulate only excitatory neurons in one associative
 * channel. Natural conditions use the real Beacon encoder. A valence-only
 * condition removes bearing input while preserving contextual stimulation.
 * No Actor, Critic, motor decoder, body movement, reward, or plasticity is used.
 *
 * The direct intervention tests whether an associative channel can recruit its
 * matched motor population. Natural conditions separately measure temporal
 * ordering from sensory to associative to motor spikes; they are not treated as
 * proof of causality by themselves.
 */
class SensorimotorAssociativeToMotorCausalityExperimentTest {
    private enum class Condition(
        val directSource: NetworkNeuronPopulation?,
        val beaconPosition: HabitatPoint?,
        val expectedAssociative: NetworkNeuronPopulation?,
        val expectedMotor: NetworkNeuronPopulation?,
        val valenceOnly: Boolean = false,
        val projectionAblated: Boolean = false,
    ) {
        CONTROL(null, null, null, null),
        DIRECT_LEFT(NetworkNeuronPopulation.ASSOCIATIVE_LEFT, null,
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT, NetworkNeuronPopulation.MOTOR_LEFT),
        DIRECT_RIGHT(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT, null,
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT, NetworkNeuronPopulation.MOTOR_RIGHT),
        DIRECT_UP(NetworkNeuronPopulation.ASSOCIATIVE_UP, null,
            NetworkNeuronPopulation.ASSOCIATIVE_UP, NetworkNeuronPopulation.MOTOR_UP),
        DIRECT_DOWN(NetworkNeuronPopulation.ASSOCIATIVE_DOWN, null,
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN, NetworkNeuronPopulation.MOTOR_DOWN),
        DIRECT_LEFT_PROJECTION_ABLATED(NetworkNeuronPopulation.ASSOCIATIVE_LEFT, null,
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT, NetworkNeuronPopulation.MOTOR_LEFT,
            projectionAblated = true),
        DIRECT_RIGHT_PROJECTION_ABLATED(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT, null,
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT, NetworkNeuronPopulation.MOTOR_RIGHT,
            projectionAblated = true),
        DIRECT_UP_PROJECTION_ABLATED(NetworkNeuronPopulation.ASSOCIATIVE_UP, null,
            NetworkNeuronPopulation.ASSOCIATIVE_UP, NetworkNeuronPopulation.MOTOR_UP,
            projectionAblated = true),
        DIRECT_DOWN_PROJECTION_ABLATED(NetworkNeuronPopulation.ASSOCIATIVE_DOWN, null,
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN, NetworkNeuronPopulation.MOTOR_DOWN,
            projectionAblated = true),
        NATURAL_LEFT(null, LEFT, NetworkNeuronPopulation.ASSOCIATIVE_LEFT, NetworkNeuronPopulation.MOTOR_LEFT),
        NATURAL_RIGHT(null, RIGHT, NetworkNeuronPopulation.ASSOCIATIVE_RIGHT, NetworkNeuronPopulation.MOTOR_RIGHT),
        NATURAL_UP(null, UP, NetworkNeuronPopulation.ASSOCIATIVE_UP, NetworkNeuronPopulation.MOTOR_UP),
        NATURAL_DOWN(null, DOWN, NetworkNeuronPopulation.ASSOCIATIVE_DOWN, NetworkNeuronPopulation.MOTOR_DOWN),
        NATURAL_VALENCE_ONLY(null, CENTER, null, null, valenceOnly = true),
    }

    private data class Observation(
        val seed: Long,
        val condition: Condition,
        val sensorySpikes: Int,
        val associativeSpikes: Int,
        val motorSpikes: Int,
        val associativeRates: Map<NetworkNeuronPopulation, Double>,
        val motorRates: Map<NetworkNeuronPopulation, Double>,
        val firstAssociativeTick: Long?,
        val firstMatchedMotorTick: Long?,
        val firstOffTargetMotorTick: Long?,
        val matchedProjectionCount: Int,
        val offTargetProjectionCount: Int,
    )

    private data class StepRow(
        val seed: Long,
        val condition: Condition,
        val tick: Int,
        val sensorySpikes: Int,
        val associativeLeft: Int,
        val associativeRight: Int,
        val associativeUp: Int,
        val associativeDown: Int,
        val motorLeft: Int,
        val motorRight: Int,
        val motorUp: Int,
        val motorDown: Int,
    )

    @Test
    fun associativeChannelsCausallyRecruitMatchedMotorPopulations() {
        val observations = mutableListOf<Observation>()
        val steps = mutableListOf<StepRow>()
        SEEDS.forEach { seed ->
            Condition.entries.forEach { condition ->
                val (observation, conditionSteps) = runCondition(seed, condition)
                observations += observation
                steps += conditionSteps
            }
        }

        assertEquals(SEEDS.size * Condition.entries.size, observations.size)
        assertEquals(SEEDS.size * Condition.entries.size * RECORDING_STEPS, steps.size)
        assertTrue(observations.all { row ->
            (row.associativeRates.values + row.motorRates.values).all(Double::isFinite)
        })
        assertTrue(observations.filter {
            it.condition.directSource != null && !it.condition.projectionAblated
        }.all {
            it.matchedProjectionCount > 0 && it.offTargetProjectionCount == 0
        })
        assertTrue(observations.filter { it.condition.projectionAblated }.all {
            it.matchedProjectionCount == 0 && it.offTargetProjectionCount == 0
        })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val summary = directory.resolve(SUMMARY_FILE)
        Files.writeString(summary, buildString {
            appendLine(
                "seed,condition,sensory_spikes,associative_spikes,motor_spikes," +
                    "assoc_left_hz,assoc_right_hz,assoc_up_hz,assoc_down_hz," +
                    "motor_left_hz,motor_right_hz,motor_up_hz,motor_down_hz," +
                    "first_associative_tick,first_matched_motor_tick,first_offtarget_motor_tick," +
                    "matched_projection_count,offtarget_projection_count,matched_minus_offtarget_hz",
            )
            observations.forEach { row ->
                val matched = row.condition.expectedMotor?.let(row.motorRates::getValue)
                val offTarget = row.condition.expectedMotor?.let { target ->
                    row.motorRates.filterKeys { it != target }.values.average()
                }
                appendLine(listOf(
                    row.seed, row.condition.name, row.sensorySpikes, row.associativeSpikes,
                    row.motorSpikes,
                    row.associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
                    row.associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
                    row.associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_UP),
                    row.associativeRates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
                    row.motorRates.getValue(NetworkNeuronPopulation.MOTOR_LEFT),
                    row.motorRates.getValue(NetworkNeuronPopulation.MOTOR_RIGHT),
                    row.motorRates.getValue(NetworkNeuronPopulation.MOTOR_UP),
                    row.motorRates.getValue(NetworkNeuronPopulation.MOTOR_DOWN),
                    row.firstAssociativeTick ?: "", row.firstMatchedMotorTick ?: "",
                    row.firstOffTargetMotorTick ?: "", row.matchedProjectionCount,
                    row.offTargetProjectionCount,
                    if (matched != null && offTarget != null) matched - offTarget else "",
                ).joinToString(","))
            }
        })

        val stepReport = directory.resolve(STEPS_FILE)
        Files.writeString(stepReport, buildString {
            appendLine(
                "seed,condition,recording_step,sensory_spikes,assoc_left_spikes," +
                    "assoc_right_spikes,assoc_up_spikes,assoc_down_spikes," +
                    "motor_left_spikes,motor_right_spikes,motor_up_spikes,motor_down_spikes",
            )
            steps.forEach { row ->
                appendLine(listOf(
                    row.seed, row.condition.name, row.tick, row.sensorySpikes,
                    row.associativeLeft, row.associativeRight, row.associativeUp,
                    row.associativeDown, row.motorLeft, row.motorRight,
                    row.motorUp, row.motorDown,
                ).joinToString(","))
            }
        })

        println("SNN_ASSOCIATIVE_MOTOR_ROWS=${observations.size}")
        println("SNN_ASSOCIATIVE_MOTOR_SUMMARY=${summary.toAbsolutePath()}")
        println("SNN_ASSOCIATIVE_MOTOR_STEPS=${stepReport.toAbsolutePath()}")
        Condition.entries.filter { it.expectedMotor != null }.forEach { condition ->
            val rows = observations.filter { it.condition == condition }
            val matched = rows.map { it.motorRates.getValue(condition.expectedMotor!!) }
            val offTarget = rows.map { row ->
                row.motorRates.filterKeys { it != condition.expectedMotor }.values.average()
            }
            val positiveSeeds = matched.indices.count { matched[it] > offTarget[it] }
            println(
                "SNN_ASSOCIATIVE_MOTOR condition=${condition.name} " +
                    "matched_mean_hz=${matched.average()} off_target_mean_hz=${offTarget.average()} " +
                    "positive_seeds=$positiveSeeds n=${rows.size}",
            )
        }
        assertTrue(Files.size(summary) > 0)
        assertTrue(Files.size(stepReport) > 0)
    }

    private fun runCondition(seed: Long, condition: Condition): Pair<Observation, List<StepRow>> {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            stdpConfig = null,
            homeostasisConfig = null,
            rewardModulationConfig = null,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = if (condition.projectionAblated) {
                NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3.copy(
                    id = "sphere-500-directional-sensorimotor-topology-v3-associative-motor-ablated",
                    associativeExcitatoryToMotorProbability = 0.0,
                    associativeInhibitoryToMotorProbability = 0.0,
                )
            } else {
                NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3
            },
        )
        val network = bundle.network
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        val beaconSensoryIds = sensoryIds.subList(64, 96)
        val encoder = BeaconSensorEncoder(beaconSensoryIds)
        val beaconDirectionIds = beaconSensoryIds.take(12).toSet()
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val counts = IntArray(bundle.neuronCount)
        val populationByNeuronId = bundle.neuronIdsByPopulation.flatMap { (population, ids) ->
            ids.map { it to population }
        }.toMap()
        val stepRows = ArrayList<StepRow>(RECORDING_STEPS)
        var sensorySpikes = 0
        var associativeSpikes = 0
        var motorSpikes = 0
        var firstAssociativeTick: Long? = null
        var firstMatchedMotorTick: Long? = null
        var firstOffTargetMotorTick: Long? = null

        val directTargets = condition.directSource?.let { source ->
            bundle.neuronIdsFor(source).filter { bundle.neuronPolarities[it] == NeuronPolarity.EXCITATORY }.toSet()
        }.orEmpty()
        require(condition.directSource == null || directTargets.isNotEmpty())

        val sourceSynapses = condition.directSource?.let { source ->
            bundle.synapses.filter { it.sourceNeuronId in directTargets }
        }.orEmpty()
        val matchedProjectionCount = condition.expectedMotor?.let { target ->
            sourceSynapses.count { synapse ->
                bundle.neuronIdsFor(target).contains(synapse.targetNeuronId)
            }
        } ?: 0
        val offTargetProjectionCount = condition.expectedMotor?.let { target ->
            sourceSynapses.count { synapse ->
                NetworkPopulationLayout.MOTOR_POPULATIONS
                    .filter { it != target }
                    .any { bundle.neuronIdsFor(it).contains(synapse.targetNeuronId) }
            }
        } ?: 0

        repeat(WARMUP_STEPS) { network.advanceStep() }
        val beacon = condition.beaconPosition?.let {
            StimulusBeacon("natural-beacon", it, BeaconValence.POSITIVE)
        }
        val beacons = listOfNotNull(beacon)

        repeat(RECORDING_STEPS) { sample ->
            val targetIds = when {
                condition.directSource != null -> directTargets
                condition.beaconPosition != null -> {
                    val encoded = encoder.encode(AGENT, beacons)
                    if (condition.valenceOnly) encoded - beaconDirectionIds else encoded
                }
                else -> emptySet()
            }
            if (targetIds.isNotEmpty()) {
                network.scheduleStimulus(
                    ExternalStimulus(
                        id = "assoc-motor-$seed-${condition.name}-$sample",
                        targetNeuronIds = targetIds,
                        currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                        startTick = network.tick,
                        durationSteps = 1,
                    ),
                )
            }

            val tickSpikes = network.advanceStep()
            val countsThisStep = IntArray(NetworkNeuronPopulation.entries.size)
            tickSpikes.forEach { spike ->
                counts[indexById.getValue(spike.neuronId)]++
                if (spike.neuronId in sensoryIds) sensorySpikes++
                val population = populationByNeuronId[spike.neuronId]
                if (population != null) countsThisStep[population.ordinal]++
            }

            val assocNow = NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
                .sumOf { countsThisStep[it.ordinal] }
            val motorNow = NetworkPopulationLayout.MOTOR_POPULATIONS
                .sumOf { countsThisStep[it.ordinal] }
            associativeSpikes += assocNow
            motorSpikes += motorNow
            if (firstAssociativeTick == null && assocNow > 0) firstAssociativeTick = sample.toLong()
            if (condition.expectedMotor != null) {
                val matchedNow = countsThisStep[condition.expectedMotor.ordinal]
                val offTargetNow = NetworkPopulationLayout.MOTOR_POPULATIONS
                    .filter { it != condition.expectedMotor }
                    .sumOf { countsThisStep[it.ordinal] }
                if (firstMatchedMotorTick == null && matchedNow > 0) firstMatchedMotorTick = sample.toLong()
                if (firstOffTargetMotorTick == null && offTargetNow > 0) firstOffTargetMotorTick = sample.toLong()
            }

            stepRows += StepRow(
                seed, condition, sample,
                tickSpikes.count { it.neuronId in sensoryIds },
                countsThisStep[NetworkNeuronPopulation.ASSOCIATIVE_LEFT.ordinal],
                countsThisStep[NetworkNeuronPopulation.ASSOCIATIVE_RIGHT.ordinal],
                countsThisStep[NetworkNeuronPopulation.ASSOCIATIVE_UP.ordinal],
                countsThisStep[NetworkNeuronPopulation.ASSOCIATIVE_DOWN.ordinal],
                countsThisStep[NetworkNeuronPopulation.MOTOR_LEFT.ordinal],
                countsThisStep[NetworkNeuronPopulation.MOTOR_RIGHT.ordinal],
                countsThisStep[NetworkNeuronPopulation.MOTOR_UP.ordinal],
                countsThisStep[NetworkNeuronPopulation.MOTOR_DOWN.ordinal],
            )
        }

        fun rate(population: NetworkNeuronPopulation): Double {
            val ids = bundle.neuronIdsFor(population)
            return ids.sumOf { counts[indexById.getValue(it)] }.toDouble() /
                (ids.size * RECORDING_SECONDS)
        }
        val associativeRates = NetworkPopulationLayout.DIRECTIONAL_ASSOCIATIVE_POPULATIONS
            .associateWith(::rate)
        val motorRates = NetworkPopulationLayout.MOTOR_POPULATIONS.associateWith(::rate)
        val observation = Observation(
            seed, condition, sensorySpikes, associativeSpikes, motorSpikes,
            associativeRates, motorRates, firstAssociativeTick, firstMatchedMotorTick,
            firstOffTargetMotorTick, matchedProjectionCount, offTargetProjectionCount,
        )
        return observation to stepRows
    }

    private companion object {
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 500
        const val RECORDING_SECONDS = RECORDING_STEPS * 0.001
        const val SUMMARY_FILE = "sensorimotor-associative-to-motor-causality.csv"
        const val STEPS_FILE = "sensorimotor-associative-to-motor-causality-steps.csv"
        val AGENT = MotorState(positionX = 0.5, positionY = 0.5)
        val CENTER = HabitatPoint(0.5, 0.5)
        val LEFT = HabitatPoint(0.25, 0.5)
        val RIGHT = HabitatPoint(0.75, 0.5)
        val UP = HabitatPoint(0.5, 0.25)
        val DOWN = HabitatPoint(0.5, 0.75)
        val SEEDS = (98_101L..98_108L).toList()
    }
}

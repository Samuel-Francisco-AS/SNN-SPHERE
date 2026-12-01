package dev.snnsphere.neural

import dev.snnsphere.domain.BeaconSensorEncoder
import dev.snnsphere.domain.BeaconValence
import dev.snnsphere.domain.HabitatPoint
import dev.snnsphere.domain.MotorState
import dev.snnsphere.domain.StimulusBeacon
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Deterministic-input causal probe for the V3 Beacon bearing -> associative path.
 *
 * No Actor, Critic, motor decoder, movement, reward, or synaptic plasticity is
 * involved. One Beacon is encoded at a time; each cardinal bearing is paired
 * with both valences. Centered Beacons isolate valence context, and an empty
 * condition is the no-input baseline. The report measures all four associative
 * populations rather than assuming the structural projection is functionally
 * selective.
 */
class SensorimotorBeaconAssociativeChannelCausalityExperimentTest {
    private enum class Condition(
        val target: HabitatPoint?,
        val valence: BeaconValence?,
        val expectedPopulation: NetworkNeuronPopulation?,
    ) {
        CONTROL(null, null, null),
        CENTER_POSITIVE(CENTER, BeaconValence.POSITIVE, null),
        CENTER_NEGATIVE(CENTER, BeaconValence.NEGATIVE, null),
        LEFT_POSITIVE(LEFT, BeaconValence.POSITIVE, NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
        LEFT_NEGATIVE(LEFT, BeaconValence.NEGATIVE, NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
        RIGHT_POSITIVE(RIGHT, BeaconValence.POSITIVE, NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
        RIGHT_NEGATIVE(RIGHT, BeaconValence.NEGATIVE, NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
        UP_POSITIVE(UP, BeaconValence.POSITIVE, NetworkNeuronPopulation.ASSOCIATIVE_UP),
        UP_NEGATIVE(UP, BeaconValence.NEGATIVE, NetworkNeuronPopulation.ASSOCIATIVE_UP),
        DOWN_POSITIVE(DOWN, BeaconValence.POSITIVE, NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
        DOWN_NEGATIVE(DOWN, BeaconValence.NEGATIVE, NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
    }

    private data class Observation(
        val seed: Long,
        val condition: Condition,
        val sensorySpikes: Int,
        val associativeLeftHz: Double,
        val associativeRightHz: Double,
        val associativeUpHz: Double,
        val associativeDownHz: Double,
        val expectedHz: Double?,
        val offTargetMeanHz: Double?,
        val selectivityHz: Double?,
    )

    @Test
    fun isolatedBeaconBearingRecruitmentIsMeasuredAcrossDirectionalAssociativePopulations() {
        val rows = SEEDS.flatMap { seed ->
            Condition.entries.map { condition -> runCondition(seed, condition) }
        }
        assertEquals(SEEDS.size * Condition.entries.size, rows.size)
        assertTrue(rows.all { row ->
            listOf(
                row.associativeLeftHz, row.associativeRightHz,
                row.associativeUpHz, row.associativeDownHz,
            ).all(Double::isFinite) &&
                row.expectedHz?.isFinite() != false &&
                row.offTargetMeanHz?.isFinite() != false &&
                row.selectivityHz?.isFinite() != false
        })

        val directory = Path.of("build", "reports", "experiments")
        Files.createDirectories(directory)
        val report = directory.resolve(REPORT_FILE)
        Files.writeString(
            report,
            buildString {
                appendLine(
                    "seed,condition,sensory_spikes,assoc_left_hz,assoc_right_hz," +
                        "assoc_up_hz,assoc_down_hz,expected_population_hz," +
                        "off_target_mean_hz,target_selectivity_hz",
                )
                rows.forEach { row ->
                    appendLine(
                        listOf(
                            row.seed, row.condition.name, row.sensorySpikes,
                            row.associativeLeftHz, row.associativeRightHz,
                            row.associativeUpHz, row.associativeDownHz,
                            row.expectedHz ?: "", row.offTargetMeanHz ?: "",
                            row.selectivityHz ?: "",
                        ).joinToString(","),
                    )
                }
            },
        )

        println("SNN_BEACON_ASSOCIATIVE_CAUSAL_ROWS=${rows.size}")
        println("SNN_BEACON_ASSOCIATIVE_CAUSAL_REPORT=${report.toAbsolutePath()}")
        Condition.entries.filter { it.expectedPopulation != null }.forEach { condition ->
            val selected = rows.filter { it.condition == condition }
            val meanSelectivity = selected.mapNotNull { it.selectivityHz }.average()
            val positiveSeeds = selected.count { (it.selectivityHz ?: 0.0) > 0.0 }
            println(
                "SNN_BEACON_ASSOCIATIVE_CAUSAL condition=${condition.name} " +
                    "mean_target_minus_offtarget_hz=$meanSelectivity " +
                    "positive_seeds=$positiveSeeds n=${selected.size}",
            )
        }
        assertTrue(Files.size(report) > 0)
    }

    private fun runCondition(seed: Long, condition: Condition): Observation {
        val bundle = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NetworkPopulationLayout.SPHERE_500_NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
            populationLayout = NetworkPopulationLayout.sphere500Directional(),
            topologyProfile = NetworkTopologyProfile.SPHERE_SENSORIMOTOR_DIRECTIONAL_V3,
        )
        val network = bundle.network
        val sensoryIds = bundle.neuronIdsFor(NetworkNeuronPopulation.SENSORY)
        // Sphere-500 V3 reserves sensory IDs 64..95 for the two Beacon encoders.
        // The first 64 sensory neurons belong to legacy bearing/velocity channels.
        val beaconSensoryStart = NetworkPopulationLayout.SENSORY_NEURONS_PER_CHANNEL * 8
        val beaconSensoryIds = sensoryIds.subList(
            beaconSensoryStart,
            NetworkPopulationLayout.SENSORY_NEURON_COUNT,
        )
        require(beaconSensoryIds.size == 32) {
            "Sphere-500 V3 Beacon input requires sensory IDs 64..95."
        }
        val encoder = BeaconSensorEncoder(beaconSensoryIds)
        val indexById = bundle.neuronIds.withIndex().associate { it.value to it.index }
        val counts = IntArray(bundle.neuronCount)
        var sensorySpikes = 0

        repeat(WARMUP_STEPS) { network.advanceStep() }

        val beacons = if (condition.target == null || condition.valence == null) {
            emptyList()
        } else {
            listOf(
                StimulusBeacon(
                    id = "causal-beacon",
                    position = condition.target,
                    valence = condition.valence,
                ),
            )
        }

        repeat(RECORDING_STEPS) { sample ->
            val targets = encoder.encode(AGENT, beacons)
            if (targets.isNotEmpty()) {
                network.scheduleStimulus(
                    ExternalStimulus(
                        id = "beacon-associative-${seed}-${condition.name}-${sample}",
                        targetNeuronIds = targets,
                        currentNanoAmps = STIMULUS_CURRENT_NANO_AMPS,
                        startTick = network.tick,
                        durationSteps = 1,
                    ),
                )
            }
            network.advanceStep().forEach { spike ->
                counts[indexById.getValue(spike.neuronId)]++
                if (spike.neuronId in sensoryIds) sensorySpikes++
            }
        }

        fun rate(population: NetworkNeuronPopulation): Double {
            val ids = bundle.neuronIdsFor(population)
            return ids.sumOf { counts[indexById.getValue(it)] }.toDouble() /
                (ids.size * RECORDING_SECONDS)
        }

        val rates = mapOf(
            NetworkNeuronPopulation.ASSOCIATIVE_LEFT to rate(NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
            NetworkNeuronPopulation.ASSOCIATIVE_RIGHT to rate(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
            NetworkNeuronPopulation.ASSOCIATIVE_UP to rate(NetworkNeuronPopulation.ASSOCIATIVE_UP),
            NetworkNeuronPopulation.ASSOCIATIVE_DOWN to rate(NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
        )
        val expected = condition.expectedPopulation?.let(rates::getValue)
        val offTarget = condition.expectedPopulation?.let { target ->
            rates.filterKeys { it != target }.values.average()
        }

        return Observation(
            seed = seed,
            condition = condition,
            sensorySpikes = sensorySpikes,
            associativeLeftHz = rates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_LEFT),
            associativeRightHz = rates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_RIGHT),
            associativeUpHz = rates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_UP),
            associativeDownHz = rates.getValue(NetworkNeuronPopulation.ASSOCIATIVE_DOWN),
            expectedHz = expected,
            offTargetMeanHz = offTarget,
            selectivityHz = if (expected != null && offTarget != null) expected - offTarget else null,
        )
    }

    private companion object {
        const val STIMULUS_CURRENT_NANO_AMPS = 32.0
        const val WARMUP_STEPS = 250
        const val RECORDING_STEPS = 500
        const val RECORDING_SECONDS = RECORDING_STEPS * 0.001
        const val REPORT_FILE = "sensorimotor-beacon-associative-channel-causality.csv"
        val AGENT = MotorState(positionX = 0.5, positionY = 0.5)
        val CENTER = HabitatPoint(0.5, 0.5)
        val LEFT = HabitatPoint(0.25, 0.5)
        val RIGHT = HabitatPoint(0.75, 0.5)
        val UP = HabitatPoint(0.5, 0.25)
        val DOWN = HabitatPoint(0.5, 0.75)
        val SEEDS = (98_001L..98_008L).toList()
    }
}

package dev.snnsphere.neural

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NetworkDynamicsProfileTest {
    @Test
    fun baselineProfilePreservesHistoricalFactoryDefaults() {
        val defaultNetwork = Network200Factory.create(
            seed = SEED,
            neuronCount = NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
        )
        val profiledBaseline = Network200Factory.create(
            seed = SEED,
            profile = NetworkDynamicsProfile.BASELINE,
            neuronCount = NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
        )

        assertEquals(
            defaultNetwork.network.exportLearnedState(),
            profiledBaseline.network.exportLearnedState(),
        )
    }

    @Test
    fun combinedDampingProfileMatchesItsExplicitParameters() {
        val profiled = Network200Factory.create(
            seed = SEED,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
        )
        val explicit = Network200Factory.create(
            seed = SEED,
            neuronCount = NEURON_COUNT,
            excitatoryFraction = 0.7,
            connectionProbability = 0.06,
            excitatoryConnectionProbability = 0.06,
            inhibitoryConnectionProbability = 0.12,
            synapseWeightNanoAmps = 1.0,
            excitatorySynapseWeightNanoAmps = 1.0,
            inhibitorySynapseWeightNanoAmps = 2.0,
            synapseDecayTimeConstantMs = 3.0,
            synapseDelaySteps = 2,
            spontaneousEventRateHz = 0.0,
        )

        assertEquals(
            explicit.network.exportLearnedState(),
            profiled.network.exportLearnedState(),
        )
    }

    @Test
    fun combinedDampingStopsPostPulseRecurrenceAndRetainsDriveResponsiveness() {
        SEEDS.forEach { seed ->
            val baselinePulseRates = runPulseProtocol(seed, NetworkDynamicsProfile.BASELINE)
            val dampedPulseRates = runPulseProtocol(seed, NetworkDynamicsProfile.COMBINED_DAMPING)

            assertTrue(
                baselinePulseRates.drop(1).takeLast(4).average() > 200.0,
                "Baseline should reproduce persistent high-rate activity for seed=$seed.",
            )
            assertTrue(
                dampedPulseRates.drop(1).all { it == 0.0 },
                "Combined damping should extinguish post-pulse activity for seed=$seed: $dampedPulseRates",
            )

            listOf(0.5, 1.25).forEach { driveHz ->
                val driven = runDriveProtocol(seed, driveHz)
                assertTrue(
                    driven.populationRateHz >= MIN_ACCEPTED_DRIVE_RATE_HZ,
                    "Combined damping must retain measurable activity at $driveHz Hz for seed=$seed.",
                )
                assertTrue(
                    driven.populationRateHz < MAX_ACCEPTED_DRIVE_RATE_HZ,
                    "Combined damping drive response unexpectedly elevated: $driven",
                )
                assertTrue(
                    driven.nearCeilingFraction == 0.0,
                    "Combined damping drive response must stay away from refractory saturation: $driven",
                )
            }
        }
    }

    private data class DriveMetrics(
        val populationRateHz: Double,
        val nearCeilingFraction: Double,
    )

    private fun runDriveProtocol(seed: Long, driveHz: Double): DriveMetrics {
        val reference = Network200Factory.create(
            seed = seed,
            profile = NetworkDynamicsProfile.COMBINED_DAMPING,
            neuronCount = NEURON_COUNT,
            spontaneousEventRateHz = driveHz,
        )
        val neuronIds = (0 until NEURON_COUNT).map(::neuronId)
        val indexById = neuronIds.withIndex().associate { it.value to it.index }
        val spikesPerNeuron = IntArray(NEURON_COUNT)
        var totalSpikes = 0

        repeat(DRIVE_STEPS) {
            reference.network.advanceStep().forEach { spike ->
                spikesPerNeuron[indexById.getValue(spike.neuronId)]++
                totalSpikes++
            }
        }

        val durationSeconds = DRIVE_STEPS * reference.network.deltaTimeMs / 1_000.0
        val ceilingHz = 1_000.0 /
            (reference.network.deltaTimeMs + NeuronParameters().refractoryPeriodMs)
        val nearCeilingCount = spikesPerNeuron.count {
            it / durationSeconds >= ceilingHz * NEAR_CEILING_FRACTION
        }
        return DriveMetrics(
            populationRateHz = totalSpikes / (NEURON_COUNT * durationSeconds),
            nearCeilingFraction = nearCeilingCount.toDouble() / NEURON_COUNT,
        )
    }

    private fun runPulseProtocol(seed: Long, profile: NetworkDynamicsProfile): List<Double> {
        val reference = Network200Factory.create(
            seed = seed,
            profile = profile,
            neuronCount = NEURON_COUNT,
            spontaneousEventRateHz = 0.0,
        )
        val excitatoryIds = reference.neuronPolarities
            .filterValues { it == NeuronPolarity.EXCITATORY }
            .keys
            .sorted()
        val targets = excitatoryIds.take((excitatoryIds.size * PULSE_EXCITATORY_FRACTION).toInt())

        reference.network.scheduleStimulus(
            ExternalStimulus(
                id = "profile-pulse-$seed-${profile.name}",
                targetNeuronIds = targets.toSet(),
                currentNanoAmps = PULSE_CURRENT_NANO_AMPS,
                startTick = 0L,
                durationSteps = 1,
            ),
        )
        val initialSpikes = reference.network.advanceStep()
        assertEquals(
            targets.size,
            initialSpikes.count { it.neuronId in targets },
            "Pulse must activate every selected excitatory target.",
        )

        val windowRates = ArrayList<Double>(PULSE_WINDOW_COUNT)
        repeat(PULSE_WINDOW_COUNT) { window ->
            var spikes = if (window == 0) initialSpikes.size else 0
            repeat(PULSE_WINDOW_STEPS - if (window == 0) 1 else 0) {
                spikes += reference.network.advanceStep().size
            }
            val durationSeconds = PULSE_WINDOW_STEPS * reference.network.deltaTimeMs / 1_000.0
            windowRates += spikes / (NEURON_COUNT * durationSeconds)
        }
        return windowRates
    }

    private fun neuronId(index: Int): String = "neuron-" + index.toString().padStart(3, '0')

    private companion object {
        const val SEED = 91_106L
        val SEEDS = listOf(91_106L, 91_107L)
        const val NEURON_COUNT = 500
        const val DRIVE_STEPS = 3_000
        const val PULSE_WINDOW_STEPS = 250
        const val PULSE_WINDOW_COUNT = 12
        const val PULSE_EXCITATORY_FRACTION = 0.25
        const val PULSE_CURRENT_NANO_AMPS = 32.0
        const val NEAR_CEILING_FRACTION = 0.9
        const val MIN_ACCEPTED_DRIVE_RATE_HZ = 0.2
        const val MAX_ACCEPTED_DRIVE_RATE_HZ = 10.0
    }
}

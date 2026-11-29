package dev.snnsphere.neural

import kotlin.math.exp
import kotlin.random.Random

/**
 * Generates independent stochastic background-current events.
 * The event probability is 1 - exp(-rateHz * deltaTimeMs / 1000), as for a
 * Poisson process. Each event contributes a one-step current pulse.
 * A seeded Random makes the sequence reproducible for equal inputs and iteration order.
 *
 * This is a simple background-drive approximation, not a biological reconstruction.
 */
class SpontaneousActivityGenerator(
    seed: Long,
    val firingRateHz: Double = 2.0,
    val pulseCurrentNanoAmps: Double = 32.0,
) {
    private val random = Random(seed)

    init {
        require(firingRateHz.isFinite() && firingRateHz >= 0.0) {
            "Spontaneous firing rate must be finite and non-negative."
        }
        require(pulseCurrentNanoAmps.isFinite() && pulseCurrentNanoAmps >= 0.0) {
            "Spontaneous pulse current must be finite and non-negative."
        }
    }

    fun generate(neuronIds: Collection<String>, deltaTimeMs: Double): Map<String, Double> {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Simulation step must be finite and greater than zero."
        }
        if (firingRateHz == 0.0 || pulseCurrentNanoAmps == 0.0) return emptyMap()

        val eventProbability = 1.0 - exp(-firingRateHz * deltaTimeMs / 1000.0)
        return buildMap {
            neuronIds.forEach { neuronId ->
                require(neuronId.isNotBlank()) { "Neuron ids must not be blank." }
                if (random.nextDouble() < eventProbability) put(neuronId, pulseCurrentNanoAmps)
            }
        }
    }
}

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
    val eventRateHz: Double = 2.0,
    val pulseCurrentNanoAmps: Double = 32.0,
) {
    private val random = Random(seed)

    init {
        require(eventRateHz.isFinite() && eventRateHz >= 0.0) {
            "Spontaneous event rate must be finite and non-negative."
        }
        require(pulseCurrentNanoAmps.isFinite() && pulseCurrentNanoAmps >= 0.0) {
            "Spontaneous pulse current must be finite and non-negative."
        }
    }

    fun generate(neuronIds: Collection<String>, deltaTimeMs: Double): Map<String, Double> {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Simulation step must be finite and greater than zero."
        }
        if (eventRateHz == 0.0 || pulseCurrentNanoAmps == 0.0) return emptyMap()

        val eventProbability = eventProbability(deltaTimeMs)
        return buildMap {
            neuronIds.forEach { neuronId ->
                require(neuronId.isNotBlank()) { "Neuron ids must not be blank." }
                if (random.nextDouble() < eventProbability) put(neuronId, pulseCurrentNanoAmps)
            }
        }
    }

    /**
     * Network hot path: writes pulses directly into a caller-owned indexed buffer.
     * [neuronIds] must be in the same stable order used by the public map API so the
     * seeded random stream produces exactly the same events.
     */
    internal fun generateInto(
        neuronIds: List<String>,
        deltaTimeMs: Double,
        destination: DoubleArray,
    ) {
        require(deltaTimeMs.isFinite() && deltaTimeMs > 0.0) {
            "Simulation step must be finite and greater than zero."
        }
        require(destination.size >= neuronIds.size) {
            "Destination buffer is smaller than the neuron population."
        }
        if (eventRateHz == 0.0 || pulseCurrentNanoAmps == 0.0) return

        val probability = eventProbability(deltaTimeMs)
        for (index in neuronIds.indices) {
            if (random.nextDouble() < probability) {
                destination[index] = pulseCurrentNanoAmps
            }
        }
    }

    private fun eventProbability(deltaTimeMs: Double): Double =
        1.0 - exp(-eventRateHz * deltaTimeMs / 1000.0)
}

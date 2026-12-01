package dev.snnsphere.neural

/**
 * Pair-selection policy for pair-based STDP.
 *
 * ALL_TO_ALL preserves the historical exponentially traced rule. NEAREST_NEIGHBOR
 * pairs each pre/post event with the most recent still-unpaired event on the
 * opposite side of the same synapse.
 */
enum class StdpPairingMode {
    ALL_TO_ALL,
    NEAREST_NEIGHBOR,
}

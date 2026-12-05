package dev.snnsphere.neural

import kotlin.math.abs

/**
 * One-second statistical summary for a single synapse.
 *
 * Counts represent effective non-negligible current applications consumed by
 * postsynaptic integration, not sampled peaks or presynaptic spikes.
 */
data class SynapticWindowStatistic(
    val synapseIndex: Int,
    val contributionCount: Long,
    val excitatoryCount: Long,
    val inhibitoryCount: Long,
    val meanAbsoluteCurrentNanoAmps: Double,
    val minimumAbsoluteCurrentNanoAmps: Double,
    val maximumAbsoluteCurrentNanoAmps: Double,
) {
    init {
        require(synapseIndex >= 0)
        require(contributionCount > 0L)
        require(excitatoryCount >= 0L && inhibitoryCount >= 0L)
        require(excitatoryCount + inhibitoryCount == contributionCount)
        require(meanAbsoluteCurrentNanoAmps.isFinite() && meanAbsoluteCurrentNanoAmps >= 0.0)
        require(minimumAbsoluteCurrentNanoAmps.isFinite() && minimumAbsoluteCurrentNanoAmps >= 0.0)
        require(maximumAbsoluteCurrentNanoAmps.isFinite() && maximumAbsoluteCurrentNanoAmps >= minimumAbsoluteCurrentNanoAmps)
    }
}

/** Immutable batch for one completed simulation-time window. */
data class SynapticWindowStatistics(
    val startTimeMs: Double,
    val endTimeMs: Double,
    val synapses: List<SynapticWindowStatistic>,
) {
    init {
        require(startTimeMs.isFinite() && endTimeMs.isFinite() && endTimeMs > startTimeMs)
        require(synapses.map { it.synapseIndex }.toSet().size == synapses.size)
    }
}

/**
 * Primitive-array accumulator. Call [record] only when a non-negligible current
 * is actually consumed by postsynaptic integration. No per-contribution objects,
 * collections, callbacks, or synchronization are created.
 *
 * [drain] materializes at most one record per active synapse per window and resets
 * the arrays. The owner must call it at one-second simulation-time boundaries.
 */
class SynapticWindowAccumulator(
    synapseCount: Int,
    private val minimumRecordedCurrentNanoAmps: Double = 1e-12,
) {
    private val counts = LongArray(synapseCount)
    private val excitatoryCounts = LongArray(synapseCount)
    private val inhibitoryCounts = LongArray(synapseCount)
    private val sums = DoubleArray(synapseCount)
    private val minima = DoubleArray(synapseCount) { Double.POSITIVE_INFINITY }
    private val maxima = DoubleArray(synapseCount)
    private val activeIndices = IntArray(synapseCount)
    private var activeCount = 0

    init {
        require(synapseCount >= 0)
        require(minimumRecordedCurrentNanoAmps.isFinite() && minimumRecordedCurrentNanoAmps >= 0.0)
    }

    fun record(synapseIndex: Int, signedCurrentNanoAmps: Double, polarity: SynapseType) {
        require(synapseIndex in counts.indices)
        require(signedCurrentNanoAmps.isFinite())
        val magnitude = abs(signedCurrentNanoAmps)
        if (magnitude < minimumRecordedCurrentNanoAmps || magnitude == 0.0) return
        if (counts[synapseIndex] == 0L) activeIndices[activeCount++] = synapseIndex
        counts[synapseIndex]++
        if (polarity == SynapseType.EXCITATORY) excitatoryCounts[synapseIndex]++
        else inhibitoryCounts[synapseIndex]++
        sums[synapseIndex] += magnitude
        if (magnitude < minima[synapseIndex]) minima[synapseIndex] = magnitude
        if (magnitude > maxima[synapseIndex]) maxima[synapseIndex] = magnitude
    }

    fun drain(startTimeMs: Double, endTimeMs: Double): SynapticWindowStatistics {
        require(startTimeMs.isFinite() && endTimeMs.isFinite() && endTimeMs > startTimeMs)
        val result = ArrayList<SynapticWindowStatistic>(activeCount)
        for (position in 0 until activeCount) {
            val index = activeIndices[position]
            val count = counts[index]
            result += SynapticWindowStatistic(
                synapseIndex = index,
                contributionCount = count,
                excitatoryCount = excitatoryCounts[index],
                inhibitoryCount = inhibitoryCounts[index],
                meanAbsoluteCurrentNanoAmps = sums[index] / count,
                minimumAbsoluteCurrentNanoAmps = minima[index],
                maximumAbsoluteCurrentNanoAmps = maxima[index],
            )
            counts[index] = 0L
            excitatoryCounts[index] = 0L
            inhibitoryCounts[index] = 0L
            sums[index] = 0.0
            minima[index] = Double.POSITIVE_INFINITY
            maxima[index] = 0.0
        }
        activeCount = 0
        return SynapticWindowStatistics(startTimeMs, endTimeMs, result)
    }

    val activeSynapseCount: Int get() = activeCount
}

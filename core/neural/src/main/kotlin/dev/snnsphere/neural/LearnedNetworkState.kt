package dev.snnsphere.neural

/** One learned synaptic magnitude, keyed by its stable structural ID. */
data class LearnedSynapseWeight(
    val synapseId: String,
    val weightNanoAmps: Double,
)

/**
 * Portable, versioned snapshot of consolidated learning.
 *
 * Transient simulation state (membrane potentials, pending deliveries, currents,
 * STDP/reward traces and eligibility) is intentionally excluded.
 */
data class LearnedNetworkState(
    val formatVersion: Int,
    val topologyFingerprint: String,
    val synapseWeights: List<LearnedSynapseWeight>,
    val integritySha256: String,
)

internal object LearnedStateIntegrity {
    const val CURRENT_FORMAT_VERSION = 1

    fun topologyFingerprint(neuronIds: Collection<String>, synapses: Collection<Synapse>): String {
        val fields = buildList {
            add("SNN-SPHERE-TOPOLOGY")
            add(CURRENT_FORMAT_VERSION.toString())
            add("NEURONS")
            add(neuronIds.size.toString())
            addAll(neuronIds.sorted())
            add("SYNAPSES")
            add(synapses.size.toString())
            synapses.sortedBy { it.id }.forEach { synapse ->
                add(synapse.id)
                add(synapse.sourceNeuronId)
                add(synapse.targetNeuronId)
                add(synapse.type.name)
                add(synapse.delaySteps.toString())
                add(java.lang.Double.doubleToLongBits(synapse.decayTimeConstantMs).toString())
            }
        }
        return sha256(fields)
    }

    fun integrityHash(
        formatVersion: Int,
        topologyFingerprint: String,
        weights: Collection<LearnedSynapseWeight>,
    ): String {
        val fields = buildList {
            add("SNN-SPHERE-LEARNED-STATE")
            add(formatVersion.toString())
            add(topologyFingerprint)
            weights.sortedBy { it.synapseId }.forEach { weight ->
                add(weight.synapseId)
                add(java.lang.Double.doubleToLongBits(weight.weightNanoAmps).toString())
            }
        }
        return sha256(fields)
    }

    private fun sha256(fields: List<String>): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        fields.forEach { field ->
            val bytes = field.toByteArray(Charsets.UTF_8)
            val size = bytes.size
            digest.update((size ushr 24).toByte())
            digest.update((size ushr 16).toByte())
            digest.update((size ushr 8).toByte())
            digest.update(size.toByte())
            digest.update(bytes)
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }
}

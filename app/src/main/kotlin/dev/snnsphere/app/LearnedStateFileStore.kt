package dev.snnsphere.app

import android.util.AtomicFile
import dev.snnsphere.neural.LearnedNetworkState
import dev.snnsphere.neural.LearnedSynapseWeight
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Atomic, app-private persistence for consolidated neural learning.
 *
 * The file is intentionally a small, explicit binary envelope rather than a Java
 * object serialization stream. The neural core remains unaware of Android storage.
 */
internal class LearnedStateFileStore(file: File) {
    private val atomicFile = AtomicFile(file)
    private val mutex = Mutex()

    suspend fun read(): LearnedNetworkState? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val base = atomicFile.baseFile
            val backup = File(base.path + ".bak")
            if (!base.exists() && !backup.exists()) return@withContext null

            DataInputStream(atomicFile.openRead().buffered()).use { input ->
                val magic = input.readInt()
                if (magic != MAGIC) throw IOException("Invalid learned-state file signature.")
                val containerVersion = input.readInt()
                if (containerVersion != CONTAINER_VERSION) {
                    throw IOException("Unsupported learned-state container version: $containerVersion.")
                }
                val formatVersion = input.readInt()
                val topologyFingerprint = input.readUTF()
                val count = input.readInt()
                if (count !in 0..MAX_SYNAPSE_COUNT) {
                    throw IOException("Invalid learned-state synapse count: $count.")
                }
                val weights = ArrayList<LearnedSynapseWeight>(count)
                repeat(count) {
                    val id = input.readUTF()
                    val weight = input.readDouble()
                    if (id.isBlank() || !weight.isFinite()) {
                        throw IOException("Learned-state file contains an invalid synapse entry.")
                    }
                    weights += LearnedSynapseWeight(id, weight)
                }
                val integrity = input.readUTF()
                if (input.read() != -1) {
                    throw IOException("Learned-state file contains unexpected trailing data.")
                }
                LearnedNetworkState(
                    formatVersion = formatVersion,
                    topologyFingerprint = topologyFingerprint,
                    synapseWeights = weights,
                    integritySha256 = integrity,
                )
            }
        }
    }

    suspend fun write(state: LearnedNetworkState) = mutex.withLock {
        withContext(Dispatchers.IO) {
            var rawOutput: FileOutputStream? = null
            try {
                val stream = atomicFile.startWrite()
                rawOutput = stream
                val output = DataOutputStream(stream)
                output.writeInt(MAGIC)
                output.writeInt(CONTAINER_VERSION)
                output.writeInt(state.formatVersion)
                output.writeUTF(state.topologyFingerprint)
                require(state.synapseWeights.size <= MAX_SYNAPSE_COUNT) {
                    "Learned state exceeds the supported synapse count."
                }
                output.writeInt(state.synapseWeights.size)
                state.synapseWeights.forEach { weight ->
                    output.writeUTF(weight.synapseId)
                    output.writeDouble(weight.weightNanoAmps)
                }
                output.writeUTF(state.integritySha256)
                output.flush()
                atomicFile.finishWrite(stream)
                rawOutput = null
            } catch (error: Throwable) {
                rawOutput?.let(atomicFile::failWrite)
                throw error
            }
        }
    }

    private companion object {
        const val MAGIC = 0x534E4E53 // "SNNS"
        const val CONTAINER_VERSION = 1
        const val MAX_SYNAPSE_COUNT = 1_000_000
    }
}

package dev.snnsphere.app

import android.util.AtomicFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.CRC32
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Atomic app-private persistence for the compact TD value-function parameters.
 * The domain model remains independent of Android storage and validates restored bounds.
 */
internal class CriticStateFileStore(file: File) {
    private val atomicFile = AtomicFile(file)
    private val mutex = Mutex()

    suspend fun read(): List<Double>? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val base = atomicFile.baseFile
            val backup = File(base.path + ".bak")
            if (!base.exists() && !backup.exists()) return@withContext null

            val bytes = atomicFile.openRead().use { it.readBytes() }
            if (bytes.size < MINIMUM_FILE_SIZE) throw IOException("Critic state file is truncated.")
            val payloadSize = bytes.size - CHECKSUM_BYTES
            val checksum = CRC32().apply { update(bytes, 0, payloadSize) }.value
            DataInputStream(ByteArrayInputStream(bytes)).use { input ->
                if (input.readInt() != MAGIC) throw IOException("Invalid critic-state file signature.")
                val version = input.readInt()
                if (version != FORMAT_VERSION) {
                    throw IOException("Unsupported critic-state format version: $version.")
                }
                val count = input.readInt()
                if (count !in 1..MAX_WEIGHT_COUNT || payloadSize != HEADER_BYTES + count * java.lang.Double.BYTES) {
                    throw IOException("Invalid critic-state weight count: $count.")
                }
                val weights = List(count) { input.readDouble() }
                val storedChecksum = input.readLong()
                if (storedChecksum != checksum || input.read() != -1) {
                    throw IOException("Critic-state checksum or trailing-data validation failed.")
                }
                if (weights.any { !it.isFinite() }) {
                    throw IOException("Critic-state file contains a non-finite weight.")
                }
                weights
            }
        }
    }

    suspend fun write(weights: List<Double>) = mutex.withLock {
        require(weights.size in 1..MAX_WEIGHT_COUNT)
        require(weights.all { it.isFinite() })
        withContext(Dispatchers.IO) {
            val payloadBuffer = ByteArrayOutputStream()
            DataOutputStream(payloadBuffer).use { output ->
                output.writeInt(MAGIC)
                output.writeInt(FORMAT_VERSION)
                output.writeInt(weights.size)
                weights.forEach(output::writeDouble)
            }
            val payload = payloadBuffer.toByteArray()
            val checksum = CRC32().apply { update(payload) }.value
            var rawOutput: FileOutputStream? = null
            try {
                val stream = atomicFile.startWrite()
                rawOutput = stream
                val output = DataOutputStream(stream)
                output.write(payload)
                output.writeLong(checksum)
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
        const val MAGIC = 0x534E4E43 // "SNNC"
        const val FORMAT_VERSION = 1
        const val MAX_WEIGHT_COUNT = 32
        const val HEADER_BYTES = Int.SIZE_BYTES * 3
        const val CHECKSUM_BYTES = java.lang.Long.BYTES
        const val MINIMUM_FILE_SIZE = HEADER_BYTES + java.lang.Double.BYTES + CHECKSUM_BYTES
    }
}

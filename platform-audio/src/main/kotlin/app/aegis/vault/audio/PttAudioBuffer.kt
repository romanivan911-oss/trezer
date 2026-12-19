package app.aegis.vault.audio

import android.os.SharedMemory
import java.io.Closeable

object AudioConstants {
    const val SAMPLE_RATE_HZ: Int = 16_000
    const val BYTES_PER_SAMPLE: Int = 2
    const val MAX_DURATION_MS: Long = 30_000L
    const val MAX_PCM_BYTES: Int = SAMPLE_RATE_HZ * BYTES_PER_SAMPLE * 30
}

class PttAudioBuffer(
    private var maxBytes: Int = AudioConstants.MAX_PCM_BYTES,
    private var maxDurationMs: Long = AudioConstants.MAX_DURATION_MS
) {
    @Synchronized fun setMaxSeconds(seconds: Int) {
        val s = seconds.coerceIn(5, 30)
        maxDurationMs = s * 1000L
        maxBytes = AudioConstants.SAMPLE_RATE_HZ * AudioConstants.BYTES_PER_SAMPLE * s
    }
    private val buffer = ByteArray(maxBytes)
    private var offset = 0
    private var recording = false
    private var startedAtMs = 0L

    @Synchronized fun isRecording(): Boolean = recording
    @Synchronized fun recordedBytes(): Int = offset

    @Synchronized
    fun start(nowMs: Long) {
        buffer.fill(0); offset = 0; startedAtMs = nowMs; recording = true
    }

    @Synchronized
    fun append(pcmChunk: ByteArray, nowMs: Long): Boolean = append(pcmChunk, pcmChunk.size, nowMs)

    @Synchronized
    fun append(pcmChunk: ByteArray, length: Int, nowMs: Long): Boolean {
        if (!recording) return false
        if (nowMs - startedAtMs >= maxDurationMs || offset >= maxBytes) { recording = false; return false }
        val toCopy = minOf(length, pcmChunk.size, maxBytes - offset)
        if (toCopy > 0) { System.arraycopy(pcmChunk, 0, buffer, offset, toCopy); offset += toCopy }
        if (offset >= maxBytes || nowMs - startedAtMs >= maxDurationMs) { recording = false; return false }
        return true
    }

    @Synchronized fun stop() { recording = false }
    @Synchronized fun snapshotCopy(): ByteArray = buffer.copyOf(offset)
    @Synchronized fun onBackground() { wipe() }

    @Synchronized
    fun wipe() {
        recording = false; buffer.fill(0); offset = 0; startedAtMs = 0L
    }
}

class SharedMemoryPcmHolder private constructor(
    val sharedMemory: SharedMemory,
    val lengthBytes: Int
) : Closeable {
    companion object {
        fun fromPcmAndWipeSource(sourcePcm: ByteArray): SharedMemoryPcmHolder {
            val length = sourcePcm.size
            val size = length.coerceAtLeast(1)
            val shm = SharedMemory.create("trezer_ptt", size)
            val mapped = shm.mapReadWrite()
            try { if (length > 0) mapped.put(sourcePcm, 0, length) } finally { SharedMemory.unmap(mapped); sourcePcm.fill(0) }
            return SharedMemoryPcmHolder(shm, length)
        }
    }

    override fun close() {
        runCatching {
            val mapped = sharedMemory.mapReadWrite()
            try {
                val zeros = ByteArray(minOf(4096, lengthBytes.coerceAtLeast(1)))
                while (mapped.hasRemaining()) mapped.put(zeros, 0, minOf(zeros.size, mapped.remaining()))
            } finally { SharedMemory.unmap(mapped) }
        }
        runCatching { sharedMemory.close() }
    }
}

package app.aegis.vault.audio

import android.os.SharedMemory
import java.io.Closeable

object AudioConstants {
    const val SAMPLE_RATE_HZ: Int = 16_000
    const val BYTES_PER_SAMPLE: Int = 2
    const val MAX_DURATION_MS: Long = 30_000L
    const val MAX_PCM_BYTES: Int = SAMPLE_RATE_HZ * BYTES_PER_SAMPLE * 30 // 960 000 байт
}

class PttAudioBuffer(
    private val maxBytes: Int = AudioConstants.MAX_PCM_BYTES,
    private val maxDurationMs: Long = AudioConstants.MAX_DURATION_MS
) {
    private val buffer = ByteArray(maxBytes)
    private var offset = 0
    private var recording = false
    private var startedAtMs = 0L

    fun isRecording(): Boolean = recording
    fun recordedBytes(): Int = offset

    fun start(nowMs: Long) {
        wipe()
        startedAtMs = nowMs
        recording = true
    }

    /**
     * Добавляет порцию 16 кГц моно PCM.
     * Возвращает true, если запись продолжается, и false, если сработал авто-стоп (30 с или лимит буфера).
     */
    fun append(pcmChunk: ByteArray, nowMs: Long): Boolean {
        if (!recording) return false
        if (nowMs - startedAtMs >= maxDurationMs || offset >= maxBytes) {
            stop()
            return false
        }
        val toCopy = minOf(pcmChunk.size, maxBytes - offset)
        if (toCopy > 0) {
            System.arraycopy(pcmChunk, 0, buffer, offset, toCopy)
            offset += toCopy
        }
        if (offset >= maxBytes || nowMs - startedAtMs >= maxDurationMs) {
            stop()
            return false
        }
        return true
    }

    fun stop() {
        recording = false
    }

    fun snapshotCopy(): ByteArray = buffer.copyOf(offset)

    fun onBackground() {
        wipe()
    }

    fun wipe() {
        recording = false
        buffer.fill(0)
        offset = 0
        startedAtMs = 0L
    }
}

class SharedMemoryPcmHolder private constructor(
    val sharedMemory: SharedMemory,
    val lengthBytes: Int
) : Closeable {
    companion object {
        fun fromPcmAndWipeSource(sourcePcm: ByteArray): SharedMemoryPcmHolder {
            val size = sourcePcm.size.coerceAtLeast(1)
            val shm = SharedMemory.create("aegis_ptt", size)
            val mapped = shm.mapReadWrite()
            try {
                if (sourcePcm.isNotEmpty()) {
                    mapped.put(sourcePcm)
                }
            } finally {
                SharedMemory.unmap(mapped)
                sourcePcm.fill(0)
            }
            return SharedMemoryPcmHolder(shm, sourcePcm.size)
        }
    }

    override fun close() {
        runCatching {
            val mapped = sharedMemory.mapReadWrite()
            try {
                while (mapped.hasRemaining()) {
                    mapped.put(0)
                }
            } finally {
                SharedMemory.unmap(mapped)
            }
        }
        runCatching { sharedMemory.close() }
    }
}

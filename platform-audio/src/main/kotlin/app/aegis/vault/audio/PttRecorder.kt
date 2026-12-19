package app.aegis.vault.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock

class PttRecorder(
    private val context: Context,
    private val buffer: PttAudioBuffer = PttAudioBuffer()
) {
    private var record: AudioRecord? = null
    private var worker: Thread? = null

    @Volatile private var running = false

    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun setMaxDurationSeconds(seconds: Int) = buffer.setMaxSeconds(seconds)
    fun isRecording(): Boolean = running
    fun recordedBytes(): Int = buffer.recordedBytes()
    fun peekPcm(): ByteArray = buffer.snapshotCopy()

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        if (running) return true
        if (!hasPermission()) return false
        val minBytes = AudioRecord.getMinBufferSize(AudioConstants.SAMPLE_RATE_HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBytes <= 0) return false
        val rec = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(AudioConstants.SAMPLE_RATE_HZ).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                .setBufferSizeInBytes(minBytes * 2)
                .build()
        } catch (_: Exception) { return false }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { runCatching { rec.release() }; return false }
        buffer.start(nowMs); record = rec; running = true
        runCatching { rec.startRecording() }.onFailure { running = false; record = null; runCatching { rec.release() }; return false }
        worker = Thread({ readLoop(rec) }, "trezer-ptt").also { it.isDaemon = true; it.start() }
        return true
    }

    private fun readLoop(rec: AudioRecord) {
        val chunk = ByteArray(AudioConstants.SAMPLE_RATE_HZ / 10 * AudioConstants.BYTES_PER_SAMPLE)
        try {
            while (running) {
                val n = rec.read(chunk, 0, chunk.size)
                if (n < 0) break
                if (n == 0) continue
                if (!buffer.append(chunk, n, SystemClock.elapsedRealtime())) { running = false; break }
            }
        } catch (_: Exception) {
        } finally { chunk.fill(0) }
    }

    @Synchronized
    fun stopAndTake(): ByteArray {
        running = false
        record?.let { rec -> runCatching { rec.stop() }; runCatching { rec.release() } }
        record = null
        worker?.let { runCatching { it.join(400L) } }
        worker = null
        buffer.stop()
        val pcm = buffer.snapshotCopy()
        buffer.wipe()
        return pcm
    }

    fun cancel() { stopAndTake().fill(0) }

    fun onBackground() {
        running = false
        record?.let { rec -> runCatching { rec.stop() }; runCatching { rec.release() } }
        record = null
        buffer.onBackground()
    }
}

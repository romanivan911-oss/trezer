package app.aegis.vault.whisper

import android.app.ActivityManager
import android.content.Context
import java.io.File

enum class WhisperPreset(
    val id: String,
    val title: String,
    val quality: String,
    val fileName: String,
    val expectedBytes: Long,
    val approxMb: Int,
    val minAudioCtx: Int,
    val audioCtxPad: Int,
    val maxTokensCap: Int,
    val wrongModelHint: String,
    val downloadUrl: String
) {
    MAX(
        id = "max", title = "Максимум",
        quality = "small · q8_0 · 252 МБ — лучшее качество",
        fileName = "whisper_small_q8.bin", expectedBytes = 264_464_607L, approxMb = 252,
        minAudioCtx = 256, audioCtxPad = 16, maxTokensCap = 384,
        wrongModelHint = "нужен ggml-small-q8_0.bin (264 464 607 байт)",
        downloadUrl = "https://huggingface.co/URSco/obereg-gemma4/resolve/main/ggml-small-q8_0.bin"
    ),
    BALANCE(
        id = "balance", title = "Баланс",
        quality = "small · q5_1 · 181 МБ",
        fileName = "whisper_small_q5.bin", expectedBytes = 190_085_487L, approxMb = 181,
        minAudioCtx = 256, audioCtxPad = 16, maxTokensCap = 384,
        wrongModelHint = "нужен ggml-small-q5_1.bin (190 085 487 байт)",
        downloadUrl = "https://huggingface.co/URSco/obereg-gemma4/resolve/main/ggml-small-q5_1.bin"
    ),
    FAST(
        id = "fast", title = "Быстро",
        quality = "base · q5_1 · 59 МБ — качество среднее",
        fileName = "whisper_base_q5.bin", expectedBytes = 59_707_625L, approxMb = 59,
        minAudioCtx = 128, audioCtxPad = 16, maxTokensCap = 320,
        wrongModelHint = "нужен ggml-base-q5_1.bin (59 707 625 байт)",
        downloadUrl = "https://huggingface.co/URSco/obereg-gemma4/resolve/main/ggml-base-q5_1.bin"
    ),
    MINIMUM(
        id = "minimum", title = "Минимум",
        quality = "tiny · q5_1 · 32 МБ — текст часто с ошибками",
        fileName = "whisper_tiny_q5.bin", expectedBytes = 32_152_673L, approxMb = 32,
        minAudioCtx = 96, audioCtxPad = 16, maxTokensCap = 256,
        wrongModelHint = "нужен ggml-tiny-q5_1.bin (32 152 673 байт)",
        downloadUrl = "https://huggingface.co/URSco/obereg-gemma4/resolve/main/ggml-tiny-q5_1.bin"
    );

    companion object {
        fun byId(id: String?): WhisperPreset = values().firstOrNull { it.id == id } ?: BALANCE
        fun all(): List<WhisperPreset> = values().toList()
    }
}

data class DeviceProfile(val ramGb: Int, val bigCores: Int) {
    val isStrong: Boolean get() = ramGb >= 6 && bigCores >= 4
    val isWeak: Boolean get() = ramGb < 4 || bigCores <= 2
}

object WhisperPresets {
    private const val PREF = "whisper_preset"
    private const val KEY_ID = "id"
    private const val KEY_MS_PER_TOK = "ms_per_ctx_tok"

    fun detect(context: Context): DeviceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        return DeviceProfile((mi.totalMem / (1024L * 1024L * 1024L)).toInt(), bigCores())
    }

    fun bigCores(): Int {
        val freqs = (0 until 8).map { cpu ->
            runCatching { File("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq").readText().trim().toLongOrNull() ?: 0L }.getOrDefault(0L)
        }
        val max = freqs.maxOrNull() ?: 0L
        if (max <= 0L) return 4
        val big = freqs.count { it > 0 && it * 10 >= max * 7 }
        return big.coerceIn(1, 4)
    }

    fun recommend(context: Context): WhisperPreset = detect(context).let {
        when { it.isWeak -> WhisperPreset.MINIMUM; it.isStrong -> WhisperPreset.BALANCE; else -> WhisperPreset.FAST }
    }

    fun current(context: Context): WhisperPreset {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val id = sp.getString(KEY_ID, null) ?: recommend(context).also { sp.edit().putString(KEY_ID, it.id).apply() }.id
        return WhisperPreset.byId(id)
    }

    fun select(context: Context, preset: WhisperPreset) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY_ID, preset.id).apply()
    }

    fun recordSpeed(context: Context, encMs: Long, audioCtx: Int) {
        if (encMs <= 0 || audioCtx <= 0) return
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putFloat(KEY_MS_PER_TOK, encMs.toFloat() / audioCtx).apply()
    }

    fun speedMsPerCtxTok(context: Context): Float =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getFloat(KEY_MS_PER_TOK, 0f)

    fun estimateFiveSecondsMs(context: Context): Int =
        speedMsPerCtxTok(context).let { if (it <= 0f) 0 else (it * 266f).toInt() }
}

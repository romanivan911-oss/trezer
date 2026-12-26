package app.aegis.vault.whisper

import android.app.ActivityManager
import android.content.Context
import java.io.File

private const val HF_BASE = "https://huggingface.co/URSco/obereg-gemma4/resolve/main/"

enum class WhisperPreset(
    val id: String,
    val title: String,
    val quality: String,
    val fileName: String,
    val expectedBytes: Long,
    val expectedSha256: String,
    val approxMb: Int,
    val minAudioCtx: Int,
    val audioCtxPad: Int,
    val maxTokensCap: Int,
    val maxRecordSeconds: Int,
    val wrongModelHint: String,
    val downloadUrl: String
) {
    MAX(
        id = "max", title = "Максимум",
        quality = "small · q8_0 · 252 МБ · запись до 30 с — лучшее качество (8–12 ГБ ОЗУ)",
        fileName = "whisper_small_q8.bin", expectedBytes = 264_464_607L,
        expectedSha256 = "49c8fb02b65e6049d5fa6c04f81f53b867b5ec9540406812c643f177317f779f", approxMb = 252,
        minAudioCtx = 320, audioCtxPad = 24, maxTokensCap = 448, maxRecordSeconds = 30,
        wrongModelHint = "нужен ggml-small-q8_0.bin (264 464 607 байт)",
        downloadUrl = HF_BASE + "ggml-small-q8_0.bin"
    ),
    BALANCE(
        id = "balance", title = "Баланс",
        quality = "small · q5_1 · 181 МБ · запись до 30 с — высокая точность (6+ ГБ ОЗУ)",
        fileName = "whisper_small_q5.bin", expectedBytes = 190_085_487L,
        expectedSha256 = "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb", approxMb = 181,
        minAudioCtx = 256, audioCtxPad = 24, maxTokensCap = 384, maxRecordSeconds = 30,
        wrongModelHint = "нужен ggml-small-q5_1.bin (190 085 487 байт)",
        downloadUrl = HF_BASE + "ggml-small-q5_1.bin"
    ),
    FAST(
        id = "fast", title = "Быстро",
        quality = "base · q5_1 · 59 МБ · запись до 15 с — оптимально для 4 ГБ ОЗУ",
        fileName = "whisper_base_q5.bin", expectedBytes = 59_707_625L,
        expectedSha256 = "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898", approxMb = 59,
        minAudioCtx = 192, audioCtxPad = 24, maxTokensCap = 320, maxRecordSeconds = 15,
        wrongModelHint = "нужен ggml-base-q5_1.bin (59 707 625 байт)",
        downloadUrl = HF_BASE + "ggml-base-q5_1.bin"
    ),
    MINIMUM(
        id = "minimum", title = "Минимум",
        quality = "tiny · q5_1 · 32 МБ · запись до 15 с — для 3–4 ГБ ОЗУ и слабых CPU",
        fileName = "whisper_tiny_q5.bin", expectedBytes = 32_152_673L,
        expectedSha256 = "818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7", approxMb = 32,
        minAudioCtx = 192, audioCtxPad = 16, maxTokensCap = 256, maxRecordSeconds = 15,
        wrongModelHint = "нужен ggml-tiny-q5_1.bin (32 152 673 байт)",
        downloadUrl = HF_BASE + "ggml-tiny-q5_1.bin"
    );

    companion object {
        fun byId(id: String?): WhisperPreset = values().firstOrNull { it.id == id } ?: BALANCE
        fun all(): List<WhisperPreset> = values().toList()
    }
}

data class DeviceProfile(val ramMb: Int, val availMb: Int, val bigCores: Int) {
    val tier: Int get() = when {
        ramMb <= 4_600 -> 1
        ramMb <= 6_800 -> 2
        else -> 3
    }
    val recommendedThreads: Int get() = when (tier) {
        1 -> bigCores.coerceIn(2, 3)
        2 -> bigCores.coerceIn(2, 4)
        else -> bigCores.coerceIn(4, 6)
    }
    val maxAudioCtxCap: Int get() = when (tier) {
        1 -> 768
        2 -> 1152
        else -> 1500
    }
    val useFlashAttn: Boolean get() = tier >= 2
    val isRamSupported: Boolean get() = ramMb >= 2_800
}

object WhisperPresets {
    private const val PREF = "whisper_preset"
    private const val KEY_ID = "id"
    private const val KEY_MS_PER_TOK = "ms_per_ctx_tok"

    fun detect(context: Context): DeviceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        val totalMb = (mi.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1024)
        val availMb = (mi.availMem / (1024L * 1024L)).toInt().coerceAtLeast(256)
        return DeviceProfile(totalMb, availMb, bigCores())
    }

    fun bigCores(): Int {
        val freqs = (0 until 8).map { cpu ->
            runCatching { File("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq").readText().trim().toLongOrNull() ?: 0L }.getOrDefault(0L)
        }
        val max = freqs.maxOrNull() ?: 0L
        if (max <= 0L) return 3
        val big = freqs.count { it > 0 && it * 10 >= max * 7 }
        return big.coerceIn(2, 6)
    }

    fun recommend(context: Context): WhisperPreset = detect(context).let {
        when {
            it.ramMb <= 3_200 -> WhisperPreset.MINIMUM
            it.tier == 1 -> WhisperPreset.FAST
            it.tier == 2 -> WhisperPreset.BALANCE
            else -> WhisperPreset.MAX
        }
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

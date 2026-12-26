package app.aegis.vault.export

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

object VaultImport {
    const val MAX_BYTES = 512 * 1024
    const val TOTAL_MAX_BYTES = 4 * 1024 * 1024
    const val MAX_FILES = 20
    private const val MAX_NAME = 64
    private val FORBIDDEN = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    fun displayName(context: Context, uri: Uri): String {
        var name = "импорт.txt"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) { val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0 && !c.isNull(i)) name = c.getString(i) }
            }
        }
        return name
    }

    fun sizeOf(context: Context, uri: Uri): Long {
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) { val i = c.getColumnIndex(OpenableColumns.SIZE); if (i >= 0 && !c.isNull(i)) size = c.getLong(i) }
            }
        }
        return size
    }

    fun sanitizeName(raw: String): String {
        var base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        base = base.filter { it !in FORBIDDEN && it >= ' ' }.trim('.', ' ')
        if (base.isEmpty()) base = "импорт"
        val dot = base.lastIndexOf('.')
        if (dot <= 0 || base.substring(dot + 1).lowercase() !in setOf("txt", "md")) base = "$base.txt"
        val ext = base.substringAfterLast('.', "txt").lowercase()
        val stem = base.substringBeforeLast('.', base).take(MAX_NAME - (ext.length + 1))
        return "$stem.$ext"
    }

    fun uniqueName(candidate: String, existing: Set<String>): String {
        val lower = existing.map { it.lowercase() }.toSet()
        if (candidate.lowercase() !in lower) return candidate
        val ext = candidate.substringAfterLast('.', "txt")
        val stem = candidate.substringBeforeLast('.', candidate)
        for (n in 2..999) {
            val next = "$stem ($n).$ext"
            if (next.lowercase() !in lower) return next
        }
        return "$stem-${System.currentTimeMillis() % 100000}.$ext"
    }

    fun importMany(
        context: Context, uris: List<Uri>, existingNames: List<String>,
        isCancelled: () -> Boolean = { false },
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> },
        writeBatch: (List<Pair<String, ByteArray>>) -> CommitOutcome
    ): Result<List<String>> {
        if (uris.isEmpty()) return Result.failure(IllegalArgumentException("Файлы не выбраны"))
        if (uris.size > MAX_FILES) return Result.failure(IllegalArgumentException("Максимум $MAX_FILES файлов за раз"))
        val taken = existingNames.filter { it.isNotEmpty() }.toMutableSet()
        val batch = mutableListOf<Pair<String, ByteArray>>()
        var sumBytes = 0L
        try {
            for ((idx, uri) in uris.withIndex()) {
                if (isCancelled()) return Result.failure(java.util.concurrent.CancellationException("Операция отменена"))
                val srcName = displayName(context, uri)
                onProgress(idx, uris.size, srcName)
                val bytes = readLimited(context, uri, MAX_BYTES)
                sumBytes += bytes.size
                if (sumBytes > TOTAL_MAX_BYTES) {
                    bytes.fill(0)
                    return Result.failure(IllegalArgumentException("Суммарный размер больше ${TOTAL_MAX_BYTES / (1024 * 1024)} МБ"))
                }
                val problem = validateText(bytes)
                if (problem != null) { bytes.fill(0); return Result.failure(IllegalArgumentException("$srcName: $problem")) }
                val target = uniqueName(sanitizeName(srcName), taken)
                taken.add(target)
                batch.add(target to bytes)
            }
            if (isCancelled()) return Result.failure(java.util.concurrent.CancellationException("Операция отменена"))
            onProgress(uris.size, uris.size, "")
            val outcome = writeBatch(batch)
            if (!outcome.isOk) return Result.failure(IllegalStateException(outcome.message()))
            return Result.success(batch.map { it.first })
        } catch (t: Throwable) {
            return Result.failure(IllegalArgumentException(t.message ?: "Ошибка импорта"))
        } finally {
            batch.forEach { (_, b) -> b.fill(0) }
        }
    }

    private fun readLimited(context: Context, uri: Uri, limit: Int): ByteArray {
        context.contentResolver.openInputStream(uri)?.use { ins ->
            val out = ByteArrayOutputStream(); val buf = ByteArray(16 * 1024); var total = 0
            try {
                while (true) {
                    val n = ins.read(buf); if (n <= 0) break
                    total += n
                    if (total > limit) { out.reset(); throw IllegalArgumentException("Файл больше ${limit / 1024} КБ") }
                    out.write(buf, 0, n)
                }
                return out.toByteArray()
            } finally { buf.fill(0) }
        }
        throw IllegalArgumentException("Не удалось открыть файл")
    }

    private fun validateText(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return "Файл пустой"
        val decoder = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try { decoder.decode(ByteBuffer.wrap(bytes)).toString() } catch (_: Exception) { return "Файл не является текстом UTF-8" }
        if (text.indexOf('\u0000') >= 0) return "Файл содержит нулевые байты"
        for (ch in text) if (ch.code < 0x20 && ch != '\n' && ch != '\r' && ch != '\t') return "Файл содержит управляющие символы"
        return null
    }
}

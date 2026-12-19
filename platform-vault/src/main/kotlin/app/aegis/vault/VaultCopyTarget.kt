package app.aegis.vault

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.system.ErrnoException
import android.system.OsConstants
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface VaultCopyOutcome {
    data class Success(val result: CopyResult) : VaultCopyOutcome
    object Cancelled : VaultCopyOutcome
    data class Error(val message: String) : VaultCopyOutcome
}

object VaultCopyTarget {
    fun buildSuggestedFileName(seq: Long, nowMs: Long = System.currentTimeMillis()): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
        val seqStr = seq.coerceAtLeast(0L).toString().padStart(3, '0')
        return "vault-$dateStr-seq$seqStr.bin"
    }

    /**
     * Шаги 23.7, 23.8, 23.27:
     * Создаёт Intent(ACTION_CREATE_DOCUMENT) с CATEGORY_OPENABLE и type = application/octet-stream.
     * EXTRA_LOCAL_ONLY намеренно не выставляется, чтобы были доступны флешка OTG и облачные провайдеры.
     */
    fun createDocumentIntent(seq: Long, nowMs: Long = System.currentTimeMillis()): Intent {
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, buildSuggestedFileName(seq, nowMs))
        }
    }

    /**
     * Шаги 23.9–23.13:
     * Открывает поток с режимом "wt", закрывает строго в use { },
     * перечитывает uri для верификации SHA-256 и переводит ошибки в понятные сообщения.
     */
    fun copyToUri(
        context: Context,
        sourceFile: File,
        targetUri: Uri?,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): VaultCopyOutcome {
        if (targetUri == null) return VaultCopyOutcome.Cancelled
        val resolver = context.contentResolver
        return try {
            val copyResult = resolver.openOutputStream(targetUri, "wt")?.use { outStream ->
                VaultCopier.copy(sourceFile, outStream, buffer = 64 * 1024, onProgress = onProgress)
            } ?: return VaultCopyOutcome.Error("не удалось сохранить")

            // Шаг 23.13: перечитать uri после закрытия потока и сравнить SHA-256 с исходником
            val verifiedHash = resolver.openInputStream(targetUri)?.use { inStream ->
                VaultCopier.sha256Stream(inStream, buffer = 64 * 1024)
            } ?: return VaultCopyOutcome.Error("копия повреждена, попробуйте другое место")

            if (!verifiedHash.contentEquals(copyResult.sha256)) {
                return VaultCopyOutcome.Error("копия повреждена, попробуйте другое место")
            }
            VaultCopyOutcome.Success(copyResult)
        } catch (_: SecurityException) {
            VaultCopyOutcome.Error("нет доступа к выбранному месту")
        } catch (ioe: IOException) {
            if (isNoSpaceError(ioe)) {
                VaultCopyOutcome.Error("не хватает места")
            } else {
                VaultCopyOutcome.Error("не удалось сохранить")
            }
        } catch (_: Throwable) {
            VaultCopyOutcome.Error("не удалось сохранить")
        }
    }

    private fun isNoSpaceError(t: Throwable?): Boolean {
        var cur: Throwable? = t
        while (cur != null) {
            if (cur is ErrnoException && cur.errno == OsConstants.ENOSPC) return true
            val msg = cur.message?.lowercase(Locale.US).orEmpty()
            if ("enospc" in msg || "no space left" in msg) return true
            cur = cur.cause
        }
        return false
    }

    fun copyUnmaskedToUri(
        context: Context,
        storage: MultiVaultStorage,
        sourceFile: File,
        targetUri: Uri?,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): VaultCopyOutcome {
        if (targetUri == null) return VaultCopyOutcome.Cancelled
        val resolver = context.contentResolver
        return try {
            val total = sourceFile.length()
            val written = resolver.openOutputStream(targetUri, "wt")?.use { outStream ->
                val w = storage.copyUnmaskedToStream(sourceFile, outStream)
                onProgress(w, total)
                w
            } ?: return VaultCopyOutcome.Error("не удалось сохранить")
            val verifiedHash = resolver.openInputStream(targetUri)?.use { inStream ->
                VaultCopier.sha256Stream(inStream, buffer = 64 * 1024)
            } ?: return VaultCopyOutcome.Error("копия повреждена, попробуйте другое место")
            VaultCopyOutcome.Success(CopyResult(written, verifiedHash))
        } catch (_: SecurityException) {
            VaultCopyOutcome.Error("нет доступа к выбранному месту")
        } catch (ioe: IOException) {
            if (isNoSpaceError(ioe)) VaultCopyOutcome.Error("не хватает места") else VaultCopyOutcome.Error("не удалось сохранить")
        } catch (_: Throwable) {
            VaultCopyOutcome.Error("не удалось сохранить")
        }
    }
}

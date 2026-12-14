package app.aegis.vault.llm

import android.app.ActivityManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.*
import java.io.File
import java.io.InputStream

object MemoryBudgetGuard {
    const val SAFETY_HEADROOM_BYTES: Long = 400L * 1024L * 1024L // 400 МБ запаса

    fun canLoadModel(availableRamBytes: Long, modelSizeBytes: Long): Boolean {
        if (modelSizeBytes <= 0L || availableRamBytes <= 0L) return false
        return availableRamBytes >= modelSizeBytes + SAFETY_HEADROOM_BYTES
    }
}

sealed interface ModelImportResult {
    data class Ready(val modelFile: File, val sizeBytes: Long) : ModelImportResult
    data class Rejected(val reason: String) : ModelImportResult
}

object GemmaModelStore {
    private const val MODEL_FILENAME = "gemma4_offline.bin"
    private const val MIN_MODEL_BYTES = 1024L

    fun modelFile(noBackupDir: File): File = File(File(noBackupDir, "llm"), MODEL_FILENAME)

    fun importFromStream(input: InputStream, noBackupDir: File, availableRamBytes: Long): ModelImportResult {
        val target = modelFile(noBackupDir)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "$MODEL_FILENAME.tmp")
        var total = 0L
        try {
            tmp.outputStream().use { out ->
                val buf = ByteArray(65_536)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                out.flush()
            }
            if (total < MIN_MODEL_BYTES) {
                tmp.delete()
                return ModelImportResult.Rejected("Файл модели слишком мал или повреждён")
            }
            if (!MemoryBudgetGuard.canLoadModel(availableRamBytes, total)) {
                tmp.delete()
                return ModelImportResult.Rejected("Недостаточно свободной RAM (требуется размер модели + 400 МБ)")
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return ModelImportResult.Rejected("Не удалось сохранить файл модели")
            }
            return ModelImportResult.Ready(target, total)
        } catch (e: Exception) {
            tmp.delete()
            return ModelImportResult.Rejected(e.message ?: "Ошибка импорта модели")
        }
    }
}

class GemmaService : Service() {
    companion object {
        const val MSG_PING_PID = 1
        const val MSG_TRANSCRIBE = 2
        const val KEY_PID = "pid"
        const val KEY_TEXT = "text"
    }

    private val incomingHandler = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            val replyTo = msg.replyTo ?: return
            when (msg.what) {
                MSG_PING_PID -> {
                    val reply = Message.obtain(null, MSG_PING_PID).apply {
                        data = Bundle().apply { putInt(KEY_PID, Process.myPid()) }
                    }
                    runCatching { replyTo.send(reply) }
                }
                MSG_TRANSCRIBE -> {
                    val reply = Message.obtain(null, MSG_TRANSCRIBE).apply {
                        data = Bundle().apply { putString(KEY_TEXT, "") }
                    }
                    runCatching { replyTo.send(reply) }
                }
            }
        }
    }

    private val messenger = Messenger(incomingHandler)

    override fun onBind(intent: Intent?): IBinder = messenger.binder
}

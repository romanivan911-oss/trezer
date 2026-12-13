package app.aegis.vault

import android.os.Build
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * Атомарное переименование файла внутри одного каталога с fsync каталога на API 26+
 */
internal object AtomicRename {
    private const val MAGIC = 0x53474541 // AEGS in little endian
    
    /**
     * Переименовывает файл в пределах одного каталога и выполняет fsync каталога на API 26+
     *
     * @param from исходный файл
     * @param to целевой файл
     * @throws Exception если операция не удалась
     */
    fun rename(from: File, to: File) {
        // Проверяем, что оба файла находятся в одном каталоге
        if (from.parentFile != to.parentFile) {
            throw IllegalArgumentException("Файлы должны находиться в одном каталоге")
        }
        
        // Выполняем атомарное переименование
        val success = from.renameTo(to)
        if (!success) {
            throw Exception("Не удалось переименовать файл: ${from.absolutePath} -> ${to.absolutePath}")
        }
        
        // На API 26+ выполняем fsync каталога
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            syncDirectory(to.parentFile)
        }
    }
    
    /**
     * Выполняет fsync для каталога
     */
    private fun syncDirectory(directory: File) {
        try {
            // Используем стандартный способ fsync для каталога
            val channel = FileChannel.open(directory.toPath(), StandardOpenOption.READ)
            channel.force(true)
            channel.close()
        } catch (e: Exception) {
            // Если не удалось выполнить fsync, игнорируем ошибку
            // Это не критично для функциональности приложения
        }
    }
}
```
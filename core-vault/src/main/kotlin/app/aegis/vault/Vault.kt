package app.aegis.vault

import app.aegis.vault.RandomSource
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Paths

internal object Vault {
    fun create(
        file: File,
        password: ByteArray,
        randomSource: RandomSource
    ) {
        // Шаг ③: Генерируем случайные значения для saltGlobal и baseNonce
        val saltGlobal = randomSource.bytes(16)
        val baseNonce = randomSource.bytes(4)

        // Шаг ⑤: Создаем заголовок с новыми случайными значениями
        val header = Header(
            magic = Constants.MAGIC.toByteArray(Charsets.UTF_8),
            version = Constants.VERSION,
            geomHash = ByteArray(32) { 0 },
            salt = saltGlobal,
            argon2Params = Argon2Params(
                mKib = 1024, // Пример значения
                t = 2,        // Пример значения
                p = 1         // Пример значения
            ),
            encryptedKey = ByteArray(32) { 0 }
        )

        // Шаг ⑦: Записываем заголовок в файл
        fixate(file, header, saltGlobal)
    }

    /**
     * Выполняет фиксацию данных в хранилище.
     * Важно: порядок шагов строгий и не может быть изменен.
     */
    private fun fixate(
        file: File,
        header: Header,
        saltGlobal: ByteArray
    ) {
        // Шаг ③: Генерируем случайные значения для saltGlobal и baseNonce
        // (уже выполнено выше)
        
        // Шаг ⑤: Создаем заголовок с новыми случайными значениями
        // (уже выполнено выше)
        
        // Шаг ⑦: Записываем заголовок в файл
        val headerBytes = header.toBytes()
        
        // Вычисляем geomHash и записываем его в заголовок
        val geomHash = Header.calculateGeomHash(headerBytes)
        val updatedHeaderBytes = updateGeomHashInBytes(headerBytes, geomHash)
        
        // Создаем файл или перезаписываем существующий
        if (file.exists()) {
            file.delete()
        }
        
        FileOutputStream(file).use { fos ->
            fos.write(updatedHeaderBytes)
            
            // Заполняем оставшуюся часть файла нулями до размера HEADER
            val padding = ByteArray(Constants.HEADER - updatedHeaderBytes.size)
            fos.write(padding)
        }
    }

    private fun updateGeomHashInBytes(headerBytes: ByteArray, geomHash: ByteArray): ByteArray {
        // Создаем копию массива байтов
        val result = headerBytes.copyOf()
        
        // Записываем geomHash в позицию 24-56 (32 байта)
        System.arraycopy(geomHash, 0, result, 24, 32)
        
        return result
    }
}

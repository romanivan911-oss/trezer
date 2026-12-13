package app.aegis.vault

import app.aegis.vault.KeySlot.Companion.MAGIC
import app.aegis.vault.Vault.Companion.CHUNK_SIZE
import app.aegis.vault.Vault.Companion.HEADER_SIZE
import app.aegis.vault.core.crypto.Aead
import app.aegis.vault.core.crypto.Digest
import app.aegis.vault.core.crypto.Kdf
import app.aegis.vault.platform.vault.Argon2id
import app.aegis.vault.platform.vault.XChaCha20Poly1305
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@Tag("slow")
class UnlockTimingTest {

    @Test
    fun testUnlockTiming() {
        val iterations = 100
        val timesExisting = mutableListOf<Long>()
        val timesNonExisting = mutableListOf<Long>()

        // Создаем временный файл для теста
        val tempFile = File.createTempFile("test_vault", ".vault")
        tempFile.deleteOnExit()

        try {
            // Создаем заголовок с 4 слотами, где все слоты невалидны (все нули)
            val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            
            // MAGIC
            header.putInt(MAGIC)
            // VERSION
            header.putShort(2.toShort())
            // FLAGS
            header.putShort(0.toShort())
            // CHUNK_SIZE
            header.putInt(CHUNK_SIZE)
            // SLOT_COUNT
            header.putInt(4)
            // BUCKET_MIB
            header.putInt(16)
            // RESERVED
            header.putInt(0)
            // GEOM_HASH (заполняем нулями для теста)
            for (i in 0..31) {
                header.put(0.toByte())
            }
            // SALT_GLOBAL (заполняем нулями)
            for (i in 0..31) {
                header.put(0.toByte())
            }
            // BASE_NONCE (заполняем нулями)
            for (i in 0..23) {
                header.put(0.toByte())
            }
            // ARGON2_PARAMS
            header.putInt(65536) // m = 64 MiB
            header.putInt(3)     // t = 3
            header.putInt(4)     // p = 4
            
            // Заполняем оставшиеся байты нулями до конца заголовка
            while (header.position() < HEADER_SIZE - 128) {
                header.put(0.toByte())
            }
            
            // Записываем слоты (все нули)
            for (slot in 0..3) {
                // METHOD = 0
                header.put(0.toByte())
                // FLAGS = 0
                header.put(0.toByte())
                // RESERVED = 0
                header.putShort(0.toShort())
                // SALT (нули)
                for (i in 0..31) {
                    header.put(0.toByte())
                }
                // M, T, P = 0
                header.putInt(0)
                header.putInt(0)
                header.putInt(0)
                // NONCE (нули)
                for (i in 0..23) {
                    header.put(0.toByte())
                }
                // CT (нули)
                for (i in 0..31) {
                    header.put(0.toByte())
                }
                // TAG (нули)
                for (i in 0..15) {
                    header.put(0.toByte())
                }
            }

            // Записываем суперблоки A и B
            val sbSize = 512
            for (i in 0 until sbSize * 2) {
                header.put(0.toByte())
            }

            // SCREEN_LOCK_SALT и SCREEN_LOCK_HASH
            for (i in 0..31) {
                header.put(0.toByte())
            }
            for (i in 0..31) {
                header.put(0.toByte())
            }

            // CRC32 (заполняем нулями)
            header.putInt(0)

            val headerBytes = header.array()
            
            tempFile.writeBytes(headerBytes)

            // Создаем тестовый ключ для проверки
            val testKey = "test_password".toCharArray()
            val salt = ByteArray(32) { 0 }
            val params = Argon2id.Params(65536, 3, 4)
            
            val kek = Argon2id.deriveKek(testKey, salt, params)
            val dek = Kdf.deriveDek(kek)

            // Проверяем, что у нас есть доступ к AEAD
            val aead: Aead = XChaCha20Poly1305()
            
            // Заполняем файл тестовыми данными для проверки
            val testChunkSize = CHUNK_SIZE - 16 // размер данных без тега
            val testData = ByteArray(testChunkSize) { (it % 256).toByte() }
            
            // Пишем тестовые данные в чанк
            val chunkBuffer = ByteBuffer.allocate(CHUNK_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            chunkBuffer.put(testData)
            // Добавляем тег (нулевой для теста)
            for (i in 0..15) {
                chunkBuffer.put(0.toByte())
            }
            
            val chunkBytes = chunkBuffer.array()
            
            // Записываем чанк в файл
            tempFile.appendBytes(chunkBytes)

            // Проверяем время открытия с существующим слотом (все нули)
            for (i in 0 until iterations) {
                val start = System.nanoTime()
                try {
                    Vault.open(tempFile.absolutePath, testKey)
                } catch (e: Exception) {
                    // Игнорируем ошибки
                }
                val end = System.nanoTime()
                timesExisting.add(end - start)
            }

            // Проверяем время открытия с несуществующим слотом (пустой массив)
            for (i in 0 until iterations) {
                val start = System.nanoTime()
                try {
                    Vault.open(tempFile.absolutePath, charArrayOf())
                } catch (e: Exception) {
                    // Игнорируем ошибки
                }
                val end = System.nanoTime()
                timesNonExisting.add(end - start)
            }

            // Вычисляем средние значения
            val avgExisting = timesExisting.average()
            val avgNonExisting = timesNonExisting.average()

            // Проверяем, что разница не превышает 15%
            val diffPercent = abs(avgExisting - avgNonExisting) / avgExisting * 100
            
            assert(diffPercent < 15.0) { 
                "Разница во времени открытия ($diffPercent%) превышает допустимые 15%" 
            }
        } finally {
            tempFile.delete()
        }
    }
}
```
package app.aegis.vault

import app.aegis.vault.crypto.Aead
import app.aegis.vault.crypto.Argon2Params
import app.aegis.vault.crypto.Kdf
import app.aegis.vault.crypto.XChaCha20Poly1305
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TamperTest {

    @Test
    fun testChunkReorderingBreaksVerification() {
        // Создаем временный файл для теста
        val tempFile = File.createTempFile("test_vault", ".vault")
        try {
            // Создаем контейнер с двумя чанками
            val header = createTestHeader()
            val chunkSize = 65536 // 64 KiB
            val data1 = ByteArray(chunkSize) { it.toByte() }
            val data2 = ByteArray(chunkSize) { (it + 1).toByte() }

            // Записываем данные в файл
            tempFile.writeBytes(header)
            
            // Записываем два чанка
            val chunk1 = encryptChunk(data1, header.geomHash, 0, header.baseNonce)
            val chunk2 = encryptChunk(data2, header.geomHash, 1, header.baseNonce)
            
            tempFile.appendBytes(chunk1)
            tempFile.appendBytes(chunk2)

            // Читаем чанки
            val readChunk1 = tempFile.readBytes(chunkSize + 8).copyOfRange(0, chunkSize + 8)
            val readChunk2 = tempFile.readBytes(chunkSize + 8).copyOfRange(0, chunkSize + 8)

            // Переставляем чанки
            val tamperedData1 = readChunk2
            val tamperedData2 = readChunk1

            // Пытаемся расшифровать переставленные чанки - должно провалиться
            assertFailsWith<IllegalStateException> {
                decryptChunk(tamperedData1, header.geomHash, 0, header.baseNonce)
            }
            
            assertFailsWith<IllegalStateException> {
                decryptChunk(tamperedData2, header.geomHash, 1, header.baseNonce)
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testTruncationBreaksReading() {
        // Создаем временный файл для теста
        val tempFile = File.createTempFile("test_vault", ".vault")
        try {
            // Создаем контейнер с одним чанком
            val header = createTestHeader()
            val chunkSize = 65536 // 64 KiB
            val data1 = ByteArray(chunkSize) { it.toByte() }

            // Записываем данные в файл
            tempFile.writeBytes(header)
            
            // Записываем чанк
            val chunk1 = encryptChunk(data1, header.geomHash, 0, header.baseNonce)
            tempFile.appendBytes(chunk1)

            // Обрезаем файл на один чанк
            val fileSize = tempFile.length()
            val newSize = fileSize - (chunkSize + 8) // Убираем размер одного чанка
            
            tempFile.setLength(newSize)

            // Пытаемся прочитать обрезанный файл - должно провалиться
            assertFailsWith<IllegalStateException> {
                decryptChunk(tempFile.readBytes(chunkSize + 8), header.geomHash, 0, header.baseNonce)
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testArgon2MBreaksSlotOpening() {
        // Создаем временный файл для теста
        val tempFile = File.createTempFile("test_vault", ".vault")
        try {
            // Создаем контейнер с правильным заголовком
            val header = createTestHeader()
            
            // Записываем данные в файл
            tempFile.writeBytes(header)
            
            // Пытаемся открыть слот с измененным значением m
            val modifiedHeader = modifyArgon2M(header, 1000) // Изменяем m на другое значение
            
            assertFailsWith<IllegalStateException> {
                openSlot(modifiedHeader)
            }
        } finally {
            tempFile.delete()
        }
    }

    private fun createTestHeader(): Header {
        val magic = "OBRG".toByteArray(Charsets.UTF_8)
        val version = 2
        val flags = 0
        val chunkSize = 65536 // 64 KiB
        val slotCount = 4
        val bucketMiB = 16
        val saltGlobal = ByteArray(32) { 0x42 }
        val baseNonce = ByteArray(24) { 0x43 }
        
        val argon2Params = Argon2Params(m = 65536, t = 3, p = 4)
        
        // Создаем geomHash
        val headerBytes = magic + version.toShort().toByteArray() + flags.toShort().toByteArray() +
                chunkSize.toByteArray() + slotCount.toByteArray() + bucketMiB.toByteArray() +
                saltGlobal + baseNonce + argon2Params.m.toByteArray() + argon2Params.t.toByteArray() +
                argon2Params.p.toByteArray()
        
        val geomHash = XChaCha20Poly1305.sha256(headerBytes)
        
        return Header(
            magic = "OBRG",
            version = 2,
            flags = 0,
            chunkSize = 65536,
            slotCount = 4,
            bucketMiB = 16,
            saltGlobal = saltGlobal,
            baseNonce = baseNonce,
            argon2Params = argon2Params,
            geomHash = geomHash
        )
    }

    private fun encryptChunk(data: ByteArray, geomHash: ByteArray, index: Int, baseNonce: ByteArray): ByteArray {
        val nonce = createNonce(baseNonce, index)
        val aad = geomHash + index.toLong().toByteArray()
        
        // Используем XChaCha20-Poly1305 для шифрования
        val key = ByteArray(32) { 0x44 } // Простой ключ для теста
        
        return XChaCha20Poly1305.seal(key, nonce, data, aad)
    }

    private fun decryptChunk(data: ByteArray, geomHash: ByteArray, index: Int, baseNonce: ByteArray): ByteArray {
        val nonce = createNonce(baseNonce, index)
        val aad = geomHash + index.toLong().toByteArray()
        
        // Используем XChaCha20-Poly1305 для расшифрования
        val key = ByteArray(32) { 0x44 } // Простой ключ для теста
        
        return XChaCha20Poly1305.open(key, nonce, data, aad)
    }

    private fun createNonce(baseNonce: ByteArray, index: Int): ByteArray {
        val nonce = baseNonce.copyOf()
        val indexBytes = index.toLong().toByteArray()
        
        // XOR индекса с последними 8 байтами nonce
        for (i in 0 until 8) {
            nonce[16 + i] = (nonce[16 + i].toInt() xor indexBytes[i].toInt()).toByte()
        }
        
        return nonce
    }

    private fun modifyArgon2M(header: Header, newM: Int): Header {
        val modifiedParams = Argon2Params(m = newM, t = header.argon2Params.t, p = header.argon2Params.p)
        return header.copy(argon2Params = modifiedParams)
    }

    private fun openSlot(header: Header) {
        // Имитируем открытие слота с измененным значением m
        val pass = CharArray(6) { 'a' }
        try {
            val salt = ByteArray(32) { 0x45 }
            val params = header.argon2Params
            
            // Вызываем KDF с параметрами из заголовка
            val kek = Kdf.deriveKek(pass, salt, params)
            
            // Если мы дошли до этого места, значит параметры совпадают
        } finally {
            pass.fill(' ') // Затираем пароль
        }
    }

    private fun Int.toByteArray(): ByteArray {
        return byteArrayOf(
            (this and 0xFF).toByte(),
            ((this shr 8) and 0xFF).toByte(),
            ((this shr 16) and 0xFF).toByte(),
            ((this shr 24) and 0xFF).toByte()
        )
    }

    private fun Long.toByteArray(): ByteArray {
        return byteArrayOf(
            (this and 0xFF).toByte(),
            ((this shr 8) and 0xFF).toByte(),
            ((this shr 16) and 0xFF).toByte(),
            ((this shr 24) and 0xFF).toByte(),
            ((this shr 32) and 0xFF).toByte(),
            ((this shr 40) and 0xFF).toByte(),
            ((this shr 48) and 0xFF).toByte(),
            ((this shr 56) and 0xFF).toByte()
        )
    }

    private fun Short.toByteArray(): ByteArray {
        return byteArrayOf(
            (this.toInt() and 0xFF).toByte(),
            ((this.toInt() shr 8) and 0xFF).toByte()
        )
    }
}
```
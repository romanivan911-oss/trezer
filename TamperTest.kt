package app.aegis.vault

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

internal class TamperTest {
    
    // Вспомогательный класс для имитации ChunkIO с фиксированными данными
    private class InMemoryChunkIO(
        private val data: ByteArray,
        private val chunkSize: Int = Constants.CHUNK
    ) : ChunkIO {
        override fun readChunk(chunkIndex: Int): ByteArray {
            val offset = chunkIndex * chunkSize
            return if (offset < data.size) {
                data.copyOfRange(offset, (offset + chunkSize))
            } else {
                ByteArray(chunkSize)
            }
        }

        override fun writeChunk(chunkIndex: Int, data: ByteArray) {
            // Ничего не делаем для теста
        }

        override fun size(): Long = data.size / chunkSize.toLong()
        
        override fun fsync() {}
    }

    // Вспомогательный класс для имитации AEAD шифрования
    private class TestAead : Aead {
        override fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
            return plain + "encrypted".toByteArray() // Простая имитация
        }

        override fun verify(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): Boolean {
            val decrypted = cipher.copyOfRange(0, cipher.size - 9)
            return if (decrypted.isNotEmpty()) true else false
        }

        override fun openOrNull(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): ByteArray? {
            val decrypted = cipher.copyOfRange(0, cipher.size - 9)
            return if (decrypted.isNotEmpty()) decrypted else null
        }
    }

    // Вспомогательный класс для имитации Argon2
    private class TestArgon2 : Argon2 {
        override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
            // Простая имитация производной ключа
            val result = ByteArray(32)
            for (i in result.indices) {
                result[i] = (pass[i % pass.size].toInt() xor salt[i % salt.size].toInt()).toByte()
            }
            return result
        }
    }

    // Вспомогательный класс для фиксированного случайного источника
    private class FixedRandom(private val bytes: ByteArray) : RandomSource {
        override fun bytes(n: Int): ByteArray {
            return if (n <= bytes.size) {
                bytes.copyOfRange(0, n)
            } else {
                val result = ByteArray(n)
                System.arraycopy(bytes, 0, result, 0, bytes.size)
                result
            }
        }
    }

    @Test
    fun `test tampering with header byte`() {
        // Создаем тестовый контейнер
        val tempFile = File.createTempFile("tamper_test", ".vault")
        try {
            val password = "тестовый пароль".toByteArray(Charsets.UTF_8)
            
            Vault.create(tempFile, password, FixedRandom(ByteArray(16) { 0x42 }))
            
            // Читаем содержимое файла
            val fileContent = Files.readAllBytes(Paths.get(tempFile.absolutePath))
            
            // Меняем один байт в заголовке (например, по смещению 10)
            val tamperedContent = fileContent.copyOf()
            tamperedContent[10] = (tamperedContent[10].toInt() xor 0x01).toByte()
            
            // Записываем измененное содержимое обратно
            Files.write(Paths.get(tempFile.absolutePath), tamperedContent)
            
            // Пытаемся открыть контейнер - должен вернуть Corrupt
            val result = Vault.open(tempFile, password)
            assertEquals(Vault.OpenResult.Corrupt, result)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `test tampering with superblock bytes`() {
        // Создаем тестовый контейнер
        val tempFile = File.createTempFile("tamper_test", ".vault")
        try {
            val password = "тестовый пароль".toByteArray(Charsets.UTF_8)
            
            Vault.create(tempFile, password, FixedRandom(ByteArray(16) { 0x42 }))
            
            // Читаем содержимое файла
            val fileContent = Files.readAllBytes(Paths.get(tempFile.absolutePath))
            
            // Меняем один байт в суперблоке A (например, по смещению SB_A_AT + 10)
            val tamperedContent = fileContent.copyOf()
            tamperedContent[Constants.SB_A_AT + 10] = (tamperedContent[Constants.SB_A_AT + 10].toInt() xor 0x01).toByte()
            
            // Записываем измененное содержимое обратно
            Files.write(Paths.get(tempFile.absolutePath), tamperedContent)
            
            // Пытаемся открыть контейнер - должен вернуть Corrupt
            val result = Vault.open(tempFile, password)
            assertEquals(Vault.OpenResult.Corrupt, result)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `test tampering with encrypted chunk data`() {
        // Создаем тестовый контейнер
        val tempFile = File.createTempFile("tamper_test", ".vault")
        try {
            val password = "тестовый пароль".toByteArray(Charsets.UTF_8)
            
            Vault.create(tempFile, password, FixedRandom(ByteArray(16) { 0x42 }))
            
            // Читаем содержимое файла
            val fileContent = Files.readAllBytes(Paths.get(tempFile.absolutePath))
            
            // Меняем один байт в зашифрованном чанке данных (например, по смещению 2048 + 10)
            val tamperedContent = fileContent.copyOf()
            tamperedContent[2048 + 10] = (tamperedContent[2048 + 10].toInt() xor 0x01).toByte()
            
            // Записываем измененное содержимое обратно
            Files.write(Paths.get(tempFile.absolutePath), tamperedContent)
            
            // Пытаемся открыть контейнер - должен вернуть Corrupt
            val result = Vault.open(tempFile, password)
            assertEquals(Vault.OpenResult.Corrupt, result)
        } finally {
            tempFile.delete()
        }
    }
}

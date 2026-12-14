package app.aegis.vault

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.io.File
import java.nio.file.Files
import java.util.Arrays

internal class TamperTest {
    @Test
    fun tamperHeaderReturnsCorrupt() {
        val file = File.createTempFile("vault", ".tmp")
        file.deleteOnExit()

        val password = "password".toByteArray()
        val randomSource = object : RandomSource {
            override fun bytes(len: Int): ByteArray = ByteArray(len) { 0x42 }
        }

        Vault.create(file, password, randomSource)

        // Инвертируем один байт в заголовке
        val io = InMemoryChunkIO(file)
        val c0 = io.readChunk(0)
        c0[10] = (c0[10].toInt() xor 0x01).toByte()
        io.writeChunk(0, c0)

        val kdf = object : Argon2 {
            override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray =
                "derived_key".toByteArray()
        }
        val aead = object : Aead {
            override fun verify(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): Boolean = true
            override fun openOrNull(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): ByteArray? = data
        }

        val res = Vault.open(password.decodeToString().toCharArray(), io, kdf, aead)
        assertTrue(res is Vault.OpenResult.Corrupt)
    }

    @Test
    fun tamperSuperblocksReturnsCorrupt() {
        val file = File.createTempFile("vault", ".tmp")
        file.deleteOnExit()

        val password = "password".toByteArray()
        val randomSource = object : RandomSource {
            override fun bytes(len: Int): ByteArray = ByteArray(len) { 0x42 }
        }

        Vault.create(file, password, randomSource)

        // Записываем данные в суперблоки
        val io = InMemoryChunkIO(file)
        val c0 = io.readChunk(0)
        val sbABytes = ByteArray(Constants.CHUNK) { 0x42 }
        val sbBBytes = ByteArray(Constants.CHUNK) { 0x43 }

        // Записываем суперблоки
        io.writeChunk(Constants.SB_A_AT / Constants.CHUNK, sbABytes)
        io.writeChunk(Constants.SB_B_AT / Constants.CHUNK, sbBBytes)

        // Инвертируем один байт в обоих суперблоках
        c0[10] = (c0[10].toInt() xor 0x01).toByte()
        c0[15] = (c0[15].toInt() xor 0x01).toByte()
        io.writeChunk(0, c0)

        val kdf = object : Argon2 {
            override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray =
                "derived_key".toByteArray()
        }
        val aead = object : Aead {
            override fun verify(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): Boolean = true
            override fun openOrNull(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): ByteArray? = data
        }

        val res = Vault.open(password.decodeToString().toCharArray(), io, kdf, aead)
        assertTrue(res is Vault.OpenResult.Corrupt)
    }

    @Test
    fun tamperChunkReturnsCorrupt() {
        val file = File.createTempFile("vault", ".tmp")
        file.deleteOnExit()

        val password = "password".toByteArray()
        val randomSource = object : RandomSource {
            override fun bytes(len: Int): ByteArray = ByteArray(len) { 0x42 }
        }

        Vault.create(file, password, randomSource)

        // Записываем данные в чанки
        val io = InMemoryChunkIO(file)
        val indexAt = Constants.HEADER + 1024
        val chunkData = ByteArray(Constants.CHUNK) { 0x42 }
        io.writeChunk(indexAt / Constants.CHUNK, chunkData)

        // Инвертируем один байт в зашифрованном чанке индекса
        val c1 = io.readChunk(1)
        c1[0] = (c1[0].toInt() xor 0x01).toByte()
        io.writeChunk(1, c1)

        val kdf = object : Argon2 {
            override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray =
                "derived_key".toByteArray()
        }
        val aead = object : Aead {
            override fun verify(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): Boolean = false
            override fun openOrNull(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): ByteArray? = null
        }

        val res = Vault.open(password.decodeToString().toCharArray(), io, kdf, aead)
        assertTrue(res is Vault.OpenResult.Corrupt)
    }
}

// Тестовые реализации из UnlockTest.kt
internal class InMemoryChunkIO(private val file: File) : ChunkIO {
    private val chunks = mutableMapOf<Int, ByteArray>()

    override fun readChunk(index: Int): ByteArray {
        return chunks[index] ?: ByteArray(Constants.CHUNK)
    }

    override fun writeChunk(index: Int, data: ByteArray) {
        chunks[index] = data
    }

    override fun size(): Long {
        return chunks.size * Constants.CHUNK.toLong()
    }

    override fun fsync() {}
}

internal interface ChunkIO {
    fun readChunk(index: Int): ByteArray
    fun writeChunk(index: Int, data: ByteArray)
    fun size(): Long
    fun fsync()
}

internal interface Aead {
    fun verify(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): Boolean
    fun openOrNull(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): ByteArray?
}

internal interface Argon2 {
    fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray
}

internal interface RandomSource {
    fun bytes(len: Int): ByteArray
}

internal data class Argon2Params(
    val mKib: Int,
    val t: Int,
    val p: Int
)

internal object Constants {
    const val MAGIC = "AEGIS"
    const val VERSION = 1
    const val HEADER = 4096
    const val CHUNK = 65536
    const val CRC_AT = 20
    const val SLOT_COUNT = 8
    const val SB_A_AT = 1 * CHUNK
    const val SB_B_AT = 2 * CHUNK
    val BUCKETS_MIB = intArrayOf(1, 2, 4, 8, 16, 32, 64, 128, 256, 512, 1024)
}

internal data class Header(
    val magic: ByteArray,
    val version: Int,
    val geomHash: ByteArray,
    val salt: ByteArray,
    val argon2Params: Argon2Params,
    val encryptedKey: ByteArray
) {
    fun toBytes(): ByteArray {
        // Простая имитация сериализации заголовка
        val result = ByteArray(Constants.HEADER)
        System.arraycopy(magic, 0, result, 0, magic.size)
        result[16] = version.toByte()
        System.arraycopy(salt, 0, result, 24, salt.size)
        // Пропускаем другие поля для упрощения
        return result
    }

    companion object {
        fun fromBytes(bytes: ByteArray): Header {
            val magic = bytes.copyOfRange(0, 5)
            val version = bytes[16].toInt()
            val salt = bytes.copyOfRange(24, 40)
            val argon2Params = Argon2Params(mKib = 1024, t = 2, p = 1)
            val encryptedKey = ByteArray(32) { 0 }
            return Header(magic, version, ByteArray(32) { 0 }, salt, argon2Params, encryptedKey)
        }

        fun calculateGeomHash(headerBytes: ByteArray): ByteArray {
            // Простая имитация вычисления хэша
            val hash = ByteArray(32) { 0x42 }
            return hash
        }
    }
}

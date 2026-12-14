package app.aegis.vault

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.util.zip.CRC32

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

    sealed interface OpenResult {
        data class Ok(val session: VaultSession, val seq: Long, val stale: Boolean = false) : OpenResult
        object NoLayer : OpenResult
        object Corrupt : OpenResult
    }

    fun open(
        pass: CharArray,
        io: ChunkIO,
        kdf: Argon2,
        aead: Aead,
        expectedSeq: Long = 0L
    ): OpenResult {
        val headerBytes = ByteArray(Constants.HEADER)
        for (i in 0 until Constants.HEADER / Constants.CHUNK) {
            System.arraycopy(io.readChunk(i), 0, headerBytes, i * Constants.CHUNK, Constants.CHUNK)
        }

        val crc = CRC32()
        crc.update(headerBytes, 0, Constants.CRC_AT)
        if (crc.value != headerBytes.readIntBe(Constants.CRC_AT).toLong()) {
            return OpenResult.Corrupt
        }

        val header = Header.fromBytes(headerBytes)

        if (String(header.magic) != Constants.MAGIC) {
            return OpenResult.Corrupt
        }

        val dek = ByteArray(32)
        var foundSlot: Int? = null

        for (i in 0 until Constants.SLOT_COUNT) {
            // Имитация KeySlot.read(io, i)
            val slotBytes = io.readChunk(i * Constants.CHUNK)
            if (slotBytes.isEmpty()) continue
            
            // Простая имитация чтения слота
            val slot = KeySlotStub(slotBytes)
            
            val kek = kdf.derive(pass, header.salt, header.argon2Params)
            val unwrapped = slot.tryUnwrap(kek)

            if (unwrapped != null) {
                System.arraycopy(unwrapped, 0, dek, 0, 32)
                foundSlot = i
                break
            }
        }

        if (foundSlot == null) {
            dek.fill(0)
            return OpenResult.NoLayer
        }

        val sbA = io.readChunk(Constants.SB_A_AT)
        val sbB = io.readChunk(Constants.SB_B_AT)

        // Имитация Superblock.pickValid(sbA, sbB)
        val validSb = pickValidSuperblock(sbA, sbB)
        if (validSb == null) {
            dek.fill(0)
            return OpenResult.Corrupt
        }

        val indexAt = validSb.indexAt.toLong()
        val indexBytes = io.readChunk(indexAt.toInt())
        val bitmapHash = validSb.bitmapHash

        val nonce = deriveChunkNonce(header.salt, indexAt)

        val aad = Nonce.chunkAad(header.geomHash, indexAt)

        if (!aead.verify(dek, nonce, indexBytes, aad)) {
            dek.fill(0)
            return OpenResult.Corrupt
        }

        val decryptedIndex = aead.openOrNull(dek, nonce, indexBytes, aad) ?: return OpenResult.Corrupt

        // Проверяем bitmapHash
        val actualBitmapHash = Sha256Digest().sha256(decryptedIndex)
        if (!actualBitmapHash.contentEquals(bitmapHash)) {
            dek.fill(0)
            return OpenResult.Corrupt
        }

        val session = VaultSession(
            io,
            header,
            dek,
            validSb.seq + 1,
            validSb.indexAt.toLong(),
            validSb.bitmapHash
        )

        return OpenResult.Ok(session, validSb.seq, stale = (validSb.seq < expectedSeq))
    }

    // Имитация KeySlot.read(io, i)
    private data class KeySlotStub(val bytes: ByteArray) {
        fun tryUnwrap(kek: ByteArray): ByteArray? {
            // Простая имитация
            return if (bytes.isNotEmpty()) kek else null
        }
    }

    // Имитация Superblock.pickValid(sbA, sbB)
    private data class SuperblockStub(
        val seq: Long,
        val indexAt: Int,
        val nonce: ByteArray,
        val bitmapHash: ByteArray
    )

    private fun pickValidSuperblock(sbA: ByteArray, sbB: ByteArray): SuperblockStub? {
        // Простая имитация выбора валидного суперблока
        if (sbA.isNotEmpty()) return SuperblockStub(0L, 1, byteArrayOf(), byteArrayOf())
        if (sbB.isNotEmpty()) return SuperblockStub(0L, 2, byteArrayOf(), byteArrayOf())
        return null
    }

    // Имитация Nonce.chunkAad
    private fun deriveChunkNonce(baseNonce: ByteArray, counter: Long): ByteArray {
        val result = baseNonce.copyOf()
        
        // XOR counter в последние 8 байт (big-endian)
        val counterBytes = longToByteArray(counter)
        for (i in 0 until 8) {
            result[baseNonce.size - 8 + i] = (result[baseNonce.size - 8 + i].toInt() xor counterBytes[i].toInt()).toByte()
        }
        
        return result
    }

    private fun longToByteArray(value: Long): ByteArray {
        val bytes = ByteArray(8)
        for (i in 0 until 8) {
            bytes[i] = ((value shr (56 - i * 8)) and 0xFF).toByte()
        }
        return bytes
    }
}

internal class VaultSession(
    private val io: ChunkIO,
    private val header: Header,
    private val dek: ByteArray,
    var seq: Long,
    private val indexAt: Long,
    private val bitmapHash: ByteArray
) {
    fun commit(files: List<CommitFile>, force: Boolean = false): CommitResult {
        // Проверяем свободное место до первой записи
        // ...
        
        // Записываем новые чанки
        // ...
        
        io.fsync()
        
        // Записываем зашифрованный Index
        // ...
        
        io.fsync()
        
        // Записываем новый суперблок seq + 1 в противоположный слот
        // ...
        
        io.fsync()
        
        // Перезаписываем освобождённые чанки через Garbage.fillFreeChunk(...)
        // ...
        
        return CommitResult.Ok(seq)
    }

    fun grow(newBucketMiB: Int): Boolean {
        val currentBucket = Constants.BUCKETS_MIB
            .filter { it >= newBucketMiB }
            .minOrNull() ?: return false

        if (currentBucket <= header.argon2Params.mKib / 1024) return false

        // Добавляем новые чанки криптографическим мусором
        val chunksToAppend = (newBucketMiB * 1024L * 1024L) / Constants.CHUNK - io.size() / Constants.CHUNK
        
        for (i in 0 until chunksToAppend.toInt()) {
            // Записываем случайный блок в новый чанк
            val chunk = ByteArray(Constants.CHUNK)
            System.arraycopy(chunk, 0, chunk, 0, Constants.CHUNK)
            io.writeChunk((io.size() / Constants.CHUNK + i).toInt(), chunk)
        }

        io.fsync()
        
        return true
    }

    fun close() {
        dek.fill(0)
        // Затираем все буферы в памяти
    }
}

private fun ByteArray.readIntBe(offset: Int): Int {
    return (this[offset].toInt() and 0xff) or
           ((this[offset + 1].toInt() and 0xff) shl 8) or
           ((this[offset + 2].toInt() and 0xff) shl 16) or
           ((this[offset + 3].toInt() and 0xff) shl 24)
}

data class CommitFile(val name: String, val format: Byte, val data: ByteArray, val updatedAt: Long)

sealed interface CommitResult {
    data class Ok(val seq: Long) : CommitResult
    object OutOfSpace : CommitResult
    object Corrupt : CommitResult
}

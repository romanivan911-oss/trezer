package app.aegis.vault

import java.nio.ByteBuffer
import java.security.MessageDigest

internal data class Superblock(
    val seq: Long,
    val indexAt: Long,
    val indexLen: Int,
    val fileCount: Int,
    val bitmapHash: ByteArray,
    val reserved: ByteArray,
    val crc32: Int
) {
    companion object {
        private const val SIZE = 512
        private const val BITMAP_HASH_SIZE = 32
        private const val RESERVED_SIZE = 476
        
        fun fromBytes(bytes: ByteArray): Superblock {
            require(bytes.size >= SIZE) { "Superblock must be at least $SIZE bytes" }
            
            val buffer = ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            
            val seq = buffer.long
            val indexAt = buffer.long
            val indexLen = buffer.int
            val fileCount = buffer.int
            
            val bitmapHash = ByteArray(BITMAP_HASH_SIZE)
            buffer.get(bitmapHash)
            
            val reserved = ByteArray(RESERVED_SIZE)
            buffer.get(reserved)
            
            val crc32 = buffer.int
            
            return Superblock(seq, indexAt, indexLen, fileCount, bitmapHash, reserved, crc32)
        }
        
        fun toBytes(superblock: Superblock): ByteArray {
            val result = ByteArray(SIZE)
            val buffer = ByteBuffer.wrap(result).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            
            buffer.putLong(superblock.seq)
            buffer.putLong(superblock.indexAt)
            buffer.putInt(superblock.indexLen)
            buffer.putInt(superblock.fileCount)
            buffer.put(superblock.bitmapHash)
            buffer.put(superblock.reserved)
            buffer.putInt(superblock.crc32)
            
            return result
        }
        
        fun crc32(bytes: ByteArray): Int {
            val digest = MessageDigest.getInstance("CRC32")
            val hash = digest.digest(bytes)
            
            // Преобразуем байты в int (CRC32 возвращает 4 байта)
            return ((hash[0].toInt() and 0xff) or
                    ((hash[1].toInt() and 0xff) shl 8) or
                    ((hash[2].toInt() and 0xff) shl 16) or
                    ((hash[3].toInt() and 0xff) shl 24))
        }
        
        fun pickValid(a: Superblock, b: Superblock): Superblock? {
            // Вычисляем CRC для обоих суперблоков
            val aCrc = crc32(toBytes(a))
            val bCrc = crc32(toBytes(b))
            
            // Проверяем валидность по CRC
            val aValid = a.crc32 == aCrc
            val bValid = b.crc32 == bCrc
            
            return when {
                aValid && bValid -> {
                    // Оба валидны, выбираем с более высоким seq
                    if (a.seq >= b.seq) a else b
                }
                aValid -> a
                bValid -> b
                else -> null // Оба некорректны
            }
        }
    }
}

package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder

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
        private const val BITMAP_HASH_LENGTH = 32
        private const val RESERVED_LENGTH = 476
        private const val SUPERBLOCK_SIZE = 512

        fun fromBytes(bytes: ByteArray): Superblock {
            require(bytes.size >= SUPERBLOCK_SIZE) { "Superblock must be at least $SUPERBLOCK_SIZE bytes" }
            
            val buffer = ByteBuffer.wrap(bytes)
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            
            val seq = buffer.long
            val indexAt = buffer.long
            val indexLen = buffer.int
            val fileCount = buffer.int
            
            val bitmapHash = ByteArray(BITMAP_HASH_LENGTH)
            buffer.get(bitmapHash)
            
            val reserved = ByteArray(RESERVED_LENGTH)
            buffer.get(reserved)
            
            val crc32 = buffer.int
            
            return Superblock(seq, indexAt, indexLen, fileCount, bitmapHash, reserved, crc32)
        }
        
        fun toBytes(superblock: Superblock): ByteArray {
            val result = ByteArray(SUPERBLOCK_SIZE)
            val buffer = ByteBuffer.wrap(result)
            buffer.order(ByteOrder.LITTLE_ENDIAN)
            
            buffer.putLong(superblock.seq)
            buffer.putLong(superblock.indexAt)
            buffer.putInt(superblock.indexLen)
            buffer.putInt(superblock.fileCount)
            buffer.put(superblock.bitmapHash)
            buffer.put(superblock.reserved)
            buffer.putInt(superblock.crc32)
            
            return result
        }
    }
    
    fun toBytes(): ByteArray {
        return Superblock.toBytes(this)
    }
}

package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class Superblock(
    val seq: Long,
    val indexAt: Long,
    val indexLen: Int,
    val fileCount: Int,
    val bitmapHash: ByteArray,
    val crc: Int
) {
    companion object {
        private const val SUPERBLOCK_SIZE = 512
        private const val MAGIC = 0x53474541 // AEGS in little endian
        private const val CRC_OFFSET = SUPERBLOCK_SIZE - 4

        fun serialize(superblock: Superblock): ByteArray {
            val buffer = ByteBuffer.allocate(SUPERBLOCK_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            
            // Write seq (u64)
            buffer.putLong(superblock.seq)
            
            // Write indexAt (u64)
            buffer.putLong(superblock.indexAt)
            
            // Write indexLen (u32)
            buffer.putInt(superblock.indexLen)
            
            // Write fileCount (u32)
            buffer.putInt(superblock.fileCount)
            
            // Write bitmapHash (32 bytes)
            buffer.put(superblock.bitmapHash)
            
            // Write reserved (4 bytes) - set to 0
            buffer.putInt(0)
            
            // Write crc (u32) at the end
            buffer.putInt(superblock.crc)
            
            return buffer.array()
        }

        fun deserialize(bytes: ByteArray): Superblock {
            if (bytes.size != SUPERBLOCK_SIZE) {
                throw IllegalArgumentException("Invalid superblock size")
            }
            
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            
            // Read seq (u64)
            val seq = buffer.getLong()
            
            // Read indexAt (u64)
            val indexAt = buffer.getLong()
            
            // Read indexLen (u32)
            val indexLen = buffer.getInt()
            
            // Read fileCount (u32)
            val fileCount = buffer.getInt()
            
            // Read bitmapHash (32 bytes)
            val bitmapHash = ByteArray(32)
            buffer.get(bitmapHash)
            
            // Skip reserved (4 bytes)
            buffer.getInt()
            
            // Read crc (u32)
            val crc = buffer.getInt()
            
            return Superblock(seq, indexAt, indexLen, fileCount, bitmapHash, crc)
        }

        fun verifyCrc(bytes: ByteArray): Boolean {
            if (bytes.size != SUPERBLOCK_SIZE) {
                return false
            }
            
            val crc = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getInt(CRC_OFFSET)
            val calculatedCrc = Crc32.calculate(bytes, CRC_OFFSET)
            return crc == calculatedCrc
        }

        fun pickValid(a: ByteArray?, b: ByteArray?): Superblock? {
            // Проверяем оба суперблока на валидность по CRC
            val aValid = a != null && verifyCrc(a)
            val bValid = b != null && verifyCrc(b)
            
            // Если оба валидны, выбираем тот с большим seq
            if (aValid && bValid) {
                val superblockA = deserialize(a)
                val superblockB = deserialize(b)
                return if (superblockA.seq >= superblockB.seq) superblockA else superblockB
            }
            
            // Если только один валиден, возвращаем его
            if (aValid) {
                return deserialize(a)
            }
            
            if (bValid) {
                return deserialize(b)
            }
            
            // Никакой из суперблоков не валиден
            return null
        }
    }
}
```
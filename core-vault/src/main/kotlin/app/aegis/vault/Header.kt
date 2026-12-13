package app.aegis.vault

import app.aegis.vault.Constants.MAGIC
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class Header(
    val version: Int = 2,
    val flags: Int = 0,
    val chunkSize: Int = Constants.CHUNK_SIZE,
    val slotCount: Int = Constants.SLOT_COUNT,
    val bucketMiB: Int = 16,
    val saltGlobal: ByteArray,
    val baseNonce: ByteArray,
    val argon2Params: Argon2Params,
    val geomHash: ByteArray,
    val screenLockSalt: ByteArray,
    val screenLockHash: ByteArray,
    val slots: List<KeySlot>
) {
    companion object {
        private const val HEADER_SIZE = 8192
        private const val CRC_OFFSET = HEADER_SIZE - 4

        fun serialize(header: Header): ByteArray {
            val buffer = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            
            // Write magic
            buffer.putInt(MAGIC)
            
            // Write version
            buffer.putShort(version.toShort())
            
            // Write flags
            buffer.putShort(flags.toShort())
            
            // Write chunkSize
            buffer.putInt(chunkSize)
            
            // Write slotCount
            buffer.putInt(slotCount)
            
            // Write bucketMiB
            buffer.putInt(bucketMiB)
            
            // Write reserved
            buffer.putInt(0)
            
            // Write geomHash
            buffer.put(header.geomHash)
            
            // Write saltGlobal
            buffer.put(header.saltGlobal)
            
            // Write baseNonce
            buffer.put(header.baseNonce)
            
            // Write argon2 params
            buffer.putInt(header.argon2Params.m)
            buffer.putInt(header.argon2Params.t)
            buffer.putInt(header.argon2Params.p)
            
            // Write reserved
            buffer.putInt(0)
            
            // Write slots (128 bytes each)
            for (slot in header.slots) {
                buffer.put(slot.serialize())
            }
            
            // Write screenLockSalt
            buffer.put(header.screenLockSalt)
            
            // Write screenLockHash
            buffer.put(header.screenLockHash)
            
            // Calculate and write CRC32 at the end
            val crc = Crc32.calculate(buffer.array().copyOfRange(0, CRC_OFFSET))
            buffer.putInt(CRC_OFFSET, crc)
            
            return buffer.array()
        }
    }
}
```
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
            
            // Write magic (0-3)
            buffer.putInt(MAGIC)
            
            // Write version (4-5)
            buffer.putShort(header.version.toShort())
            
            // Write flags (6-7)
            buffer.putShort(header.flags.toShort())
            
            // Write chunkSize (8-11)
            buffer.putInt(header.chunkSize)
            
            // Write slotCount (12-15)
            buffer.putInt(header.slotCount)
            
            // Write bucketMiB (16-19)
            buffer.putInt(header.bucketMiB)
            
            // Write reserved (20-23)
            buffer.putInt(0)
            
            // Write geomHash (24-55)
            buffer.put(header.geomHash)
            
            // Write saltGlobal (56-87)
            buffer.put(header.saltGlobal)
            
            // Write baseNonce (88-111)
            buffer.put(header.baseNonce)
            
            // Write argon2 params (112-123)
            buffer.putInt(header.argon2Params.m)
            buffer.putInt(header.argon2Params.t)
            buffer.putInt(header.argon2Params.p)
            
            // Write reserved (124-127)
            buffer.putInt(0)
            
            // Write slots (128-639) - 4 slots * 128 bytes each = 512 bytes
            buffer.position(128)
            for (slot in header.slots) {
                buffer.put(slot.serialize())
            }
            
            // Write screenLockSalt (2048-2079)
            buffer.position(2048)
            buffer.put(header.screenLockSalt)
            
            // Write screenLockHash (2080-2111)
            buffer.position(2080)
            buffer.put(header.screenLockHash)
            
            // Calculate and write CRC32 at the end (8188-8191)
            val crc = Crc32.calculate(buffer.array().copyOfRange(0, CRC_OFFSET))
            buffer.putInt(CRC_OFFSET, crc)
            
            return buffer.array()
        }
    }
}
```
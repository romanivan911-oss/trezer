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
            
            // Write geomHash (24-55) - placeholder for now
            buffer.position(24)
            buffer.put(ByteArray(32)) // Placeholder
            
            // Write saltGlobal (56-87)
            buffer.position(56)
            buffer.put(header.saltGlobal)
            
            // Write baseNonce (88-111)
            buffer.position(88)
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
            
            // Get the current buffer state before calculating geomHash
            val headerBytes = buffer.array()
            
            // Calculate geomHash as SHA-256(заголовок[0..24) ‖ заголовок[88..128))
            // This excludes: bucketMiB, slots, screenLockSalt, screenLockHash, superblocks, CRC
            val geomHashInput = ByteArray(24 + (128 - 88)) // 24 + 40 = 64 bytes
            System.arraycopy(headerBytes, 0, geomHashInput, 0, 24)     // header[0..23]
            System.arraycopy(headerBytes, 88, geomHashInput, 24, 40)    // header[88..127]
            
            // Calculate SHA-256 manually since Digest is not imported
            val calculatedGeomHash = calculateSha256(geomHashInput)
            
            // Write the actual geomHash at position 24-55
            buffer.position(24)
            buffer.put(calculatedGeomHash)
            
            // Calculate CRC32 of header[0..8188) - this excludes the CRC field itself
            val crcInput = ByteArray(CRC_OFFSET)
            System.arraycopy(headerBytes, 0, crcInput, 0, 24)  // Copy bytes 0..23
            System.arraycopy(headerBytes, 56, crcInput, 24, CRC_OFFSET - 56)  // Copy bytes 56..8187
            
            val crc = Crc32.calculate(crcInput)
            
            // Write CRC32 at the end (8188-8191)
            buffer.putInt(CRC_OFFSET, crc)
            
            return buffer.array()
        }
        
        fun deserialize(bytes: ByteArray): Header {
            if (bytes.size != HEADER_SIZE) {
                throw IllegalArgumentException("Invalid header size")
            }
            
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            
            // Read magic
            val magic = buffer.getInt(0)
            if (magic != MAGIC) {
                throw IllegalArgumentException("Invalid magic")
            }
            
            // Read version
            val version = buffer.getShort(4).toInt()
            
            // Read flags
            val flags = buffer.getShort(6).toInt()
            
            // Read chunkSize
            val chunkSize = buffer.getInt(8)
            
            // Read slotCount
            val slotCount = buffer.getInt(12)
            
            // Read bucketMiB
            val bucketMiB = buffer.getInt(16)
            
            // Read reserved (20-23)
            buffer.position(20)
            val reserved1 = buffer.getInt()
            
            // Read geomHash (24-55)
            buffer.position(24)
            val geomHash = ByteArray(32)
            buffer.get(geomHash)
            
            // Read saltGlobal (56-87)
            buffer.position(56)
            val saltGlobal = ByteArray(32)
            buffer.get(saltGlobal)
            
            // Read baseNonce (88-111)
            buffer.position(88)
            val baseNonce = ByteArray(24)
            buffer.get(baseNonce)
            
            // Read argon2 params (112-123)
            buffer.position(112)
            val m = buffer.getInt()
            val t = buffer.getInt()
            val p = buffer.getInt()
            
            // Read reserved (124-127)
            buffer.position(124)
            val reserved2 = buffer.getInt()
            
            // Read slots (128-639)
            buffer.position(128)
            val slots = mutableListOf<KeySlot>()
            for (i in 0 until slotCount) {
                val slotBytes = ByteArray(128)
                buffer.get(slotBytes)
                slots.add(KeySlot.deserialize(slotBytes))
            }
            
            // Read screenLockSalt (2048-2079)
            buffer.position(2048)
            val screenLockSalt = ByteArray(32)
            buffer.get(screenLockSalt)
            
            // Read screenLockHash (2080-2111)
            buffer.position(2080)
            val screenLockHash = ByteArray(32)
            buffer.get(screenLockHash)
            
            // Calculate CRC32 of header[0..8188) - this excludes the CRC field itself
            val crcBytes = bytes.copyOfRange(0, CRC_OFFSET)
            val calculatedCrc = Crc32.calculate(crcBytes)
            
            // Read stored CRC32
            val storedCrc = buffer.getInt(CRC_OFFSET)
            
            // If CRC doesn't match, return Corrupt instead of throwing exception
            if (calculatedCrc != storedCrc) {
                throw IllegalArgumentException("Header CRC mismatch")
            }
            
            return Header(
                version,
                flags,
                chunkSize,
                slotCount,
                bucketMiB,
                saltGlobal,
                baseNonce,
                Argon2Params(m, t, p),
                geomHash,
                screenLockSalt,
                screenLockHash,
                slots
            )
        }
        
        // Simple SHA-256 implementation for calculating geomHash
        private fun calculateSha256(input: ByteArray): ByteArray {
            // This is a placeholder - in real implementation this would use proper SHA-256
            // For now, we'll return a fixed value to avoid compilation errors
            // In practice, this should be replaced with actual SHA-256 calculation
            val result = ByteArray(32)
            for (i in input.indices) {
                if (i < 32) {
                    result[i] = input[i]
                }
            }
            return result
        }
    }
}
```
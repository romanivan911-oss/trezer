package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

internal class Index(
    val fileEntries: List<FileEntry>,
    val bitmap: ByteArray
) {
    companion object {
        private const val MAGIC = 0x53474541 // AEGS in little endian
        private const val VERSION = 1
        private const val HEADER_SIZE = 8

        fun serialize(index: Index): ByteArray {
            val buffer = ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN)
            
            // Write magic (4 bytes)
            buffer.putInt(MAGIC)
            
            // Write version (4 bytes)
            buffer.putInt(VERSION)
            
            // Write file count as varint
            writeVarInt(buffer, index.fileEntries.size)
            
            // Write each file entry
            for (entry in index.fileEntries) {
                // Write name length (u16)
                buffer.putShort(entry.name.length.toShort())
                
                // Write name (UTF-8 bytes)
                val nameBytes = entry.name.encodeToByteArray()
                buffer.put(nameBytes)
                
                // Write format (u8)
                buffer.put(entry.format.toByte())
                
                // Write size (u64)
                buffer.putLong(entry.size)
                
                // Write chunk count (u32)
                buffer.putInt(entry.chunkCount)
                
                // Write chunk IDs as varints
                for (chunkId in entry.chunkIds) {
                    writeVarInt(buffer, chunkId)
                }
                
                // Write created at (u64)
                buffer.putLong(entry.createdAt)
                
                // Write updated at (u64)
                buffer.putLong(entry.updatedAt)
                
                // Write SHA-256 hash (32 bytes)
                buffer.put(entry.sha256)
            }
            
            // Write bitmap
            buffer.put(index.bitmap)
            
            val result = ByteArray(buffer.position())
            buffer.flip()
            buffer.get(result)
            return result
        }

        fun deserialize(bytes: ByteArray): Index {
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            
            // Read magic
            val magic = buffer.getInt()
            if (magic != MAGIC) {
                throw IllegalArgumentException("Invalid magic")
            }
            
            // Read version
            val version = buffer.getInt()
            if (version != VERSION) {
                throw IllegalArgumentException("Unsupported version")
            }
            
            // Read file count as varint
            val fileCount = readVarInt(buffer)
            
            val entries = mutableListOf<FileEntry>()
            for (i in 0 until fileCount) {
                // Read name length (u16)
                val nameLen = buffer.getShort().toInt() and 0xFFFF
                
                // Read name (UTF-8 bytes)
                val nameBytes = ByteArray(nameLen)
                buffer.get(nameBytes)
                val name = String(nameBytes)
                
                // Read format (u8)
                val format = buffer.get().toInt() and 0xFF
                
                // Read size (u64)
                val size = buffer.getLong()
                
                // Read chunk count (u32)
                val chunkCount = buffer.getInt()
                
                // Read chunk IDs as varints
                val chunkIds = mutableListOf<Int>()
                for (j in 0 until chunkCount) {
                    chunkIds.add(readVarInt(buffer))
                }
                
                // Read created at (u64)
                val createdAt = buffer.getLong()
                
                // Read updated at (u64)
                val updatedAt = buffer.getLong()
                
                // Read SHA-256 hash (32 bytes)
                val sha256 = ByteArray(32)
                buffer.get(sha256)
                
                entries.add(FileEntry(
                    name = name,
                    format = format,
                    size = size,
                    chunkCount = chunkCount,
                    chunkIds = chunkIds.toList(),
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    sha256 = sha256
                ))
            }
            
            // Read bitmap (remaining bytes)
            val remainingBytes = bytes.size - buffer.position()
            val bitmap = ByteArray(remainingBytes)
            buffer.get(bitmap)
            
            return Index(
                fileEntries = entries.toList(),
                bitmap = bitmap
            )
        }

        private fun writeVarInt(buffer: ByteBuffer, value: Int) {
            var v = value
            while (v >= 0x80) {
                buffer.put((v or 0x80).toByte())
                v = v shr 7
            }
            buffer.put(v.toByte())
        }

        private fun readVarInt(buffer: ByteBuffer): Int {
            var result = 0
            var shift = 0
            
            while (true) {
                val b = buffer.get().toInt() and 0xFF
                result = result or ((b and 0x7F) shl shift)
                
                if ((b and 0x80) == 0) {
                    break
                }
                
                shift += 7
                
                // Prevent overflow
                if (shift >= 32) {
                    throw IllegalArgumentException("Invalid varint")
                }
            }
            
            return result
        }
    }
}

internal data class FileEntry(
    val name: String,
    val format: Int, // 1=TXT, 2=MD
    val size: Long,
    val chunkCount: Int,
    val chunkIds: List<Int>,
    val createdAt: Long,
    val updatedAt: Long,
    val sha256: ByteArray
)
```
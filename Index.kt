package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder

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

internal class Index(
    val fileEntries: List<FileEntry>,
    val bitmap: ByteArray
) {
    companion object {
        private const val MAGIC = 0x53474541 // AEGS in little endian
        private const val VERSION = 1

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
                // Проверяем валидность имени файла перед сериализацией
                validateFileName(entry.name)
                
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
            if (buffer.remaining() < 4) {
                throw Corrupt("Invalid index: insufficient data for magic")
            }
            val magic = buffer.getInt()
            if (magic != MAGIC) {
                throw Corrupt("Invalid index: wrong magic")
            }
            
            // Read version
            if (buffer.remaining() < 4) {
                throw Corrupt("Invalid index: insufficient data for version")
            }
            val version = buffer.getInt()
            if (version != VERSION) {
                throw Corrupt("Invalid index: unsupported version")
            }
            
            // Read file count as varint
            if (buffer.remaining() < 1) {
                throw Corrupt("Invalid index: insufficient data for file count")
            }
            val fileCount = try {
                readVarInt(buffer)
            } catch (e: IllegalArgumentException) {
                throw Corrupt("Invalid index: malformed varint for file count", e)
            }
            
            val entries = mutableListOf<FileEntry>()
            for (i in 0 until fileCount) {
                // Read name length (u16)
                if (buffer.remaining() < 2) {
                    throw Corrupt("Invalid index: insufficient data for name length")
                }
                val nameLen = buffer.getShort().toInt() and 0xFFFF
                
                // Read name (UTF-8 bytes)
                if (buffer.remaining() < nameLen) {
                    throw Corrupt("Invalid index: insufficient data for name")
                }
                val nameBytes = ByteArray(nameLen)
                buffer.get(nameBytes)
                val name = String(nameBytes)
                
                // Проверяем валидность имени файла при десериализации
                validateFileName(name)
                
                // Read format (u8)
                if (buffer.remaining() < 1) {
                    throw Corrupt("Invalid index: insufficient data for format")
                }
                val format = buffer.get().toInt() and 0xFF
                
                // Read size (u64)
                if (buffer.remaining() < 8) {
                    throw Corrupt("Invalid index: insufficient data for size")
                }
                val size = buffer.getLong()
                
                // Read chunk count (u32)
                if (buffer.remaining() < 4) {
                    throw Corrupt("Invalid index: insufficient data for chunk count")
                }
                val chunkCount = buffer.getInt()
                
                // Read chunk IDs as varints
                val chunkIds = mutableListOf<Int>()
                for (j in 0 until chunkCount) {
                    if (buffer.remaining() < 1) {
                        throw Corrupt("Invalid index: insufficient data for chunk ID")
                    }
                    try {
                        chunkIds.add(readVarInt(buffer))
                    } catch (e: IllegalArgumentException) {
                        throw Corrupt("Invalid index: malformed varint for chunk ID", e)
                    }
                }
                
                // Read created at (u64)
                if (buffer.remaining() < 8) {
                    throw Corrupt("Invalid index: insufficient data for created at")
                }
                val createdAt = buffer.getLong()
                
                // Read updated at (u64)
                if (buffer.remaining() < 8) {
                    throw Corrupt("Invalid index: insufficient data for updated at")
                }
                val updatedAt = buffer.getLong()
                
                // Read SHA-256 hash (32 bytes)
                if (buffer.remaining() < 32) {
                    throw Corrupt("Invalid index: insufficient data for SHA-256 hash")
                }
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
            if (remainingBytes < 0) {
                throw Corrupt("Invalid index: negative bitmap size")
            }
            val bitmap = ByteArray(remainingBytes)
            try {
                buffer.get(bitmap)
            } catch (e: Exception) {
                throw Corrupt("Invalid index: failed to read bitmap", e)
            }
            
            return Index(
                fileEntries = entries.toList(),
                bitmap = bitmap
            )
        }

        private fun validateFileName(name: String) {
            // Проверка максимальной длины имени (255 байт UTF-8)
            if (name.encodeToByteArray().size > 255) {
                throw IllegalArgumentException("Имя файла превышает максимальную длину в 255 байт")
            }
            
            // Проверка на наличие ".." в имени
            if (name.contains("..")) {
                throw IllegalArgumentException("Имя файла не может содержать '..'")
            }
            
            // Дополнительная проверка: имя не должно быть пустым
            if (name.isEmpty()) {
                throw IllegalArgumentException("Имя файла не может быть пустым")
            }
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
                if (!buffer.hasRemaining()) {
                    throw IllegalArgumentException("Invalid varint: unexpected end of data")
                }
                val b = buffer.get().toInt() and 0xFF
                result = result or ((b and 0x7F) shl shift)
                
                if ((b and 0x80) == 0) {
                    break
                }
                
                shift += 7
                
                // Prevent overflow
                if (shift >= 32) {
                    throw IllegalArgumentException("Invalid varint: too many bytes")
                }
            }
            
            return result
        }
    }
}
```
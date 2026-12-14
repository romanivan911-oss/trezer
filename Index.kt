package app.aegis.vault

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

internal data class Index(
    val fileCount: Long,
    val files: List<FileEntry>
) {
    internal data class FileEntry(
        val name: String,
        val format: Format,
        val size: Long,
        val chunkCount: Int,
        val chunkIds: List<Long>,
        val createdAt: Long,
        val updatedAt: Long,
        val sha256: ByteArray
    ) {
        enum class Format {
            TXT, MD
        }
    }

    fun toBytes(): ByteArray {
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)
        
        // Записываем fileCount как varint
        writeVarInt(dos, fileCount)
        
        // Записываем файлы
        files.forEach { file ->
            // Записываем nameLen (u16) и name (utf8)
            val nameBytes = file.name.toByteArray(Charsets.UTF_8)
            dos.writeShort(nameBytes.size)
            dos.write(nameBytes)
            
            // Записываем format (u8: 1=TXT, 2=MD)
            dos.writeByte(file.format.ordinal + 1)
            
            // Записываем size (u64)
            dos.writeLong(file.size)
            
            // Записываем chunkCount (u32)
            dos.writeInt(file.chunkCount)
            
            // Записываем chunkIds как varint
            file.chunkIds.forEach { chunkId ->
                writeVarInt(dos, chunkId)
            }
            
            // Записываем createdAt (u64)
            dos.writeLong(file.createdAt)
            
            // Записываем updatedAt (u64)
            dos.writeLong(file.updatedAt)
            
            // Записываем sha256 (32 байта)
            dos.write(file.sha256)
        }
        
        return baos.toByteArray()
    }

    companion object {
        fun fromBytes(bytes: ByteArray): Index {
            val bais = java.io.ByteArrayInputStream(bytes)
            val dis = DataInputStream(bais)
            
            // Читаем fileCount как varint
            val fileCount = readVarInt(dis)
            
            val files = mutableListOf<FileEntry>()
            
            repeat(fileCount.toInt()) {
                // Читаем nameLen (u16) и name (utf8)
                val nameLen = dis.readUnsignedShort()
                val nameBytes = ByteArray(nameLen)
                dis.readFully(nameBytes)
                val name = String(nameBytes, Charsets.UTF_8)
                
                // Читаем format (u8: 1=TXT, 2=MD)
                val formatOrdinal = dis.readByte().toInt() - 1
                val format = when (formatOrdinal) {
                    0 -> FileEntry.Format.TXT
                    1 -> FileEntry.Format.MD
                    else -> throw IllegalArgumentException("Unknown format")
                }
                
                // Читаем size (u64)
                val size = dis.readLong()
                
                // Читаем chunkCount (u32)
                val chunkCount = dis.readInt()
                
                // Читаем chunkIds как varint
                val chunkIds = mutableListOf<Long>()
                repeat(chunkCount) {
                    chunkIds.add(readVarInt(dis))
                }
                
                // Читаем createdAt (u64)
                val createdAt = dis.readLong()
                
                // Читаем updatedAt (u64)
                val updatedAt = dis.readLong()
                
                // Читаем sha256 (32 байта)
                val sha256 = ByteArray(32)
                dis.readFully(sha256)
                
                files.add(FileEntry(
                    name = name,
                    format = format,
                    size = size,
                    chunkCount = chunkCount,
                    chunkIds = chunkIds,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    sha256 = sha256
                ))
            }
            
            return Index(fileCount, files)
        }

        private fun writeVarInt(dos: DataOutputStream, value: Long) {
            var v = value
            while (v >= 0x80) {
                dos.writeByte((v and 0x7F).toInt() or 0x80)
                v = v shr 7
            }
            dos.writeByte(v.toInt())
        }

        private fun readVarInt(dis: DataInputStream): Long {
            var result = 0L
            var shift = 0
            
            while (true) {
                val b = dis.readByte().toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                
                if (b and 0x80 == 0) {
                    break
                }
                
                shift += 7
            }
            
            return result
        }
    }
}

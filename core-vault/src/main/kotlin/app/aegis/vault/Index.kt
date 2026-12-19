package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class VaultEntry(
    val id: Long,
    val name: String,
    val format: Byte,
    val chunks: List<Int>,
    val sizeBytes: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val nonces: List<ByteArray> = emptyList()
)

data class VaultIndex(
    val entries: List<VaultEntry>,
    val usedChunks: Set<Int>
)

object IndexCodec {
    private const val MAGIC = 0x41494458 // "AIDX"
    private const val VERSION_V1: Byte = 1
    private const val VERSION: Byte = 2

    fun encode(index: VaultIndex): ByteArray {
        val encodedEntries = index.entries.map { entry ->
            val nameBytes = entry.name.toByteArray(StandardCharsets.UTF_8)
            val size = 8 + 2 + nameBytes.size + 1 + 4 + (entry.chunks.size * 28) + 8 + 8 + 1
            val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            buf.putLong(entry.id)
            buf.putShort(nameBytes.size.toShort())
            buf.put(nameBytes)
            buf.put(entry.format)
            buf.putInt(entry.chunks.size)
            for (c in entry.chunks) buf.putInt(c)
            for (i in entry.chunks.indices) {
                val n = entry.nonces.getOrNull(i)
                buf.put(if (n != null && n.size == 24) n else ByteArray(24))
            }
            buf.putLong(entry.sizeBytes)
            buf.putLong(entry.updatedAt)
            buf.put(if (entry.deleted) 1.toByte() else 0.toByte())
            buf.array()
        }
        val totalSize = 4 + 1 + 4 + encodedEntries.sumOf { it.size } + 4 + (index.usedChunks.size * 4)
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(MAGIC); out.put(VERSION); out.putInt(encodedEntries.size)
        for (eb in encodedEntries) out.put(eb)
        out.putInt(index.usedChunks.size)
        for (uc in index.usedChunks.sorted()) out.putInt(uc)
        return out.array()
    }

    fun decodeOrNull(bytes: ByteArray): VaultIndex? {
        if (bytes.size < 13) return null
        return try {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (buf.int != MAGIC) return null
            val ver = buf.get()
            if (ver != VERSION_V1 && ver != VERSION) return null
            val entryCount = buf.int
            if (entryCount < 0 || entryCount > 100_000) return null
            val entries = ArrayList<VaultEntry>(entryCount)
            repeat(entryCount) {
                if (buf.remaining() < 10) return null
                val id = buf.long
                val nameLen = buf.short.toInt() and 0xFFFF
                if (buf.remaining() < nameLen + 22) return null
                val nameBytes = ByteArray(nameLen); buf.get(nameBytes)
                val name = String(nameBytes, StandardCharsets.UTF_8)
                val format = buf.get()
                val chunkCount = buf.int
                val step = if (ver == VERSION) 28 else 4
                if (chunkCount < 0 || buf.remaining() < chunkCount * step + 17) return null
                val chunks = ArrayList<Int>(chunkCount)
                repeat(chunkCount) { chunks.add(buf.int) }
                val nonces = if (ver == VERSION) {
                    ArrayList<ByteArray>(chunkCount).apply {
                        repeat(chunkCount) { val nb = ByteArray(24); buf.get(nb); add(nb) }
                    }
                } else emptyList()
                val sizeBytes = buf.long
                val updatedAt = buf.long
                val deleted = buf.get() != 0.toByte()
                entries.add(VaultEntry(id, name, format, chunks, sizeBytes, updatedAt, deleted, nonces))
            }
            if (buf.remaining() < 4) return null
            val usedCount = buf.int
            if (usedCount < 0 || buf.remaining() != usedCount * 4) return null
            val used = LinkedHashSet<Int>(usedCount)
            repeat(usedCount) { used.add(buf.int) }
            VaultIndex(entries, used)
        } catch (_: Exception) { null }
    }
}

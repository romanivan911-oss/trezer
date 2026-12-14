package app.aegis.vault

class Allocator(
    totalBytes: Long,
    initialUsedChunks: Set<Int> = emptySet()
) {
    private var totalChunks: Int = (totalBytes / Constants.CHUNK).toInt().coerceAtLeast(1)
    private val used: MutableSet<Int> = LinkedHashSet<Int>().apply {
        for (idx in initialUsedChunks) {
            if (idx in 1 until totalChunks) add(idx)
        }
    }

    fun totalDataChunks(): Int = (totalChunks - 1).coerceAtLeast(0)
    fun freeCount(): Int = (totalDataChunks() - used.size).coerceAtLeast(0)
    fun usedSnapshot(): Set<Int> = used.toSet()
    fun isUsed(index: Int): Boolean = index == 0 || used.contains(index)

    fun allocate(count: Int): List<Int>? {
        require(count >= 0) { "count must be non-negative" }
        if (count == 0) return emptyList()
        if (freeCount() < count) return null

        val result = ArrayList<Int>(count)
        for (idx in 1 until totalChunks) {
            if (!used.contains(idx)) {
                result.add(idx)
                if (result.size == count) break
            }
        }
        if (result.size < count) return null
        used.addAll(result)
        return result
    }

    fun free(chunks: Iterable<Int>, wipeChunk: (Int) -> Unit) {
        val toRelease = chunks.filter { it in 1 until totalChunks && used.contains(it) }.distinct()
        for (idx in toRelease) {
            used.remove(idx)
            wipeChunk(idx)
        }
    }

    fun free(
        chunks: Iterable<Int>,
        dek: ByteArray,
        geomHash: ByteArray,
        baseNonce: ByteArray,
        random: RandomSource,
        aead: Aead,
        io: ChunkIO
    ) {
        free(chunks) { idx ->
            Garbage.fillFreeChunk(
                index = idx,
                dek = dek,
                geomHash = geomHash,
                baseNonce = baseNonce,
                random = random,
                aead = aead,
                io = io
            )
        }
    }

    fun onGrow(newTotalBytes: Long) {
        val updated = (newTotalBytes / Constants.CHUNK).toInt()
        require(updated >= totalChunks) { "Vault cannot shrink: $updated < $totalChunks" }
        totalChunks = updated
    }
}

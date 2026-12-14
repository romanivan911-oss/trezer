package app.aegis.vault

interface ChunkIO {
    fun readChunk(i: Int): ByteArray
    fun writeChunk(i: Int, b: ByteArray)
    fun fsync()
    fun size(): Long
}

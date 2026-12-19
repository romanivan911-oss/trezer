package app.aegis.vault

interface ChunkIO : java.io.Closeable {
    override fun close() {}
    fun readChunk(i: Int): ByteArray
    fun writeChunk(i: Int, b: ByteArray)
    fun fsync()
    fun size(): Long
}

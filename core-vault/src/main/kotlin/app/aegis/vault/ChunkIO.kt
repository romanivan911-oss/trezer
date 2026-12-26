package app.aegis.vault

interface ChunkIO : java.io.Closeable {
    override fun close() {}
    fun readChunk(i: Int): ByteArray
    fun writeChunk(i: Int, b: ByteArray)
    fun fsync()
    fun size(): Long
    /** P0-3: слой ввода-вывода сообщает, что контейнер повреждён, а не пуст. */
    fun isCorrupt(): Boolean = false
}

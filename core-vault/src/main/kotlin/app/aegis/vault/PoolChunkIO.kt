package app.aegis.vault

class PoolChunkIO(
    val base: ChunkIO,
    val fileIndex: Int,
    private val provider: PoolKeyProvider,
    private val aead: Aead,
    private val random: RandomSource,
    private val onHeaderWritten: () -> Unit = {}
) : ChunkIO {
    override fun size(): Long = base.size()

    override fun readChunk(index: Int): ByteArray {
        val raw = base.readChunk(index)
        if (index != 0 || raw.size < Constants.ENVELOPE_TOTAL_SIZE) return raw
        val plainHdr = HeaderEnvelope.openOrNull(raw.copyOfRange(0, Constants.ENVELOPE_TOTAL_SIZE), fileIndex, provider, aead)
            ?: return raw
        return try {
            val out = ByteArray(Constants.CHUNK)
            System.arraycopy(plainHdr, 0, out, 0, Constants.HEADER)
            System.arraycopy(raw, Constants.HEADER, out, Constants.HEADER, Constants.CHUNK - Constants.HEADER)
            out
        } finally {
            plainHdr.fill(0)
            raw.fill(0)
        }
    }

    override fun writeChunk(index: Int, data: ByteArray) {
        if (index != 0) {
            base.writeChunk(index, data)
            return
        }
        val env = HeaderEnvelope.seal(data.copyOfRange(0, Constants.HEADER), fileIndex, provider, aead, random)
        val wrapped = ByteArray(Constants.CHUNK)
        try {
            System.arraycopy(env, 0, wrapped, 0, Constants.ENVELOPE_TOTAL_SIZE)
            val tail = random.bytes(Constants.CHUNK - Constants.ENVELOPE_TOTAL_SIZE)
            System.arraycopy(tail, 0, wrapped, Constants.ENVELOPE_TOTAL_SIZE, tail.size)
            base.writeChunk(0, wrapped)
            onHeaderWritten()
        } finally {
            env.fill(0)
            wrapped.fill(0)
        }
    }

    override fun fsync() = base.fsync()
    override fun close() { (base as? java.io.Closeable)?.close() }
}

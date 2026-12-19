package app.aegis.vault

object Garbage {
    fun fillFreeChunk(index: Int, dek: ByteArray, geomHash: ByteArray, baseNonce: ByteArray, random: RandomSource, aead: Aead, io: ChunkIO) {
        io.writeChunk(index, random.bytes(Constants.CHUNK))
    }
}

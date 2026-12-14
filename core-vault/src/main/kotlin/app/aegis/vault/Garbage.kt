package app.aegis.vault

internal object Garbage {
    fun fillFreeChunk(
        index: Int,
        dek: ByteArray,
        geomHash: ByteArray,
        baseNonce: ByteArray,
        random: RandomSource,
        aead: Aead,
        io: ChunkIO
    ) {
        // Размер случайного блока без тега (65536 - 16 = 65520 байт)
        val randomBlockSize = Constants.CHUNK - 16
        
        // Генерируем случайный блок
        val randomBlock = random.bytes(randomBlockSize)
        
        // Вычисляем nonce для чанка
        val nonce = chunkNonce(baseNonce, index)
        
        // Вычисляем AAD для чанка
        val aad = Nonce.chunkAad(geomHash, index.toLong())
        
        // Шифруем блок с использованием AEAD
        val cipherChunk = aead.seal(dek, nonce, randomBlock, aad)
        
        // Записываем зашифрованный чанк в хранилище
        io.writeChunk(index, cipherChunk)
    }
    
    private fun chunkNonce(baseNonce: ByteArray, index: Int): ByteArray {
        val nonce = baseNonce.copyOf()
        for (i in 0..7) {
            nonce[nonce.size - 8 + i] = (index shr (i * 8)).toByte()
        }
        return nonce
    }
}
```
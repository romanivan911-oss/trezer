package app.aegis.vault

object VaultWiper {
    const val FLAG_WIPED: Int = 0x01

    fun isWipedFlagSet(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < Constants.HEADER) return false
        val flags = (headerBytes[6].toInt() and 0xFF) or ((headerBytes[7].toInt() and 0xFF) shl 8)
        return (flags and FLAG_WIPED) != 0
    }

    fun wipe(
        io: ChunkIO,
        aead: Aead,
        random: RandomSource,
        activeDek: ByteArray? = null,
        onProgress: (Float) -> Unit = {},
        onDeleteFile: () -> Unit = {}
    ) {
        val c0 = io.readChunk(0).copyOf()
        val hb = c0.copyOfRange(0, Constants.HEADER)

        // 1. Выставляем флаг WIPED и перезаписываем все 4 слота (512 байт) случайными байтами
        val oldFlags = (hb[6].toInt() and 0xFF) or ((hb[7].toInt() and 0xFF) shl 8)
        val newFlags = oldFlags or FLAG_WIPED
        hb[6] = (newFlags and 0xFF).toByte()
        hb[7] = ((newFlags shr 8) and 0xFF).toByte()

        val randomSlots = random.bytes(Constants.SLOT_COUNT * Constants.SLOT_SIZE)
        System.arraycopy(randomSlots, 0, hb, 128, randomSlots.size)
        Vault.writeHeaderCrc(hb)

        System.arraycopy(hb, 0, c0, 0, Constants.HEADER)
        io.writeChunk(0, c0)

        // 2. fsync заголовка (точка невозврата: соли уничтожены)
        io.fsync()

        // 3. Перезаписываем область чанков шифротекстом под новым одноразовым ключом
        val ephemeralKey = random.bytes(32)
        val ephemeralNonce = random.bytes(24)
        val geomHash = hb.copyOfRange(24, 56)
        val totalChunks = (io.size() / Constants.CHUNK).toInt().coerceAtLeast(1)
        val dataChunks = (totalChunks - 1).coerceAtLeast(1)

        try {
            for (idx in 1 until totalChunks) {
                Garbage.fillFreeChunk(idx, ephemeralKey, geomHash, ephemeralNonce, random, aead, io)
                onProgress(idx.toFloat() / dataChunks.toFloat())
            }
            // 4. Финальный fsync и затирание ключей в памяти
            io.fsync()
        } finally {
            ephemeralKey.fill(0)
            ephemeralNonce.fill(0)
            activeDek?.fill(0)
        }

        // 5. Удаление файла контейнера
        onDeleteFile()
    }
}

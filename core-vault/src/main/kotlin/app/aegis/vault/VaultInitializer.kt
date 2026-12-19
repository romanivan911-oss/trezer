package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder

object VaultInitializer {
    fun initialize(
        io: ChunkIO,
        primaryPass: CharArray,
        kdf: Argon2,
        aead: Aead,
        random: RandomSource = Csprng(),
        bucketMiB: Int = Constants.DEFAULT_BUCKET_MIB,
        argon2Params: Argon2Params = Argon2Params(mKib = 65_536, t = 3, p = 4),
        secondaryPass: CharArray? = null,
        duressPass: CharArray? = null,
        poolKeyProvider: PoolKeyProvider? = null,
        createdSeq: Long = System.currentTimeMillis(),
        onProgress: (Int) -> Unit = {}
    ) {
        require(bucketMiB in Constants.BUCKETS_MIB) { "Unsupported bucketMiB: $bucketMiB" }
        val totalChunks = ((bucketMiB.toLong() * 1024L * 1024L) / Constants.CHUNK).toInt()
        require(totalChunks >= 4) { "Container must have at least 4 chunks" }

        onProgress(5)
        val saltGlobal = random.bytes(16)
        val baseNonce = random.bytes(24)
        val dek = random.bytes(32)

        val hb = Header(
            magic = Constants.MAGIC.toByteArray(Charsets.UTF_8),
            version = Constants.VERSION,
            geomHash = ByteArray(32),
            salt = saltGlobal,
            argon2Params = argon2Params,
            encryptedKey = ByteArray(32)
        ).toBytes()
        Header.writeCreatedSeq(hb, createdSeq)
        System.arraycopy(baseNonce, 0, hb, 88, 24)
        val geomHash = Header.calculateGeomHash(hb)
        System.arraycopy(geomHash, 0, hb, 24, 32)

        try {
            sealSlot(hb, 0, primaryPass, saltGlobal, argon2Params, geomHash, dek, kdf, aead, random, poolKeyProvider, false)
            onProgress(20)
            if (secondaryPass != null && secondaryPass.isNotEmpty()) {
                sealSlot(hb, 1, secondaryPass, saltGlobal, argon2Params, geomHash, dek, kdf, aead, random)
            }
            if (duressPass != null && duressPass.isNotEmpty()) {
                sealSlot(hb, 2, duressPass, saltGlobal, argon2Params, geomHash, WipeMarker.MARKER, kdf, aead, random, poolKeyProvider, true)
            }
            onProgress(35)

            val emptyEncoded = IndexCodec.encode(VaultIndex(emptyList(), emptySet()))
            val bitmapHash = Sha256Digest().sha256(emptyEncoded)
            val plainPerChunk = Constants.CHUNK - 16
            val paddedIndex = ByteArray(2 * plainPerChunk)
            ByteBuffer.wrap(paddedIndex, 0, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(emptyEncoded.size)
            System.arraycopy(emptyEncoded, 0, paddedIndex, 4, emptyEncoded.size)

            val sbNonce0 = random.bytes(24)
            val sbNonce1 = random.bytes(24)
            val sbNonces = listOf(sbNonce0, sbNonce1)
            for (partIdx in 0..1) {
                val chunkIdx = 1 + partIdx
                val part = paddedIndex.copyOfRange(partIdx * plainPerChunk, (partIdx + 1) * plainPerChunk)
                io.writeChunk(chunkIdx, aead.seal(dek, sbNonces[partIdx], part, Nonce.chunkAad(geomHash, chunkIdx.toLong())))
                part.fill(0)
            }
            paddedIndex.fill(0)

            val sbA = Superblock(seq = 1L, indexAt = 1, indexLen = 2, bitmapHash = bitmapHash, nonce = sbNonce0, nonce1 = sbNonce1).toBytes()
            System.arraycopy(sbA, 0, hb, Constants.SB_A_AT, Constants.SB_SIZE)
            Vault.writeHeaderCrc(hb)

            val c0 = ByteArray(Constants.CHUNK)
            System.arraycopy(hb, 0, c0, 0, Constants.HEADER)
            val tailNoise = random.bytes(Constants.CHUNK - Constants.HEADER)
            System.arraycopy(tailNoise, 0, c0, Constants.HEADER, tailNoise.size)
            io.writeChunk(0, c0)
            onProgress(45)

            val freeTotal = (totalChunks - 3).coerceAtLeast(1)
            for (idx in 3 until totalChunks) {
                Garbage.fillFreeChunk(idx, dek, geomHash, baseNonce, random, aead, io)
                if (idx % 16 == 0 || idx == totalChunks - 1) {
                    onProgress((45 + (((idx - 2) * 50) / freeTotal)).coerceIn(45, 95))
                }
            }
            io.fsync()
            onProgress(100)
        } finally {
            dek.fill(0)
            baseNonce.fill(0)
        }
    }

    private fun sealSlot(
        hb: ByteArray, slotIndex: Int, pass: CharArray, saltGlobal: ByteArray, params: Argon2Params,
        geomHash: ByteArray, secret32: ByteArray, kdf: Argon2, aead: Aead, random: RandomSource,
        poolKeyProvider: PoolKeyProvider? = null, isDuress: Boolean = false
    ) {
        val kek = kdf.derive(pass, saltGlobal, params)
        try {
            val slot = ByteArray(Constants.SLOT_SIZE).apply { this[0] = 1 }
            val v32 = if (poolKeyProvider != null) VaultName.slotTag(poolKeyProvider, saltGlobal, isDuress, pass) else random.bytes(32)
            System.arraycopy(v32, 0, slot, 4, 32)
            ByteBuffer.wrap(slot, 36, 12).order(ByteOrder.LITTLE_ENDIAN).apply { putInt(params.mKib); putInt(params.t); putInt(params.p) }
            val slotNonce = random.bytes(24)
            System.arraycopy(slotNonce, 0, slot, 48, 24)
            val aad = ByteBuffer.allocate(51).order(ByteOrder.LITTLE_ENDIAN).apply {
                put(Constants.MAGIC.toByteArray(Charsets.UTF_8)); putShort(Constants.VERSION.toShort()); put(slotIndex.toByte()); put(slot, 36, 12); put(geomHash)
            }.array()
            System.arraycopy(aead.seal(kek, slotNonce, secret32, aad), 0, slot, 72, 48)
            System.arraycopy(slot, 0, hb, 128 + slotIndex * Constants.SLOT_SIZE, Constants.SLOT_SIZE)
        } finally {
            kek.fill(0)
        }
    }
}

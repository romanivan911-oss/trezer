package app.aegis.vault

object Constants {
    const val MAGIC = "AEGS"
    const val VERSION = 2
    const val CHUNK = 65_536
    const val HEADER = 8_192
    const val SLOT_COUNT = 4
    const val SLOT_SIZE = 128
    const val SB_SIZE = 512
    const val SB_A_AT = 1024
    const val SB_B_AT = 1536
    const val CRC_AT = 8188

    const val ENVELOPE_NONCE_SIZE = 24
    const val ENVELOPE_TAG_SIZE = 16
    const val ENVELOPE_TOTAL_SIZE = HEADER + ENVELOPE_NONCE_SIZE + ENVELOPE_TAG_SIZE // 8232

    const val POOL_SLOT_MIB = 256
    const val DEFAULT_POOL_SLOTS = 5
    val POOL_SLOT_PRESETS = listOf(3, 5, 8)

    const val DEFAULT_BUCKET_MIB = 256
    val BUCKETS_MIB = listOf(16, 64, 256)

    fun nextBucketFor(bytes: Long): Int {
        for (bucket in BUCKETS_MIB) {
            if (bytes <= bucket * 1024L * 1024L) return bucket
        }
        return BUCKETS_MIB.last()
    }
}

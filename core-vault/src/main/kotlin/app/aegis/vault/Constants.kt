package app.aegis.vault

internal val BUCKETS_MIB = listOf(16, 64, 256)

internal fun nextBucketFor(bytes: Long): Int {
    val bytesPerMiB = 1024 * 1024L
    val sizeMiB = bytes / bytesPerMiB
    
    return when {
        sizeMiB < 16 -> 16
        sizeMiB < 64 -> 64
        else -> 256
    }
}

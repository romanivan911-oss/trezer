package app.aegis.vault

internal object Constants {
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
    
    // Добавленные константы для бакетов
    val BUCKETS_MIB = listOf(16, 64, 256)
    
    /**
     * Возвращает следующий размер бакета в MiB для заданного количества байтов.
     *
     * @param bytes количество байтов
     * @return размер бакета в MiB
     */
    fun nextBucketFor(bytes: Long): Int {
        for (bucket in BUCKETS_MIB) {
            if (bytes <= bucket * 1024L * 1024L) {
                return bucket
            }
        }
        // Если размер больше всех заданных бакетов, возвращаем максимальный
        return BUCKETS_MIB.last()
    }
}

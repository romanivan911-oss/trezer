package app.aegis.vault

/**
 * Реализация CRC-32 без использования java.util.zip.
 * Соответствует требованиям проекта: JVM совместимость, отсутствие INTERNET,
 * использование только байтовых операций и таблицы.
 */
internal object Crc32 {
    private const val POLYNOMIAL = 0xEDB88320.toInt()
    private val TABLE = IntArray(256) { i ->
        var crc = i
        for (_ in 0..7) {
            if (crc and 1 != 0) {
                crc = (crc ushr 1) xor POLYNOMIAL
            } else {
                crc = crc ushr 1
            }
        }
        crc
    }

    /**
     * Вычисляет CRC-32 для массива байтов.
     *
     * @param data данные для вычисления CRC
     * @return значение CRC-32
     */
    fun calculate(data: ByteArray): Int {
        var crc = 0xFFFFFFFF.toInt()
        for (b in data) {
            val tableIndex = (crc xor b.toInt()) and 0xFF
            crc = TABLE[tableIndex] xor (crc ushr 8)
        }
        return crc xor 0xFFFFFFFF.toInt()
    }

    /**
     * Вычисляет CRC-32 для части массива байтов.
     *
     * @param data данные для вычисления CRC
     * @param offset начальная позиция в массиве
     * @param length количество байтов для обработки
     * @return значение CRC-32
     */
    fun calculate(data: ByteArray, offset: Int, length: Int): Int {
        var crc = 0xFFFFFFFF.toInt()
        for (i in 0 until length) {
            val tableIndex = (crc xor data[offset + i].toInt()) and 0xFF
            crc = TABLE[tableIndex] xor (crc ushr 8)
        }
        return crc xor 0xFFFFFFFF.toInt()
    }

    /**
     * MAGIC-код для идентификации CRC32 в проекте.
     * Соответствует значению AEGS в little-endian формате.
     */
    internal const val MAGIC = 0x53474541 // AEGS in little endian
}

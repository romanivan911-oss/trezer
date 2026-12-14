package app.aegis.vault

internal object Nonce {
    fun chunkAad(geomHash: ByteArray, index: Long): ByteArray {
        val result = ByteArray(32 + 8) // geomHash (32 байта) + index (8 байт)
        
        System.arraycopy(geomHash, 0, result, 0, 32)
        result.putLong(32, index)
        
        return result
    }
}

// Расширение для ByteArray чтобы записать Long в байты
private fun ByteArray.putLong(index: Int, value: Long) {
    this[index] = (value and 0xff).toByte()
    this[index + 1] = (value shr 8 and 0xff).toByte()
    this[index + 2] = (value shr 16 and 0xff).toByte()
    this[index + 3] = (value shr 24 and 0xff).toByte()
    this[index + 4] = (value shr 32 and 0xff).toByte()
    this[index + 5] = (value shr 40 and 0xff).toByte()
    this[index + 6] = (value shr 48 and 0xff).toByte()
    this[index + 7] = (value shr 56 and 0xff).toByte()
}

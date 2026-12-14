package app.aegis.vault

import java.util.zip.CRC32

internal object Crc32 {
    fun compute(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Int {
        val crc = CRC32()
        crc.update(data, offset, length)
        return crc.value.toInt()
    }
}

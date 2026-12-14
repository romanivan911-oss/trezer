package app.aegis.vault

import java.security.MessageDigest

internal data class KeySlot(
    val method: UByte,
    val flags: UByte,
    val reserved: UShort,
    val salt: ByteArray,
    val m: UInt,
    val t: UInt,
    val p: UInt,
    val nonce: ByteArray,
    val ct: ByteArray,
    val tag: ByteArray
) {
    companion object {
        private const val SLOT_SIZE = 128
        private const val SALT_LENGTH = 32
        private const val NONCE_LENGTH = 24
        private const val CT_LENGTH = 32
        private const val TAG_LENGTH = 16
        
        fun fromBytes(bytes: ByteArray): KeySlot {
            require(bytes.size >= SLOT_SIZE) { "KeySlot must be at least $SLOT_SIZE bytes" }
            
            val method = bytes[0].toUByte()
            val flags = bytes[1].toUByte()
            val reserved = (bytes[2].toInt() and 0xff or ((bytes[3].toInt() and 0xff) shl 8)).toUShort()
            
            val salt = bytes.copyOfRange(4, 36)
            val m = (bytes[36].toInt() and 0xff) or
                    ((bytes[37].toInt() and 0xff) shl 8) or
                    ((bytes[38].toInt() and 0xff) shl 16) or
                    ((bytes[39].toInt() and 0xff) shl 24)
            
            val t = (bytes[40].toInt() and 0xff) or
                    ((bytes[41].toInt() and 0xff) shl 8) or
                    ((bytes[42].toInt() and 0xff) shl 16) or
                    ((bytes[43].toInt() and 0xff) shl 24)
            
            val p = (bytes[44].toInt() and 0xff) or
                    ((bytes[45].toInt() and 0xff) shl 8) or
                    ((bytes[46].toInt() and 0xff) shl 16) or
                    ((bytes[47].toInt() and 0xff) shl 24)
            
            val nonce = bytes.copyOfRange(48, 72)
            val ct = bytes.copyOfRange(72, 104)
            val tag = bytes.copyOfRange(104, 120)
            
            return KeySlot(method, flags, reserved, salt, m, t, p, nonce, ct, tag)
        }
        
        fun toBytes(slot: KeySlot): ByteArray {
            val result = ByteArray(SLOT_SIZE)
            
            // method
            result[0] = slot.method.toByte()
            
            // flags
            result[1] = slot.flags.toByte()
            
            // reserved
            result[2] = (slot.reserved.toInt() and 0xff).toByte()
            result[3] = (slot.reserved.toInt() shr 8 and 0xff).toByte()
            
            // salt
            System.arraycopy(slot.salt, 0, result, 4, SALT_LENGTH)
            
            // m
            result[36] = (slot.m.toInt() and 0xff).toByte()
            result[37] = (slot.m.toInt() shr 8 and 0xff).toByte()
            result[38] = (slot.m.toInt() shr 16 and 0xff).toByte()
            result[39] = (slot.m.toInt() shr 24 and 0xff).toByte()
            
            // t
            result[40] = (slot.t.toInt() and 0xff).toByte()
            result[41] = (slot.t.toInt() shr 8 and 0xff).toByte()
            result[42] = (slot.t.toInt() shr 16 and 0xff).toByte()
            result[43] = (slot.t.toInt() shr 24 and 0xff).toByte()
            
            // p
            result[44] = (slot.p.toInt() and 0xff).toByte()
            result[45] = (slot.p.toInt() shr 8 and 0xff).toByte()
            result[46] = (slot.p.toInt() shr 16 and 0xff).toByte()
            result[47] = (slot.p.toInt() shr 24 and 0xff).toByte()
            
            // nonce
            System.arraycopy(slot.nonce, 0, result, 48, NONCE_LENGTH)
            
            // ct
            System.arraycopy(slot.ct, 0, result, 72, CT_LENGTH)
            
            // tag
            System.arraycopy(slot.tag, 0, result, 104, TAG_LENGTH)
            
            return result
        }
        
        fun calculateSlotHash(slot: KeySlot): ByteArray {
            val bytes = toBytes(slot)
            val prefix = bytes.copyOfRange(0, 4)
            val suffix = bytes.copyOfRange(8, 128)
            
            val combined = prefix + suffix
            
            return MessageDigest.getInstance("SHA-256").digest(combined)
        }
    }
    
    fun toBytes(): ByteArray {
        return KeySlot.toBytes(this)
    }
}

// Расширение для ByteArray чтобы получить Int из байтов
private fun ByteArray.getInt(index: Int): Int {
    return (this[index].toInt() and 0xff) or
           ((this[index + 1].toInt() and 0xff) shl 8) or
           ((this[index + 2].toInt() and 0xff) shl 16) or
           ((this[index + 3].toInt() and 0xff) shl 24)
}

// Расширение для ByteArray чтобы записать Int в байты
private fun ByteArray.putInt(index: Int, value: Int) {
    this[index] = (value and 0xff).toByte()
    this[index + 1] = (value shr 8 and 0xff).toByte()
    this[index + 2] = (value shr 16 and 0xff).toByte()
    this[index + 3] = (value shr 24 and 0xff).toByte()
}

// Расширение для ByteArray чтобы получить Long из байтов
private fun ByteArray.getLong(index: Int): Long {
    return (this[index].toLong() and 0xff) or
           ((this[index + 1].toLong() and 0xff) shl 8) or
           ((this[index + 2].toLong() and 0xff) shl 16) or
           ((this[index + 3].toLong() and 0xff) shl 24) or
           ((this[index + 4].toLong() and 0xff) shl 32) or
           ((this[index + 5].toLong() and 0xff) shl 40) or
           ((this[index + 6].toLong() and 0xff) shl 48) or
           ((this[index + 7].toLong() and 0xff) shl 56)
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

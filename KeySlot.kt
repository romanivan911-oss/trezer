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
        
        fun wrapAad(index: Long, geomHash: ByteArray, method: UByte, m: UInt, t: UInt, p: UInt): ByteArray {
            // Создаем AAD в формате:
            // magic (4 байта) + version (4 байта) + index (1 байт) + m (4 байта) + t (4 байта) + p (4 байта) + geomHash (32 байта)
            
            val magic = Constants.MAGIC.toByteArray(Charsets.US_ASCII)
            val version = Constants.VERSION
            
            val result = ByteArray(magic.size + 4 + 1 + 4 + 4 + 4 + geomHash.size)
            
            // Записываем MAGIC
            System.arraycopy(magic, 0, result, 0, magic.size)
            
            // Записываем version
            result.putInt(4, version)
            
            // Записываем index (как UByte)
            result[8] = index.toByte()
            
            // Записываем m
            result.putInt(9, m.toInt())
            
            // Записываем t
            result.putInt(13, t.toInt())
            
            // Записываем p
            result.putInt(17, p.toInt())
            
            // Записываем geomHash
            System.arraycopy(geomHash, 0, result, 21, geomHash.size)
            
            return result
        }
        
        fun calculateSlotHash(slot: KeySlot): ByteArray {
            val bytes = toBytes(slot)
            val prefix = bytes.copyOfRange(0, 4)
            val suffix = bytes.copyOfRange(8, 128)
            
            val combined = prefix + suffix
            
            return MessageDigest.getInstance("SHA-256").digest(combined)
        }
        
        private fun ByteArray.putInt(index: Int, value: Int) {
            this[index] = (value and 0xff).toByte()
            this[index + 1] = (value shr 8 and 0xff).toByte()
            this[index + 2] = (value shr 16 and 0xff).toByte()
            this[index + 3] = (value shr 24 and 0xff).toByte()
        }
    }
    
    fun toBytes(): ByteArray {
        return KeySlot.toBytes(this)
    }
}

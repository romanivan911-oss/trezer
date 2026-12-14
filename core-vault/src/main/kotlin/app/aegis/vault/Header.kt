package app.aegis.vault

import java.security.MessageDigest

internal data class Header(
    val magic: ByteArray,
    val version: Int,
    val geomHash: ByteArray,
    val salt: ByteArray,
    val argon2Params: Argon2Params,
    val encryptedKey: ByteArray
) {
    companion object {
        private const val MAGIC_LENGTH = 4
        private const val VERSION_LENGTH = 4
        private const val GEOM_HASH_LENGTH = 32
        private const val SALT_LENGTH = 16
        private const val ARGON2_PARAMS_LENGTH = 12
        private const val ENCRYPTED_KEY_LENGTH = 32

        fun fromBytes(bytes: ByteArray): Header {
            require(bytes.size >= Constants.HEADER) { "Header must be at least ${Constants.HEADER} bytes" }
            
            val magic = bytes.copyOfRange(0, MAGIC_LENGTH)
            require(String(magic) == Constants.MAGIC) { "Invalid magic number" }
            
            val version = bytes.getInt(4)
            require(version == Constants.VERSION) { "Unsupported version" }
            
            val geomHash = bytes.copyOfRange(24, 56)
            val salt = bytes.copyOfRange(56, 72)
            val argon2Params = Argon2Params(
                bytes.getInt(72),
                bytes.getInt(76),
                bytes.getInt(80)
            )
            val encryptedKey = bytes.copyOfRange(84, 116)
            
            return Header(magic, version, geomHash, salt, argon2Params, encryptedKey)
        }
        
        fun toBytes(header: Header): ByteArray {
            val result = ByteArray(Constants.HEADER)
            
            // MAGIC
            System.arraycopy(header.magic, 0, result, 0, MAGIC_LENGTH)
            
            // VERSION
            result.putInt(4, header.version)
            
            // geomHash - будет вычислен позже
            
            // salt
            System.arraycopy(header.salt, 0, result, 56, SALT_LENGTH)
            
            // argon2Params
            result.putInt(72, header.argon2Params.mKib)
            result.putInt(76, header.argon2Params.t)
            result.putInt(80, header.argon2Params.p)
            
            // encryptedKey
            System.arraycopy(header.encryptedKey, 0, result, 84, ENCRYPTED_KEY_LENGTH)
            
            return result
        }
        
        fun calculateGeomHash(header: ByteArray): ByteArray {
            require(header.size >= Constants.HEADER) { "Header must be at least ${Constants.HEADER} bytes" }
            
            val prefix = header.copyOfRange(0, 24)
            val suffix = header.copyOfRange(88, 128)
            
            val combined = prefix + suffix
            
            return MessageDigest.getInstance("SHA-256").digest(combined)
        }
    }
    
    fun toBytes(): ByteArray {
        return Header.toBytes(this)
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

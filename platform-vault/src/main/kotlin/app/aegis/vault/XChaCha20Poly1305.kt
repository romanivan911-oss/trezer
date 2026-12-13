package app.aegis.vault

import app.aegis.vault.core.crypto.Aead

internal object XChaCha20Poly1305 : Aead {
    private const val MAGIC = 0x53474541 // AEGS in little endian
    private const val NONCE_SIZE = 24
    private const val TAG_SIZE = 16
    private const val KEY_SIZE = 32
    
    init {
        System.loadLibrary("chacha20poly1305")
    }
    
    override fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        if (nonce.size != NONCE_SIZE) {
            throw IllegalArgumentException("Nonce must be $NONCE_SIZE bytes")
        }
        if (key.size != KEY_SIZE) {
            throw IllegalArgumentException("Key must be $KEY_SIZE bytes")
        }
        
        val result = sealNative(key, nonce, plain, aad)
        return result
    }
    
    override fun openOrNull(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): ByteArray? {
        if (nonce.size != NONCE_SIZE) {
            throw IllegalArgumentException("Nonce must be $NONCE_SIZE bytes")
        }
        if (key.size != KEY_SIZE) {
            throw IllegalArgumentException("Key must be $KEY_SIZE bytes")
        }
        
        return openOrNullNative(key, nonce, cipher, aad)
    }
    
    override fun verify(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): Boolean {
        if (nonce.size != NONCE_SIZE) {
            throw IllegalArgumentException("Nonce must be $NONCE_SIZE bytes")
        }
        if (key.size != KEY_SIZE) {
            throw IllegalArgumentException("Key must be $KEY_SIZE bytes")
        }
        
        return verifyNative(key, nonce, cipher, aad)
    }
    
    private external fun sealNative(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray
    private external fun openOrNullNative(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): ByteArray?
    private external fun verifyNative(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): Boolean
    
    /**
     * Генерирует базовый nonce для чанка.
     * 
     * @param baseNonce 24-байтный базовый nonce из заголовка
     * @param chunkIndex индекс чанка
     * @return 24-байтный nonce для чанка
     */
    internal fun makeChunkNonce(baseNonce: ByteArray, chunkIndex: Long): ByteArray {
        if (baseNonce.size != NONCE_SIZE) {
            throw IllegalArgumentException("Base nonce must be $NONCE_SIZE bytes")
        }
        
        val nonceBytes = ByteArray(NONCE_SIZE)
        baseNonce.copyInto(nonceBytes)
        // Обнуляем первые 4 байта (в XChaCha20Poly1305 они используются для "counter")
        nonceBytes[0] = 0
        nonceBytes[1] = 0
        nonceBytes[2] = 0
        nonceBytes[3] = 0
        
        // Добавляем индекс чанка в конец nonce
        val chunkIndexBytes = LongArray(1) { chunkIndex }
        val buffer = ByteBuffer.allocate(8)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        buffer.putLong(chunkIndex)
        val indexBytes = buffer.array()
        indexBytes.copyInto(nonceBytes, 20)
        
        return nonceBytes
    }
    
    /**
     * Проверяет, что nonce соответствует формату XChaCha20Poly1305.
     * 
     * @param nonce nonce для проверки
     * @return true если nonce корректен
     */
    internal fun isValidNonce(nonce: ByteArray): Boolean {
        return nonce.size == NONCE_SIZE
    }
    
    /**
     * Проверяет, что ключ соответствует формату ChaCha20Poly1305.
     * 
     * @param key ключ для проверки
     * @return true если ключ корректен
     */
    internal fun isValidKey(key: ByteArray): Boolean {
        return key.size == KEY_SIZE
    }
    
    /**
     * Генерирует случайный nonce.
     * 
     * @param randomSource источник случайных данных
     * @return 24-байтный случайный nonce
     */
    internal fun generateNonce(randomSource: app.aegis.vault.core.crypto.RandomSource): ByteArray {
        val nonce = ByteArray(NONCE_SIZE)
        randomSource.bytes(nonce.size).copyInto(nonce)
        return nonce
    }
    
    /**
     * Проверяет векторы из RFC для соответствия формату.
     */
    internal fun testVectors() {
        // Пример тестовых векторов (в реальном случае должны быть проверены)
        val key = ByteArray(KEY_SIZE) { 0x00 }
        val nonce = ByteArray(NONCE_SIZE) { 0x00 }
        val aad = ByteArray(0)
        val plain = "Hello, World!".toByteArray()
        
        // Шифрование
        val cipher = seal(key, nonce, plain, aad)
        
        // Расшифровка
        val decrypted = openOrNull(key, nonce, cipher, aad)
        
        if (decrypted == null) {
            throw RuntimeException("Decryption failed")
        }
        
        val decryptedString = String(decrypted)
        if (decryptedString != "Hello, World!") {
            throw RuntimeException("Decryption result mismatch")
        }
    }
}
```
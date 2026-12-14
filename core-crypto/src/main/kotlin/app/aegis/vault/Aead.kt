package app.aegis.vault

import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Интерфейс для аутентифицированного шифрования с дополнительными данными (AEAD).
 */
interface Aead {
    /**
     * Шифрует данные с использованием ключа, nonce и дополнительных данных.
     *
     * @param key ключ шифрования
     * @param nonce nonce для шифрования
     * @param plain исходные данные
     * @param aad дополнительные данные
     * @return зашифрованные данные
     */
    fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray

    /**
     * Проверяет подлинность и расшифровывает данные.
     *
     * @param key ключ шифрования
     * @param nonce nonce для расшифровки
     * @param cipher зашифрованные данные
     * @param aad дополнительные данные
     * @return true, если данные подлинны и успешно расшифрованы, false в противном случае
     */
    fun verify(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): Boolean

    /**
     * Расшифровывает данные и возвращает результат или null при ошибке.
     *
     * @param key ключ шифрования
     * @param nonce nonce для расшифровки
     * @param cipher зашифрованные данные
     * @param aad дополнительные данные
     * @return расшифрованные данные или null при ошибке
     */
    fun openOrNull(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): ByteArray?
}

/**
 * Реализация AEAD с использованием AES-GCM.
 */
class AesGcm : Aead {
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    private val tagLength = 128 // 16 байт для GCM

    override fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        val secretKey = SecretKeySpec(key, "AES")
        val gcmSpec = GCMParameterSpec(tagLength, nonce)
        
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec)
        cipher.updateAAD(aad)
        
        return cipher.doFinal(plain)
    }

    override fun verify(key: ByteArray, nonce: ByteArray, cipherText: ByteArray, aad: ByteArray): Boolean {
        return try {
            val secretKey = SecretKeySpec(key, "AES")
            val gcmSpec = GCMParameterSpec(tagLength, nonce)
            
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)
            cipher.updateAAD(aad)
            
            val result = cipher.doFinal(cipherText)
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun openOrNull(key: ByteArray, nonce: ByteArray, cipherText: ByteArray, aad: ByteArray): ByteArray? {
        return try {
            val secretKey = SecretKeySpec(key, "AES")
            val gcmSpec = GCMParameterSpec(tagLength, nonce)
            
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec)
            cipher.updateAAD(aad)
            
            cipher.doFinal(cipherText)
        } catch (e: Exception) {
            null
        }
    }
}

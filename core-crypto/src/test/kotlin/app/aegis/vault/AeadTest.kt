package app.aegis.vault

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AeadTest {
    
    @Test
    fun testSealVerify() {
        val aead = AesGcm()
        val key = ByteArray(32) { 0x42 }
        val nonce = ByteArray(12) { 0x12 }
        val plain = "Hello, World!".toByteArray(Charsets.UTF_8)
        val aad = "Additional authenticated data".toByteArray(Charsets.UTF_8)
        
        // Шифруем данные
        val cipher = aead.seal(key, nonce, plain, aad)
        
        // Проверяем, что данные подлинны и успешно расшифрованы
        assertTrue { aead.verify(key, nonce, cipher, aad) }
    }
    
    @Test
    fun testSealVerifyWithWrongAad() {
        val aead = AesGcm()
        val key = ByteArray(32) { 0x42 }
        val nonce = ByteArray(12) { 0x12 }
        val plain = "Hello, World!".toByteArray(Charsets.UTF_8)
        val aad = "Additional authenticated data".toByteArray(Charsets.UTF_8)
        val wrongAad = "Wrong additional data".toByteArray(Charsets.UTF_8)
        
        // Шифруем данные
        val cipher = aead.seal(key, nonce, plain, aad)
        
        // Проверяем, что с неправильными AAD проверка не пройдет
        assertTrue { !aead.verify(key, nonce, cipher, wrongAad) }
    }
    
    @Test
    fun testOpenOrNull() {
        val aead = AesGcm()
        val key = ByteArray(32) { 0x42 }
        val nonce = ByteArray(12) { 0x12 }
        val plain = "Hello, World!".toByteArray(Charsets.UTF_8)
        val aad = "Additional authenticated data".toByteArray(Charsets.UTF_8)
        
        // Шифруем данные
        val cipher = aead.seal(key, nonce, plain, aad)
        
        // Расшифровываем данные
        val result = aead.openOrNull(key, nonce, cipher, aad)
        
        // Проверяем, что расшифрованные данные совпадают с оригиналом
        assertEquals(plain.contentToString(), result!!.contentToString())
    }
    
    @Test
    fun testOpenOrNullWithWrongAad() {
        val aead = AesGcm()
        val key = ByteArray(32) { 0x42 }
        val nonce = ByteArray(12) { 0x12 }
        val plain = "Hello, World!".toByteArray(Charsets.UTF_8)
        val aad = "Additional authenticated data".toByteArray(Charsets.UTF_8)
        val wrongAad = "Wrong additional data".toByteArray(Charsets.UTF_8)
        
        // Шифруем данные
        val cipher = aead.seal(key, nonce, plain, aad)
        
        // Пытаемся расшифровать с неправильными AAD - должно вернуть null
        val result = aead.openOrNull(key, nonce, cipher, wrongAad)
        
        assertNull(result)
    }
    
    @Test
    fun testOpenOrNullWithWrongKey() {
        val aead = AesGcm()
        val key = ByteArray(32) { 0x42 }
        val wrongKey = ByteArray(32) { 0x55 }
        val nonce = ByteArray(12) { 0x12 }
        val plain = "Hello, World!".toByteArray(Charsets.UTF_8)
        val aad = "Additional authenticated data".toByteArray(Charsets.UTF_8)
        
        // Шифруем данные
        val cipher = aead.seal(key, nonce, plain, aad)
        
        // Пытаемся расшифровать с неправильным ключом - должно вернуть null
        val result = aead.openOrNull(wrongKey, nonce, cipher, aad)
        
        assertNull(result)
    }
    
    @Test
    fun testOpenOrNullWithWrongNonce() {
        val aead = AesGcm()
        val key = ByteArray(32) { 0x42 }
        val nonce = ByteArray(12) { 0x12 }
        val wrongNonce = ByteArray(12) { 0x33 }
        val plain = "Hello, World!".toByteArray(Charsets.UTF_8)
        val aad = "Additional authenticated data".toByteArray(Charsets.UTF_8)
        
        // Шифруем данные
        val cipher = aead.seal(key, nonce, plain, aad)
        
        // Пытаемся расшифровать с неправильным nonce - должно вернуть null
        val result = aead.openOrNull(key, wrongNonce, cipher, aad)
        
        assertNull(result)
    }
}

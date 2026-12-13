package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.system.measureTimeMillis

/**
 * JNI-обёртка для Argon2id.
 * Вход принимается как CharArray, не копируется в String внутри.
 */
internal object Argon2id {
    private const val MAGIC = 0x53474541 // AEGS in little endian
    
    init {
        System.loadLibrary("argon2")
    }
    
    /**
     * Вычисляет ключ из пароля с использованием Argon2id.
     *
     * @param pass пароль как массив символов (не копируется в String)
     * @param salt соль
     * @param params параметры Argon2id
     * @return производный ключ
     */
    fun deriveKek(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
        try {
            // Преобразуем CharArray в UTF-8 байты для передачи в JNI
            val passBytes = charArrayToUtf8ByteArray(pass)
            
            val result = deriveKekNative(
                passBytes,
                salt,
                params.m,
                params.t,
                params.p
            )
            
            // Затираем пароль после использования
            java.util.Arrays.fill(pass, '\u0000')
            java.util.Arrays.fill(passBytes, 0.toByte())
            
            return result
        } catch (e: Exception) {
            // Затираем пароль в случае ошибки
            java.util.Arrays.fill(pass, '\u0000')
            throw e
        }
    }
    
    /**
     * Преобразует CharArray в UTF-8 байтовый массив.
     */
    private fun charArrayToUtf8ByteArray(chars: CharArray): ByteArray {
        // Используем ByteBuffer для преобразования в UTF-8
        val buffer = ByteBuffer.allocate(chars.size * 4) // Максимальный размер UTF-8 символа
        buffer.order(ByteOrder.BIG_ENDIAN)
        
        for (c in chars) {
            if (c <= 0x7F) {
                // ASCII
                buffer.put(c.toByte())
            } else if (c <= 0x7FF) {
                // Двухбайтовый UTF-8
                buffer.put((0xC0 or (c shr 6).toByte()).toByte())
                buffer.put((0x80 or (c and 0x3F).toByte()).toByte())
            } else {
                // Трёхбайтовый UTF-8
                buffer.put((0xE0 or (c shr 12).toByte()).toByte())
                buffer.put((0x80 or ((c shr 6) and 0x3F).toByte()).toByte())
                buffer.put((0x80 or (c and 0x3F).toByte()).toByte())
            }
        }
        
        val result = ByteArray(buffer.position())
        buffer.flip()
        buffer.get(result)
        return result
    }
    
    /**
     * Нативный метод для вычисления ключа с использованием Argon2id.
     */
    private external fun deriveKekNative(
        pass: ByteArray,
        salt: ByteArray,
        m: Int,
        t: Int,
        p: Int
    ): ByteArray
    
    /**
     * Параметры Argon2id.
     */
    internal class Argon2Params(
        val m: Int, // память в КиБ
        val t: Int, // время
        val p: Int  // параллелизм
    ) {
        init {
            require(m >= 65536) { "Минимальное значение m должно быть не менее 65536 КиБ" }
            require(t >= 1) { "Значение t должно быть не менее 1" }
            require(p >= 1) { "Значение p должно быть не менее 1" }
        }
    }
    
    /**
     * Тест производительности Argon2id с замером времени.
     * Этот метод предназначен для тестирования производительности в разработке,
     * но не должен использоваться в production коде.
     */
    internal fun testPerformance() {
        // Для целей тестирования можно использовать параметры по умолчанию
        val params = Argon2Params(m = 65536, t = 3, p = 4)
        
        // Генерируем тестовый пароль и соль
        val testPass = CharArray(10) { 'a' }
        val testSalt = ByteArray(32) { 0x00 }
        
        // Замеряем время выполнения
        val timeMillis = measureTimeMillis {
            deriveKek(testPass, testSalt, params)
        }
        
        println("Время выполнения Argon2id: $timeMillis мс")
    }
}
```
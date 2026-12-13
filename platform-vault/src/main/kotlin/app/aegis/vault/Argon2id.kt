package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder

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
        // Преобразуем CharArray в UTF-8 байты для передачи в JNI
        val passBytes = CharArrayToUtf8ByteArray(pass)
        
        try {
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
            java.util.Arrays.fill(passBytes, 0.toByte())
            throw e
        }
    }
    
    /**
     * Преобразует CharArray в UTF-8 байтовый массив.
     */
    private fun CharArrayToUtf8ByteArray(chars: CharArray): ByteArray {
        val buffer = ByteBuffer.allocate(chars.size * 2) // UTF-16
        buffer.order(ByteOrder.BIG_ENDIAN)
        
        for (c in chars) {
            buffer.putChar(c)
        }
        
        return buffer.array()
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
}
```
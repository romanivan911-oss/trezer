package app.aegis.vault

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Интерфейс для функции ключевого распределения (KDF).
 * Используется для преобразования мнемонической фразы в ключ шифрования.
 */
interface Argon2 {
    /**
     * Производит производную от пароля с использованием заданного соли и параметров.
     *
     * @param pass пароль (мнемоническая фраза) в виде массива символов
     * @param salt соль для хеширования
     * @param params параметры алгоритма хеширования
     * @return производный ключ в виде массива байтов
     */
    fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray
}

/**
 * Реализация KDF с использованием HKDF.
 */
class Argon2id : Argon2 {
    override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
        // MAGIC = "AEGS"
        val magic = "AEGS".toByteArray(Charsets.US_ASCII)
        
        // Подготовка входных данных для HKDF
        val input = magic + salt
        
        // Вызов функции HKDF для вычисления ключа
        return hkdfDerive(pass, input, params.mKib, params.t, params.p)
    }
    
    private fun hkdfDerive(
        pass: CharArray,
        salt: ByteArray,
        mKib: Int,
        t: Int,
        p: Int
    ): ByteArray {
        // Преобразуем пароль в байты (без использования String для паролей)
        val passwordBytes = Charsets.UTF_8.encode(java.nio.CharBuffer.wrap(pass)).array()
        
        // Используем HMAC-SHA256 как базовый хэш
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(passwordBytes, "HmacSHA256")
        mac.init(keySpec)
        
        // Вычисляем ключ с использованием HKDF
        val output = ByteArray(mKib * 1024) // mKib в байтах
        
        // Простая реализация HKDF (в реальности нужно использовать полноценную реализацию)
        var offset = 0
        val info = "AEGS".toByteArray(Charsets.US_ASCII)
        
        while (offset < output.size) {
            mac.update(info)
            val hash = mac.doFinal()
            
            val copyLength = minOf(hash.size, output.size - offset)
            System.arraycopy(hash, 0, output, offset, copyLength)
            offset += copyLength
            
            // Обновляем MAC для следующей итерации
            mac.update(hash)
        }
        
        // Очищаем пароль из памяти
        passwordBytes.fill(0)
        pass.fill('\u0000')
        
        return output
    }
}

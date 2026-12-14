package app.aegis.vault

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Интерфейс для хеш-функций.
 */
interface Digest {
    /**
     * Вычисляет SHA-256 хеш от данных.
     *
     * @param input данные для хеширования
     * @return хеш в виде массива байтов
     */
    fun sha256(input: ByteArray): ByteArray

    /**
     * Выполняет HKDF с использованием SHA-256.
     *
     * @param ikm входной ключевой материал
     * @param salt соль
     * @param info дополнительная информация
     * @param len длина выходных данных
     * @return производный ключ в виде массива байтов
     */
    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, len: Int): ByteArray

    /**
     * Вычисляет HMAC-SHA256.
     *
     * @param key ключ для HMAC
     * @param input данные для подписи
     * @return подпись в виде массива байтов
     */
    fun hmacSha256(key: ByteArray, input: ByteArray): ByteArray
}

/**
 * Реализация интерфейса Digest с использованием стандартных Java API.
 */
class Sha256Digest : Digest {
    override fun sha256(input: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input)
    }

    override fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, len: Int): ByteArray {
        // Реализация HKDF-SHA256
        val prk = hmacSha256(salt, ikm)
        
        val output = ByteArray(len)
        var offset = 0
        var counter = 1
        val blockLen = 32 // длина хеша SHA-256
        
        while (offset < len) {
            val mac = Mac.getInstance("HmacSHA256")
            val keySpec = SecretKeySpec(prk, "HmacSHA256")
            mac.init(keySpec)
            
            // Подготовка данных для HMAC
            val data = ByteArray(counter + info.size)
            if (counter > 1) {
                System.arraycopy(output, 0, data, 0, offset)
            }
            System.arraycopy(info, 0, data, offset, info.size)
            data[offset + info.size] = counter.toByte()
            
            val hash = mac.doFinal(data)
            val copyLength = minOf(hash.size, len - offset)
            System.arraycopy(hash, 0, output, offset, copyLength)
            offset += copyLength
            counter++
        }
        
        return output
    }

    override fun hmacSha256(key: ByteArray, input: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(key, "HmacSHA256")
        mac.init(keySpec)
        return mac.doFinal(input)
    }
}

package app.aegis.vault

/**
 * Интерфейс для функции ключевого распределения (KDF).
 * Используется для преобразования мнемонической фразы в ключ шифрования.
 */
interface Kdf {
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
 * Реализация KDF с использованием Argon2id.
 */
class Argon2id : Kdf {
    override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
        // MAGIC = "AEGS"
        val magic = "AEGS".toByteArray(Charsets.US_ASCII)
        
        // Подготовка входных данных для Argon2id
        val input = magic + salt
        
        // Вызов JNI-функции для вычисления ключа
        return argon2idDerive(pass, input, params.mKib, params.t, params.p)
    }
    
    private external fun argon2idDerive(
        pass: CharArray,
        salt: ByteArray,
        mKib: Int,
        t: Int,
        p: Int
    ): ByteArray
}

/**
 * Обёртка для вызова JNI-функции Argon2id.
 */
object Argon2idWrapper {
    init {
        System.loadLibrary("argon2")
    }
    
    @JvmStatic
    external fun derive(
        pass: CharArray,
        salt: ByteArray,
        mKib: Int,
        t: Int,
        p: Int
    ): ByteArray
}
```
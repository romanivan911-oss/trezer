package app.aegis.vault

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class KekTest {
    @Test
    fun testKekGeneration() {
        // Используем saltGlobal из Constants
        val saltGlobal = "AEGS".toByteArray(Charsets.US_ASCII)
        
        // Создаем параметры для Argon2
        val params = Argon2Params(65536, 3, 1)
        
        // Пароль в виде CharArray (как требуются требования)
        val pass = "password".toCharArray()
        
        // Генерируем kek с использованием Argon2id
        val kek = Argon2id().derive(pass, saltGlobal, params)
        
        // Проверяем, что kek не пустой
        assertEquals(65536 * 1024, kek.size)
    }
}

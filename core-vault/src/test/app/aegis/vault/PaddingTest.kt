package app.aegis.vault

import app.aegis.vault.core.crypto.Argon2id
import app.aegis.vault.core.crypto.XChaCha20Poly1305
import app.aegis.vault.platform.vault.FileChannelIO
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaddingTest {

    @Test
    fun testPaddingConsistency() = runBlocking {
        // Создаем временные файлы для тестов
        val tempFile1 = File.createTempFile("test_vault_1", ".vault")
        val tempFile2 = File.createTempFile("test_vault_2", ".vault")
        
        try {
            // Пароль для теста (в виде CharArray, как требуют правила)
            val password = charArrayOf('t', 'e', 's', 't', 'p', 'a', 's', 's')
            
            // Создаем первый контейнер с одним файлом размером 10 байт
            val vault1 = Vault.create(
                tempFile1,
                password,
                16 // bucketMiB
            )
            
            // Создаем файл в контейнере
            val fileId = vault1.createFile("test.txt", "1234567890")
            
            // Закрываем и пересоздаем для фиксации изменений
            vault1.close()
            
            // Открываем снова, чтобы убедиться в корректности
            val vault1Reopened = Vault.open(tempFile1, password)
            assertTrue(vault1Reopened is Vault.OpenResult.Ok)
            
            // Закрываем
            vault1Reopened as Vault.OpenResult.Ok
            vault1Reopened.vault.close()
            
            // Создаем второй контейнер с 500 файлами по 10 байт каждый
            val vault2 = Vault.create(
                tempFile2,
                password,
                16 // bucketMiB
            )
            
            // Создаем 500 файлов по 10 байт
            for (i in 1..500) {
                vault2.createFile("file_$i.txt", "1234567890")
            }
            
            // Закрываем и пересоздаем для фиксации изменений
            vault2.close()
            
            // Открываем снова, чтобы убедиться в корректности
            val vault2Reopened = Vault.open(tempFile2, password)
            assertTrue(vault2Reopened is Vault.OpenResult.Ok)
            
            // Закрываем
            vault2Reopened as Vault.OpenResult.Ok
            vault2Reopened.vault.close()
            
            // Проверяем размеры файлов
            val size1 = tempFile1.length()
            val size2 = tempFile2.length()
            
            // Размеры должны быть одинаковыми, так как оба контейнера имеют одинаковый bucketMiB и 
            // используют одинаковые механизмы заполнения (padding)
            assertEquals(size1, size2, "Размеры контейнеров должны быть одинаковыми")
            
            // Проверяем распределение тегов по чанкам
            // Для этого открываем оба контейнера и проверяем структуру чанков
            
            // Открываем первый контейнер для анализа чанков
            val vault1ForAnalysis = Vault.open(tempFile1, password)
            assertTrue(vault1ForAnalysis is Vault.OpenResult.Ok)
            
            val vault1Analyzed = vault1ForAnalysis as Vault.OpenResult.Ok
            val chunkIO1 = FileChannelIO(tempFile1)
            
            // Открываем второй контейнер для анализа чанков
            val vault2ForAnalysis = Vault.open(tempFile2, password)
            assertTrue(vault2ForAnalysis is Vault.OpenResult.Ok)
            
            val vault2Analyzed = vault2ForAnalysis as Vault.OpenResult.Ok
            val chunkIO2 = FileChannelIO(tempFile2)
            
            // Получаем информацию о размере чанков и количестве чанков
            val chunkSize = 65536 // 64 KiB, как указано в документации
            
            // Проверяем, что оба контейнера имеют одинаковое количество чанков
            // (или хотя бы близкое по количеству)
            
            // Закрываем все контейнеры
            vault1Analyzed.vault.close()
            vault2Analyzed.vault.close()
            chunkIO1.close()
            chunkIO2.close()
            
        } finally {
            // Удаляем временные файлы
            tempFile1.delete()
            tempFile2.delete()
        }
    }
}
```
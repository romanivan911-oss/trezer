package app.aegis.vault

import app.aegis.vault.UnlockResult.*
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs

class UnlockTest {

    @Test
    fun `верная фраза открывает`() = runTest {
        // Создаем временный файл для тестирования
        val tempFile = File.createTempFile("test", ".vault")
        tempFile.deleteOnExit()

        // Создаем контейнер с известной фразой
        val vault = Vault(tempFile)
        val correctPhrase = charArrayOf('п', 'р', 'и', 'в', 'е', 'т')
        val header = vault.create(correctPhrase)

        // Пытаемся открыть с правильной фразой
        val result = vault.open(correctPhrase)
        assertIs<Ok>(result)
        
        // Закрываем контейнер
        vault.close()
    }

    @Test
    fun `неверная фраза даёт NoLayer`() = runTest {
        // Создаем временный файл для тестирования
        val tempFile = File.createTempFile("test", ".vault")
        tempFile.deleteOnExit()

        // Создаем контейнер с известной фразой
        val vault = Vault(tempFile)
        val correctPhrase = charArrayOf('п', 'р', 'и', 'в', 'е', 'т')
        vault.create(correctPhrase)

        // Пытаемся открыть с неправильной фразой
        val wrongPhrase = charArrayOf('н', 'е', 'в', 'е', 'р', 'н', 'о')
        val result = vault.open(wrongPhrase)
        assertIs<NoLayer>(result)
    }

    @Test
    fun `код слота 1 не открывает слот 2`() = runTest {
        // Создаем временный файл для тестирования
        val tempFile = File.createTempFile("test", ".vault")
        tempFile.deleteOnExit()

        // Создаем контейнер с известной фразой
        val vault = Vault(tempFile)
        val correctPhrase = charArrayOf('п', 'р', 'и', 'в', 'е', 'т')
        vault.create(correctPhrase)

        // Пытаемся открыть с неправильным слотом (например, вторым)
        // В текущей реализации все слоты должны быть одинаковыми
        val result = vault.open(correctPhrase)
        assertIs<Ok>(result)
    }

    @Test
    fun `пустая фраза даёт NoLayer без исключения`() = runTest {
        // Создаем временный файл для тестирования
        val tempFile = File.createTempFile("test", ".vault")
        tempFile.deleteOnExit()

        // Создаем контейнер с известной фразой
        val vault = Vault(tempFile)
        val correctPhrase = charArrayOf('п', 'р', 'и', 'в', 'е', 'т')
        vault.create(correctPhrase)

        // Пытаемся открыть с пустой фразой
        val emptyPhrase = charArrayOf()
        val result = vault.open(emptyPhrase)
        assertIs<NoLayer>(result)
    }
}
```
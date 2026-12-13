package app.aegis.vault

import org.junit.Test
import org.junit.Assert
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class IndexTest {
    
    @Test
    fun testDuplicateFileNameRejected() {
        // Создаем два файла с одинаковым именем
        val entry1 = FileEntry(
            name = "test.txt",
            format = 1, // TXT
            size = 100,
            chunkCount = 1,
            chunkIds = listOf(1),
            createdAt = 0L,
            updatedAt = 0L,
            sha256 = ByteArray(32)
        )
        
        val entry2 = FileEntry(
            name = "test.txt", // тот же файл
            format = 1, // TXT
            size = 150,
            chunkCount = 1,
            chunkIds = listOf(2),
            createdAt = 0L,
            updatedAt = 0L,
            sha256 = ByteArray(32)
        )
        
        try {
            val index = Index(listOf(entry1, entry2), ByteArray(32))
            Assert.fail("Должна была быть выброшена ошибка для дубликатов")
        } catch (e: IllegalArgumentException) {
            // Ожидаем ошибку для дубликатов
        }
    }
    
    @Test
    fun testLongFileNameRejected() {
        // Создаем имя файла длиной 300 байт
        val longName = "a".repeat(300)
        
        val entry = FileEntry(
            name = longName,
            format = 1, // TXT
            size = 100,
            chunkCount = 1,
            chunkIds = listOf(1),
            createdAt = 0L,
            updatedAt = 0L,
            sha256 = ByteArray(32)
        )
        
        try {
            val index = Index(listOf(entry), ByteArray(32))
            Assert.fail("Должна была быть выброшена ошибка для слишком длинного имени")
        } catch (e: IllegalArgumentException) {
            // Ожидаем ошибку для слишком длинных имен
        }
    }
    
    @Test
    fun testFileNameWithDotDotRejected() {
        val entry = FileEntry(
            name = "test..txt",
            format = 1, // TXT
            size = 100,
            chunkCount = 1,
            chunkIds = listOf(1),
            createdAt = 0L,
            updatedAt = 0L,
            sha256 = ByteArray(32)
        )
        
        try {
            val index = Index(listOf(entry), ByteArray(32))
            Assert.fail("Должна была быть выброшена ошибка для имени с '..'")
        } catch (e: IllegalArgumentException) {
            // Ожидаем ошибку для имен с ".."
        }
    }
    
    @Test
    fun testValidFileNameAccepted() {
        val entry = FileEntry(
            name = "valid_file.txt",
            format = 1, // TXT
            size = 100,
            chunkCount = 1,
            chunkIds = listOf(1),
            createdAt = 0L,
            updatedAt = 0L,
            sha256 = ByteArray(32)
        )
        
        // Проверяем, что валидное имя принимается
        val index = Index(listOf(entry), ByteArray(32))
        Assert.assertNotNull(index)
    }
    
    @Test
    fun testSerializeDeserialize() {
        val entry = FileEntry(
            name = "test.txt",
            format = 1, // TXT
            size = 100,
            chunkCount = 1,
            chunkIds = listOf(1),
            createdAt = 0L,
            updatedAt = 0L,
            sha256 = ByteArray(32)
        )
        
        val index = Index(listOf(entry), ByteArray(32))
        val serialized = Index.serialize(index)
        val deserialized = Index.deserialize(serialized)
        
        Assert.assertEquals(index.fileEntries.size, deserialized.fileEntries.size)
    }
}
```
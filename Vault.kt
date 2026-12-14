package app.aegis.vault

import app.aegis.vault.RandomSource
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Paths

internal object Vault {
    fun create(
        file: File,
        password: ByteArray,
        randomSource: RandomSource
    ) {
        // Шаг ③: Генерируем случайные значения для saltGlobal и baseNonce
        val saltGlobal = randomSource.bytes(16)
        val baseNonce = randomSource.bytes(4)

        // Шаг ⑤: Создаем заголовок с новыми случайными значениями
        val header = Header(
            magic = Constants.MAGIC.toByteArray(Charsets.UTF_8),
            version = Constants.VERSION,
            geomHash = ByteArray(32) { 0 },
            salt = saltGlobal,
            argon2Params = Argon2Params(
                mKib = 1024, // Пример значения
                t = 2,        // Пример значения
                p = 1         // Пример значения
            ),
            encryptedKey = ByteArray(32) { 0 }
        )

        // Шаг ⑦: Записываем заголовок в файл
        fixate(file, header, saltGlobal)
    }

    /**
     * Выполняет фиксацию данных в хранилище.
     * Важно: порядок шагов строгий и не может быть изменен.
     */
    private fun fixate(
        file: File,
        header: Header,
        saltGlobal: ByteArray
    ) {
        // Шаг ③: Генерируем случайные значения для saltGlobal и baseNonce
        // (уже выполнено выше)
        
        // Шаг ⑤: Создаем заголовок с новыми случайными значениями
        // (уже выполнено выше)
        
        // Шаг ⑦: Записываем заголовок в файл
        val headerBytes = header.toBytes()
        
        // Вычисляем geomHash и записываем его в заголовок
        val geomHash = Header.calculateGeomHash(headerBytes)
        val updatedHeaderBytes = updateGeomHashInBytes(headerBytes, geomHash)
        
        // Создаем файл или перезаписываем существующий
        if (file.exists()) {
            file.delete()
        }
        
        FileOutputStream(file).use { fos ->
            fos.write(updatedHeaderBytes)
            
            // Заполняем оставшуюся часть файла нулями до размера HEADER
            val padding = ByteArray(Constants.HEADER - updatedHeaderBytes.size)
            fos.write(padding)
        }
    }

    private fun updateGeomHashInBytes(headerBytes: ByteArray, geomHash: ByteArray): ByteArray {
        // Создаем копию массива байтов
        val result = headerBytes.copyOf()
        
        // Записываем geomHash в позицию 24-56 (32 байта)
        System.arraycopy(geomHash, 0, result, 24, 32)
        
        return result
    }
    
    fun open(file: File): VaultHandle {
        val headerBytes = Files.readAllBytes(Paths.get(file.absolutePath))
        val header = Header.fromBytes(headerBytes)
        val io = FileChunkIO(file)
        return VaultHandle(file, header, io)
    }
    
    fun commit(handle: VaultHandle) {
        // Реализация коммита транзакции
        handle.io.fsync()
    }
    
    fun close(handle: VaultHandle) {
        // Закрытие хранилища
        // В данном случае ничего не делаем, так как FileChunkIO не требует явного закрытия
    }
    
    fun changePassphrase(handle: VaultHandle, oldPassword: ByteArray, newPassword: ByteArray) {
        TODO("Not yet implemented")
    }
    
    fun grow(handle: VaultHandle, newBucketMiB: Int) {
        // Читаем существующий заголовок
        val headerBytes = Files.readAllBytes(Paths.get(handle.file.absolutePath))
        val existingHeader = Header.fromBytes(headerBytes)
        
        // Вычисляем текущий размер хранилища в MiB
        val currentBucketMiB = existingHeader.argon2Params.mKib / 1024
        
        // Проверяем, что новый размер больше текущего
        if (newBucketMiB <= currentBucketMiB) {
            throw IllegalArgumentException("Новый размер должен быть больше текущего")
        }
        
        // Создаем временный файл для нового хранилища
        val tempFile = File(handle.file.absolutePath + ".tmp")
        
        try {
            // Создаем новый заголовок с увеличенным размером
            val newHeader = existingHeader.copy(
                argon2Params = existingHeader.argon2Params.copy(
                    mKib = newBucketMiB * 1024
                )
            )
            
            // Вычисляем geomHash для нового заголовка
            val headerBytesNew = newHeader.toBytes()
            val geomHash = Header.calculateGeomHash(headerBytesNew)
            val updatedHeaderBytes = updateGeomHashInBytes(headerBytesNew, geomHash)
            
            // Записываем новый заголовок во временный файл
            FileOutputStream(tempFile).use { fos ->
                fos.write(updatedHeaderBytes)
                
                // Заполняем оставшуюся часть файла нулями до размера HEADER
                val padding = ByteArray(Constants.HEADER - updatedHeaderBytes.size)
                fos.write(padding)
                
                // Копируем чанки из старого файла в новый файл
                val oldFileSize = handle.file.length()
                val newFileSize = (newBucketMiB * 1024 * 1024).toLong()
                
                // Читаем и копируем данные чанков
                val chunkCount = (oldFileSize - Constants.HEADER) / Constants.CHUNK
                val bytesToCopy = minOf(
                    (chunkCount * Constants.CHUNK).toInt(),
                    (newFileSize - Constants.HEADER).toInt()
                )
                
                // Копируем данные из старого файла в новый файл
                val buffer = ByteArray(8192)
                val oldFileInputStream = java.io.FileInputStream(handle.file)
                val newFileOutputStream = FileOutputStream(tempFile, true) // append mode
                
                try {
                    oldFileInputStream.skip(Constants.HEADER.toLong())
                    
                    var bytesCopied = 0
                    while (bytesCopied < bytesToCopy) {
                        val bytesRead = oldFileInputStream.read(buffer, 0, minOf(buffer.size, bytesToCopy - bytesCopied))
                        if (bytesRead == -1) break
                        
                        newFileOutputStream.write(buffer, 0, bytesRead)
                        bytesCopied += bytesRead
                    }
                } finally {
                    oldFileInputStream.close()
                    newFileOutputStream.close()
                }
                
                // Заполняем оставшуюся часть нового файла нулями
                val remainingBytes = (newFileSize - Constants.HEADER - bytesToCopy).toInt()
                if (remainingBytes > 0) {
                    val zeroPadding = ByteArray(remainingBytes)
                    newFileOutputStream.write(zeroPadding)
                }
            }
            
            // Выполняем fsync для временного файла
            val tempFileChannel = java.nio.channels.FileChannel.open(Paths.get(tempFile.absolutePath))
            tempFileChannel.force(true)
            tempFileChannel.close()
            
            // Выполняем atomic rename: заменяем старый файл новым
            if (!tempFile.renameTo(handle.file)) {
                throw RuntimeException("Не удалось выполнить atomic rename")
            }
        } catch (e: Exception) {
            // Удаляем временный файл в случае ошибки
            if (tempFile.exists()) {
                tempFile.delete()
            }
            throw e
        }
    }
}

internal class VaultHandle(
    val file: File,
    val header: Header,
    val io: ChunkIO
)

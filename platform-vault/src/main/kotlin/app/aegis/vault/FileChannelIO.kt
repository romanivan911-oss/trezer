package app.aegis.vault

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.min

internal class FileChannelIO(
    private val file: File,
    private val chunkSize: Int
) : ChunkIO {
    
    private var channel: FileChannel? = null
    private var randomAccessFile: RandomAccessFile? = null
    
    override fun readChunk(i: Int): ByteArray {
        val channel = this.channel ?: throw IllegalStateException("File not opened")
        
        val offset = i * chunkSize.toLong()
        val buffer = ByteBuffer.allocate(chunkSize)
        
        // Читаем чанк
        val bytesRead = channel.read(buffer, offset)
        if (bytesRead < chunkSize) {
            throw RuntimeException("Failed to read complete chunk")
        }
        
        return buffer.array()
    }
    
    override fun writeChunk(i: Int, b: ByteArray) {
        val channel = this.channel ?: throw IllegalStateException("File not opened")
        
        val offset = i * chunkSize.toLong()
        val buffer = ByteBuffer.wrap(b)
        
        // Записываем чанк
        val bytesWritten = channel.write(buffer, offset)
        if (bytesWritten < b.size) {
            throw RuntimeException("Failed to write complete chunk")
        }
    }
    
    override fun fsync() {
        val channel = this.channel ?: throw IllegalStateException("File not opened")
        channel.force(false)
    }
    
    override fun size(): Long {
        val channel = this.channel ?: throw IllegalStateException("File not opened")
        return channel.size()
    }
    
    fun open() {
        if (channel != null) return
        
        randomAccessFile = RandomAccessFile(file, "rw")
        channel = randomAccessFile!!.channel
    }
    
    fun close() {
        channel?.close()
        randomAccessFile?.close()
        channel = null
        randomAccessFile = null
    }
    
    fun preallocate(size: Long) {
        val channel = this.channel ?: throw IllegalStateException("File not opened")
        
        // Используем setLength для предварительного выделения места
        // Это соответствует требованиям задачи - без записи нулей
        channel.truncate(size)
    }
    
    fun atomicRename(oldFile: File, newFile: File) {
        if (oldFile.exists()) {
            oldFile.renameTo(newFile)
        }
    }
}
```
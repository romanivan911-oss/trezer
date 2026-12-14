package app.aegis.vault

import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption

class FileChannelIO(path: Path) : ChunkIO, Closeable {
    private val channel: FileChannel = FileChannel.open(
        path,
        StandardOpenOption.CREATE,
        StandardOpenOption.READ,
        StandardOpenOption.WRITE
    )

    override fun readChunk(i: Int): ByteArray {
        val buf = ByteBuffer.allocate(Constants.CHUNK)
        val offset = i.toLong() * Constants.CHUNK
        var total = 0
        while (total < Constants.CHUNK) {
            val n = channel.read(buf, offset + total)
            if (n <= 0) break
            total += n
        }
        return buf.array()
    }

    override fun writeChunk(i: Int, b: ByteArray) {
        val buf = ByteBuffer.wrap(b)
        val offset = i.toLong() * Constants.CHUNK
        var written = 0
        while (buf.hasRemaining()) {
            written += channel.write(buf, offset + written)
        }
    }

    override fun fsync() {
        channel.force(true)
    }

    override fun size(): Long = channel.size()

    override fun close() {
        channel.force(true)
        channel.close()
    }
}

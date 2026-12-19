package app.aegis.vault

import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption

class FileChannelIO(
    private val path: Path,
    private val createIfMissing: Boolean = false
) : ChunkIO, Closeable {
    private var channel: FileChannel? = null

    private fun options(): Set<OpenOption> = if (createIfMissing) {
        setOf(StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)
    } else {
        setOf(StandardOpenOption.READ, StandardOpenOption.WRITE)
    }

    private fun ch(): FileChannel {
        val current = channel
        if (current != null && current.isOpen) return current
        return FileChannel.open(path, options()).also { channel = it }
    }

    override fun readChunk(i: Int): ByteArray {
        val buf = ByteBuffer.allocate(Constants.CHUNK)
        val offset = i.toLong() * Constants.CHUNK
        val c = ch()
        var total = 0
        while (total < Constants.CHUNK) {
            val n = c.read(buf, offset + total)
            if (n <= 0) break
            total += n
        }
        return buf.array()
    }

    override fun writeChunk(i: Int, b: ByteArray) {
        val buf = ByteBuffer.wrap(b)
        val offset = i.toLong() * Constants.CHUNK
        val c = ch()
        while (buf.hasRemaining()) c.write(buf, offset + buf.position())
    }

    override fun fsync() { ch().force(true) }
    override fun size(): Long = try { ch().size() } catch (_: java.nio.file.NoSuchFileException) { 0L }

    override fun close() {
        val current = channel
        channel = null
        if (current != null) { runCatching { current.force(true) }; runCatching { current.close() } }
    }

    fun isUsable(): Boolean = runCatching { ch().isOpen }.getOrDefault(false)

    companion object {
        fun openExisting(path: Path): FileChannelIO? = try { FileChannelIO(path, createIfMissing = false).also { it.isUsable() } } catch (_: java.nio.file.NoSuchFileException) { null }
        fun createNew(path: Path): FileChannelIO = FileChannelIO(path, createIfMissing = true)
    }
}

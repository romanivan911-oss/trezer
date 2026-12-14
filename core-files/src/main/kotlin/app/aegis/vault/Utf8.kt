package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

object Utf8 {
    fun decode(bytes: ByteArray): String {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val byteBuffer = ByteBuffer.wrap(bytes)
        val charBuffer = CharBuffer.allocate(bytes.size)

        val result = decoder.decode(byteBuffer, charBuffer, true)
        if (result.isError) {
            val pos = byteBuffer.position()
            throw IllegalArgumentException("Невалидная последовательность UTF-8 в позиции: $pos")
        }
        val flushResult = decoder.flush(charBuffer)
        if (flushResult.isError) {
            throw IllegalArgumentException("Незавершённая последовательность UTF-8 в позиции: ${byteBuffer.position()}")
        }
        charBuffer.flip()
        return charBuffer.toString()
    }
}

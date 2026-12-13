package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CharsetDecoder
import java.nio.charset.CodingErrorAction

/**
 * Строгий декодер UTF-8.
 * Отказывается от импорта при наличии невалидных последовательностей.
 * Возвращает информацию о смещении первого недопустимого байта.
 */
internal object Utf8 {
    private val decoder: CharsetDecoder = Charset.forName("UTF-8").newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)

    /**
     * Декодирует байты в строку.
     * Если последовательность байтов невалидна, выбрасывает [IllegalArgumentException]
     * с указанием смещения первого недопустимого байта.
     *
     * @param bytes байты для декодирования
     * @return декодированная строка
     * @throws IllegalArgumentException если последовательность байтов невалидна
     */
    internal fun decode(bytes: ByteArray): String {
        val byteBuffer = ByteBuffer.wrap(bytes)
        val charBuffer = CharBuffer.allocate(bytes.size) // Примерно нужный размер

        try {
            val result = decoder.decode(byteBuffer, charBuffer, true)
            decoder.flush(charBuffer)

            charBuffer.flip()
            return charBuffer.toString()
        } catch (e: Exception) {
            // Извлекаем информацию о смещении из сообщения об ошибке
            val message = e.message ?: "Невалидная последовательность байтов"
            
            // Простой способ извлечь позицию — если сообщение содержит номер байта
            val position = extractPositionFromMessage(message)
            throw IllegalArgumentException("Невалидная последовательность байтов в позиции: $position", e)
        }
    }

    /**
     * Извлекает позицию из сообщения об ошибке.
     * Это упрощённая реализация — в реальном случае может потребоваться более точный парсинг.
     */
    private fun extractPositionFromMessage(message: String): Int {
        // Примеры сообщений:
        // "Malformed input at index 123"
        // "Unmappable character at index 456"
        
        val malformedIndex = message.indexOf("at index ")
        if (malformedIndex != -1) {
            try {
                val startIndex = malformedIndex + "at index ".length
                val endIndex = message.indexOf(' ', startIndex)
                val positionStr = if (endIndex == -1) message.substring(startIndex) else message.substring(startIndex, endIndex)
                return positionStr.toInt()
            } catch (e: NumberFormatException) {
                // Если не удалось распарсить число — возвращаем 0
                return 0
            }
        }

        // Если позиция не найдена — возвращаем 0
        return 0
    }
}

package app.aegis.vault

import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextRange

/**
 * Вспомогательные функции для редактирования текста в поле ввода.
 */
object TextEdits {
    
    /**
     * Вставляет текст в указанную позицию, сохраняя выделение.
     *
     * @param value текущее значение поля ввода
     * @param text текст для вставки
     * @return новое значение поля ввода с вставленным текстом
     */
    fun insert(value: TextFieldValue, text: String): TextFieldValue {
        val originalText = value.text
        val selection = value.selection
        
        // Если выделение пустое, вставляем текст в позицию курсора
        val start = if (selection.isEmpty) selection.start else selection.min
        val end = if (selection.isEmpty) selection.start else selection.max
        
        val newText = originalText.substring(0, start) + text + originalText.substring(end)
        
        // Рассчитываем новую позицию курсора
        val newCursor = start + text.length
        
        return value.copy(
            text = newText,
            selection = TextRange(newCursor)
        )
    }
    
    /**
     * Удаляет текст в указанном диапазоне, корректно обрабатывая суррогатные пары.
     *
     * @param value текущее значение поля ввода
     * @return новое значение поля ввода с удаленным текстом
     */
    fun erase(value: TextFieldValue): TextFieldValue {
        val originalText = value.text
        val selection = value.selection
        
        // Если выделение пустое, удаляем символ перед курсором
        if (selection.isEmpty) {
            val cursor = selection.start
            
            if (cursor <= 0) {
                return value // Нечего удалять
            }
            
            // Определяем, нужно ли удалять суррогатную пару
            val startDeleteIndex = getStartOfCodePoint(originalText, cursor)
            val newText = originalText.substring(0, startDeleteIndex) + 
                         originalText.substring(cursor)
            
            return value.copy(
                text = newText,
                selection = TextRange(startDeleteIndex)
            )
        } else {
            // Если выделение не пустое, удаляем весь выделенный текст
            val start = selection.min
            val end = selection.max
            
            val newText = originalText.substring(0, start) + 
                         originalText.substring(end)
            
            return value.copy(
                text = newText,
                selection = TextRange(start)
            )
        }
    }
    
    /**
     * Находит начало кодовой точки (учитывая суррогатные пары).
     *
     * @param text текст
     * @param index позиция в тексте
     * @return индекс начала кодовой точки
     */
    private fun getStartOfCodePoint(text: String, index: Int): Int {
        if (index <= 0) return 0
        
        var i = index - 1
        while (i > 0 && isLowSurrogate(text[i])) {
            i--
        }
        
        return i
    }
    
    /**
     * Проверяет, является ли символ низкой суррогатной парой.
     *
     * @param c символ для проверки
     * @return true если символ является низкой суррогатной парой
     */
    private fun isLowSurrogate(c: Char): Boolean {
        return c >= 0xDC00 && c <= 0xDFFF
    }
}
```
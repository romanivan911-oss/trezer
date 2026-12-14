package app.aegis.vault

/**
 * Простой стеммер для русского языка.
 * Отсекает падежные окончания без использования словаря.
 */
internal object RuStemmer {
    
    /**
     * Стемминг слова - удаление падежных окончаний
     *
     * @param word слово для стемминга
     * @return основа слова
     */
    fun stem(word: String): String {
        if (word.isEmpty()) return word
        
        val lowerWord = word.lowercase()
        
        // Удаление падежных окончаний
        var result = removeCaseEndings(lowerWord)
        
        // Удаление других окончаний (например, для глаголов)
        result = removeOtherEndings(result)
        
        return result
    }
    
    /**
     * Удаление падежных окончаний
     */
    private fun removeCaseEndings(word: String): String {
        // Проверяем на окончания в порядке убывания длины для корректной обработки
        val endings = listOf(
            "ов", "ев", "ин", "ын", "ан", "ян", "ен", "он", "ун", "ун",
            "а", "я", "е", "о", "у", "и", "ы", "й", "ь"
        )
        
        var result = word
        
        // Проверяем окончания с конца строки
        for (ending in endings) {
            if (result.endsWith(ending)) {
                result = result.substring(0, result.length - ending.length)
                break
            }
        }
        
        return result
    }
    
    /**
     * Удаление других окончаний (например, для глаголов)
     */
    private fun removeOtherEndings(word: String): String {
        // Список окончаний для удаления
        val endings = listOf(
            "ть", "ти", "ла", "ли", "ло", "лы", "ть", "т", "л"
        )
        
        var result = word
        
        for (ending in endings) {
            if (result.endsWith(ending)) {
                result = result.substring(0, result.length - ending.length)
                break
            }
        }
        
        return result
    }
}

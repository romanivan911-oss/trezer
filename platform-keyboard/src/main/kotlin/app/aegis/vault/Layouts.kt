package app.aegis.vault

object Layouts {
    val ruRows: List<List<Char>> = listOf(
        listOf('й', 'ц', 'у', 'к', 'е', 'н', 'г', 'ш', 'щ', 'з', 'х', 'ъ'),
        listOf('ф', 'ы', 'в', 'а', 'п', 'р', 'о', 'л', 'д', 'ж', 'э'),
        listOf('я', 'ч', 'с', 'м', 'и', 'т', 'ь', 'б', 'ю', 'ё')
    )
    val digitRows: List<List<Char>> = listOf(
        listOf('1', '2', '3', '4', '5', '6', '7', '8', '9', '0'),
        listOf('-', '/', ':', ';', '(', ')', '₽', '&', '@', '"'),
        listOf('.', ',', '?', '!', '\'')
    )
    val symbolRows: List<List<Char>> = listOf(
        listOf('[', ']', '{', '}', '#', '%', '^', '*', '+', '='),
        listOf('_', '\\', '|', '~', '<', '>', '€', '£', '¥', '•'),
        listOf('.', ',', '?', '!', '\'')
    )
    val longPressMap: Map<Char, Char> = mapOf('е' to 'ё', 'ь' to 'ъ', 'Е' to 'Ё', 'Ь' to 'Ъ')

    fun rowsForLayer(layer: KeyboardLayer, uppercase: Boolean = false): List<List<Char>> {
        val base = when (layer) {
            KeyboardLayer.LETTERS_RU -> ruRows
            KeyboardLayer.DIGITS -> digitRows
            KeyboardLayer.SYMBOLS -> symbolRows
        }
        return if (!uppercase || layer != KeyboardLayer.LETTERS_RU) base else base.map { r -> r.map { it.uppercaseChar() } }
    }

    fun shuffledDigits(rng: RandomSource): List<Char> {
        val digits = mutableListOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9')
        val rnd = rng.bytes(digits.size)
        for (i in digits.size - 1 downTo 1) {
            val j = (rnd[i].toInt() and 0xFF) % (i + 1)
            val tmp = digits[i]; digits[i] = digits[j]; digits[j] = tmp
        }
        rnd.fill(0)
        return digits
    }
}

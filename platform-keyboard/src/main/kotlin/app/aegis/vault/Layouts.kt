package app.aegis.vault

object Layouts {
    val ruRows: List<List<Char>> = listOf(
        listOf('й', 'ц', 'у', 'к', 'е', 'н', 'г', 'ш', 'щ', 'з', 'х', 'ъ'),
        listOf('ф', 'ы', 'в', 'а', 'п', 'р', 'о', 'л', 'д', 'ж', 'э'),
        listOf('я', 'ч', 'с', 'м', 'и', 'т', 'ь', 'б', 'ю')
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

    fun rowsForMode(mode: PhraseInputMode, rng: RandomSource? = null, uppercase: Boolean = false): List<List<Char>> {
        return if (!uppercase) ruRows else ruRows.map { r -> r.map { it.uppercaseChar() } }
    }
}

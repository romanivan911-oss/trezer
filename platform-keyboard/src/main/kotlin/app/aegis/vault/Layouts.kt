package app.aegis.vault

object Layouts {
    val ruRows: List<List<Char>> = listOf(
        listOf('й', 'ц', 'у', 'к', 'е', 'н', 'г', 'ш', 'щ', 'з', 'х', 'ъ'),
        listOf('ф', 'ы', 'в', 'а', 'п', 'р', 'о', 'л', 'д', 'ж', 'э'),
        listOf('я', 'ч', 'с', 'м', 'и', 'т', 'ь', 'б', 'ю', 'ё')
    )

    val enRows: List<List<Char>> = listOf(
        listOf('q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p'),
        listOf('a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l'),
        listOf('z', 'x', 'c', 'v', 'b', 'n', 'm')
    )

    fun shuffledDigits(rng: RandomSource): List<Char> {
        val digits = mutableListOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9')
        val rnd = rng.bytes(digits.size)
        for (i in digits.size - 1 downTo 1) {
            val j = (rnd[i].toInt() and 0xFF) % (i + 1)
            val tmp = digits[i]
            digits[i] = digits[j]
            digits[j] = tmp
        }
        rnd.fill(0)
        return digits
    }
}

package app.aegis.vault

/**
 * Клавиша клавиатуры
 */
sealed class Key {
    data class CharKey(val char: Char, val longPress: Char? = null) : Key()
    data object Shift : Key()
    data object Backspace : Key()
    data object Enter : Key()
    data object Space : Key()
    data object Mic : Key()
    data object Layer : Key()
    data object Tab : Key()
}
```
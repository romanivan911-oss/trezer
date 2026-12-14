package app.aegis.vault

sealed interface Key {
    data class CharKey(val ch: Char) : Key
    object Backspace : Key
    object Space : Key
    object Shift : Key
    object Submit : Key
}

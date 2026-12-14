package app.aegis.vault

enum class KeyboardLayer { LETTERS_RU, DIGITS, SYMBOLS }

sealed interface Key {
    data class CharKey(val ch: Char) : Key
    object Backspace : Key
    object Space : Key
    object Shift : Key
    object Submit : Key
    data class SwitchLayer(val layer: KeyboardLayer) : Key
    data class SelectSuggestion(val word: String) : Key
}

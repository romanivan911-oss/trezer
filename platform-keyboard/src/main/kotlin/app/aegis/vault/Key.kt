package app.aegis.vault

sealed interface Key {
    data object Ch : Key
    data object Alt : Key
    data object Shift : Key
    data object Backspace : Key
    data object Enter : Key
    data object Space : Key
    data object Mic : Key
    data object Layer : Key
    data object Tab : Key
}

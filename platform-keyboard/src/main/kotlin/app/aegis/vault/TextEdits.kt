package app.aegis.vault

class SecureKeyBuffer(capacity: Int = 256) {
    private val buf = CharArray(capacity)
    private var len = 0
    val length: Int get() = len

    fun currentWordPrefix(): CharArray {
        if (len == 0) return CharArray(0)
        var start = len
        while (start > 0 && buf[start - 1] != ' ') start--
        return buf.copyOfRange(start, len)
    }

    fun onKey(key: Key): Boolean {
        when (key) {
            is Key.CharKey -> if (len < buf.size) buf[len++] = key.ch
            is Key.Space -> if (len < buf.size) buf[len++] = ' '
            is Key.Backspace -> if (len > 0) { len--; buf[len] = '\u0000' }
            is Key.SelectSuggestion -> {
                while (len > 0 && buf[len - 1] != ' ') { len--; buf[len] = '\u0000' }
                for (ch in key.word) if (len < buf.size) buf[len++] = ch
                if (len < buf.size) buf[len++] = ' '
            }
            is Key.Shift, is Key.SwitchLayer -> Unit
            is Key.Submit -> return true
        }
        return false
    }

    fun copyToCharArray(): CharArray = buf.copyOf(len)
    fun wipe() { buf.fill('\u0000'); len = 0 }
}

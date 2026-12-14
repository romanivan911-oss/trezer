package app.aegis.vault

class SecureKeyBuffer(capacity: Int = 256) {
    private val buf = CharArray(capacity)
    private var len = 0

    val length: Int get() = len

    fun onKey(key: Key): Boolean {
        when (key) {
            is Key.CharKey -> if (len < buf.size) buf[len++] = key.ch
            is Key.Space -> if (len < buf.size) buf[len++] = ' '
            is Key.Backspace -> if (len > 0) {
                len--
                buf[len] = '\u0000'
            }
            is Key.Shift -> Unit
            is Key.Submit -> return true
        }
        return false
    }

    fun copyToCharArray(): CharArray = buf.copyOf(len)

    fun wipe() {
        buf.fill('\u0000')
        len = 0
    }
}

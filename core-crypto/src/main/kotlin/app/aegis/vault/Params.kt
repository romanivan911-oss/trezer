package app.aegis.vault

data class Argon2Params(val mKib: Int, val t: Int, val p: Int) {
    init {
        if (mKib < 65536) {
            throw IllegalArgumentException("mKib must be at least 65536")
        }
        if (t < 3) {
            throw IllegalArgumentException("t must be at least 3")
        }
        if (p < 1) {
            throw IllegalArgumentException("p must be at least 1")
        }
    }
}

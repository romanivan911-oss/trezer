package app.aegis.vault

data class Argon2Params(val mKib: Int, val t: Int, val p: Int) {
    init {
        if (mKib !in 65536..1_048_576) {
            throw IllegalArgumentException("mKib must be in 65536..1048576")
        }
        if (t !in 3..20) {
            throw IllegalArgumentException("t must be in 3..20")
        }
        if (p !in 1..8) {
            throw IllegalArgumentException("p must be in 1..8")
        }
    }
}

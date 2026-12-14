package app.aegis.vault

interface Argon2 {
    fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray
}

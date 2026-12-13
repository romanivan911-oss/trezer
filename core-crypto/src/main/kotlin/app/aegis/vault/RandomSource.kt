package app.aegis.vault

interface RandomSource {
    fun bytes(n: Int): ByteArray
}

class Csprng : RandomSource {
    private val secureRandom = java.security.SecureRandom()

    override fun bytes(n: Int): ByteArray {
        val array = ByteArray(n)
        secureRandom.nextBytes(array)
        return array
    }
}

class FixedRandom(private val seed: Long) : RandomSource {
    private val random = java.util.Random(seed)

    override fun bytes(n: Int): ByteArray {
        val array = ByteArray(n)
        random.nextBytes(array)
        return array
    }
}

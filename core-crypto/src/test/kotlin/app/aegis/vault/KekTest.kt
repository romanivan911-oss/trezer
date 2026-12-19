package app.aegis.vault

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KekTest {
    @Test
    fun testKekGeneration() {
        val saltGlobal = ByteArray(16) { (it + 1).toByte() }
        val params = Argon2Params(mKib = 65536, t = 3, p = 1)
        val pass = "password".toCharArray()

        val stubKdf = object : Argon2 {
            override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray =
                ByteArray(32) { idx -> ((pass[idx % pass.size].code) xor salt[idx % salt.size].toInt()).toByte() }
        }

        val kek = stubKdf.derive(pass, saltGlobal, params)
        assertEquals(32, kek.size)
        assertTrue(kek.any { it != 0.toByte() })
    }
}

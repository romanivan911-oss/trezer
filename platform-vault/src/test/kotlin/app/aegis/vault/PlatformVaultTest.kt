package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.file.Files

class PlatformVaultTest {
    @Test
    fun realXChaCha20AndArgon2idRoundTrip() {
        val aead = XChaCha20Poly1305()
        val kdf = Argon2id()
        val rng = Csprng()

        val pass = "correct horse battery staple".toCharArray()
        val salt = rng.bytes(32)
        val nonce = rng.bytes(24)
        val aad = "vault-kek-v1".toByteArray()
        val plain = "secret payload".toByteArray()

        val key = kdf.derive(pass, salt, Argon2Params(65536, 3, 1))
        val cipher = aead.seal(key, nonce, plain, aad)
        assertTrue(aead.verify(key, nonce, cipher, aad))
        assertArrayEquals(plain, aead.openOrNull(key, nonce, cipher, aad))

        val tampered = cipher.copyOf()
        tampered[0] = (tampered[0].toInt() xor 0x01).toByte()
        assertFalse(aead.verify(key, nonce, tampered, aad))
        assertNull(aead.openOrNull(key, nonce, tampered, aad))
    }

    @Test
    fun fileChannelIoRoundTripAndFsync() {
        val tempFile = Files.createTempFile("aegis_disk", ".vault")
        try {
            FileChannelIO(tempFile).use { io ->
                val data = ByteArray(Constants.CHUNK) { (it % 251).toByte() }
                io.writeChunk(0, data)
                io.fsync()
                assertEquals(Constants.CHUNK.toLong(), io.size())
                assertArrayEquals(data, io.readChunk(0))
            }
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }
}

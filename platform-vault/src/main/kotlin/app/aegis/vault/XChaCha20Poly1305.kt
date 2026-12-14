package app.aegis.vault

import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.KeyParameter
import java.nio.ByteBuffer
import java.nio.ByteOrder

class XChaCha20Poly1305 : Aead {
    override fun seal(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        require(key.size == 32) { "Key must be 32 bytes" }
        require(nonce.size == 24) { "XChaCha20 nonce must be 24 bytes" }
        val subKey = hChaCha20(key, nonce.copyOfRange(0, 16))
        val chachaNonce = ByteArray(12)
        System.arraycopy(nonce, 16, chachaNonce, 4, 8)
        try {
            val cipher = ChaCha20Poly1305()
            cipher.init(true, AEADParameters(KeyParameter(subKey), 128, chachaNonce, aad))
            val out = ByteArray(cipher.getOutputSize(plain.size))
            val len = cipher.processBytes(plain, 0, plain.size, out, 0)
            cipher.doFinal(out, len)
            return out
        } finally {
            subKey.fill(0)
        }
    }

    override fun verify(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): Boolean {
        val opened = openOrNull(key, nonce, cipher, aad) ?: return false
        opened.fill(0)
        return true
    }

    override fun openOrNull(key: ByteArray, nonce: ByteArray, cipher: ByteArray, aad: ByteArray): ByteArray? {
        if (key.size != 32 || nonce.size != 24 || cipher.size < 16) return null
        val subKey = hChaCha20(key, nonce.copyOfRange(0, 16))
        val chachaNonce = ByteArray(12)
        System.arraycopy(nonce, 16, chachaNonce, 4, 8)
        return try {
            val aead = ChaCha20Poly1305()
            aead.init(false, AEADParameters(KeyParameter(subKey), 128, chachaNonce, aad))
            val out = ByteArray(aead.getOutputSize(cipher.size))
            val len = aead.processBytes(cipher, 0, cipher.size, out, 0)
            val finalLen = aead.doFinal(out, len)
            if (len + finalLen == out.size) out else out.copyOf(len + finalLen)
        } catch (_: Exception) {
            null
        } finally {
            subKey.fill(0)
        }
    }

    private fun hChaCha20(key: ByteArray, nonce16: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = 0x61707865
        state[1] = 0x3320646e
        state[2] = 0x79622d32
        state[3] = 0x6b206574
        val kb = ByteBuffer.wrap(key).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 8) state[4 + i] = kb.int
        val nb = ByteBuffer.wrap(nonce16).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 4) state[12 + i] = nb.int

        repeat(10) {
            quarterRound(state, 0, 4, 8, 12)
            quarterRound(state, 1, 5, 9, 13)
            quarterRound(state, 2, 6, 10, 14)
            quarterRound(state, 3, 7, 11, 15)
            quarterRound(state, 0, 5, 10, 15)
            quarterRound(state, 1, 6, 11, 12)
            quarterRound(state, 2, 7, 8, 13)
            quarterRound(state, 3, 4, 9, 14)
        }

        val out = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 4) out.putInt(state[i])
        for (i in 12 until 16) out.putInt(state[i])
        state.fill(0)
        return out.array()
    }

    private fun quarterRound(s: IntArray, a: Int, b: Int, c: Int, d: Int) {
        s[a] += s[b]; s[d] = Integer.rotateLeft(s[d] xor s[a], 16)
        s[c] += s[d]; s[b] = Integer.rotateLeft(s[b] xor s[c], 12)
        s[a] += s[b]; s[d] = Integer.rotateLeft(s[d] xor s[a], 8)
        s[c] += s[d]; s[b] = Integer.rotateLeft(s[b] xor s[c], 7)
    }
}

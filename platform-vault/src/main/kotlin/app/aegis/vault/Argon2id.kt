package app.aegis.vault

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets

class Argon2id : Argon2 {
    override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
        val byteBuffer = StandardCharsets.UTF_8.encode(CharBuffer.wrap(pass))
        val passBytes = ByteArray(byteBuffer.remaining())
        byteBuffer.get(passBytes)
        if (byteBuffer.hasArray()) {
            byteBuffer.array().fill(0)
        }
        try {
            val builder = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(salt)
                .withMemoryAsKB(params.mKib)
                .withIterations(params.t)
                .withParallelism(params.p)
            val gen = Argon2BytesGenerator()
            gen.init(builder.build())
            val out = ByteArray(32)
            gen.generateBytes(passBytes, out)
            return out
        } finally {
            passBytes.fill(0)
        }
    }
}

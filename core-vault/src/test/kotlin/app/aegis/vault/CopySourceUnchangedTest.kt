package app.aegis.vault

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.File

class CopySourceUnchangedTest {
    @Test
    fun `step 23_21 source file remains byte-for-byte identical after copy`() {
        val tempFile = File.createTempFile("aegis_src_unchanged_", ".bin")
        try {
            val payload = FixedRandom(9876L).bytes(512 * 1024)
            tempFile.writeBytes(payload)
            val before = tempFile.readBytes()

            val out = ByteArrayOutputStream()
            VaultCopier.copy(tempFile, out)

            val after = tempFile.readBytes()
            assertArrayEquals(before, after)
            assertArrayEquals(before, out.toByteArray())
        } finally {
            tempFile.delete()
        }
    }
}

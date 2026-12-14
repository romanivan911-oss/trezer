package app.aegis.vault.nav

import app.aegis.vault.Constants
import app.aegis.vault.FixedRandom
import app.aegis.vault.Vault
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

class StartRouteTest {
    @Test
    fun `returns Onboarding when vault file is missing or too short`() {
        val missing = File(System.getProperty("java.io.tmpdir"), "non_existent_aegis_${System.nanoTime()}.bin")
        assertEquals(StartRoute.Onboarding, StartRouteResolver.resolve(missing))

        val shortFile = File.createTempFile("aegis_short", ".bin").apply { deleteOnExit() }
        shortFile.writeBytes(ByteArray(Constants.HEADER - 1))
        assertEquals(StartRoute.Onboarding, StartRouteResolver.resolve(shortFile))
    }

    @Test
    fun `returns Unlock when vault header is valid and Onboarding when CRC is broken`() {
        val vaultFile = File.createTempFile("aegis_valid", ".bin").apply { deleteOnExit() }
        Vault.create(vaultFile, "unused".toByteArray(), FixedRandom(1L))
        assertEquals(StartRoute.Unlock, StartRouteResolver.resolve(vaultFile))

        val bytes = vaultFile.readBytes()
        bytes[12] = (bytes[12].toInt() xor 0xFF).toByte()
        vaultFile.writeBytes(bytes)
        assertEquals(StartRoute.Onboarding, StartRouteResolver.resolve(vaultFile))
    }
}

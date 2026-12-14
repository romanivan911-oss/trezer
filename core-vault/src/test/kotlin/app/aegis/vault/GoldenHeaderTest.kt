package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class GoldenHeaderTest {
    @Test
    fun headerLayoutAndGeomHashAreFrozen() {
        val baseHeader = Header(
            magic = Constants.MAGIC.toByteArray(Charsets.UTF_8),
            version = Constants.VERSION,
            geomHash = ByteArray(32) { 0 },
            salt = ByteArray(16) { (it + 1).toByte() },
            argon2Params = Argon2Params(65536, 3, 1),
            encryptedKey = ByteArray(32) { (it + 0x10).toByte() }
        )

        val headerBytes = baseHeader.toBytes()
        assertEquals(Constants.HEADER, headerBytes.size)
        assertEquals("AEGS", String(headerBytes.copyOfRange(0, 4), Charsets.UTF_8))

        val parsed = Header.fromBytes(headerBytes)
        assertEquals(Constants.VERSION, parsed.version)
        assertArrayEquals(baseHeader.salt, parsed.salt)

        // Заморозка стабильности сериализации
        assertArrayEquals(headerBytes, parsed.toBytes())

        // geomHash имеет фиксированную длину 32 байта (SHA-256) и не меняется при правке слотов
        val geomHash = Header.calculateGeomHash(headerBytes)
        assertEquals(32, geomHash.size)

        val changedSlotBytes = baseHeader.copy(encryptedKey = ByteArray(32) { 0x7F }).toBytes()
        assertArrayEquals(geomHash, Header.calculateGeomHash(changedSlotBytes))
    }
}

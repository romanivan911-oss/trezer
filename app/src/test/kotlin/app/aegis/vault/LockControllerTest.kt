package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.Closeable

class LockControllerTest {
    private class DummyChunkIO : ChunkIO {
        override fun readChunk(i: Int): ByteArray = ByteArray(Constants.CHUNK)
        override fun writeChunk(i: Int, b: ByteArray) {}
        override fun fsync() {}
        override fun size(): Long = 4L * Constants.CHUNK
    }

    private fun createDummySession(dek: ByteArray): VaultSession = VaultSession(
        io = DummyChunkIO(),
        hb = ByteArray(Constants.HEADER),
        geomHash = ByteArray(32),
        baseNonce = ByteArray(24) { 0x11 },
        dek = dek,
        aead = AesGcm(),
        random = FixedRandom(1L),
        allocator = Allocator(4L * Constants.CHUNK),
        currentIndex = VaultIndex(emptyList(), emptySet()),
        currentIndexChunks = listOf(1, 2),
        seq = 1L,
        activeSbIsA = true
    )

    @Test
    fun `idle 15s locks screen UI without wiping DEK while 5min TTL wipes DEK`() {
        val killedPids = mutableListOf<Int>()
        var searchCleared = 0
        var shmClosed = 0
        var ioClosed = 0

        val controller = LockController(
            myPid = 1000,
            processKiller = { pid -> killedPids.add(pid) },
            onClearSearchIndex = { searchCleared++ },
            onCloseSharedMemory = { shmClosed++ }
        )
        controller.registerLlmProcess(2000)

        val dek = ByteArray(32) { 0x7A }
        val session = createDummySession(dek)
        controller.onSessionOpened(session, Closeable { ioClosed++ }, nowMs = 1_000L)
        assertEquals(LockState.Unlocked, controller.currentState())

        // 15 секунд бездействия -> ScreenLocked, но DEK не затёрт и сессия жива
        controller.onTick(nowMs = 16_000L)
        assertEquals(LockState.ScreenLocked, controller.currentState())
        assertNotNull(controller.activeSession())
        assertTrue(dek.any { it != 0.toByte() })

        // Разблокировка экрана возвращает Unlocked
        controller.onScreenPinVerified(nowMs = 17_000L)
        assertEquals(LockState.Unlocked, controller.currentState())

        // Истечение TTL 5 минут (300_000 мс) -> полная криптоблокировка с затиранием DEK и убийством :llm
        controller.onTick(nowMs = 301_000L)
        assertEquals(LockState.CryptoLocked, controller.currentState())
        assertNull(controller.activeSession())
        assertTrue(dek.all { it == 0.toByte() })
        assertEquals(1, searchCleared)
        assertEquals(1, shmClosed)
        assertEquals(1, ioClosed)
        assertEquals(listOf(2000), killedPids)
    }

    @Test
    fun `onBackground wipes DEK and never kills own process pid`() {
        val killedPids = mutableListOf<Int>()
        val controller = LockController(
            myPid = 1000,
            processKiller = { pid -> killedPids.add(pid) }
        )
        // Защита от случайного убийства собственного процесса (шаг 167)
        controller.registerLlmProcess(1000)

        val dek = ByteArray(32) { 0x55 }
        controller.onSessionOpened(createDummySession(dek), null, nowMs = 100L)
        controller.onBackground()

        assertEquals(LockState.CryptoLocked, controller.currentState())
        assertTrue(dek.all { it == 0.toByte() })
        assertTrue(killedPids.isEmpty())
    }
}

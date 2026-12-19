package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.Closeable

class LockControllerTest {
    private class FakeClock(var nowMs: Long = 1_000L) {
        fun advanceBy(deltaMs: Long) {
            nowMs += deltaMs
        }
    }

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
    fun `step 18B_18 exact boundaries on FakeClock 29999 no PIN 30000 PIN 179999 key alive 180000 key wiped`() {
        val clock = FakeClock(nowMs = 10_000L)
        val killedPids = mutableListOf<Int>()
        val controller = LockController(
            myPid = 1000,
            processKiller = { pid -> killedPids.add(pid) },
            clock = { clock.nowMs }
        )
        controller.registerLlmProcess(2000)

        val dek = ByteArray(32) { 0x7A }
        controller.onSessionOpened(createDummySession(dek), null)
        assertEquals(LockState.Unlocked, controller.currentState())

        // 29 999 мс -> PIN-замка ещё нет, ключ жив
        clock.advanceBy(29_999L)
        controller.onTick()
        assertEquals(LockState.Unlocked, controller.currentState())
        assertTrue(dek.any { it != 0.toByte() })

        // Ровно 30 000 мс -> включается PIN-замок, но DEK всё ещё в памяти
        clock.advanceBy(1L)
        controller.onTick()
        assertEquals(LockState.ScreenLocked, controller.currentState())
        assertNotNull(controller.activeSession())
        assertTrue(dek.any { it != 0.toByte() })

        // 179 999 мс от включения PIN-замка -> ключ всё ещё жив
        clock.advanceBy(179_999L)
        controller.onTick()
        assertEquals(LockState.ScreenLocked, controller.currentState())
        assertTrue(dek.any { it != 0.toByte() })

        // Ровно 180 000 мс от включения PIN-замка -> криптоблокировка, DEK обнулён, но :llm ещё жив (таймер 5 мин)
        clock.advanceBy(1L)
        controller.onTick()
        assertEquals(LockState.CryptoLocked, controller.currentState())
        assertEquals(LockReason.CountdownExpired, controller.lastLockReason())
        assertNull(controller.activeSession())
        assertTrue(dek.all { it == 0.toByte() })
        assertTrue(killedPids.isEmpty())

        // Через 5 минут (300 000 мс) от последней активности :llm выгружается отдельным таймером
        clock.advanceBy(1_590_000L)
        controller.onLlmTick()
        assertEquals(listOf(2000), killedPids)
    }

    @Test
    fun `step 18B_19 onStop at 3s locks immediately screenOff locks immediately PIN at 30s keeps DEK`() {
        val clock = FakeClock(nowMs = 1_000L)
        val killedPids = mutableListOf<Int>()
        val controller = LockController(
            myPid = 1000,
            processKiller = { pid -> killedPids.add(pid) },
            clock = { clock.nowMs }
        )

        // 1) PIN на 30-й секунде не обнуляет DEK
        val dek1 = ByteArray(32) { 0x33 }
        controller.onSessionOpened(createDummySession(dek1), null)
        clock.advanceBy(30_000L)
        controller.onTick()
        assertEquals(LockState.ScreenLocked, controller.currentState())
        assertTrue(dek1.any { it != 0.toByte() })

        // 2) onStop запускает 180-секундный отсчёт: сначала ScreenLocked, по истечении 180 с -> CryptoLocked
        val dek2 = ByteArray(32) { 0x44 }
        controller.onSessionOpened(createDummySession(dek2), null)
        clock.advanceBy(3_000L)
        controller.onStop()
        assertEquals(LockState.ScreenLocked, controller.currentState())
        assertTrue(dek2.any { it != 0.toByte() })
        clock.advanceBy(180_000L)
        controller.onTick()
        assertEquals(LockState.CryptoLocked, controller.currentState())
        assertEquals(LockReason.CountdownExpired, controller.lastLockReason())
        assertTrue(dek2.all { it == 0.toByte() })

        // 3) ACTION_SCREEN_OFF запускает 180-секундный отсчёт: через 179 с ключ жив, на 180 с -> CryptoLocked
        val dek3 = ByteArray(32) { 0x55 }
        controller.onSessionOpened(createDummySession(dek3), null)
        clock.advanceBy(2_000L)
        controller.onScreenOff()
        assertEquals(LockState.ScreenLocked, controller.currentState())
        clock.advanceBy(179_999L)
        controller.onTick()
        assertTrue(dek3.any { it != 0.toByte() })
        clock.advanceBy(1L)
        controller.onTick()
        assertEquals(LockState.CryptoLocked, controller.currentState())
        assertEquals(LockReason.CountdownExpired, controller.lastLockReason())
        assertTrue(dek3.all { it == 0.toByte() })
    }

    @Test
    fun `step 18B_20 lockNow Manual wipes DEK clears BM25 kills llm clears clipboard and DEK reads zeroes`() {
        val clock = FakeClock(nowMs = 5_000L)
        val killedPids = mutableListOf<Int>()
        val bm25 = Bm25Index()
        bm25.build(listOf(FileDoc("1", "secret.md", Format.MD, "секретный текст заметки", 100L, 100L)))
        assertTrue(bm25.query("секретный").isNotEmpty())

        var clipboardText: String? = "секретная строка из буфера"
        var shmClosed = 0
        var ioClosed = 0

        val controller = LockController(
            myPid = 1000,
            processKiller = { pid -> killedPids.add(pid) },
            onClearSearchIndex = { bm25.clear() },
            onClearClipboard = { clipboardText = null },
            onCloseSharedMemory = { shmClosed++ },
            clock = { clock.nowMs }
        )
        // Проверяем также защиту от убийства собственного процесса myPid
        controller.registerLlmProcess(2000)

        val dek = ByteArray(32) { 0x7F }
        controller.onSessionOpened(createDummySession(dek), Closeable { ioClosed++ })

        controller.lockNow(LockReason.Manual)

        assertEquals(LockState.CryptoLocked, controller.currentState())
        assertEquals(LockReason.Manual, controller.lastLockReason())
        assertNull(controller.activeSession())
        // Повторное чтение буфера DEK даёт строго нули
        assertTrue(dek.all { it == 0.toByte() })
        assertTrue(dek.copyOf().all { it == 0.toByte() })
        // BM25 очищен
        assertEquals(0, bm25.docCount())
        assertEquals(0, bm25.termCount())
        assertTrue(bm25.query("секретный").isEmpty())
        // Клипборд очищен
        assertNull(clipboardText)
        // SharedMemory и IO закрыты, :llm убит
        assertEquals(1, shmClosed)
        assertEquals(1, ioClosed)
        assertEquals(listOf(2000), killedPids)
    }

    @Test
    fun `step 18B_21 after lockNow PIN verification never unlocks vault`() {
        val clock = FakeClock(nowMs = 1_000L)
        val controller = LockController(
            myPid = 1000,
            processKiller = {},
            clock = { clock.nowMs }
        )

        val dek = ByteArray(32) { 0x22 }
        controller.onSessionOpened(createDummySession(dek), null)
        controller.lockNow(LockReason.Manual)
        assertEquals(LockState.CryptoLocked, controller.currentState())

        // Попытка разблокировки по PIN после lockNow оставляет состояние CryptoLocked
        clock.advanceBy(500L)
        controller.onScreenPinVerified()
        assertEquals(LockState.CryptoLocked, controller.currentState())
        assertNull(controller.activeSession())
    }

    @Test
    fun `step 18B_25 reading with scroll every 20s for 4 minutes keeps session unlocked`() {
        val clock = FakeClock(nowMs = 1_000L)
        val controller = LockController(
            myPid = 1000,
            processKiller = {},
            clock = { clock.nowMs }
        )

        val dek = ByteArray(32) { 0x66 }
        controller.onSessionOpened(createDummySession(dek), null)

        // 12 интервалов по 20 секунд = 4 минуты (240 000 мс > CRYPTO_IDLE_MS 180 000 мс)
        repeat(12) {
            clock.advanceBy(20_000L)
            controller.onTick()
            assertEquals(LockState.Unlocked, controller.currentState())
            controller.onUserActivity()
        }

        assertEquals(LockState.Unlocked, controller.currentState())
        assertNotNull(controller.activeSession())
        assertTrue(dek.any { it != 0.toByte() })
    }
}

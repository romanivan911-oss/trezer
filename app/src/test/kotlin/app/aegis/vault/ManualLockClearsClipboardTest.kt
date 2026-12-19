package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ManualLockClearsClipboardTest {
    private class DummyChunkIO : ChunkIO {
        override fun readChunk(i: Int): ByteArray = ByteArray(Constants.CHUNK)
        override fun writeChunk(i: Int, b: ByteArray) {}
        override fun fsync() {}
        override fun size(): Long = 4L * Constants.CHUNK
    }

    private class FakeClipboardManager {
        private var primaryClip: String? = null
        fun setPrimaryClip(text: String) {
            primaryClip = text
        }
        fun getPrimaryClip(): String? = primaryClip
        fun clearPrimaryClip() {
            primaryClip = null
        }
    }

    @Test
    fun `step 18B_23 manual lock clears clipboard after wiping DEK and BM25`() {
        val clipboard = FakeClipboardManager()
        clipboard.setPrimaryClip("конфиденциальный фрагмент текста")
        assertEquals("конфиденциальный фрагмент текста", clipboard.getPrimaryClip())

        val events = mutableListOf<String>()
        val dek = ByteArray(32) { 0x42 }
        val session = VaultSession(
            io = DummyChunkIO(),
            hb = ByteArray(Constants.HEADER),
            geomHash = ByteArray(32),
            baseNonce = ByteArray(24) { 0x05 },
            dek = dek,
            aead = AesGcm(),
            random = FixedRandom(1L),
            allocator = Allocator(4L * Constants.CHUNK),
            currentIndex = VaultIndex(emptyList(), emptySet()),
            currentIndexChunks = listOf(1, 2),
            seq = 1L,
            activeSbIsA = true
        )

        val bm25 = Bm25Index().apply {
            build(listOf(FileDoc("1", "doc.md", Format.MD, "секрет", 10L, 10L)))
        }

        val controller = LockController(
            myPid = 1000,
            processKiller = { pid -> events.add("kill:$pid") },
            onClearSearchIndex = {
                assertTrue(dek.all { it == 0.toByte() }, "DEK должен быть обнулён ДО очистки BM25")
                bm25.clear()
                events.add("bm25_cleared")
            },
            onClearClipboard = {
                assertTrue(dek.all { it == 0.toByte() }, "DEK должен быть обнулён ДО очистки клипборда")
                assertEquals(0, bm25.docCount(), "BM25 должен быть очищен ДО клипборда")
                clipboard.clearPrimaryClip()
                events.add("clipboard_cleared")
            },
            onCloseSharedMemory = { events.add("shm_closed") }
        )
        controller.registerLlmProcess(2000)
        controller.onSessionOpened(session, null, nowMs = 1_000L)

        // Ручная блокировка
        controller.lockNow(LockReason.Manual)

        // Клипборд пуст, порядок шагов обнуления соблюдён
        assertNull(clipboard.getPrimaryClip())
        assertTrue(dek.all { it == 0.toByte() })
        assertEquals(listOf("bm25_cleared", "clipboard_cleared", "shm_closed", "kill:2000"), events)
    }
}

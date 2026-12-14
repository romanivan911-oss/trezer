package app.aegis.vault.llm

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.File

class GemmaIsolationTest {
    @Test
    fun `memory budget guard enforces model size plus 400MB headroom`() {
        val modelSize = 1_500L * 1024L * 1024L // 1.5 ГБ
        val headroom = 400L * 1024L * 1024L   // 400 МБ

        assertFalse(MemoryBudgetGuard.canLoadModel(modelSize + headroom - 1L, modelSize))
        assertTrue(MemoryBudgetGuard.canLoadModel(modelSize + headroom, modelSize))
        assertFalse(MemoryBudgetGuard.canLoadModel(2_000L * 1024L * 1024L, 0L))
    }

    @Test
    fun `model store imports valid offline model and rejects when RAM is insufficient`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "aegis_llm_${System.nanoTime()}").apply { mkdirs() }
        try {
            val fakeModel = ByteArray(4096) { 0x5A }
            val rejected = GemmaModelStore.importFromStream(
                input = ByteArrayInputStream(fakeModel),
                noBackupDir = dir,
                availableRamBytes = 100L * 1024L * 1024L // меньше 400 МБ запаса
            )
            assertTrue(rejected is ModelImportResult.Rejected)
            assertFalse(GemmaModelStore.modelFile(dir).exists())

            val ok = GemmaModelStore.importFromStream(
                input = ByteArrayInputStream(fakeModel),
                noBackupDir = dir,
                availableRamBytes = 1_024L * 1024L * 1024L // 1 ГБ свободно
            )
            assertTrue(ok is ModelImportResult.Ready)
            assertEquals(4096L, (ok as ModelImportResult.Ready).sizeBytes)
            assertTrue(GemmaModelStore.modelFile(dir).exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}

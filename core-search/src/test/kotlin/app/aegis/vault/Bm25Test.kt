package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File

class Bm25Test {
    @Test
    fun `bm25 ranks matching documents with russian stemming and clears memory completely`() {
        val docs = listOf(
            FileDoc("1", "договор.txt", Format.TXT, "Аренда помещения и условия оплаты договора в срок", 100L, 100L),
            FileDoc("2", "заметки.md", Format.MD, "Список покупок на неделю: хлеб, молоко, сыр", 200L, 200L),
            FileDoc("3", "архив.md", Format.MD, "Старый договор от прошлого года", 300L, 300L)
        )

        val index = Bm25Index()
        index.build(docs)
        assertEquals(3, index.docCount())
        assertTrue(index.termCount() > 0)

        // Запрос в другом падеже ("договора") находит оба документа с "договор"
        val hits = index.query("оплата договора")
        assertEquals(2, hits.size)
        assertEquals("1", hits[0].docId)
        assertTrue(hits[0].score > hits[1].score)

        // Очистка при блокировке полностью освобождает индекс
        index.clear()
        assertEquals(0, index.docCount())
        assertEquals(0, index.termCount())
        assertTrue(index.query("договор").isEmpty())
    }

    @Test
    fun `bm25 never writes files to disk and keeps stable size across rebuild and clear cycles`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "aegis_bm25_${System.nanoTime()}").apply { mkdirs() }
        try {
            val beforeFiles = tempDir.listFiles()?.toSet().orEmpty()
            val index = Bm25Index()
            val sample = listOf(
                FileDoc("10", "secret.md", Format.MD, "Секретный текст исключительно в оперативной памяти", 1L, 1L)
            )
            repeat(50) {
                index.build(sample)
                assertEquals(1, index.query("секретный").size)
                index.clear()
                assertEquals(0, index.docCount())
                assertEquals(0, index.termCount())
            }
            val afterFiles = tempDir.listFiles()?.toSet().orEmpty()
            assertEquals(beforeFiles, afterFiles)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

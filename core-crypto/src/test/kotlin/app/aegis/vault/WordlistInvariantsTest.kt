package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File
import java.security.MessageDigest

class WordlistInvariantsTest {
    companion object {
        const val EXPECTED_SHA256 = "2faad9050748072e7ec8be14d2692c93dfee1418a9886f226cffcac3e026475f"
    }

    @Test
    fun `step 20_10 wordlist_ru satisfies all strict invariants and exact sha256`() {
        val stream = Mnemonic::class.java.getResourceAsStream("/wordlist_ru.txt")
        assertNotNull(stream, "Ресурс /wordlist_ru.txt должен присутствовать")
        val rawBytes = stream!!.use { it.readBytes() }

        // Точный SHA-256 и размер
        val shaHex = MessageDigest.getInstance("SHA-256")
            .digest(rawBytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals(EXPECTED_SHA256, shaHex, "SHA-256 словаря не совпадает с эталонным!")
        assertEquals(52_712, rawBytes.size)

        // UTF-8 без BOM и LF
        assertFalse(rawBytes.size >= 3 && rawBytes[0] == 0xEF.toByte() && rawBytes[1] == 0xBB.toByte() && rawBytes[2] == 0xBF.toByte())
        assertFalse(rawBytes.contains('\r'.code.toByte()), "Файл не должен содержать CR (CRLF)")
        assertEquals('\n'.code.toByte(), rawBytes.last(), "Файл должен оканчиваться LF")

        val list = Mnemonic.WORDS_LIST
        assertEquals(4096, list.size)

        // Валидация уникальности, длин 4..8, а-я без ё, уникальных 4-префиксов и отсутствия омофонов
        val report = WordlistValidator.validateExact(list, expectedCount = 4096)
        assertTrue(report.valid, "Ошибки валидации: ${report.errors}")

        // Проверка свойств префиксов: после 4 букв ровно 1 кандидат, после 3 букв <= 21
        for (w in list) {
            val by4 = Mnemonic.resolve(w.substring(0, 4).toCharArray())
            assertEquals(1, by4.size, "Для 4-префикса '${w.substring(0, 4)}' ожидался 1 кандидат")
            val by3 = Mnemonic.resolve(w.substring(0, 3).toCharArray())
            assertTrue(by3.size in 1..21, "Для 3-префикса '${w.substring(0, 3)}' получено ${by3.size} кандидатов (>21)")
        }

        // Проверка отсутствия точных совпадений со стоп-листом (если файл присутствует)
        val stopFile = listOf(File("scripts/stop-words.txt"), File("../scripts/stop-words.txt")).firstOrNull { it.exists() }
        if (stopFile != null) {
            val stopWords = stopFile.readLines(Charsets.UTF_8).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
            val hits = list.filter { it in stopWords }
            assertTrue(hits.isEmpty(), "Найдены запрещённые стоп-слова по точному совпадению: $hits")
        }
    }
}

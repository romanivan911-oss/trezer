package app.aegis.vault

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File

class NameRulesTest {

    @Test
    fun `проверка запрещённых имён`() {
        val forbiddenNames = listOf(
            "/",
            "../",
            "..",
            "a/b.txt",
            "a\\b.txt",
            "a\\b",
            "a/b",
            "\u0000",
            "\u0001",
            "\u0002",
            "\u0003",
            "\u0004"
        )

        for (name in forbiddenNames) {
            assertThrows<IllegalArgumentException> {
                NameRules.validate(name)
            }
        }
    }

    @Test
    fun `проверка разрешённых имён`() {
        val allowedNames = listOf(
            "договор (копия).txt",
            "записи 14.12.md",
            "file.txt",
            "test.md",
            "a",
            "a.txt",
            "file with spaces.txt",
            "file-with-dashes.txt",
            "file_with_underscores.txt",
            "file.with.dots.txt",
            "file123.txt",
            "file-123.md"
        )

        for (name in allowedNames) {
            NameRules.validate(name)
        }
    }

    @Test
    fun `проверка максимальной длины имени`() {
        val longName = "a".repeat(256) // 256 байт в UTF-8
        assertThrows<IllegalArgumentException> {
            NameRules.validate(longName)
        }

        val validName = "a".repeat(255) // 255 байт в UTF-8
        NameRules.validate(validName)
    }
}

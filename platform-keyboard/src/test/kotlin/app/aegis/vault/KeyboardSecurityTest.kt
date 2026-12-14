package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class KeyboardSecurityTest {
    @Test
    fun secureBufferInputBackspaceAndWipe() {
        val kb = SecureKeyBuffer(32)
        assertFalse(kb.onKey(Key.CharKey('a')))
        assertFalse(kb.onKey(Key.CharKey('b')))
        assertFalse(kb.onKey(Key.Space))
        assertFalse(kb.onKey(Key.CharKey('c')))
        assertFalse(kb.onKey(Key.Backspace))
        assertTrue(kb.onKey(Key.Submit))

        val out = kb.copyToCharArray()
        assertArrayEquals(charArrayOf('a', 'b', ' '), out)
        out.fill('\u0000')

        kb.wipe()
        assertEquals(0, kb.length)
        assertEquals(0, kb.copyToCharArray().size)
    }

    @Test
    fun layoutsAndShuffledDigitsHaveNoDuplicates() {
        val allRu = Layouts.ruRows.flatten()
        assertEquals(33, allRu.toSet().size)

        val digits = Layouts.shuffledDigits(Csprng())
        assertEquals(10, digits.toSet().size)
    }

    @Test
    fun suggestionsMatchPrefixWithoutAllocatingStringSecret() {
        val dict = listOf("лес", "лето", "луна", "море")
        val matches = Suggestions.filterWords(dict, charArrayOf('л', 'е'))
        assertEquals(listOf("лес", "лето"), matches)
    }
}

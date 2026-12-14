package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class KeyboardSecurityTest {
    @Test
    fun secureBufferInputBackspaceSuggestionAndWipe() {
        val kb = SecureKeyBuffer(64)
        assertFalse(kb.onKey(Key.CharKey('а')))
        assertFalse(kb.onKey(Key.CharKey('б')))
        assertFalse(kb.onKey(Key.CharKey('а')))
        assertArrayEquals(charArrayOf('а', 'б', 'а'), kb.currentWordPrefix())

        assertFalse(kb.onKey(Key.SelectSuggestion("абажур")))
        assertArrayEquals("абажур ".toCharArray(), kb.copyToCharArray())
        assertEquals(0, kb.currentWordPrefix().size)

        assertFalse(kb.onKey(Key.CharKey('в')))
        assertFalse(kb.onKey(Key.Backspace))
        assertTrue(kb.onKey(Key.Submit))

        kb.wipe()
        assertEquals(0, kb.length)
        assertEquals(0, kb.copyToCharArray().size)
    }

    @Test
    fun layoutsThreeLayersAndLongPressAlternativesAreConsistent() {
        assertEquals(33, Layouts.ruRows.flatten().toSet().size)
        assertEquals(3, Layouts.rowsForLayer(KeyboardLayer.LETTERS_RU).size)
        assertEquals(3, Layouts.rowsForLayer(KeyboardLayer.DIGITS).size)
        assertEquals(3, Layouts.rowsForLayer(KeyboardLayer.SYMBOLS).size)
        assertEquals('ё', Layouts.longPressMap['е'])
        assertEquals('ъ', Layouts.longPressMap['ь'])
        assertEquals(10, Layouts.shuffledDigits(Csprng()).toSet().size)
    }
}

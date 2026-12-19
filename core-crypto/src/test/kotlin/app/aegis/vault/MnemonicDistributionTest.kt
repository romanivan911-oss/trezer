package app.aegis.vault

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MnemonicDistributionTest {
    @Test
    fun `step 20_12 generating 100000 indices hits all 4096 words`() {
        val rng = FixedRandom(20260409L)
        val seenIndices = HashSet<Int>(4096)
        // 15 000 вызовов * 7 слов = 105 000 индексов
        repeat(15_000) {
            val words = Mnemonic.generate(rng)
            for (w in words) {
                val idx = Mnemonic.indexOf(w)
                if (idx >= 0) seenIndices.add(idx)
                w.fill(' ')
            }
        }
        assertEquals(4096, seenIndices.size, "За 105 000 индексов должны встретиться все 4096 слов словаря")
    }
}

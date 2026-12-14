package app.aegis.vault

import java.security.MessageDigest

internal class Allocator(
    private val randomSource: RandomSource,
    private val header: Header
) {
    private val slots = BooleanArray(Constants.SLOT_COUNT) { false }
    
    fun alloc(): Int? {
        // Ищем свободный слот
        for (i in slots.indices) {
            if (!slots[i]) {
                slots[i] = true
                return i
            }
        }
        
        // Если нет свободных слотов, возвращаем null
        return null
    }
    
    fun free(i: Int) {
        if (i >= 0 && i < slots.size) {
            slots[i] = false
        }
    }
    
    fun snapshot(): ByteArray {
        val result = ByteArray(Constants.SLOT_COUNT)
        
        for (i in slots.indices) {
            result[i] = if (slots[i]) 1.toByte() else 0.toByte()
        }
        
        return result
    }
    
    val freeCount: Int
        get() {
            var count = 0
            for (slot in slots) {
                if (!slot) count++
            }
            return count
        }
}

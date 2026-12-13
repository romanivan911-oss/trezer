package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

internal class Allocator(
    private val chunkCount: Int,
    private val randomSource: RandomSource,
    private val bitmap: ByteArray
) {
    companion object {
        private const val MAGIC = 0x53474541 // AEGS in little endian
        private const val BITMAP_SIZE = 512 // 4096 bits for 512 bytes of bitmap
    }

    fun alloc(): Int? {
        val freeIndices = mutableListOf<Int>()
        
        // Find all free indices
        for (i in 0 until chunkCount) {
            if (!isSet(i)) {
                freeIndices.add(i)
            }
        }
        
        // If no free chunks, return null
        if (freeIndices.isEmpty()) {
            return null
        }

        // Select random index from free indices
        val randomIndex = randomSource.bytes(4).asInt()
        val selected = abs(randomIndex) % freeIndices.size
        
        val chunkIndex = freeIndices[selected]
        
        // Mark as allocated
        set(chunkIndex)
        
        return chunkIndex
    }

    fun free(i: Int) {
        if (i < 0 || i >= chunkCount) {
            throw IllegalArgumentException("Chunk index out of bounds")
        }
        clear(i)
    }

    fun snapshot(): ByteArray {
        val result = ByteArray(bitmap.size)
        System.arraycopy(bitmap, 0, result, 0, bitmap.size)
        return result
    }

    fun freeCount(): Int {
        var count = 0
        for (i in 0 until chunkCount) {
            if (!isSet(i)) {
                count++
            }
        }
        return count
    }

    private fun isSet(index: Int): Boolean {
        val byteIndex = index / 8
        val bitIndex = index % 8
        return (bitmap[byteIndex].toInt() and (1 shl bitIndex)) != 0
    }

    private fun set(index: Int) {
        val byteIndex = index / 8
        val bitIndex = index % 8
        bitmap[byteIndex] = (bitmap[byteIndex].toInt() or (1 shl bitIndex)).toByte()
    }

    private fun clear(index: Int) {
        val byteIndex = index / 8
        val bitIndex = index % 8
        bitmap[byteIndex] = (bitmap[byteIndex].toInt() and (0.inv() xor (1 shl bitIndex))).toByte()
    }
    
    // Helper function to convert bytes to int
    private fun ByteArray.asInt(): Int {
        if (this.size < 4) {
            throw IllegalArgumentException("ByteArray must be at least 4 bytes")
        }
        
        val buffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)
        return buffer.getInt()
    }
    
    // Helper function to get absolute value of an int
    private fun abs(value: Int): Int {
        return if (value < 0) -value else value
    }
}
```
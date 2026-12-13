package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

internal sealed class AllocResult {
    data class Free(val index: Int) : AllocResult()
    object OutOfSpace : AllocResult()
}

internal class Allocator(
    private val chunkCount: Int,
    private val randomSource: RandomSource,
    private val bitmap: ByteArray
) {
    companion object {
        private const val MAGIC = 0x53474541 // AEGS in little endian
        private const val BITMAP_SIZE = 512 // 4096 bits for 512 bytes of bitmap
    }

    fun alloc(): AllocResult {
        // Find all free indices
        val freeIndices = mutableListOf<Int>()
        
        for (i in 0 until chunkCount) {
            if (!isSet(i)) {
                freeIndices.add(i)
            }
        }
        
        // If no free chunks, return OutOfSpace
        if (freeIndices.isEmpty()) {
            return AllocResult.OutOfSpace
        }

        // Select random index from free indices
        val randomBytes = randomSource.bytes(4)
        val randomIndex = ByteBuffer.wrap(randomBytes).order(ByteOrder.LITTLE_ENDIAN).int
        val selected = kotlin.math.abs(randomIndex) % freeIndices.size
        
        val chunkIndex = freeIndices[selected]
        
        // Mark as allocated
        set(chunkIndex)
        
        return AllocResult.Free(chunkIndex)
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
}

// Test function to verify that allocations are not sequential
internal fun testAllocatorNonSequential(): Boolean {
    // Create a mock random source that returns predictable values for testing
    val mockRandomSource = object : RandomSource {
        private var counter = 0
        
        override fun bytes(n: Int): ByteArray {
            // Return predictable bytes to make tests deterministic
            val result = ByteArray(4)
            result[0] = (counter and 0xFF).toByte()
            result[1] = ((counter shr 8) and 0xFF).toByte()
            result[2] = ((counter shr 16) and 0xFF).toByte()
            result[3] = ((counter shr 24) and 0xFF).toByte()
            counter++
            return result
        }
    }
    
    // Create an allocator with 100 chunks for testing
    val chunkCount = 100
    val bitmap = ByteArray(512) // 512 bytes for 4096 bits (enough for 100 chunks)
    
    val allocator = Allocator(chunkCount, mockRandomSource, bitmap)
    
    // Allocate 1000 chunks and collect indices
    val indices = mutableListOf<Int>()
    repeat(1000) {
        val result = allocator.alloc()
        if (result is AllocResult.Free) {
            indices.add(result.index)
        }
    }
    
    // Check that the sequence is not monotonically increasing
    // If it's monotonically increasing, then each element should be >= previous element
    for (i in 1 until indices.size) {
        if (indices[i] <= indices[i - 1]) {
            // Not monotonically increasing - this is good!
            return true
        }
    }
    
    // If we get here, the sequence was monotonically increasing
    // This would indicate a sequential allocator, which is bad
    return false
}

// Test function to verify that allocator returns OutOfSpace when fully allocated
internal fun testAllocatorOutOfSpace(): Boolean {
    // Create a mock random source that returns predictable values for testing
    val mockRandomSource = object : RandomSource {
        override fun bytes(n: Int): ByteArray {
            // Return fixed bytes to make tests deterministic
            return byteArrayOf(0, 0, 0, 1)
        }
    }
    
    // Create an allocator with 10 chunks for testing
    val chunkCount = 10
    val bitmap = ByteArray(512) // 512 bytes for 4096 bits (enough for 10 chunks)
    
    val allocator = Allocator(chunkCount, mockRandomSource, bitmap)
    
    // Allocate all chunks
    repeat(chunkCount) {
        val result = allocator.alloc()
        if (result !is AllocResult.Free) {
            // If we get something other than Free, that's unexpected
            return false
        }
    }
    
    // Try to allocate one more chunk - should return OutOfSpace
    val result = allocator.alloc()
    return result is AllocResult.OutOfSpace
}

package app.aegis.vault

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AllocatorTest {

    @Test
    fun `allocate reserves free chunks skipping zero and returns null on out of space`() {
        val allocator = Allocator(totalBytes = 5L * Constants.CHUNK, initialUsedChunks = setOf(2))
        assertEquals(4, allocator.totalDataChunks())
        assertEquals(3, allocator.freeCount())
        assertTrue(allocator.isUsed(0))
        assertNull(allocator.allocate(4))
        assertEquals(3, allocator.freeCount())

        val first = allocator.allocate(2)
        assertNotNull(first)
        assertEquals(listOf(1, 3), first)
        assertEquals(listOf(4), allocator.allocate(1))
        assertEquals(0, allocator.freeCount())
        assertNull(allocator.allocate(1))
    }

    @Test
    fun `free releases chunks and invokes wipe callback for each freed chunk`() {
        val allocator = Allocator(totalBytes = 4L * Constants.CHUNK, initialUsedChunks = setOf(1, 2, 3))
        val wiped = mutableListOf<Int>()

        allocator.free(listOf(1, 3, 1)) { idx ->
            wiped.add(idx)
        }

        assertFalse(allocator.isUsed(1))
        assertTrue(allocator.isUsed(2))
        assertFalse(allocator.isUsed(3))
        assertEquals(listOf(1, 3), wiped)
        assertEquals(setOf(2), allocator.usedSnapshot())
        assertEquals(listOf(1, 3), allocator.allocate(2))
    }

    @Test
    fun `onGrow expands available chunk pool`() {
        val allocator = Allocator(totalBytes = 3L * Constants.CHUNK, initialUsedChunks = setOf(1, 2))
        assertEquals(0, allocator.freeCount())
        allocator.onGrow(5L * Constants.CHUNK)
        assertEquals(2, allocator.freeCount())
        assertEquals(listOf(3, 4), allocator.allocate(2))
    }
}

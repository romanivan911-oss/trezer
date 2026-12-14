package app.aegis.vault

import java.security.MessageDigest

internal data class Index(
    val magic: ByteArray,
    val version: Int,
    val mapSize: Int,
    val map: ByteArray
) {
    companion object {
        private const val MAGIC_LENGTH = 4
        private const val VERSION_LENGTH = 4
        private const val MAP_SIZE_LENGTH = 4
        
        // Фиксированные размеры карты в МиБ и соответствующие количества чанков
        private val FIXED_SIZES = mapOf(
            16 to 256,   // 16 MiB -> 256 chunks (32 bytes)
            64 to 1024,  // 64 MiB -> 1024 chunks (128 bytes)
            256 to 4096  // 256 MiB -> 4096 chunks (512 bytes)
        )
        
        fun fromBytes(bytes: ByteArray): Index {
            require(bytes.size >= Constants.HEADER) { "Index must be at least ${Constants.HEADER} bytes" }
            
            val magic = bytes.copyOfRange(0, MAGIC_LENGTH)
            require(String(magic) == Constants.MAGIC) { "Invalid magic number" }
            
            val version = bytes.getInt(4)
            require(version == Constants.VERSION) { "Unsupported version" }
            
            val mapSize = bytes.getInt(8)
            
            // Проверяем, что размер карты соответствует одному из фиксированных значений
            require(FIXED_SIZES.values.contains(mapSize)) { "Invalid map size: $mapSize" }
            
            val map = bytes.copyOfRange(12, 12 + mapSize * 32) // Каждый чанк - 32 байта
            
            return Index(magic, version, mapSize, map)
        }
        
        fun toBytes(index: Index): ByteArray {
            val result = ByteArray(Constants.HEADER)
            
            // MAGIC
            System.arraycopy(index.magic, 0, result, 0, MAGIC_LENGTH)
            
            // VERSION
            result.putInt(4, index.version)
            
            // MAP_SIZE
            result.putInt(8, index.mapSize)
            
            // MAP
            System.arraycopy(index.map, 0, result, 12, index.map.size)
            
            return result
        }
        
        fun createEmpty(mapSizeMiB: Int): Index {
            val mapSize = FIXED_SIZES[mapSizeMiB] ?: throw IllegalArgumentException("Unsupported map size: $mapSizeMiB")
            val map = ByteArray(mapSize * 32) // Каждый чанк - 32 байта
            
            return Index(
                magic = Constants.MAGIC.toByteArray(Charsets.UTF_8),
                version = Constants.VERSION,
                mapSize = mapSize,
                map = map
            )
        }
        
        fun encodeMap(map: ByteArray, mapSize: Int): ByteArray {
            // Кодирование карты - простое копирование с проверкой размера
            val expectedSize = mapSize * 32
            require(map.size == expectedSize) { "Invalid map size. Expected: $expectedSize, Actual: ${map.size}" }
            
            return map.copyOf()
        }
        
        fun decodeMap(encodedMap: ByteArray, mapSize: Int): ByteArray {
            // Декодирование карты - простое копирование с проверкой размера
            val expectedSize = mapSize * 32
            require(encodedMap.size == expectedSize) { "Invalid encoded map size. Expected: $expectedSize, Actual: ${encodedMap.size}" }
            
            return encodedMap.copyOf()
        }
        
        // Тесты для проверки кодирования и декодирования на всех размерах
        fun testEncodingDecoding() {
            // Тест 1: 16 MiB -> 256 чанков (32 байта)
            val map16MiB = createEmpty(16)
            val encoded16MiB = encodeMap(map16MiB.map, 256)
            val decoded16MiB = decodeMap(encoded16MiB, 256)
            
            assert(map16MiB.map.contentEquals(decoded16MiB)) { "Encoding/decoding failed for 16 MiB map" }
            
            // Тест 2: 64 MiB -> 1024 чанков (128 байт)
            val map64MiB = createEmpty(64)
            val encoded64MiB = encodeMap(map64MiB.map, 1024)
            val decoded64MiB = decodeMap(encoded64MiB, 1024)
            
            assert(map64MiB.map.contentEquals(decoded64MiB)) { "Encoding/decoding failed for 64 MiB map" }
            
            // Тест 3: 256 MiB -> 4096 чанков (512 байт)
            val map256MiB = createEmpty(256)
            val encoded256MiB = encodeMap(map256MiB.map, 4096)
            val decoded256MiB = decodeMap(encoded256MiB, 4096)
            
            assert(map256MiB.map.contentEquals(decoded256MiB)) { "Encoding/decoding failed for 256 MiB map" }
        }
    }
    
    fun toBytes(): ByteArray {
        return Index.toBytes(this)
    }
}

// Расширение для ByteArray чтобы получить Int из байтов
private fun ByteArray.getInt(index: Int): Int {
    return (this[index].toInt() and 0xff) or
           ((this[index + 1].toInt() and 0xff) shl 8) or
           ((this[index + 2].toInt() and 0xff) shl 16) or
           ((this[index + 3].toInt() and 0xff) shl 24)
}

// Расширение для ByteArray чтобы записать Int в байты
private fun ByteArray.putInt(index: Int, value: Int) {
    this[index] = (value and 0xff).toByte()
    this[index + 1] = (value shr 8 and 0xff).toByte()
    this[index + 2] = (value shr 16 and 0xff).toByte()
    this[index + 3] = (value shr 24 and 0xff).toByte()
}

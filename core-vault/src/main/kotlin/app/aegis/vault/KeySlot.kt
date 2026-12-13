package app.aegis.vault

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

internal class KeySlot(
    val method: Int,
    val flags: Int,
    val salt: ByteArray,
    val m: Int,
    val t: Int,
    val p: Int,
    val nonce: ByteArray,
    val ct: ByteArray,
    val tag: ByteArray
) {
    companion object {
        private const val SLOT_SIZE = 128
        private const val MAGIC = 0x53474541 // AEGS in little endian
        
        fun serialize(slot: KeySlot): ByteArray {
            val buffer = ByteBuffer.allocate(SLOT_SIZE).order(ByteOrder.LITTLE_ENDIAN)
            
            // Write method (u8)
            buffer.put(slot.method.toByte())
            
            // Write flags (u8)
            buffer.put(slot.flags.toByte())
            
            // Write reserved (u16) - set to 0
            buffer.putShort(0)
            
            // Write salt (32 bytes)
            buffer.put(slot.salt)
            
            // Write m (u32)
            buffer.putInt(slot.m)
            
            // Write t (u32)
            buffer.putInt(slot.t)
            
            // Write p (u32)
            buffer.putInt(slot.p)
            
            // Write nonce (24 bytes)
            buffer.put(slot.nonce)
            
            // Write ct (32 bytes)
            buffer.put(slot.ct)
            
            // Write tag (16 bytes)
            buffer.put(slot.tag)
            
            return buffer.array()
        }
        
        fun deserialize(bytes: ByteArray): KeySlot {
            if (bytes.size != SLOT_SIZE) {
                throw IllegalArgumentException("Invalid slot size")
            }
            
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            
            // Read method (u8)
            val method = buffer.get().toInt() and 0xFF
            
            // Read flags (u8)
            val flags = buffer.get().toInt() and 0xFF
            
            // Read reserved (u16) - ignore
            buffer.short()
            
            // Read salt (32 bytes)
            val salt = ByteArray(32)
            buffer.get(salt)
            
            // Read m (u32)
            val m = buffer.int
            
            // Read t (u32)
            val t = buffer.int
            
            // Read p (u32)
            val p = buffer.int
            
            // Read nonce (24 bytes)
            val nonce = ByteArray(24)
            buffer.get(nonce)
            
            // Read ct (32 bytes)
            val ct = ByteArray(32)
            buffer.get(ct)
            
            // Read tag (16 bytes)
            val tag = ByteArray(16)
            buffer.get(tag)
            
            return KeySlot(method, flags, salt, m, t, p, nonce, ct, tag)
        }
        
        fun calculateAad(
            magic: Int,
            version: Int,
            slotIndex: Int,
            m: Int,
            t: Int,
            p: Int,
            geomHash: ByteArray
        ): ByteArray {
            val buffer = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
            
            // Write magic (u32)
            buffer.putInt(magic)
            
            // Write version (u16)
            buffer.putShort(version.toShort())
            
            // Write slotIndex (u8)
            buffer.put(slotIndex.toByte())
            
            // Write m (u32)
            buffer.putInt(m)
            
            // Write t (u32)
            buffer.putInt(t)
            
            // Write p (u32)
            buffer.putInt(p)
            
            // Write geomHash (32 bytes)
            buffer.put(geomHash)
            
            return buffer.array()
        }
        
        fun wrapAad(
            magic: Int,
            version: Int,
            index: Int,
            m: Int,
            t: Int,
            p: Int,
            geomHash: ByteArray
        ): ByteArray {
            // AAD = magic ‖ version ‖ index(u8) ‖ m ‖ t ‖ p ‖ geomHash
            val buffer = ByteBuffer.allocate(41).order(ByteOrder.LITTLE_ENDIAN)
            
            // Write magic (u32)
            buffer.putInt(magic)
            
            // Write version (u16)
            buffer.putShort(version.toShort())
            
            // Write index (u8)
            buffer.put(index.toByte())
            
            // Write m (u32)
            buffer.putInt(m)
            
            // Write t (u32)
            buffer.putInt(t)
            
            // Write p (u32)
            buffer.putInt(p)
            
            // Write geomHash (32 bytes)
            buffer.put(geomHash)
            
            return buffer.array()
        }
        
        fun tryUnwrap(kek: ByteArray, slot: KeySlot): ByteArray? {
            // Используем AEAD для расшифровки
            // В соответствии с архитектурой, используем реализацию из platform-vault
            val aead = XChaCha20Poly1305()
            
            // Создаем AAD из данных слота
            val aad = wrapAad(
                MAGIC,
                2, // version
                0, // slot index (не используется в данном случае)
                slot.m,
                slot.t,
                slot.p,
                ByteArray(32) // geomHash не нужен для расшифровки
            )
            
            // Пытаемся расшифровать данные слота с помощью KEK
            val plain = aead.openOrNull(kek, slot.nonce, slot.ct + slot.tag, aad)
            
            return if (plain != null) {
                plain
            } else {
                null
            }
        }
    }
}
```
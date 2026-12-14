package app.aegis.vault

object WipeMarker {
    val MARKER: ByteArray = ByteArray(32) { idx -> (0xA5 xor ((idx * 17 + 0x3C) and 0xFF)).toByte() }

    fun isWipeMarker(candidate: ByteArray): Boolean {
        if (candidate.size != MARKER.size) return false
        var diff = 0
        for (i in MARKER.indices) {
            diff = diff or (candidate[i].toInt() xor MARKER[i].toInt())
        }
        return diff == 0
    }
}

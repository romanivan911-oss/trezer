package app.aegis.vault

internal object Constants {
    const val MAGIC = "AEGS"
    const val VERSION = 2
    const val CHUNK = 65_536
    const val HEADER = 8_192
    const val SLOT_COUNT = 4
    const val SLOT_SIZE = 128
    const val SB_SIZE = 512
    const val SB_A_AT = 1024
    const val SB_B_AT = 1536
    const val CRC_AT = 8188
}

package app.aegis.vault.nav

import app.aegis.vault.Constants
import app.aegis.vault.Header
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.CRC32

sealed interface StartRoute {
    object Onboarding : StartRoute
    object Unlock : StartRoute
}

object StartRouteResolver {
    fun resolve(vaultFile: File): StartRoute {
        if (!vaultFile.exists() || !vaultFile.isFile || vaultFile.length() < Constants.HEADER) {
            return StartRoute.Onboarding
        }
        val headerBytes = ByteArray(Constants.HEADER)
        val readBytes = runCatching {
            RandomAccessFile(vaultFile, "r").use { raf ->
                var total = 0
                while (total < Constants.HEADER) {
                    val n = raf.read(headerBytes, total, Constants.HEADER - total)
                    if (n <= 0) break
                    total += n
                }
                total
            }
        }.getOrElse { return StartRoute.Onboarding }

        if (readBytes < Constants.HEADER) return StartRoute.Onboarding
        return resolveFromHeader(headerBytes)
    }

    fun resolveFromHeader(headerBytes: ByteArray): StartRoute {
        if (headerBytes.size < Constants.HEADER) return StartRoute.Onboarding
        if (!verifyHeaderCrc(headerBytes)) return StartRoute.Onboarding
        val header = runCatching { Header.fromBytes(headerBytes) }.getOrNull() ?: return StartRoute.Onboarding
        if (String(header.magic, Charsets.UTF_8) != Constants.MAGIC || header.version != Constants.VERSION) {
            return StartRoute.Onboarding
        }
        return StartRoute.Unlock
    }

    private fun verifyHeaderCrc(hb: ByteArray): Boolean {
        val crc = CRC32().apply { update(hb, 0, Constants.CRC_AT) }.value.toInt()
        var exp = 0
        for (i in 0..3) exp = exp or ((hb[Constants.CRC_AT + i].toInt() and 0xFF) shl (i * 8))
        return crc == exp
    }
}

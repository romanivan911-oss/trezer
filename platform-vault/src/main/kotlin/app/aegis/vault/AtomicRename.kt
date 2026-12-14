package app.aegis.vault

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

object AtomicRename {
    fun replace(tempFile: Path, targetFile: Path) {
        Files.move(tempFile, targetFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        val parent = targetFile.toAbsolutePath().parent
        if (parent != null && Files.isDirectory(parent)) {
            runCatching {
                FileChannel.open(parent, StandardOpenOption.READ).use { it.force(true) }
            }
        }
    }
}

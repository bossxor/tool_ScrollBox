package com.bossxor.scrollbox.data

import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption

internal enum class RenameResult { RENAMED, UNCHANGED, INVALID_NAME, TARGET_EXISTS, FAILED }

internal object SafeRename {
    fun rename(source: File, newName: String): RenameResult {
        if (newName.isBlank() || newName == "." || newName == ".." ||
            newName.any { it == '/' || it == '\\' || it.isISOControl() }
        ) return RenameResult.INVALID_NAME

        val parent = source.parentFile ?: return RenameResult.FAILED
        val sourcePath = source.toPath()
        val destination = File(parent, newName).toPath()
        return try {
            if (!Files.exists(sourcePath, LinkOption.NOFOLLOW_LINKS)) return RenameResult.FAILED
            if (newName == source.name) return RenameResult.UNCHANGED
            if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) return RenameResult.TARGET_EXISTS
            // API 26+: never opt into REPLACE_EXISTING (or ATOMIC_MOVE with provider-specific replacement).
            Files.move(sourcePath, destination)
            RenameResult.RENAMED
        } catch (_: FileAlreadyExistsException) {
            RenameResult.TARGET_EXISTS
        } catch (_: IOException) {
            RenameResult.FAILED
        } catch (_: SecurityException) {
            RenameResult.FAILED
        }
    }
}

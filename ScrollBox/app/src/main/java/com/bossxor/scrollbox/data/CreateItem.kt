package com.bossxor.scrollbox.data

import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files

internal enum class CreateResult { CREATED, EXISTS, INVALID_NAME, FAILED }

internal object CreateItem {
    fun create(parent: File, name: String, folder: Boolean): CreateResult {
        if (name.isBlank() || name == "." || name == ".." ||
            name.any { it == '/' || it == '\\' || it.isISOControl() }
        ) return CreateResult.INVALID_NAME
        return try {
            if (folder) {
                Files.createDirectory(File(parent, name).toPath())
            } else {
                val full = if (name.endsWith(".txt", true)) name else "$name.txt"
                val stem = full.dropLast(4)
                val extension = full.takeLast(4)
                var index = 0
                while (true) {
                    val file = File(parent, if (index == 0) full else "$stem ($index)$extension")
                    try {
                        Files.createFile(file.toPath())
                        break
                    } catch (_: FileAlreadyExistsException) {
                        index++
                    }
                }
            }
            CreateResult.CREATED
        } catch (_: FileAlreadyExistsException) {
            CreateResult.EXISTS
        } catch (_: IOException) {
            CreateResult.FAILED
        } catch (_: SecurityException) {
            CreateResult.FAILED
        }
    }
}

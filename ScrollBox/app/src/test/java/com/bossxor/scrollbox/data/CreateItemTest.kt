package com.bossxor.scrollbox.data

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class CreateItemTest {
    private fun withDir(check: (File) -> Unit) {
        val dir = Files.createTempDirectory("scrollbox-create").toFile()
        try { check(dir) } finally { dir.deleteRecursively() }
    }
    @Test fun folderCollisionPreservesExistingFileAndAllowsRetry() = withDir { root ->
        val original = File(root, "책").apply { writeText("보존") }
        assertEquals(CreateResult.EXISTS, CreateItem.create(root, "책", true))
        assertEquals("보존", original.readText())
        assertEquals(CreateResult.CREATED, CreateItem.create(root, "새 책", true))
        assertTrue(File(root, "새 책").isDirectory)
        assertEquals(CreateResult.EXISTS, CreateItem.create(root, "새 책", true))
    }
    @Test fun textCollisionKeepsSuffixAndOriginalContents() = withDir { root ->
        File(root, "notes.TXT").writeText("keep")
        assertEquals(CreateResult.CREATED, CreateItem.create(root, "notes.TXT", false))
        assertEquals("keep", File(root, "notes.TXT").readText())
        assertTrue(File(root, "notes (1).TXT").isFile)
    }
    @Test fun rejectsNestedNamesAndMissingParent() = withDir { root ->
        for (bad in listOf("..", ".", "a/b", "a\\b", "a\u0001", " ")) {
            assertEquals(CreateResult.INVALID_NAME, CreateItem.create(root, bad, true))
        }
        assertEquals(CreateResult.FAILED, CreateItem.create(File(root,"missing"), "next", true))
        assertFalse(File(root, "missing").exists())
    }
}

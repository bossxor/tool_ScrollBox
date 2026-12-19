package com.bossxor.scrollbox.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SafeRenameTest {
    @get:Rule val scratch = TemporaryFolder()

    @Test fun existingTargetKeepsBothFilesAndBytes() {
        val source = scratch.newFile("source.txt").apply { writeText("synthetic source") }
        val target = scratch.newFile("target.txt").apply { writeText("synthetic target") }
        assertEquals(RenameResult.TARGET_EXISTS, SafeRename.rename(source, target.name))
        assertEquals("synthetic source", source.readText())
        assertEquals("synthetic target", target.readText())
    }

    @Test fun validNewNameMovesFileAndDirectoryWithinTheirParent() {
        val source = scratch.newFile("source.txt").apply { writeText("synthetic source") }
        assertEquals(RenameResult.RENAMED, SafeRename.rename(source, "이름 변경.txt"))
        assertFalse(source.exists())
        assertEquals("synthetic source", File(scratch.root, "이름 변경.txt").readText())
        val folder = scratch.newFolder("old-folder")
        File(folder, "inside.txt").writeText("synthetic folder contents")
        assertEquals(RenameResult.RENAMED, SafeRename.rename(folder, "new-folder"))
        assertFalse(folder.exists())
        assertEquals("synthetic folder contents", File(scratch.root, "new-folder/inside.txt").readText())
    }

    @Test fun unchangedAndInvalidNamesDoNotTouchSource() {
        val source = scratch.newFile("source.txt").apply { writeText("original") }
        assertEquals(RenameResult.UNCHANGED, SafeRename.rename(source, source.name))
        listOf("", " ", ".", "..", "/escape", "inner/file.txt", "inner\\file.txt", "a\u0000b", "a\nb").forEach {
            assertEquals(RenameResult.INVALID_NAME, SafeRename.rename(source, it))
        }
        assertEquals("original", source.readText())
        assertEquals(listOf(source.name), scratch.root.list()!!.toList())
    }

    @Test fun missingSourceAndExistingDestinationDirectoryDoNotMutate() {
        val folder = scratch.newFolder("existing")
        val source = scratch.newFile("source.txt")
        assertEquals(RenameResult.TARGET_EXISTS, SafeRename.rename(source, folder.name))
        assertTrue(source.exists())
        assertTrue(folder.isDirectory)
        assertEquals(RenameResult.FAILED, SafeRename.rename(File(scratch.root, "missing"), "new"))
        assertFalse(File(scratch.root, "new").exists())
    }
}

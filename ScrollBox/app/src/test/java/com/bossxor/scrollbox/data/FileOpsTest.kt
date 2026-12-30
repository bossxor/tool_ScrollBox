package com.bossxor.scrollbox.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileOpsTest {
    @get:Rule val scratch = TemporaryFolder()

    @Test fun moveReportsCopyLeftBehindWhenSourceDeleteFailsAfterCopy() {
        val parent = scratch.newFolder("locked-parent")
        val src = File(parent, "note.txt").apply { writeText("payload") }
        val destDir = scratch.newFolder("dest")
        // No write on the source parent: rename/delete fail, but reading for copy still works.
        assertTrue(parent.setWritable(false))
        try {
            val result = FileOps.move(src, destDir)
            assertEquals(MoveResult.COPY_CREATED_SOURCE_NOT_REMOVED, result)
            assertEquals("payload", File(destDir, "note.txt").readText())
            assertTrue(src.isFile)
        } finally {
            parent.setWritable(true)
        }
    }

    @Test fun moveAndCopyStayInsideDestinationAndAvoidClobbering() {
        val src = scratch.newFile("note.txt").apply { writeText("hello") }
        val dest = scratch.newFolder("out")
        assertEquals(MoveResult.MOVED, FileOps.move(src, dest))
        assertFalse(src.exists())
        assertEquals("hello", File(dest, "note.txt").readText())

        val other = scratch.newFile("note.txt").apply { writeText("second") }
        assertTrue(FileOps.copy(other, dest))
        assertEquals("hello", File(dest, "note.txt").readText())
        assertEquals("second", File(dest, "note (1).txt").readText())
        assertTrue(other.exists())
    }

    @Test fun sameFolderCutIsNoOpSuccessAndNestedIntoSelfFails() {
        val folder = scratch.newFolder("docs")
        val file = File(folder, "a.txt").apply { writeText("x") }
        assertEquals(MoveResult.MOVED, FileOps.move(file, folder))
        assertTrue(file.exists())
        assertEquals(MoveResult.FAILED, FileOps.move(folder, File(folder, "child").also { it.mkdir() }))
    }

    @Test fun createFolderRejectsExistingOrUnsafeNames() {
        val parent = scratch.root
        scratch.newFolder("exists")
        assertNull(FileOps.createFolder(parent, "exists"))
        assertNull(FileOps.createFolder(parent, ""))
        assertNull(FileOps.createFolder(parent, "a/b"))
        assertNull(FileOps.createFolder(parent, ".."))
        val made = FileOps.createFolder(parent, "새 폴더")
        assertNotNull(made)
        assertTrue(made!!.isDirectory)
        assertNull(FileOps.createEmptyTxt(parent, "../escape"))
        val txt = FileOps.createEmptyTxt(parent, "메모")
        assertEquals("메모.txt", txt!!.name)
        assertEquals("", txt.readText())
    }

    @Test fun deleteRemovesFilesAndEmptyTrees() {
        val tree = scratch.newFolder("tree")
        File(tree, "leaf.txt").writeText("bye")
        assertTrue(FileOps.delete(File(tree, "leaf.txt")))
        assertFalse(File(tree, "leaf.txt").exists())
        assertTrue(FileOps.delete(tree))
        assertFalse(tree.exists())
    }
}

package com.bossxor.scrollbox.data

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

class BackupPayloadTest {
    @Test fun validatesLaterSectionBeforeReturningPayloadToRestore() {
        val malformed = """{
            "settings":{"theme_mode":"dark"},
            "progress":[{"path":"/synthetic.txt","offset":99},{}],
            "bookmarks":[{"path":"/synthetic.txt","offset":88}]
        }"""
        assertTrue(runCatching { BackupPayload.parse(malformed) }.isFailure)
        assertTrue(runCatching { BackupPayload.parse("""{"unrelated":true}""") }.isFailure)
        assertTrue(runCatching { BackupPayload.parse("""{"progress":{}}""") }.isFailure)
    }

    @Test fun refusesTrailingDataButAllowsOrdinaryTrailingWhitespace() {
        val backup = """{"settings":{"theme_mode":"dark"}}"""
        assertEquals("dark", BackupPayload.parse(backup + " \t\r\n").settings?.get("theme_mode"))
        listOf("aborted save", "{}", "\u0000").forEach { trailing ->
            assertTrue("accepted trailing data: $trailing", runCatching { BackupPayload.parse(backup + trailing) }.isFailure)
        }
    }

    @Test fun reimportOnlyAddsNeverSeenExactBookmarksAndHighlights() {
        val fixture = """{
            "bookmarks":[
                {"path":"/synthetic.txt","offset":88,"label":"첫 페이지","createdAt":1},
                {"path":"/synthetic.txt","offset":88,"label":"별도 항목","createdAt":2}],
            "highlights":[
                {"path":"/synthetic.txt","start":4,"end":6,"memo":"첫 메모","createdAt":3},
                {"path":"/synthetic.txt","start":4,"end":6,"memo":"별도 메모","createdAt":4}]
        }"""
        val payload = BackupPayload.parse(fixture)
        val oldBookmark = payload.bookmarks[0].copy(id = 51)
        val oldHighlight = payload.highlights[0].copy(id = 71)
        val newBookmarks = payload.missingBookmarks(listOf(oldBookmark))
        val newHighlights = payload.missingHighlights(listOf(oldHighlight))
        assertEquals(listOf(payload.bookmarks[1]), newBookmarks)
        assertEquals(listOf(payload.highlights[1]), newHighlights)
        assertTrue(payload.missingBookmarks(listOf(oldBookmark, newBookmarks.single().copy(id = 52))).isEmpty())
        assertTrue(payload.missingHighlights(listOf(oldHighlight, newHighlights.single().copy(id = 72))).isEmpty())
    }

    @Test fun keepsOrdinaryRowsAndOldMarksWithoutTimestampsRoundTripStable() {
        val source = """{
            "settings":{"theme_mode":"dark"},
            "progress":[{"path":"/synthetic.txt","offset":100}],
            "favorites":[{"path":"/synthetic.txt","name":"시험"}],
            "bookmarks":[{"path":"/synthetic.txt","offset":88}, {"path":"/synthetic.txt","offset":88}],
            "highlights":[{"path":"/synthetic.txt","start":4,"end":6}]
        }"""
        val p = BackupPayload.parse(source)
        assertEquals("dark", p.settings?.get("theme_mode"))
        assertEquals(100, p.progress.single().offset)
        assertEquals("시험", p.favorites.single().name)
        val earliestMarks = p.missingBookmarks(emptyList())
        assertEquals(1, earliestMarks.size)
        assertTrue(BackupPayload.parse(source).missingBookmarks(earliestMarks).isEmpty())
        assertTrue(BackupPayload.parse(source).missingHighlights(p.highlights).isEmpty())
    }

    @Test fun exportedQuotedStringsPreserveMultilineLabelsAndControlCharacters() {
        val label = "첫줄\n둘째줄\t\"quote\"\\slash\r끝"
        val quoted = BackupPayload.quote(label)
        assertFalse(quoted.contains('\n'))
        val parsed = BackupPayload.parse("""{"bookmarks":[{"path":"/synthetic.txt","label":$quoted}]}""")
        assertEquals(label, parsed.bookmarks.single().label)
    }

    @Test fun outputFailureCannotReportSuccessfulExport() {
        val json = """{"sample":"한글"}"""
        assertTrue(runCatching { writeBackupFile(null, json) }.isFailure)
        val bad = object : OutputStream() {
            override fun write(b: Int) { throw IOException("synthetic output failure") }
        }
        assertTrue(runCatching { writeBackupFile(bad, json) }.isFailure)
        val closeFails = object : ByteArrayOutputStream() {
            override fun close() { throw IOException("synthetic close failure") }
        }
        assertTrue(runCatching { writeBackupFile(closeFails, json) }.isFailure)
        val good = ByteArrayOutputStream()
        writeBackupFile(good, json)
        assertEquals(json, good.toByteArray().toString(Charsets.UTF_8))
    }
}

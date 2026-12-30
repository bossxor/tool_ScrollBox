package com.bossxor.scrollbox.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TextLoaderTest {
    @get:Rule val scratch = TemporaryFolder()

    @Test fun detectCharsetPrefersUtf8BomAndFallsBackWhenReplacementCharsDominate() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "한글".toByteArray(Charsets.UTF_8)
        assertEquals(Charsets.UTF_8, TextLoader.detectCharset(bom))
        assertEquals(Charsets.UTF_8, TextLoader.detectCharset("plain ascii".toByteArray(Charsets.UTF_8)))
        val eucKr = Charset.forName("EUC-KR")
        val korean = "가나다라마바사아자차카타파하".toByteArray(eucKr)
        assertEquals(eucKr, TextLoader.detectCharset(korean))
    }

    @Test fun loadHonorsExplicitEncodingAndAutoPath() {
        val file = scratch.newFile("sample.txt")
        file.writeBytes("한글".toByteArray(Charset.forName("EUC-KR")))
        assertEquals("한글", TextLoader.load(file, "euc-kr"))
        assertEquals("한글", TextLoader.load(file, "auto"))
    }

    @Test fun loadEpubConcatenatesHtmlChaptersAndRejectsArchivesWithoutThem() {
        val book = scratch.newFile("sample.epub")
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("META-INF/container.xml"))
            zip.write("<container/>".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OEBPS/ch1.xhtml"))
            zip.write("<html><body><h1>첫째</h1><p>본문</p></body></html>".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("OEBPS/ignore.css"))
            zip.write("body{}".toByteArray())
            zip.closeEntry()
        }
        book.writeBytes(bytes.toByteArray())
        val text = TextLoader.loadEpub(book)
        assertTrue(text.contains("첫째"))
        assertTrue(text.contains("본문"))
        assertFalse(text.contains("<h1>"))
        assertFalse(text.contains("body{}"))

        val empty = scratch.newFile("empty.epub")
        ZipOutputStream(empty.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("only.txt"))
            zip.write("no chapters".toByteArray())
            zip.closeEntry()
        }
        try {
            TextLoader.loadEpub(empty)
            throw AssertionError("expected IOException")
        } catch (_: IOException) {
            // expected
        }
    }
}

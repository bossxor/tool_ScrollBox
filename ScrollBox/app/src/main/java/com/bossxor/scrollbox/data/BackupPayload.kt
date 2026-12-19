package com.bossxor.scrollbox.data

import org.json.JSONObject
import org.json.JSONTokener
import java.io.OutputStream

internal data class BackupPayload(
    val settings: Map<String, Any?>?,
    val progress: List<ReadingProgress>,
    val bookmarks: List<Bookmark>,
    val favorites: List<Favorite>,
    val highlights: List<Highlight>,
) {
    fun missingBookmarks(existing: List<Bookmark>): List<Bookmark> {
        val known = existing.mapTo(hashSetOf()) { it.copy(id = 0) }
        return bookmarks.filter { known.add(it) }
    }

    fun missingHighlights(existing: List<Highlight>): List<Highlight> {
        val known = existing.mapTo(hashSetOf()) { it.copy(id = 0) }
        return highlights.filter { known.add(it) }
    }

    companion object {
        private val sections = listOf("settings", "progress", "bookmarks", "favorites", "highlights")
        fun quote(value: String): String = JSONObject.quote(value)

        // Materialize and validate all present sections before any restore side effects.
        fun parse(json: String): BackupPayload {
            require('\u0000' !in json) { "Invalid backup text" }
            val parser = JSONTokener(json)
            val root = parser.nextValue() as? JSONObject ?: throw IllegalArgumentException("Not a ScrollBox backup")
            while (parser.more()) {
                require(parser.next() in " \t\r\n") { "Unexpected text after the backup" }
            }
            require(sections.any(root::has)) { "Not a ScrollBox backup" }
            val settings = if (root.has("settings")) {
                val prefs = root.getJSONObject("settings")
                prefs.keys().asSequence().associateWith { prefs.get(it) }
            } else null
            fun <T> rows(name: String, read: (JSONObject) -> T): List<T> {
                if (!root.has(name)) return emptyList()
                val array = root.getJSONArray(name)
                return List(array.length()) { i -> read(array.getJSONObject(i)) }
            }
            return BackupPayload(
                settings = settings,
                progress = rows("progress") {
                    ReadingProgress(
                        path = it.getString("path"),
                        offset = it.optInt("offset"),
                        pageMode = it.optString("pageMode", "scroll"),
                        encoding = it.optString("encoding", "auto"),
                        lastOpened = it.optLong("lastOpened", System.currentTimeMillis()),
                        percent = it.optDouble("percent", 0.0).toFloat(),
                    )
                },
                bookmarks = rows("bookmarks") {
                    Bookmark(
                        path = it.getString("path"),
                        offset = it.optInt("offset"),
                        label = it.optString("label"),
                        // Backups from older readers sometimes omit this field. A stable
                        // default prevents an extra mark on each import of the same file.
                        createdAt = it.optLong("createdAt", 0L),
                    )
                },
                favorites = rows("favorites") {
                    Favorite(it.getString("path"), it.optString("name"), it.optLong("addedAt", System.currentTimeMillis()))
                },
                highlights = rows("highlights") {
                    Highlight(
                        path = it.getString("path"),
                        start = it.optInt("start"),
                        end = it.optInt("end"),
                        color = it.optLong("color", 0xFFFFFF00),
                        memo = it.optString("memo"),
                        createdAt = it.optLong("createdAt", 0L),
                    )
                },
            )
        }
    }
}

internal fun writeBackupFile(output: OutputStream?, json: String) {
    checkNotNull(output).use { it.write(json.toByteArray(Charsets.UTF_8)) }
}

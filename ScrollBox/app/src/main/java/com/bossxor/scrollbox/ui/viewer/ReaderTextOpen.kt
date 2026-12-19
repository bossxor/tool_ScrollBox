package com.bossxor.scrollbox.ui.viewer

import kotlinx.coroutines.CancellationException
import java.io.IOException

internal data class ReaderTextDocument(val text: String, val encoding: String) {
    suspend fun reopenWith(nextEncoding: String, read: suspend () -> String?): ReaderTextDocument =
        openReaderText(nextEncoding, read) ?: this
}

// A null stream is not an empty file. Keep the two distinct for the viewer.
internal suspend fun openReaderText(
    encoding: String,
    read: suspend () -> String?,
): ReaderTextDocument? = try {
    read()?.let { ReaderTextDocument(it, encoding) }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    // A document provider's grant can be revoked while the reader is open.
    null
}

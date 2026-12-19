package com.bossxor.scrollbox.ui.viewer

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class ReadingNavigationTest {
    @Test fun scrollPageOverlapsVisibleViewportRatherThanJumpingAcrossBook() {
        assertEquals(740, ScrollReadingPosition.pageTarget(200, 12000, 600, 1))
        assertEquals(200, ScrollReadingPosition.pageTarget(740, 12000, 600, -1))
        assertEquals(90, ScrollReadingPosition.pageTarget(0, 12000, 100, 1))
        assertEquals(12000, ScrollReadingPosition.pageTarget(11800, 12000, 600, 1))
        assertEquals(0, ScrollReadingPosition.pageTarget(90, 12000, 600, -1))
        assertEquals(50, ScrollReadingPosition.pageTarget(50, Int.MAX_VALUE, 0, 1))
        assertEquals(0, ScrollReadingPosition.pageTarget(0, 0, 600, 1))
    }

    @Test fun progressUsesScrollRangeAndClamps() {
        assertEquals(0.25f, ScrollReadingPosition.fraction(3000, 12000), 0f)
        assertEquals(1f, ScrollReadingPosition.fraction(12001, 12000), 0f)
        assertEquals(0f, ScrollReadingPosition.fraction(-1, 12000), 0f)
        assertEquals(0f, ScrollReadingPosition.fraction(0, 0), 0f)
        assertEquals(0f, ScrollReadingPosition.fraction(42, Int.MAX_VALUE), 0f)
    }

    @Test fun deliberateLeaveWaitsForDelayedWrite() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        val job = launch {
            leaveAfterReadingCheckpoint(
                persist = { started.complete(Unit); release.await(); events.add("saved") },
                leave = { events.add("left") },
                onSaveFailure = { fail("unexpected save failure") }
            )
        }
        started.await()
        yield()
        assertTrue(events.isEmpty())
        release.complete(Unit)
        job.join()
        assertEquals(listOf("saved", "left"), events)
    }

    @Test fun failedWriteDoesNotLeaveSilentlyAndCancellationStaysCancellation() = runBlocking {
        val events = mutableListOf<String>()
        leaveAfterReadingCheckpoint(
            persist = { error("synthetic database failure") },
            leave = { events.add("left") },
            onSaveFailure = { events.add("failed") }
        )
        assertEquals(listOf("failed"), events)
        try {
            leaveAfterReadingCheckpoint(
                persist = { throw kotlinx.coroutines.CancellationException("fixture cancelled") },
                leave = { fail("navigated after cancellation") },
                onSaveFailure = { fail("classified cancellation as save failure") }
            )
            fail("cancellation must propagate")
        } catch (_: kotlinx.coroutines.CancellationException) {
            // expected
        }
    }
}

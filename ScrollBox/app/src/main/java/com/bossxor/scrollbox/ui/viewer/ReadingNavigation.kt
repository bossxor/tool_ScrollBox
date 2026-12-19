package com.bossxor.scrollbox.ui.viewer

import kotlinx.coroutines.CancellationException

internal object ScrollReadingPosition {
    fun pageTarget(current: Int, max: Int, viewport: Int, direction: Int): Int {
        if (viewport <= 0 || max == Int.MAX_VALUE) return current
        if (max <= 0) return 0
        val step = (viewport * 9L / 10L).coerceAtLeast(1)
        val sign = direction.compareTo(0)
        return (current + sign * step).coerceIn(0L, max.toLong()).toInt()
    }

    fun fraction(current: Int, max: Int): Float =
        if (max <= 0 || max == Int.MAX_VALUE) 0f else current.coerceIn(0, max).toFloat() / max
}

internal suspend fun leaveAfterReadingCheckpoint(
    persist: suspend () -> Unit,
    leave: () -> Unit,
    onSaveFailure: () -> Unit,
) {
    try {
        persist()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        onSaveFailure()
        return
    }
    leave()
}

package com.pace.elite

import kotlin.math.abs

/** Keep all hit tests on the same elapsed-time axis as the plot, including non-uniform samples. */
internal fun chartFractions(size: Int, positions: List<Float>?): List<Float> = List(size) { index ->
    positions?.getOrNull(index)?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
        ?: if (size == 1) .5f else index.toFloat() / (size - 1)
}

/** One touch owns either horizontal chart inspection or vertical page scrolling, never both. */
internal class ChartScrub(
    private val before: Int?,
    private val first: Int,
    private val slop: Float
) {
    var horizontal = false
        private set
    var selection: Int? = first
        private set

    /** A false result leaves this touch to the scroll container. */
    fun move(dx: Float, dy: Float, nearest: Int, released: Boolean): Boolean {
        if (!horizontal && dx * dx + dy * dy >= slop * slop) {
            if (abs(dy) >= abs(dx)) {
                cancel()
                return false
            }
            horizontal = true
        }
        selection = when {
            horizontal -> nearest
            released && before == first -> null
            else -> first
        }
        return true
    }

    fun cancel() { selection = before }
}

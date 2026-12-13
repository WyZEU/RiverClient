package dev.wyz.clientcore.ui.screen

import kotlin.math.min

/** The inspector reads down each column. Cards and search results read across each row. */
class ModuleLayout(
    cards: Boolean,
    width: Int,
    height: Int,
    count: Int,
    private val downFirst: Boolean
) {
    val gap = if (cards) 5 else 8
    val columns = when {
        cards -> (width / 100).coerceIn(2, 6)
        width >= 374 -> 3
        width >= 244 -> 2
        else -> 1
    }
    val cellWidth = (width - gap * (columns - 1)) / columns
    private val rows = (count + columns - 1) / columns
    private val pageRows = if (cards) (height / 63).coerceIn(1, 4)
        else rows.coerceIn(1, (height / 15).coerceAtLeast(1))
    val stride = min(if (cards) 105 else 26, height / pageRows).coerceAtLeast(1)
    val viewport = if (cards) pageRows * stride else height / stride * stride
    val content = rows * stride

    fun row(index: Int): Int = if (downFirst && rows > 0) index % rows else index / columns
    fun index(row: Int, column: Int): Int = if (downFirst) column * rows + row else row * columns + column
}

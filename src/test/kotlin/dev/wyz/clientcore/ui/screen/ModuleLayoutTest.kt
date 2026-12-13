package dev.wyz.clientcore.ui.screen

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModuleLayoutTest {
    @Test fun `all modules fit beside the editor at scale two`() {
        for ((width, height) in listOf(388 to 275, 585 to 413)) {
            val layout = ModuleLayout(false, width, height, 51, downFirst = true)
            assertEquals(3, layout.columns)
            assertEquals(17, layout.index(0, 1))
            assertEquals(50, layout.index(16, 2))
            assertTrue(layout.content <= layout.viewport)
        }
    }

    @Test fun `cards fit four rows and preserve arrow key order`() {
        for ((width, height) in listOf(611 to 275, 879 to 413)) {
            val layout = ModuleLayout(true, width, height, 22, downFirst = false)
            assertEquals(6, layout.columns)
            assertEquals(6, layout.index(1, 0))
            assertTrue(layout.content <= layout.viewport)
        }
    }

    @Test fun `short lists and partial last rows visit each module once`() {
        for (size in listOf(0, 1, 2, 4, 17, 22, 51, 52)) {
            for ((cards, down) in listOf(false to true, false to false, true to false)) {
                for (width in listOf(220, 310, 388, 590, 879)) {
                    val layout = ModuleLayout(cards, width, 155, size, down)
                    val visited = mutableListOf<Int>()
                    assertEquals(0, layout.viewport % layout.stride)
                    for (r in 0 until layout.content / layout.stride) {
                        for (c in 0 until layout.columns) {
                            val index = layout.index(r, c)
                            if (index >= size) continue
                            assertEquals(r, layout.row(index))
                            visited.add(index)
                        }
                    }
                    assertEquals((0 until size).toList(), visited.sorted())
                }
            }
        }
    }
}

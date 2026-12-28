package dev.wyz.clientcore.ui.tooltip

import dev.wyz.clientcore.ui.ClientUi
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}

/**
 * Draws a container's contents inside the tooltip itself.
 *
 * Being part of the tooltip rather than a panel floating beside it is the whole point: the
 * tooltip already knows how to keep itself on screen, above other windows, and next to the
 * item the contents belong to. It also means anything else in the tooltip - lore, a server
 * plugin's lines - is laid out around this rather than underneath it, because the width
 * and height reported here are reserved before a single line is drawn.
 */
class ShulkerTooltipComponent(private val data: ShulkerTooltipData) : ClientTooltipComponent {

    private companion object {
        /** 16px item plus a pixel of air each side. */
        const val CELL = 18
        const val COLUMNS = 9
        const val PADDING = 1
        const val HEADER = 14
    }

    /** Cell to cell, so spacing pushes the next one along rather than shrinking this one. */
    private val pitch: Int get() = CELL + data.spacing.coerceIn(0, 4)

    // Always nine across, so every box reads the same shape; empty slots are part of it.
    private val rows: Int get() = ((data.items.size + COLUMNS - 1) / COLUMNS).coerceIn(1, data.maxRows)

    private val scale: Float get() = data.scale.coerceIn(0.5f, 1f)

    /*
      The reserved size is the scaled size, so the tooltip lays its other lines out around
      what is actually drawn. Reporting the unscaled size would leave a band of empty
      tooltip under a shrunken grid.
    */
    // The last cell contributes no trailing gap, so the panel still ends on the grid.
    private val rawWidth: Int get() = COLUMNS * pitch - data.spacing.coerceIn(0, 4) + PADDING * 2
    private val rawHeight: Int get() = HEADER + rows * pitch - data.spacing.coerceIn(0, 4) + PADDING * 2

    override fun getWidth(font: Font): Int = Math.round(rawWidth * scale)

    // getHeight only gained a Font parameter in 1.21.2 - the vanilla method used to be
    // no-arg.
//? if >=1.21.2 {
    override fun getHeight(font: Font): Int = Math.round(rawHeight * scale)
//?} else {
/*    override fun getHeight(): Int = Math.round(rawHeight * scale)
*///?}

// renderImage only gained width/height parameters in 1.21.2 (unused here either way -
// the grid draws at its own reserved size regardless of what the tooltip offers).
//? if >=26.1 {
/*    override fun extractImage(font: Font, x: Int, y: Int, width: Int, height: Int, graphics: GuiGraphics) {
        draw(font, x, y, graphics)
    }
*///?} elif >=1.21.2 {
    override fun renderImage(font: Font, x: Int, y: Int, width: Int, height: Int, graphics: GuiGraphics) {
        draw(font, x, y, graphics)
    }
//?} else {
/*    override fun renderImage(font: Font, x: Int, y: Int, graphics: GuiGraphics) {
        draw(font, x, y, graphics)
    }
*///?}

    private fun draw(font: Font, x: Int, y: Int, graphics: GuiGraphics) {
        if (scale == 1f) {
            drawGrid(font, x, y, graphics)
            return
        }
        // Scaled about the top left corner, which is where the tooltip placed us.
        val pose = graphics.pose()
//? if >=1.21.6 {
        pose.pushMatrix()
        pose.translate(x.toFloat(), y.toFloat())
        pose.scale(scale, scale)
        pose.translate(-x.toFloat(), -y.toFloat())
//?} else {
/*        pose.pushPose()
        pose.translate(x.toFloat(), y.toFloat(), 0f)
        pose.scale(scale, scale, 1f)
        pose.translate(-x.toFloat(), -y.toFloat(), 0f)
*///?}
        drawGrid(font, x, y, graphics)
//? if >=1.21.6 {
        pose.popMatrix()
//?} else {
/*        pose.popPose()
*///?}
    }

    private fun drawGrid(font: Font, x: Int, y: Int, graphics: GuiGraphics) {
        val w = rawWidth
        val h = rawHeight
        // Tinted to the dye the shulker was made with, so the box you are after is
        // recognisable before you have read a single item in it.
        val tint = if (data.tinted) data.tint and 0xFFFFFF else 0x8A8F98

        ClientUi.fillRounded(graphics, x, y, w, h, 3, 0xF0101216.toInt())
        ClientUi.fillRounded(graphics, x, y, w, HEADER, 3, (0x55 shl 24) or tint)
        graphics.fill(x, y + HEADER - 1, x + w, y + HEADER, (0xFF shl 24) or tint)

        val count = "${data.used}/27"
        val countWidth = font.width(count)
        val name = font.plainSubstrByWidth(data.title.string, w - countWidth - 14)
        graphics.drawString(font, name, x + 4, y + 3, 0xFFF3F4F6.toInt(), true)
        graphics.drawString(font, count, x + w - 4 - countWidth, y + 3, if (data.used >= 27) 0xFFFFB454.toInt() else 0xFFB6BBC6.toInt(), true)

        for (index in 0 until rows * COLUMNS) {
            val cellX = x + PADDING + (index % COLUMNS) * pitch
            val cellY = y + HEADER + PADDING + (index / COLUMNS) * pitch
            // A slot is a shade darker than the panel with a light lower edge, as in an inventory.
            graphics.fill(cellX, cellY, cellX + CELL, cellY + CELL, 0xFF23262D.toInt())
            graphics.fill(cellX, cellY, cellX + CELL - 1, cellY + CELL - 1, 0xFF15171C.toInt())
            val item = data.items.getOrNull(index) ?: continue
            if (item.isEmpty) continue
            // The item is 16 wide in an 18 cell, so one pixel of air on every side.
            graphics.renderItem(item, cellX + 1, cellY + 1)
            // Merged stacks run into the thousands, which would spill over the next slot.
            if (data.counts) graphics.renderItemDecorations(font, item, cellX + 1, cellY + 1, shortCount(item.count))
        }
    }

    /** "1.7k" from a thousand up; null leaves vanilla's own number. */
    private fun shortCount(count: Int): String? =
        if (count < 1000) null else "${count / 1000}.${count % 1000 / 100}k"
}

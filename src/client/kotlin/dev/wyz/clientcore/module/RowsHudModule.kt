package dev.wyz.clientcore.module

import dev.wyz.clientcore.compat.riverBlit
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}

/**
 * A HUD readout made of label/value rows in one panel, drawn the way the Time module
 * draws its own. A row with an empty label is a single value across the panel.
 *
 * The small info modules (pack display, server address, saturation, ...) are nothing but
 * this, so they say what to show and the drawing lives here once.
 */
abstract class RowsHudModule(
    id: String,
    displayName: String,
    description: String,
    icon: String,
    defaultX: Int,
    defaultY: Int,
    defaultEnabled: Boolean = false
) : Module(id, displayName, description, ModuleCategory.HUD, icon, defaultX, defaultY, defaultEnabled) {
    // Line layout, line spacing and label colour only where this module has more than one row / labels.
    override val rowsCanBeHorizontal: Boolean
        get() = previewRows().size > 1
    override val multiLine: Boolean
        get() = previewRows().size > 1 && !effectiveStyle().layoutHorizontal
    override val styleOpts: Set<StyleOpt>
        get() = if (previewRows().any { it.first.isNotEmpty() }) super.styleOpts else super.styleOpts - StyleOpt.LABEL

    /** What to show right now, or an empty list to draw nothing. */
    protected abstract fun rows(client: Minecraft): List<Pair<String, String>>

    /** What the HUD editor shows when there is no world to read from. */
    protected abstract fun previewRows(): List<Pair<String, String>>

    /** A small square picture before the rows (a server's icon), or null for none. */
    protected open fun leadingIcon(client: Minecraft): dev.wyz.clientcore.compat.McId? = null

    override fun render(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        drawRows(client, graphics, rows(client), leadingIcon(client))
    }

    override fun renderEditorPreview(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        drawRows(client, graphics, previewRows(), null)
    }

    private fun drawRows(client: Minecraft, graphics: GuiGraphics, rows: List<Pair<String, String>>, icon: dev.wyz.clientcore.compat.McId?) {
        if (rows.isEmpty()) return
        if (icon == null && effectiveStyle().layoutHorizontal) {
            drawRowsInLine(client.font, graphics, rows)
            return
        }
        val font = client.font
        val st = effectiveStyle()
        val pad = st.padding.coerceIn(2, 20)
        val gap = 6
        val lineH = font.lineHeight + 2 + st.spacing
        // The icon is as tall as one line of text, with a small gap before the text.
        val iconSize = font.lineHeight + 1
        val iconW = if (icon != null) iconSize + 4 else 0
        val labelW = rows.filter { it.first.isNotEmpty() }.maxOfOrNull { font.width(it.first) } ?: 0
        val rowW = rows.maxOf { (label, value) ->
            if (label.isEmpty()) font.width(value) else labelW + gap + font.width(value)
        }
        val w = pad + 4 + iconW + rowW + pad
        val h = pad * 2 + rows.size * lineH - 2

        drawPillBackground(graphics, w, h)
        if (icon != null) {
            graphics.riverBlit(icon, x + pad + 4, y + pad - 1, 0f, 0f, iconSize, iconSize, 64, 64, 64, 64)
        }
        val value = panelTextColor()
        val lx = x + pad + 4 + iconW
        rows.forEachIndexed { i, (label, text) ->
            val ly = y + pad + i * lineH
            if (label.isEmpty()) {
                graphics.drawString(font, text, lx, ly, value, st.textShadow)
            } else {
                graphics.drawString(font, label, lx, ly, labelColor, st.textShadow)
                graphics.drawString(font, text, lx + labelW + gap, ly, value, st.textShadow)
            }
        }
    }
}

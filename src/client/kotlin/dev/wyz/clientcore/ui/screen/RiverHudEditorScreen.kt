package dev.wyz.clientcore.ui.screen

import dev.wyz.clientcore.RiverRuntime
import dev.wyz.clientcore.hud.HudLayout
import dev.wyz.clientcore.hud.VanillaHud
import dev.wyz.clientcore.hud.VanillaHudPart
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.ui.ClientUi
import dev.wyz.clientcore.ui.RiverIcons
import dev.wyz.clientcore.ui.RiverScreen
import dev.wyz.clientcore.ui.menu.RiverMainMenu
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import net.minecraft.client.gui.screens.Screen
//? if >=1.21.9 {
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
//?} else {
/**///?}
import net.minecraft.network.chat.Component
//? if >=26.3 {
/*import dev.wyz.clientcore.compat.GLFW
*///?} else {
import org.lwjgl.glfw.GLFW
//?}
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Drag-and-drop HUD layout editor. Elements snap to screen edges, centre lines,
 * and to each other's edges/centres (nearest alignment wins)
 * with visible alignment guides; positions save into the active profile. Selecting
 * an element opens its settings in a panel on the side of the screen away from it.
 */
class RiverHudEditorScreen(private val parent: Screen?) : Screen(Component.literal("HUD Editor")), RiverScreen {

    /** The editor has to show the HUD at exactly the scale the game draws it at. */
    override fun capsGuiScale(): Boolean = false

    private var selected: Module? = null
    private var pickerOpen = false
    private var listScroll = 0
    private var maxListScroll = 0
    private val elements by lazy {
        ModuleRegistry.all.filter { it.showInMenu && !it.comingSoon && it.acceptsDraggablePosition() }
            .sortedBy { it.displayName.lowercase() }
    }

    /*
      The selected element's settings, in a panel on the side of the screen away from it, so
      a colour or a size can be changed while the element itself stays in view. Before
      (0.3.0) the cog left the editor for the menu and you had to come back to see the result.
    */
    private val settingsPanel = dev.wyz.clientcore.ui.widget.SettingsPanel { selected?.settings() ?: emptyList() }
    private var sideRect = intArrayOf(0, 0, 0, 0)
    private var sideBodyTop = 0
    private var sideBodyBottom = 0

    private fun overSide(mx: Double, my: Double): Boolean =
        (selected != null || pickerOpen) && mx >= sideRect[0] && mx <= sideRect[2] && my >= sideRect[1] && my <= sideRect[3]
    private var dragging: Module? = null
    private var dragOffsetX = 0
    private var dragOffsetY = 0

    /**
     * Corner-drag resize.
     *
     * Scrolling to resize works but is invisible - nothing on screen says it is
     * possible. Grabbing the bottom-right corner is what every editor does, so the
     * handle is drawn on the selected module and dragging it scales from the size
     * the drag started at.
     */
    private var resizing: Module? = null
    private var resizeStartScale = 100
    private var resizeStartDist = 1.0

    /** Side of the square grab handle, in GUI pixels. */
    private val handleSize = 7

//? if >=1.21.9 {
     // Square grab handle on the module's bottom-right corner.
     // Drawn only on the selected module so the editor does not turn into a grid of
     // handles, and brightened on hover so it is obvious it can be taken hold of.
    private fun drawResizeHandle(g: GuiGraphics, module: Module, mw: Int, mh: Int, mx: Double, my: Double) {
//?} else {
/*    // True when (mx,my) is inside the resize handle of [module].
    private fun overHandle(module: Module, mw: Int, mh: Int, mx: Double, my: Double): Boolean {
*///?}
        val hx = module.x + mw - handleSize / 2
        val hy = module.y + mh - handleSize / 2
//? if >=1.21.9 {
        val hot = overHandle(module, mw, mh, mx, my) || resizing === module
        val fill = if (hot) ClientUi.ACCENT_B else ClientUi.alpha(ClientUi.ACCENT_B, 0.75f)
        g.fill(hx, hy, hx + handleSize, hy + handleSize, fill)
        g.fill(hx, hy, hx + handleSize, hy + 1, ClientUi.alpha(ClientUi.TEXT, 0.55f))
        g.fill(hx, hy, hx + 1, hy + handleSize, ClientUi.alpha(ClientUi.TEXT, 0.55f))
//?} else {
/*        val pad = 3
        return mx >= hx - pad && mx <= hx + handleSize + pad &&
               my >= hy - pad && my <= hy + handleSize + pad
*///?}
    }

    /**
     * Distance from the module's anchor to the cursor.
     *
     * Modules scale about their (x, y) anchor, so the ratio of this distance
     * before and during the drag is exactly the ratio to scale by - which makes
     * the corner follow the mouse instead of drifting away from it.
     */
    private fun handleDistance(module: Module, mx: Double, my: Double): Double {
        val dx = mx - module.x
        val dy = my - module.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

//? if >=1.21.9 {
    // True when (mx,my) is inside the resize handle of [module].
    private fun overHandle(module: Module, mw: Int, mh: Int, mx: Double, my: Double): Boolean {
//?} else {
/*     // Square grab handle on the module's bottom-right corner.
     // Drawn only on the selected module so the editor does not turn into a grid of
     // handles, and brightened on hover so it is obvious it can be taken hold of.
    private fun drawResizeHandle(g: GuiGraphics, module: Module, mw: Int, mh: Int, mx: Double, my: Double) {
*///?}
        val hx = module.x + mw - handleSize / 2
        val hy = module.y + mh - handleSize / 2
//? if >=1.21.9 {
        val pad = 3
        return mx >= hx - pad && mx <= hx + handleSize + pad &&
               my >= hy - pad && my <= hy + handleSize + pad
//?} else {
/*        val hot = overHandle(module, mw, mh, mx, my) || resizing === module
        val fill = if (hot) ClientUi.ACCENT_B else ClientUi.alpha(ClientUi.ACCENT_B, 0.75f)
        g.fill(hx, hy, hx + handleSize, hy + handleSize, fill)
        g.fill(hx, hy, hx + handleSize, hy + 1, ClientUi.alpha(ClientUi.TEXT, 0.55f))
        g.fill(hx, hy, hx + 1, hy + handleSize, ClientUi.alpha(ClientUi.TEXT, 0.55f))
*///?}
    }
    private var guideX = -1
    private var guideY = -1
    private var resetArmedAt = 0L
    private var snapEnabled = true
    private var quickModule: Module? = null



    private class Hit(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val onClick: () -> Unit)

    private val hits = ArrayList<Hit>()

    private fun hit(x: Int, y: Int, w: Int, h: Int, onClick: () -> Unit) {
        hits.add(Hit(x, y, x + w, y + h, onClick))
    }

    /**
     * Only enabled elements appear in the editor; disabled ones vanish from the layout. The
     * game's own parts come first, so River's elements win where the two overlap.
     */
    private fun editableModules(): List<Module> =
        VanillaHud.editable(net.minecraft.client.Minecraft.getInstance()) +
            ModuleRegistry.all.filter { it.acceptsDraggablePosition() && it.enabled }

    /** Dev screenshots only: open with [module] selected. */
    fun selectForDevShot(module: Module?) = select(module)
    internal fun showElementsForDevShot() { pickerOpen = true }

    private fun select(module: Module?) {
        pickerOpen = false
        if (selected !== module) {
            settingsPanel.scrollToTop()
            settingsPanel.resetTransientState()
        }
        selected = module
    }

//? if >=26.1 {
/*    override fun extractRenderState(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
*///?} else {
    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
//?}
        ClientUi.beginFrame()
        hits.clear()

        val client = minecraft ?: return
        // Very light veil so the real world stays clearly visible for placement.
        // When there is no world (opened from a menu), renderBackground drew the
        // panorama instead, so keep this subtle either way.
        g.fillGradient(0, 0, width, height, 0x22050608, 0x33050608)

        // Keep un-placed elements flowing in their stacks.
        HudLayout.apply(client, includeDisabled = false)
        // Turning Game HUD off takes its parts out of the editor.
        selected?.let { if (!it.enabled || (it is VanillaHudPart && it !in VanillaHud.editable(client))) select(null) }

        val snapMargin = 4

        // Safe-area frame
        ClientUi.drawRoundedBorder(g, snapMargin - 1, snapMargin - 1, width - snapMargin * 2 + 2, height - snapMargin * 2 + 2, 6, ClientUi.alpha(ClientUi.BORDER, 0.35f))

        // Alignment guides while dragging
        if (dragging != null) {
            if (guideX >= 0) g.fill(guideX, 0, guideX + 1, height, ClientUi.alpha(ClientUi.ACCENT_B, 0.85f))
            if (guideY >= 0) g.fill(0, guideY, width, guideY + 1, ClientUi.alpha(ClientUi.ACCENT_B, 0.85f))
        }

        val editing = dragging != null || resizing != null
        var hoveredModule: Module? = null
        var dockClear = true
        val modules = editableModules()
        modules.forEach { module ->
            val (mw, mh) = module.editorApproximateSize(client)
            val hovered = mouseX in module.x until module.x + mw && mouseY in module.y until module.y + mh &&
                !overSide(mouseX.toDouble(), mouseY.toDouble())
            val isSelected = selected === module
            val isDragging = dragging === module

            ClientUi.menuFrame = false
            try {
                module.renderScaled(g) { module.renderEditorPreview(client, g, partialTick) }
            } finally {
                ClientUi.menuFrame = true
            }

            if (isSelected && module !is VanillaHudPart) drawResizeHandle(g, module, mw, mh, mouseX.toDouble(), mouseY.toDouble())

            val border = when {
                isDragging -> ClientUi.ACCENT_B
                isSelected -> ClientUi.alpha(ClientUi.ACCENT_B, 0.85f)
                hovered -> ClientUi.alpha(ClientUi.BORDER_STRONG, 0.8f)
                else -> ClientUi.alpha(ClientUi.BORDER, 0.55f)
            }
            ClientUi.drawRoundedBorder(g, module.x - 3, module.y - 3, mw + 6, mh + 6, 6, border)
            if (hovered) hoveredModule = module
            if (module !is VanillaHudPart && module.x < width / 2 + 66 && module.x + mw > width / 2 - 66 &&
                module.y < height / 2 + 64 && module.y + mh > height / 2 - 64) dockClear = false
        }

        ClientUi.withOverlayLayer(g) {
            if (!editing && !pickerOpen && selected == null) {
                val previous = quickModule?.takeIf { it.enabled }
                val quick = previous?.takeIf { overQuick(it, mouseX, mouseY) } ?: hoveredModule
                quickModule = quick
                quick?.let { drawQuickActions(g, it, mouseX, mouseY) }
                if (dockClear) drawDock(g, mouseX, mouseY) else drawTopBar(g, mouseX, mouseY)
            } else {
                quickModule = null
                if (!editing) drawTopBar(g, mouseX, mouseY)
            }
            if (pickerOpen) drawElements(g, mouseX, mouseY)
            else selected?.let { drawSidePanel(g, client, it, mouseX, mouseY) }
        }
    }

    /** Choose an element without leaving the world or hunting for its current position. */
    private fun drawElements(g: GuiGraphics, mouseX: Int, mouseY: Int) {
        val w = min(218, width - 16)
        val x = (width - w) / 2
        val y = 44
        val rowH = 24
        val visible = ((height - y - 16) / rowH).coerceIn(1, maxOf(1, elements.size))
        val h = visible * rowH + 8
        sideRect = intArrayOf(x, y, x + w, y + h)
        maxListScroll = maxOf(0, elements.size - visible)
        listScroll = listScroll.coerceIn(0, maxListScroll)
        ClientUi.drawPanel(g, x, y, w, h)
        ClientUi.fillRounded(g, x, y, w, h, ClientUi.RADIUS_PANEL, ClientUi.alpha(ClientUi.PANEL_SOFT, 0.94f))
        for (index in 0 until visible) {
            val module = elements.getOrNull(listScroll + index) ?: break
            val top = y + 4 + index * rowH
            val hovered = mouseX in x + 4 until x + w - 10 && mouseY in top until top + rowH
            if (hovered) ClientUi.fillRounded(g, x + 4, top, w - 14, rowH, ClientUi.RADIUS_BUTTON, ClientUi.PANEL_ALT)
            RiverIcons.draw(g, module.icon, x + 12, top + 6, 12, if (module.enabled) ClientUi.ACCENT_B else ClientUi.MUTED)
            g.drawString(font, trimTo(module.displayName, w - 94), x + 32, top + 8, ClientUi.TEXT, false)
            val toggleX = x + w - 52
            ClientUi.drawMinimalToggle(g, toggleX, top + 5, module.enabled, hovered && mouseX >= toggleX - 4, "editor:" + module.id)
            hit(x + 4, top, w - 61, rowH - 1) {
                module.enabled = true
                select(module)
            }
            hit(toggleX - 4, top, 45, rowH - 1) { module.enabled = !module.enabled }
        }
        ClientUi.drawScrollbar(g, x + w - 8, y + 4, h - 8, elements.size * rowH, h - 8, listScroll * rowH)
    }

    /** The selected element's settings, on whichever side of the screen it is not on. */
    private fun drawSidePanel(g: GuiGraphics, client: net.minecraft.client.Minecraft, module: Module, mouseX: Int, mouseY: Int) {
        val (mw, _) = module.editorApproximateSize(client)
        val pw = min(252, (width * 0.44f).roundToInt())
        val top = 48
        val ph = height - top - 8
        if (ph < 80) return
        val onLeft = module.x + mw / 2 > width / 2
        val px = if (onLeft) 8 else width - pw - 8
        sideRect = intArrayOf(px, top, px + pw, top + ph)
        ClientUi.drawPanel(g, px, top, pw, ph)

        dev.wyz.clientcore.ui.RiverText.drawBold(g, font, trimTo(module.displayName, pw - 83), px + 10, top + 9, ClientUi.TEXT, false)
        g.drawString(font, trimTo(module.description, pw - 20), px + 10, top + 24, ClientUi.MUTED, false)
        // The game's own parts have no switch: Game HUD is what turns moving them on.
        if (module !is VanillaHudPart) {
            val toggleX = px + pw - 64
            val overToggle = mouseX in toggleX - 3..toggleX + 37 && mouseY in top + 3..top + 22
            ClientUi.drawMinimalToggle(g, toggleX, top + 6, module.enabled, overToggle, "editor:" + module.id)
            hit(toggleX - 3, top + 3, 40, 19) {
                module.enabled = false
                select(null)
                RiverRuntime.saveConfig()
            }
        }
        val closeX = px + pw - 22
        val closeHovered = mouseX in closeX..(closeX + 14) && mouseY in (top + 6)..(top + 20)
        RiverIcons.draw(g, "x", closeX + 2, top + 8, 10, if (closeHovered) ClientUi.TEXT else ClientUi.MUTED)
        hit(closeX, top + 6, 14, 14) { select(null) }
        g.fill(px + 1, top + 38, px + pw - 1, top + 39, ClientUi.BORDER)

        sideBodyTop = top + 40
        sideBodyBottom = top + ph - 4
        settingsPanel.render(g, font, px + 2, sideBodyTop, pw - 4, sideBodyBottom - sideBodyTop, mouseX, mouseY)
    }

    private fun trimTo(text: String, maxWidth: Int): String {
        if (font.width(text) <= maxWidth) return text
        var t = text
        while (t.isNotEmpty() && font.width("$t…") > maxWidth) t = t.dropLast(1)
        return "$t…"
    }

    private fun quickBounds(module: Module): IntArray {
        val (_, mh) = module.editorApproximateSize(net.minecraft.client.Minecraft.getInstance())
        val w = font.width(module.displayName) + 52
        val x = module.x.coerceIn(2, maxOf(2, width - w - 2))
        val y = if (module.y + mh + 26 < height) module.y + mh + 5 else maxOf(2, module.y - 24)
        return intArrayOf(x, y, w)
    }

    private fun overQuick(module: Module, mx: Int, my: Int): Boolean {
        val (x, y, w) = quickBounds(module)
        return mx in x..x + w && my in y - 6..y + 25
    }

    private fun drawQuickActions(g: GuiGraphics, module: Module, mx: Int, my: Int) {
        val (x, y, w) = quickBounds(module)
        ClientUi.fillRounded(g, x, y, w, 19, ClientUi.RADIUS_BUTTON, ClientUi.PANEL)
        g.drawString(font, module.displayName, x + 6, y + 6, ClientUi.TEXT, false)
        val edit = x + w - 40
        val hide = x + w - 20
        RiverIcons.draw(g, "gear", edit + 4, y + 4, 11, if (mx in edit until hide && my in y..y + 19) ClientUi.ACCENT_B else ClientUi.MUTED)
        val part = module is VanillaHudPart
        RiverIcons.draw(g, if (part) "reset" else "x", hide + 4, y + 4, 11, if (mx in hide..hide + 20 && my in y..y + 19) ClientUi.DANGER else ClientUi.MUTED)
        hit(x, y, w - 21, 19) { select(module) }
        hit(hide, y, 20, 19) {
            if (part) module.resetPosition() else module.enabled = false
            quickModule = null
        }
    }

    private fun resetLayout() {
        val now = System.currentTimeMillis()
        if (now - resetArmedAt < 3000) {
            ModuleRegistry.all.filter { it.acceptsDraggablePosition() }.forEach { it.resetPosition() }
            VanillaHud.parts.forEach { it.resetPosition() }
            resetArmedAt = 0
        } else resetArmedAt = now
    }

    /** Keep the middle of the world free whenever a widget occupies it. */
    private fun drawDock(g: GuiGraphics, mx: Int, my: Int) {
        val x = width / 2 - 58
        val y = height / 2 - 4
        RiverMainMenu.drawBrand(g, width / 2 - 20, y - 46, 40)
        ClientUi.drawPanel(g, x, y, 116, 28, shadowSize = 7f)
        val widthLabel = font.width("Modules")
        val left = x + (116 - widthLabel - 17) / 2
        val over = mx in x until x + 116 && my in y until y + 28
        RiverIcons.draw(g, "grid", left, y + 8, 12, if (over) ClientUi.ACCENT_B else ClientUi.TEXT)
        g.drawString(font, "Modules", left + 17, y + 10, ClientUi.TEXT, false)
        hit(x, y, 116, 28) {
            if (parent is RiverMenuScreen) onClose() else minecraft?.setScreen(RiverMenuScreen(parent))
        }
        val ty = y + 33
        var hint = ""
        fun action(i: Int, icon: String, label: String, active: Boolean = false, click: () -> Unit) {
            val bx = x + i * 30
            val hovered = mx in bx until bx + 26 && my in ty until ty + 26
            ClientUi.drawPanel(g, bx, ty, 26, 26, ClientUi.RADIUS_BUTTON, shadowSize = 5f)
            if (hovered) hint = label
            RiverIcons.draw(g, icon, bx + 7, ty + 7, 12, if (active || hovered) ClientUi.ACCENT_B else ClientUi.TEXT)
            hit(bx, ty, 26, 26, click)
        }
        val armed = System.currentTimeMillis() - resetArmedAt < 3000
        action(0, "plus", "Elements") { pickerOpen = true }
        action(1, "reset", if (armed) "Confirm reset" else "Reset positions", armed) { resetLayout() }
        action(2, "layout", if (snapEnabled) "Snapping on" else "Snapping off", snapEnabled) { snapEnabled = !snapEnabled }
        action(3, "x", "Done") { onClose() }
        if (hint.isNotEmpty()) {
            val tw = font.width(hint)
            ClientUi.fillRounded(g, (width - tw) / 2 - 5, ty + 30, tw + 10, 16, ClientUi.RADIUS_BUTTON, ClientUi.PANEL)
            g.drawString(font, hint, (width - tw) / 2, ty + 34, ClientUi.TEXT, false)
        }
    }

    private fun drawTopBar(g: GuiGraphics, mouseX: Int, mouseY: Int) {
        val resetArmed = System.currentTimeMillis() - resetArmedAt < 3000
        val resetLabel = if (resetArmed) "Confirm" else "Reset"
        val doneLabel = "Done"
        val pad = 8
        val gap = 6
        val btnH = 18
        val barH = 30
        val resetW = font.width("Confirm") + 16
        val doneW = font.width(doneLabel) + 16
        val iconGap = 6
        val labelW = 12 + iconGap + font.width("HUD Editor")

        val pickerW = font.width("Elements") + 18
        val barW = pad + labelW + 12 + pickerW + gap + resetW + gap + doneW + pad
        val barX = (width - barW) / 2
        val barY = 8
        ClientUi.drawPanel(g, barX, barY, barW, barH)

        if (dev.wyz.clientcore.ui.menu.SeasonalFx.decorated()) {
            dev.wyz.clientcore.ui.menu.SeasonalFx.drawSeasonIcon(g, barX + pad - 2, barY + (barH - 16) / 2, 16)
        } else {
            RiverIcons.draw(g, "layout", barX + pad, barY + (barH - 12) / 2, 12, ClientUi.ACCENT_B)
        }
        g.drawString(font, "HUD Editor", barX + pad + 12 + iconGap, barY + (barH - font.lineHeight) / 2, ClientUi.TEXT, true)

        val btnY = barY + (barH - btnH) / 2
        val pickerX = barX + pad + labelW + 12
        val overPicker = mouseX in pickerX..pickerX + pickerW && mouseY in btnY..btnY + btnH
        ClientUi.drawFlatButton(g, font, pickerX, btnY, pickerW, btnH, "Elements", overPicker, pickerOpen)
        hit(pickerX, btnY, pickerW, btnH) {
            val opening = !pickerOpen
            select(null)
            pickerOpen = opening
        }
        val doneX = barX + barW - pad - doneW
        val doneHovered = mouseX in doneX..(doneX + doneW) && mouseY in btnY..(btnY + btnH)
        ClientUi.drawFlatButton(g, font, doneX, btnY, doneW, btnH, doneLabel, doneHovered, true)
        hit(doneX, btnY, doneW, btnH) { onClose() }

        val resetX = doneX - gap - resetW
        val resetHovered = mouseX in resetX..(resetX + resetW) && mouseY in btnY..(btnY + btnH)
        ClientUi.drawFlatButton(g, font, resetX, btnY, resetW, btnH, resetLabel, resetHovered, false, danger = resetArmed)
        hit(resetX, btnY, resetW, btnH) { resetLayout() }

        if (pickerOpen || dragging != null || resizing != null) return
        val hint = when {
            selected is VanillaHudPart -> "Drag to move"
            selected != null -> "Scroll to resize"
            elements.none { it.enabled } -> "Choose an element to start"
            else -> "Drag to move"
        }
        val hx = (width - font.width(hint)) / 2
        ClientUi.fillRounded(g, hx - 6, barY + barH + 3, font.width(hint) + 12, 14, ClientUi.RADIUS_BUTTON, ClientUi.alpha(ClientUi.PANEL, 0.9f))
        g.drawString(font, hint, hx, barY + barH + 6, ClientUi.TEXT, false)
    }

    // ------------------------------------------------------------------ input

//? if >=1.21.9 {
    override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
        val mx = event.x()
        val my = event.y()
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubled)
//?} else {
/*    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val mx = mouseX
        val my = mouseY
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(mouseX, mouseY, button)
*///?}

        hits.asReversed().forEach { h ->
            if (mx >= h.x1 && mx <= h.x2 && my >= h.y1 && my <= h.y2) {
                h.onClick()
                return true
            }
        }

        if (pickerOpen) {
            if (!overSide(mx, my)) pickerOpen = false
            return true
        }
        // The side panel owns every click inside it, so nothing behind it starts moving.
        if (overSide(mx, my)) {
            if (my >= sideBodyTop && my <= sideBodyBottom) settingsPanel.mouseClicked(mx, my)
            return true
        }

        val client = minecraft ?: return false

        // The handle is only drawn on the selected module, so it gets first refusal
        // on the click - otherwise the module underneath starts moving instead.
        selected?.takeIf { it !is VanillaHudPart }?.let { module ->
            val (mw, mh) = module.editorApproximateSize(client)
            if (overHandle(module, mw, mh, mx, my)) {
                resizing = module
                resizeStartScale = module.editorScalePercent()
                resizeStartDist = handleDistance(module, mx, my)
                return true
            }
        }

        // Topmost module under cursor (iterate reversed so later-rendered wins).
        editableModules().asReversed().forEach { module ->
            val (mw, mh) = module.editorApproximateSize(client)
            if (mx >= module.x && mx <= module.x + mw && my >= module.y && my <= module.y + mh) {
                select(module)
                dragging = module
                dragOffsetX = (mx - module.x).toInt()
                dragOffsetY = (my - module.y).toInt()
                return true
            }
        }

        select(null)
//? if >=1.21.9 {
        return super.mouseClicked(event, doubled)
//?} else {
/*        return super.mouseClicked(mouseX, mouseY, button)
*///?}
    }

    /** Nearest snap candidate within [snap] px, or null. Returns (snappedPos, guideCoord). */
    private fun snapAxis(current: Int, candidates: List<Pair<Int, Int>>, snap: Int): Pair<Int, Int>? {
        var best: Pair<Int, Int>? = null
        var bestDist = snap + 1
        for ((target, guide) in candidates) {
            val dist = abs(current - target)
            if (dist <= snap && dist < bestDist) {
                bestDist = dist
                best = target to guide
            }
        }
        return best
    }

//? if >=1.21.9 {
    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
//?} else {
/*    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
*///?}

//? if >=1.21.9 {
        if (settingsPanel.mouseDragged(event.x())) return true
//?} else {
/*        if (settingsPanel.mouseDragged(mouseX)) return true
*///?}

        // Resizing takes priority; the module is not moving while its corner is held.
        resizing?.let { module ->
//? if >=1.21.9 {
            val dist = handleDistance(module, event.x(), event.y())
//?} else {
/*            val dist = handleDistance(module, mouseX, mouseY)
*///?}
            val ratio = if (resizeStartDist <= 0.5) 1.0 else dist / resizeStartDist
            module.editorSetScalePercent((resizeStartScale * ratio).roundToInt())
            return true
        }

//? if >=1.21.9 {
        val module = dragging ?: return super.mouseDragged(event, dragX, dragY)
//?} else {
/*        val module = dragging ?: return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
*///?}
        val client = minecraft ?: return false
        val (mw, mh) = module.editorApproximateSize(client)

//? if >=1.21.9 {
        var nx = (event.x() - dragOffsetX).roundToInt()
        var ny = (event.y() - dragOffsetY).roundToInt()
//?} else {
/*        var nx = (mouseX - dragOffsetX).roundToInt()
        var ny = (mouseY - dragOffsetY).roundToInt()
*///?}

        val snap = if (snapEnabled) 6 else -1
        val margin = 4
        guideX = -1
        guideY = -1

        // Each candidate is (position the module would snap to, screen coord to draw the
        // guide at). Screen edges/centre first, then alignment against every other element
        // so elements line up with each other, not just with the screen.
        val candidatesX = ArrayList<Pair<Int, Int>>(16)
        candidatesX.add(margin to margin)
        candidatesX.add((width - mw) / 2 to width / 2)
        candidatesX.add(width - mw - margin to width - margin)

        val candidatesY = ArrayList<Pair<Int, Int>>(16)
        candidatesY.add(margin to margin)
        candidatesY.add((height - mh) / 2 to height / 2)
        candidatesY.add(height - mh - margin to height - margin)

        for (other in editableModules()) {
            if (other === module) continue
            val (ow, oh) = other.editorApproximateSize(client)
            val ox = other.x
            val oy = other.y
            // Shared left / right / centre, plus edge-to-edge so elements can sit flush.
            candidatesX.add(ox to ox)
            candidatesX.add(ox + ow - mw to ox + ow)
            candidatesX.add(ox + ow / 2 - mw / 2 to ox + ow / 2)
            candidatesX.add(ox + ow to ox + ow)
            candidatesX.add(ox - mw to ox)

            candidatesY.add(oy to oy)
            candidatesY.add(oy + oh - mh to oy + oh)
            candidatesY.add(oy + oh / 2 - mh / 2 to oy + oh / 2)
            candidatesY.add(oy + oh to oy + oh)
            candidatesY.add(oy - mh to oy)
        }

        // Nearest wins (not first match), so the closest alignment is the one that takes.
        snapAxis(nx, candidatesX, snap)?.let { (target, guide) -> nx = target; guideX = guide }
        snapAxis(ny, candidatesY, snap)?.let { (target, guide) -> ny = target; guideY = guide }

        module.x = nx.coerceIn(0, (width - mw).coerceAtLeast(0))
        module.y = ny.coerceIn(0, (height - mh).coerceAtLeast(0))
        module.placed = true
        // Re-capture on every drag step: HudLayout re-resolves anchors each frame, so the
        // stored anchor must always reproduce the position the user is currently holding.
        module.captureAnchor(client, width, height)
        return true
    }

//? if >=1.21.9 {
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
//?} else {
/*    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
*///?}
        var acted = settingsPanel.mouseReleased()
        if (resizing != null) {
            resizing = null
            acted = true
        }
        if (dragging != null) {
            dragging = null
            guideX = -1
            guideY = -1
            acted = true
        }
        if (acted) {
            RiverRuntime.saveConfig()
            return true
        }
//? if >=1.21.9 {
        return super.mouseReleased(event)
//?} else {
/*        return super.mouseReleased(mouseX, mouseY, button)
*///?}
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, deltaX: Double, deltaY: Double): Boolean {
        if (pickerOpen) {
            listScroll = (listScroll - (deltaY * 2).roundToInt()).coerceIn(0, maxListScroll)
            return true
        }
        if (overSide(mouseX, mouseY)) return settingsPanel.mouseScrolled(deltaY)
        val client = minecraft ?: return false
        editableModules().asReversed().forEach { module ->
            val (mw, mh) = module.editorApproximateSize(client)
            if (module !is VanillaHudPart && mouseX >= module.x && mouseX <= module.x + mw && mouseY >= module.y && mouseY <= module.y + mh) {
                module.editorSetScalePercent(module.editorScalePercent() + (deltaY * 5).roundToInt())
                return true
            }
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY)
    }

//? if >=1.21.9 {
    override fun keyPressed(event: KeyEvent): Boolean {
//?} else {
/*    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
*///?}
//? if >=1.21.9 {
        val key = event.key()
//?} else {
/*        val key = keyCode
*///?}
        if (settingsPanel.keyPressed(key)) return true
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> {
                if (pickerOpen || selected != null) { select(null); return true }
                onClose()
                return true
            }
        }
        if (key == dev.wyz.clientcore.input.ClientKeybinds.menuKey()) {
            dev.wyz.clientcore.input.ClientKeybinds.swallowMenuKey()
            onClose()
            return true
        }
        // Arrow-key nudging for precision.
        selected?.let { module ->
            fun nudge(dx: Int, dy: Int): Boolean {
                module.moveBy(dx, dy)
                module.placed = true
                minecraft?.let { module.captureAnchor(it, width, height) }
                return true
            }
//? if >=1.21.9 {
            when (event.key()) {
//?} else {
/*            when (keyCode) {
*///?}
                GLFW.GLFW_KEY_LEFT -> return nudge(-1, 0)
                GLFW.GLFW_KEY_RIGHT -> return nudge(1, 0)
                GLFW.GLFW_KEY_UP -> return nudge(0, -1)
                GLFW.GLFW_KEY_DOWN -> return nudge(0, 1)
            }
        }
//? if >=1.21.9 {
        return super.keyPressed(event)
//?} else {
/*        return super.keyPressed(keyCode, scanCode, modifiers)
*///?}
    }

    override fun onClose() {
        RiverRuntime.saveConfig()
        minecraft?.setScreen(parent)
    }

    override fun removed() {
        RiverRuntime.saveConfig()
        super.removed()
    }

    override fun isPauseScreen(): Boolean = false

    /**
     * In a world: draw nothing so the live world shows behind the editor. Outside a
     * world (opened from a menu) there's no world to show, so paint the rotating
     * panorama instead of a black screen. Never blur (one blur per frame).
     */
//? if >=26.1 {
/*    override fun extractBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
*///?} else {
    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
//?}
        // Outside a world: the main menu's slideshow, or vanilla's panorama if it cannot load.
        if (minecraft?.level == null && dev.wyz.clientcore.ui.menu.MenuSlides.draw(g, width, height)) {
            // drawn; the HUD previews go straight on top
        } else if (minecraft?.level == null) {
//? if >=26.1 {
/*            extractPanorama(g, partialTick)
*///?} else {
            renderPanorama(g, partialTick)
//?}
        }
    }
}

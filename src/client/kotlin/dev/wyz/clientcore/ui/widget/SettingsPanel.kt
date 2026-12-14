package dev.wyz.clientcore.ui.widget

import dev.wyz.clientcore.module.settings.ActionSetting
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.ColorSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.KeybindSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.ui.ClientUi
import dev.wyz.clientcore.ui.RiverIcons
import net.minecraft.client.gui.Font
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
//? if >=26.3 {
/*import dev.wyz.clientcore.compat.GLFW
*///?} else {
import org.lwjgl.glfw.GLFW
//?}
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Immediate-mode renderer for a list of [Setting]s inside a scissored, scrollable rect.
 * The host screen forwards mouse/key events. Hit regions are rebuilt every frame.
 */
class SettingsPanel(private val compactSliders: Boolean = false, private val settingsProvider: () -> List<Setting>) {

    var scroll = 0
        private set
    private var contentHeight = 0
    private var viewHeight = 0
    private var rowHeights = IntArray(32)

    // The settings list is rebuilt from scratch every frame, so transient UI state
    // must be tracked by LABEL, never by object identity.
    private var capturingKeybind: KeybindSetting? = null
    private var capturingLabel: String? = null
    private var openChoiceLabel: String? = null
    private var activeSlider: ((Double) -> Unit)? = null

    // The open dropdown, filled in while the rows draw and painted on top afterwards.
    private var popSetting: ChoiceSetting? = null
    private var popBoxX = 0
    private var popBoxY = 0
    private var popBoxW = 0
    // Where the popup sat last frame, so rows under it do not light up.
    private var popX1 = 0
    private var popY1 = 0
    private var popX2 = 0
    private var popY2 = 0
    private val popHits = ArrayList<Hit>()
    private var devOpened = false

    private class Hit(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val onClick: (Double, Double) -> Unit)

    private val hits = ArrayList<Hit>()
    private class SliderHit(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val drag: (Double) -> Unit)
    private val sliderHits = ArrayList<SliderHit>()

    val isCapturingKey: Boolean get() = capturingKeybind != null

    fun scrollToTop() {
        scroll = 0
    }

    fun resetTransientState() {
        capturingKeybind = null
        capturingLabel = null
        openChoiceLabel = null
        activeSlider = null
    }

    fun overChoice(mx: Double, my: Double): Boolean = openChoiceLabel != null &&
        mx >= popX1 && mx <= popX2 && my >= popY1 && my <= popY2

    fun render(g: GuiGraphics, font: Font, x: Int, y: Int, w: Int, h: Int, mouseXRaw: Int, mouseYRaw: Int,
               popupTop: Int = y, popupBottom: Int = y + h) {
        hits.clear()
        sliderHits.clear()
        popHits.clear()
        popSetting = null
        viewHeight = h
        // Hidden screenshot runs open one dropdown by name; never set in a normal game.
        if (!devOpened) {
            devOpened = true
            System.getProperty("river.devshot.openChoice")?.let { openChoiceLabel = it }
        }
        val settings = settingsProvider()
        // Rows under the open popup ignore the pointer.
        val underPopup = openChoiceLabel != null && mouseXRaw in popX1..popX2 && mouseYRaw in popY1..popY2
        val mouseX = if (underPopup) -10000 else mouseXRaw
        val mouseY = if (underPopup) -10000 else mouseYRaw

        // Measure the current rows before clipping. A switch can remove half the list
        // while the player is scrolled to its bottom.
        val rowW = w - 26
        contentHeight = 10
        if (rowHeights.size < settings.size) rowHeights = IntArray(settings.size)
        for (i in settings.indices) {
            val setting = settings[i]
            val rowH = if (isSwitchHeader(settings, i)) 0 else rowHeight(setting, font, rowW)
            rowHeights[i] = rowH
            if (rowH > 0) contentHeight += rowH + if (setting.hint != null) 11 else 0
        }
        scroll = scroll.coerceIn(0, (contentHeight - h).coerceAtLeast(0))
        ClientUi.withScissor(g, x, y, x + w, y + h) {
            var cy = y - scroll + 4
            for (i in settings.indices) {
                val setting = settings[i]
                val rowH = rowHeights[i]
                if (rowH == 0) continue
                if (cy < y + h && cy + rowH > y) {
                    renderSetting(g, font, setting, x + 10, cy, rowW, mouseX, mouseY, rowH,
                        i > 0 && rowHeights[i - 1] == 0)
                }
                cy += rowH
                setting.hint?.let { hint ->
                    if (cy - 2 < y + h && cy + 10 > y)
                        g.drawString(font, trim(font, hint, rowW), x + 10, cy - 2, ClientUi.DIM, false)
                    cy += 11
                }
            }
        }
        if (popSetting == null) openChoiceLabel = null
        // A slim thumb, the same one the friends lists use, rather than a bar in the accent.
        if (contentHeight > h) {
            val thumbH = (h * h / contentHeight).coerceAtLeast(16)
            val maxScroll = (contentHeight - h).coerceAtLeast(1)
            val thumbY = y + ((h - thumbH) * scroll / maxScroll)
            g.fill(x + w - 5, thumbY, x + w - 3, thumbY + thumbH, ClientUi.alpha(ClientUi.MUTED, 0.5f))
        }
        if (popSetting != null) {
            ClientUi.withOverlayLayer(g) { drawPopup(g, font, x, popupTop, popupBottom - popupTop, mouseXRaw, mouseYRaw) }
        } else drawPopup(g, font, x, popupTop, popupBottom - popupTop, mouseXRaw, mouseYRaw)
    }

    private fun drawPopup(g: GuiGraphics, font: Font, panelX: Int, panelY: Int, panelH: Int, mouseX: Int, mouseY: Int) {
        val setting = popSetting
        if (setting == null) {
            // Closed (or scrolled out): let the reveal rewind for the next open.
            ClientUi.animate("choice:pop", 0f, 40f)
            popX2 = -1
            popY2 = -1
            popX1 = 0
            popY1 = 0
            return
        }
        val rowH = 18
        val options = setting.options
        var widest = 0
        for (o in options) widest = max(widest, font.width(o))
        val pw = max(popBoxW, widest + 30)
        val ph = options.size * rowH + 6
        val px = max(panelX + 4, popBoxX + popBoxW - pw)
        // Below the box; above it when the bottom of the page would cut it off.
        val below = popBoxY + 21
        val up = below + ph > panelY + panelH - 2 && popBoxY - 3 - ph >= panelY
        val desiredY = if (up) popBoxY - 3 - ph else below
        val py = desiredY.coerceIn(panelY, max(panelY, panelY + panelH - ph))
        popX1 = px
        popY1 = py
        popX2 = px + pw
        popY2 = py + ph

        // A short wipe from the box edge. One float and one scissor; nothing is allocated.
        val p = ClientUi.animate("choice:pop", 1f, 22f)
        val t = 1f - (1f - p).let { it * it * it }
        val shown = max(1, (ph * t).toInt())
        val clipY0 = if (up) py + ph - shown else py
        ClientUi.withScissor(g, px - 1, clipY0, px + pw + 1, clipY0 + shown) {
            ClientUi.fillRounded(g, px, py, pw, ph, ClientUi.RADIUS_CARD, ClientUi.PANEL_ALT)
            ClientUi.drawRoundedBorder(g, px, py, pw, ph, ClientUi.RADIUS_CARD, ClientUi.alpha(ClientUi.BORDER_STRONG, 0.55f))
            val current = setting.get()
            options.forEachIndexed { i, option ->
                val oy = py + 3 + i * rowH
                val selected = option == current
                val hovered = mouseX in px..(px + pw) && mouseY in oy until (oy + rowH) && t >= 0.99f
                if (selected) {
                    ClientUi.fillRounded(g, px + 3, oy, pw - 6, rowH, ClientUi.RADIUS_CARD, ClientUi.over(ClientUi.alpha(ClientUi.ACCENT_A, 0.24f), ClientUi.PANEL_ALT))
                } else if (hovered) {
                    ClientUi.fillRounded(g, px + 3, oy, pw - 6, rowH, ClientUi.RADIUS_CARD, ClientUi.over(ClientUi.alpha(ClientUi.LIFT, 0.08f), ClientUi.PANEL_ALT))
                }
                g.drawString(font, trim(font, option, pw - 30), px + 9, oy + 5, if (selected || hovered) ClientUi.TEXT else ClientUi.MUTED, false)
                if (selected) RiverIcons.draw(g, "check", px + pw - 18, oy + 5, 9, ClientUi.ACCENT_B)
                popHits.add(Hit(px + 3, oy, px + pw - 3, oy + rowH) { _, _ ->
                    setting.set(option)
                    openChoiceLabel = null
                })
            }
        }
    }

    /** Pair a heading and identically named switch into one clickable row. */
    private fun isSwitchHeader(rows: List<Setting>, i: Int): Boolean {
        val header = rows[i] as? SectionSetting ?: return false
        val toggle = rows.getOrNull(i + 1) as? BoolSetting ?: return false
        return header.label == toggle.label
    }

    private fun rowHeight(setting: Setting, font: Font, w: Int): Int = when (setting) {
        is BoolSetting, is ColorSetting -> 20
        is IntSetting -> {
            val field = max(25, font.width("${setting.get().coerceIn(setting.min, setting.max)}${setting.suffix}") + 10)
            if (compactSliders && w >= 168 && font.width(setting.label) + field + 84 <= w) 22 else 32
        }
        else -> 22
    }

    private fun renderSetting(g: GuiGraphics, font: Font, setting: Setting, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int,
                              rowH: Int, header: Boolean) {
        when (setting) {
            is SectionSetting -> {
                val sectionText = dev.wyz.clientcore.ui.RiverText.label(font, setting.label)
                dev.wyz.clientcore.ui.RiverText.drawBold(g, font, sectionText, x, y + 8, ClientUi.TEXT)
                g.fill(x + font.width(sectionText) + 6, y + 11, x + w, y + 12, ClientUi.alpha(ClientUi.BORDER, 0.6f))
            }
            is BoolSetting -> {
                val toggleX = x + w - 34
                val hovered = mouseY in y..(y + 18) && mouseX in x..(x + w)
                // The same lift a settings row takes on the Settings page.
                if (hovered) g.fill(x - 4, y - 1, x + w + 4, y + 19, ClientUi.alpha(ClientUi.LIFT, 0.04f))
                val title = trim(font, setting.label, w - 44)
                if (header) {
                    dev.wyz.clientcore.ui.RiverText.drawBold(g, font, title, x, y + 5, ClientUi.TEXT)
                    val line = x + font.width(title) + 6
                    if (line < toggleX - 6) g.fill(line, y + 9, toggleX - 6, y + 10, ClientUi.alpha(ClientUi.BORDER, 0.6f))
                } else g.drawString(font, title, x, y + 5, if (hovered) ClientUi.TEXT else ClientUi.MUTED, false)
                ClientUi.drawMinimalToggle(g, toggleX, y + 2, setting.get(), hovered, id = "set:${setting.label}")
                hits.add(Hit(x, y, x + w, y + 18) { _, _ -> setting.set(!setting.get()) })
            }
            is IntSetting -> {
                val value = setting.get().coerceIn(setting.min, setting.max)
                val valueText = "$value${setting.suffix}"
                val fieldW = max(25, font.width(valueText) + 10)
                val inline = rowH == 22
                val x0 = if (inline) x + max(w * 2 / 5, font.width(setting.label) + 10) else x
                val x1 = if (inline) x + w - fieldW - 9 else x + w
                val sliderY = if (inline) y + 6 else y + 15
                if (inline) {
                    ClientUi.fillRounded(g, x + w - fieldW, y + 1, fieldW, 17, ClientUi.RADIUS_BUTTON, ClientUi.alpha(ClientUi.PANEL, 0.8f))
                    g.drawString(font, setting.label, x, y + 5, ClientUi.TEXT, false)
                    g.drawString(font, valueText, x + w - (fieldW + font.width(valueText)) / 2, y + 5, ClientUi.TEXT, false)
                } else {
                    g.drawString(font, trim(font, setting.label, w - fieldW - 5), x, y + 2, ClientUi.MUTED, false)
                    g.drawString(font, valueText, x + w - font.width(valueText), y + 2, ClientUi.TEXT, false)
                }
                val t = (value - setting.min).toFloat() / (setting.max - setting.min).coerceAtLeast(1).toFloat()
                val hovered = mouseY in sliderY - 4..(sliderY + 11) && mouseX in x0..x1
                if (inline) {
                    val knob = x0 + ((x1 - x0) * t).roundToInt()
                    ClientUi.fillRounded(g, x0, sliderY + 2, x1 - x0, 3, 1, ClientUi.BORDER)
                    if (knob > x0) ClientUi.fillRounded(g, x0, sliderY + 2, knob - x0, 3, 1, ClientUi.ACCENT_A)
                    ClientUi.fillRounded(g, knob - 4, sliderY, 8, 8, if (ClientUi.minecraftUi) 0 else 4, if (hovered) ClientUi.ACCENT_B else ClientUi.TEXT)
                } else ClientUi.drawSlider(g, x0, x1, sliderY, t, hovered)
                val drag: (Double) -> Unit = { mx ->
                    val nt = ((mx - x0) / (x1 - x0).coerceAtLeast(1)).coerceIn(0.0, 1.0)
                    setting.set((setting.min + nt * (setting.max - setting.min)).roundToInt())
                }
                sliderHits.add(SliderHit(x0, sliderY - 5, x1, sliderY + 12, drag))
            }
            is ChoiceSetting -> {
                val open = openChoiceLabel == setting.label
                val hovered = mouseY in y..(y + 18) && mouseX in x..(x + w)
                val value = setting.get()
                val room = (w - font.width(setting.label) - 8).coerceAtLeast(78)
                val boxW = (font.width(value) + 24).coerceIn(78, room)
                g.drawString(font, trim(font, setting.label, w - boxW - 6), x, y + 5, ClientUi.MUTED, false)
                val boxX = x + w - boxW
                ClientUi.drawListRow(g, boxX, y, boxW, 18, if (hovered) 1f else 0f, open)
                g.drawString(font, trim(font, value, boxW - 24), boxX + 6, y + 5, ClientUi.TEXT, false)
                RiverIcons.draw(g, "chevron_down", boxX + boxW - 15, y + 4, 10, ClientUi.MUTED)
                hits.add(Hit(boxX, y, boxX + boxW, y + 18) { _, _ ->
                    openChoiceLabel = if (open) null else setting.label
                })
                // The options are drawn after the list as a floating popup, so opening one
                // never moves the rows below it.
                if (open) {
                    popSetting = setting
                    popBoxX = boxX
                    popBoxY = y
                    popBoxW = boxW
                }
            }
            is ColorSetting -> {
                val hovered = mouseY in y..(y + 18) && mouseX in x..(x + w)
                if (hovered) g.fill(x - 4, y - 1, x + w + 4, y + 19, ClientUi.alpha(ClientUi.LIFT, 0.04f))
                g.drawString(font, trim(font, setting.label, w - 44), x, y + 5, ClientUi.MUTED, false)
                val swX = x + w - 26
                val color = setting.get()
                ClientUi.fillRounded(g, swX, y + 1, 26, 15, ClientUi.RADIUS_CARD, dev.wyz.clientcore.ui.RiverColor.resolve((0xFF shl 24) or (color and 0xFFFFFF)))
                ClientUi.drawRoundedBorder(g, swX, y + 1, 26, 15, ClientUi.RADIUS_CARD, if (hovered) ClientUi.BORDER_STRONG else ClientUi.BORDER)
                hits.add(Hit(x, y, x + w, y + 18) { _, _ ->
                    // Open the visual colour wheel; keep the setting's existing alpha byte.
                    val mc = net.minecraft.client.Minecraft.getInstance()
                    val parent = mc.screen
                    val alphaMask = if (setting.hasAlpha) setting.get() and 0xFF000000.toInt() else 0xFF000000.toInt()
                    mc.setScreen(dev.wyz.clientcore.ui.screen.RiverColorPickerScreen(
                        parent, setting.label, setting.get() and 0xFFFFFF,
                        onPick = { rgb -> setting.set(alphaMask or (rgb and 0xFFFFFF)) },
                        allowRainbow = true
                    ))
                })
            }
            is KeybindSetting -> {
                val capturing = capturingLabel == setting.label
                val hovered = mouseY in y..(y + 18) && mouseX in x..(x + w)
                if (capturing) g.drawString(font, trim(font, "Esc = no key", w - 84), x, y + 5, ClientUi.ACCENT_B, false)
                else g.drawString(font, trim(font, setting.label, w - 84), x, y + 5, ClientUi.MUTED, false)
                val label = if (capturing) "press a key" else InputNames.keyName(setting.get())
                val boxW = 78
                val boxX = x + w - boxW
                ClientUi.drawListRow(g, boxX, y, boxW, 18, if (hovered) 1f else 0f, capturing)
                val labelColor = if (capturing) ClientUi.ACCENT_B else ClientUi.TEXT
                g.drawString(font, trim(font, label, boxW - 12), boxX + 6, y + 5, labelColor, false)
                hits.add(Hit(boxX, y, boxX + boxW, y + 18) { _, _ ->
                    if (capturing) {
                        capturingKeybind = null
                        capturingLabel = null
                    } else {
                        capturingKeybind = setting
                        capturingLabel = setting.label
                    }
                })
            }
            is ActionSetting -> {
                val btnW = (font.width(setting.buttonLabel) + 16).coerceAtLeast(52)
                val btnX = x + w - btnW
                val hovered = mouseY in y..(y + 18) && mouseX in btnX..(btnX + btnW)
                g.drawString(font, trim(font, setting.label, w - btnW - 8), x, y + 5, ClientUi.MUTED, false)
                val labelColor = if (setting.destructive) 0xFFFF8080.toInt() else ClientUi.TEXT
                val hoverAnim = ClientUi.hover("panelact:${setting.label}:${setting.buttonLabel}", hovered)
                ClientUi.drawListRow(g, btnX, y, btnW, 18, hoverAnim, false)
                g.drawString(font, setting.buttonLabel, btnX + (btnW - font.width(setting.buttonLabel)) / 2, y + 5, labelColor, false)
                hits.add(Hit(btnX, y, btnX + btnW, y + 18) { _, _ -> setting.action() })
            }
        }
    }

    fun mouseClicked(mx: Double, my: Double): Boolean {
        if (capturingKeybind != null) {
            // Clicking elsewhere cancels capture.
            capturingKeybind = null
            capturingLabel = null
        }
        if (openChoiceLabel != null) {
            // The popup sits on top: an option picks, anything else just closes it.
            val hit = popHits.firstOrNull { mx >= it.x1 && mx <= it.x2 && my >= it.y1 && my <= it.y2 }
            if (hit != null) hit.onClick(mx, my) else openChoiceLabel = null
            return true
        }
        sliderHits.forEach { s ->
            if (mx >= s.x1 && mx <= s.x2 && my >= s.y1 && my <= s.y2) {
                activeSlider = s.drag
                s.drag(mx)
                return true
            }
        }
        // Later hits are drawn later (on top); walk in reverse.
        hits.asReversed().forEach { hit ->
            if (mx >= hit.x1 && mx <= hit.x2 && my >= hit.y1 && my <= hit.y2) {
                hit.onClick(mx, my)
                return true
            }
        }
        return false
    }

    fun mouseDragged(mx: Double): Boolean {
        val slider = activeSlider ?: return false
        slider(mx)
        return true
    }

    fun mouseReleased(): Boolean {
        val had = activeSlider != null
        activeSlider = null
        return had
    }

    fun mouseScrolled(deltaY: Double): Boolean {
        openChoiceLabel = null
        val maxScroll = (contentHeight - viewHeight).coerceAtLeast(0)
        scroll = (scroll - (deltaY * 18).roundToInt()).coerceIn(0, maxScroll)
        return true
    }

    /** Returns true when the key press was consumed by keybind capture or an open dropdown. */
    fun keyPressed(keyCode: Int): Boolean {
        if (openChoiceLabel != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            openChoiceLabel = null
            return true
        }
        val capture = capturingKeybind ?: return false
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            capture.set(-1)
        } else {
            capture.set(keyCode)
        }
        capturingKeybind = null
        capturingLabel = null
        return true
    }

    private fun trim(font: Font, text: String, maxWidth: Int): String {
        if (font.width(text) <= maxWidth) return text
        var t = text
        while (t.isNotEmpty() && font.width("$t…") > maxWidth) t = t.dropLast(1)
        return "$t…"
    }
}

object InputNames {
    fun keyName(code: Int): String {
        if (code < 0) return "None"
        val special = when (code) {
            GLFW.GLFW_KEY_LEFT_SHIFT -> "LShift"
            GLFW.GLFW_KEY_RIGHT_SHIFT -> "RShift"
            GLFW.GLFW_KEY_LEFT_CONTROL -> "LCtrl"
            GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCtrl"
            GLFW.GLFW_KEY_LEFT_ALT -> "LAlt"
            GLFW.GLFW_KEY_RIGHT_ALT -> "RAlt"
            GLFW.GLFW_KEY_SPACE -> "Space"
            GLFW.GLFW_KEY_TAB -> "Tab"
            GLFW.GLFW_KEY_ENTER -> "Enter"
            GLFW.GLFW_KEY_BACKSPACE -> "Back"
            GLFW.GLFW_KEY_CAPS_LOCK -> "Caps"
            GLFW.GLFW_KEY_UP -> "Up"
            GLFW.GLFW_KEY_DOWN -> "Down"
            GLFW.GLFW_KEY_LEFT -> "Left"
            GLFW.GLFW_KEY_RIGHT -> "Right"
            // The navigation block and keypad have no printable name, so GLFW gives
            // nothing back for them and the row used to read "Key 260".
            GLFW.GLFW_KEY_INSERT -> "Insert"
            GLFW.GLFW_KEY_DELETE -> "Delete"
            GLFW.GLFW_KEY_HOME -> "Home"
            GLFW.GLFW_KEY_END -> "End"
            GLFW.GLFW_KEY_PAGE_UP -> "PgUp"
            GLFW.GLFW_KEY_PAGE_DOWN -> "PgDn"
            GLFW.GLFW_KEY_ESCAPE -> "Esc"
            GLFW.GLFW_KEY_PRINT_SCREEN -> "PrtSc"
            GLFW.GLFW_KEY_SCROLL_LOCK -> "ScrLk"
            GLFW.GLFW_KEY_PAUSE -> "Pause"
            GLFW.GLFW_KEY_NUM_LOCK -> "NumLk"
            GLFW.GLFW_KEY_MENU -> "Menu"
            GLFW.GLFW_KEY_KP_ENTER -> "Num Enter"
//? if >=26.3 {
            /*// SDL runs the keypad 1 to 9 and then 0, and its F keys come in two separate runs.
            in 89..98 -> "Num ${(code - 88) % 10}"
            in 58..69 -> "F${code - 57}"
            in 104..115 -> "F${code - 91}"
*///?} else {
            in GLFW.GLFW_KEY_KP_0..GLFW.GLFW_KEY_KP_9 -> "Num ${code - GLFW.GLFW_KEY_KP_0}"
//?}
            else -> null
        }
        if (special != null) return special
//? if <26.3 {
        if (code in GLFW.GLFW_KEY_F1..GLFW.GLFW_KEY_F25) return "F${code - GLFW.GLFW_KEY_F1 + 1}"
//?}
        val name = runCatching { GLFW.glfwGetKeyName(code, 0) }.getOrNull()
        return name?.uppercase() ?: "Key $code"
    }
}

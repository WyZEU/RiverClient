package dev.wyz.clientcore.ui.screen

import dev.wyz.clientcore.media.ShortsFeed
import dev.wyz.clientcore.ui.ClientUi
import dev.wyz.clientcore.ui.RiverScreen
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import net.minecraft.client.gui.screens.Screen
//? if >=1.21.9 {
import net.minecraft.client.input.CharacterEvent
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
import kotlin.math.min

/**
 * The mouse and a search box for the YouTube panel, over a game that stays as it is: no blur
 * and no dimming, at the HUD's own scale, so the panel can be clicked and scrolled. Clicks on
 * the panel itself are taken before they get here (MouseHandlerMixin).
 */
class RiverVideoScreen(private val parent: Screen?) : Screen(Component.literal("YouTube")), RiverScreen {
    private var input = ""
    private var searchBox = IntArray(4)
    private var shortsBox = IntArray(4)

    override fun capsGuiScale(): Boolean = false

    override fun isPauseScreen(): Boolean = false

//? if >=26.1 {
/*    override fun extractBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) = Unit

    override fun extractRenderState(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
*///?} else {
    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) = Unit

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
//?}
        ClientUi.beginFrame()
        val button = 48
        val boxW = min(300, width - 20)
        val left = (width - boxW) / 2
        val top = height - 66
        ClientUi.drawPanel(g, left - 6, top - 6, boxW + 12, 32)

        val inputW = boxW - button * 2 - 8
        ClientUi.drawListRow(g, left, top, inputW, 20, 0f, true)
        val caret = if (System.currentTimeMillis() / 500 % 2 == 0L) "_" else ""
        val shown = if (input.isEmpty()) "Search or paste a link" else input + caret
        // The end of a long link is the part being typed, so that is what shows.
        var visible = shown
        while (visible.length > 1 && font.width(visible) > inputW - 12) visible = visible.drop(1)
        g.drawString(font, visible, left + 6, top + 6, if (input.isEmpty()) ClientUi.DIM else ClientUi.TEXT, true)

        searchBox = intArrayOf(left + inputW + 4, top, button, 20)
        shortsBox = intArrayOf(searchBox[0] + button + 4, top, button, 20)
        for ((box, label) in listOf(searchBox to "Search", shortsBox to "Shorts")) {
            ClientUi.drawFlatButton(g, font, box[0], box[1], box[2], box[3], label, inside(box, mouseX.toDouble(), mouseY.toDouble()), true)
        }
    }

    private fun inside(box: IntArray, mx: Double, my: Double) = mx >= box[0] && mx <= box[0] + box[2] && my >= box[1] && my <= box[1] + box[3]

    private fun search() {
        val text = input.trim()
        if (text.isEmpty()) return
        ShortsFeed.send("open $text")
        input = ""
    }

    private fun type(text: String) {
        input = (input + text.replace("\n", "").replace("\r", "")).take(300)
    }

//? if >=1.21.9 {
    override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
        val mx = event.x()
        val my = event.y()
//?} else {
/*    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val mx = mouseX
        val my = mouseY
*///?}
        if (inside(searchBox, mx, my)) search()
        if (inside(shortsBox, mx, my)) ShortsFeed.send("shorts")
        return true
    }

//? if >=1.21.9 {
    override fun keyPressed(event: KeyEvent): Boolean {
        val key = event.key()
        val modifiers = event.modifiers()
//?} else {
/*    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val key = keyCode
*///?}
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> onClose()
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> search()
            GLFW.GLFW_KEY_BACKSPACE -> input = input.dropLast(1)
            GLFW.GLFW_KEY_V -> if ((modifiers and GLFW.GLFW_MOD_CONTROL) != 0) type(minecraft!!.keyboardHandler.clipboard)
        }
        return true
    }

//? if >=1.21.9 {
    override fun charTyped(event: CharacterEvent): Boolean {
        type(event.codepointAsString())
//?} else {
/*    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        type(codePoint.toString())
*///?}
        return true
    }

//? if >=26.3 {
/*    override fun added() {
        super.added()
        minecraft.onTextInputFocusChange(this, true)
    }

*///?}
    override fun onClose() {
        minecraft?.setScreen(parent)
    }
}

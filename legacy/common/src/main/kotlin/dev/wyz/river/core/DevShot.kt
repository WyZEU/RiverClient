package dev.wyz.river.core

/**
 * Development screenshots with no window shown: -Driver.devshot=world walks the HUD, menu,
 * settings and editor in a test world, -Driver.devshot=title only proves the game starts.
 * Does nothing in a normal game.
 */
object DevShot {
    @JvmField val mode: String? = System.getProperty("river.devshot")

    interface Harness {
        val onTitle: Boolean
        val inWorld: Boolean
        fun enterWorld()

        /** Wears armor and takes an effect, so those HUD boxes have something real to show. */
        fun dress()
        fun screenshot(name: String)
        fun close()
        fun quit()
    }

    private var step = 0
    private var wait = 0
    private var menu = MenuScreen()
    private var brightness = 0.0

    fun tick(h: Harness) {
        if (mode == null) return
        if (wait > 0) {
            wait--
            return
        }
        when (step) {
            0 -> if (h.onTitle) next(40)
            1 -> {
                println("[River] devshot: reached the title screen")
                h.screenshot("river-title.png")
                if (mode != "world") {
                    next(20)
                    step = QUIT
                } else {
                    h.enterWorld()
                    next(20)
                }
            }
            2 -> if (h.inWorld) next(100)
            3 -> {
                River.hudModules.forEach {
                    it.resetPosition()
                    it.enabled = true
                }
                h.dress()
                // Long enough for the recipe and advancement popups to leave the corner.
                next(220)
            }
            4 -> shot(h, "river-hud.png") {
                menu = MenuScreen()
                River.platform.open(menu)
            }
            5 -> shot(h, "river-menu.png") {
                checkMenu()
                River.platform.open(MenuScreen(River.coords))
            }
            6 -> shot(h, "river-settings.png") {
                drag = HudEditorScreen()
                River.platform.open(drag!!)
            }
            7 -> shot(h, "river-editor.png") {
                checkEditor()
                h.close()
                brightness = River.platform.gamma
                River.fullbright.enabled = true
            }
            8 -> {
                check("fullbright raises brightness", River.platform.gamma > 10.0)
                River.fullbright.enabled = false
                next(5)
            }
            9 -> {
                check("fullbright restores brightness", River.platform.gamma == brightness)
                next(1)
            }
            QUIT, 10 -> {
                println("[River] devshot: done")
                step = -1
                h.quit()
            }
        }
    }

    private var drag: HudEditorScreen? = null

    private fun check(what: String, ok: Boolean) = println("[River] check ${if (ok) "PASS" else "FAIL"}: $what")

    /** Clicks the first switch of the menu (FPS) where it was just drawn, mid-switch and at its edge. */
    private fun checkMenu() {
        val width = River.width
        val height = River.height
        val w = minOf(360, width - 16)
        val x = (width - w) / 2 + 6
        val y = (height - minOf(220, height - 16)) / 2 + 32
        val cell = (w - 12 - 4) / 2
        menu.click(x + cell - 18, y + 10, 0)
        check("clicking the switch turns FPS off", !River.fps.enabled)
        menu.click(x + cell - 34, y, 0)
        check("the switch's edge turns FPS back on", River.fps.enabled)
    }

    private fun checkEditor() {
        val editor = drag ?: return
        val x = River.fps.fx
        editor.click(8, 8, 0)
        editor.drag(150, 100)
        editor.release()
        check("dragging moves the FPS box", River.fps.fx > x + 0.1f)
        River.fps.resetPosition()
        editor.scroll(8, 8, 1)
        check("the wheel resizes the box", River.fps.scale > 1.05f)
        editor.click(8, 8, 1)
        check("right-click resets the box", River.fps.scale == 1f && River.fps.fx == x)
    }

    private fun shot(h: Harness, name: String, then: () -> Unit) {
        h.screenshot(name)
        then()
        next(15)
    }

    private fun next(ticks: Int) {
        step++
        wait = ticks
    }

    private const val QUIT = 99
}

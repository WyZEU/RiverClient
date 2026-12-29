package dev.wyz.clientcore.module.impl

import dev.globalphone.client.VideoTexture
import dev.wyz.clientcore.media.ShortsFeed
import dev.wyz.clientcore.module.HudStack
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.settings.ActionSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.KeybindSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.module.settings.hint
import dev.wyz.clientcore.ui.RiverScreen
import dev.wyz.clientcore.ui.screen.RiverVideoScreen
import net.minecraft.client.Minecraft
//? if >=26.3 {
/*import dev.wyz.clientcore.compat.GLFW
*///?} else {
import org.lwjgl.glfw.GLFW
//?}
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import dev.wyz.clientcore.compat.riverBlit

/**
 * YouTube in a panel on the HUD: Shorts, or any video searched for or pasted in as a link, with
 * the page's own like, comment, save, share, subscribe, pause and volume buttons. Keys move
 * between videos while playing. One more key brings up the mouse and a search box
 * ([RiverVideoScreen]); the panel can also be clicked with chat or a menu open. See [ShortsFeed]
 * for where the picture comes from.
 */
class ShortsModule : Module("shorts", "YouTube", "Shorts and videos while you play", ModuleCategory.HUD, "item:minecraft:painting", 8, 60, false) {
    private companion object {
        /** How much of the screen a Short's height and a video's width take at 100% size. */
        const val SCREEN_SHARE = 0.55f
        const val WIDE_SHARE = 0.32f
        const val SIGN_IN_NOTE_MS = 4000L
    }

    override val hudStack: HudStack = HudStack.TOP_RIGHT
    override val stylable: Boolean = false

    private val picture = VideoTexture("shorts")
    private var width = 108
    private var height = 192
    private var drawnAt = 0L
    private var nextWasDown = false
    private var prevWasDown = false
    private var pauseWasDown = false
    private var searchWasDown = false
    private var pointedAt: Pair<Float, Float>? = null

    fun volume(): Int = scalar("shorts_volume", 60)
    private fun nextKey() = scalar("shorts_next", GLFW.GLFW_KEY_DOWN)
    private fun prevKey() = scalar("shorts_prev", GLFW.GLFW_KEY_UP)
    private fun pauseKey() = scalar("shorts_pause", GLFW.GLFW_KEY_RIGHT)
    private fun searchKey() = scalar("shorts_search", GLFW.GLFW_KEY_LEFT)

    private fun openSearch(client: Minecraft) {
        client.setScreen(RiverVideoScreen(client.screen))
    }

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("YouTube"))
        list.add(ActionSetting("Search or paste a link", "Open") {
            enabled = true
            openSearch(Minecraft.getInstance())
        })
        list.add(KeybindSetting("Search and mouse", { searchKey() }, { setScalar("shorts_search", it) }))
        list.add(KeybindSetting("Next video", { nextKey() }, { setScalar("shorts_next", it) }))
        list.add(KeybindSetting("Previous video", { prevKey() }, { setScalar("shorts_prev", it) }))
        list.add(KeybindSetting("Pause", { pauseKey() }, { setScalar("shorts_pause", it) }))
        list.add(IntSetting("Volume", 0, 100, { volume() }, { setScalar("shorts_volume", it) }))
        list.add(ActionSetting("YouTube account", "Sign in") {
            enabled = true
            ShortsFeed.signIn()
        }
            .hint("To like, save and subscribe."))
    }

    override fun tick(client: Minecraft) {
//? if >=1.21.9 {
        val window = client.window.handle()
//?} else {
/*        val window = client.window.getWindow()
*///?}
        fun down(key: Int) = client.screen == null && key >= 0 && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS
        val next = down(nextKey())
        val prev = down(prevKey())
        val pause = down(pauseKey())
        val search = down(searchKey())
        if (next && !nextWasDown) ShortsFeed.send("next")
        if (prev && !prevWasDown) ShortsFeed.send("prev")
        if (pause && !pauseWasDown) ShortsFeed.send("pause")
        nextWasDown = next
        prevWasDown = prev
        pauseWasDown = pause
        if (search && !searchWasDown) openSearch(client)
        searchWasDown = search
    }

    override fun render(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        ShortsFeed.drawn()
        drawnAt = System.currentTimeMillis()
        val ready = picture.update(ShortsFeed.frames)
        fit(client)
        drawPillBackground(graphics, width, height)
        // The page shows its own controls when the mouse moves over the video.
        val point = cursor(client)
        if (point != null && point != pointedAt) ShortsFeed.send("move ${point.first} ${point.second}")
        pointedAt = point
        if (ready) {
            graphics.riverBlit(picture.id(), x, y, 0f, 0f, width, height, picture.width(), picture.height(), picture.width(), picture.height())
        } else {
            graphics.fill(x, y, x + width, y + height, 0xF00D0E11.toInt())
            lines(client, graphics, when (ShortsFeed.state) {
                ShortsFeed.State.NO_LAUNCHER -> arrayOf("Start from", "the River", "launcher")
                ShortsFeed.State.OFFLINE -> arrayOf("No internet")
                else -> arrayOf("Loading YouTube")
            }, y + height / 2 - 8)
        }
        if (System.currentTimeMillis() - ShortsFeed.signInAskedAt < SIGN_IN_NOTE_MS) {
            graphics.fill(x, y + height - 26, x + width, y + height, 0xF00D0E11.toInt())
            lines(client, graphics, arrayOf("Sign in from the", "YouTube settings"), y + height - 22)
        }
    }

    override fun renderEditorPreview(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        // The video itself, so it can be placed and sized by what it looks like.
        if (active) return render(client, graphics, tickDelta)
        fit(client)
        drawPillBackground(graphics, width, height)
        graphics.fill(x, y, x + width, y + height, 0xF00D0E11.toInt())
        lines(client, graphics, arrayOf("YouTube"), y + height / 2 - 4)
    }

    /** A share of the screen, so it is the same real size at every GUI scale. Videos are wide. */
    private fun fit(client: Minecraft) {
        if (picture.width() > picture.height()) {
            width = (client.window.guiScaledWidth * WIDE_SHARE).toInt()
            height = width * picture.height() / picture.width()
        } else {
            height = (client.window.guiScaledHeight * SCREEN_SHARE).toInt()
            width = height * 9 / 16
        }
    }

    private fun lines(client: Minecraft, graphics: GuiGraphics, text: Array<String>, top: Int) {
        text.forEachIndexed { i, line ->
            graphics.drawString(client.font, line, x + (width - client.font.width(line)) / 2, top + i * 10, 0xFFF3F4F6.toInt(), false)
        }
    }

    /** Where the cursor is on the picture, as fractions of it, or null when it is elsewhere. */
    private fun cursor(client: Minecraft): Pair<Float, Float>? {
        val screen = client.screen
        if (!active || screen == null || (screen is RiverScreen && screen !is RiverVideoScreen)) return null
        if (System.currentTimeMillis() - drawnAt > 200) return null
//? if >=1.21.9 {
        val mx = client.mouseHandler.getScaledXPos(client.window)
        val my = client.mouseHandler.getScaledYPos(client.window)
//?} else {
/*        val mx = client.mouseHandler.xpos() * client.window.guiScaledWidth / client.window.screenWidth
        val my = client.mouseHandler.ypos() * client.window.guiScaledHeight / client.window.screenHeight
*///?}
        val scale = scaleFactor()
        val fx = ((mx - x) / scale / width).toFloat()
        val fy = ((my - y) / scale / height).toFloat()
        return if (fx in 0f..1f && fy in 0f..1f) fx to fy else null
    }

    fun onClick(client: Minecraft): Boolean {
        val (fx, fy) = cursor(client) ?: return false
        ShortsFeed.send("click $fx $fy")
        return true
    }

    fun onScroll(client: Minecraft, amount: Double): Boolean {
        val (fx, fy) = cursor(client) ?: return false
        // Wheel up is the previous video, as on the page.
        if (amount != 0.0) ShortsFeed.send("wheel $fx $fy ${if (amount > 0) 1 else -1}")
        return true
    }
}

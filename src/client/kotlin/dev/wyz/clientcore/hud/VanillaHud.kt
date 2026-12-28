package dev.wyz.clientcore.hud

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.GameHudModule
import dev.wyz.clientcore.module.impl.ScoreboardModule
import dev.wyz.clientcore.module.settings.ActionSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.ui.ClientUi
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}

/**
 * The game's own HUD parts, movable in the HUD editor while Game HUD is on. Each is a Module
 * only so the editor can drag, snap and anchor it like any other element; none is registered,
 * so they never show up in the menu. Where one is dragged, the mixins move vanilla's drawing
 * by the same distance.
 */
class VanillaHudPart(
    id: String,
    name: String,
    /** Where the game draws it: x, y, width, height for a screen of this GUI size. */
    private val home: (sw: Int, sh: Int) -> IntArray,
    private val sizes: GameHudModule.(MutableList<Setting>) -> Unit = {}
) : Module("vanilla_$id", name, "The game's own ${name.lowercase()}", ModuleCategory.HUD, "item:minecraft:item_frame", 0, 0) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override val showInMenu: Boolean = false
    override val hasKeybind: Boolean = false

    private fun homeRect(client: Minecraft) = home(client.window.guiScaledWidth, client.window.guiScaledHeight)

    override fun editorApproximateSize(client: Minecraft): Pair<Int, Int> {
        val rect = homeRect(client)
        return rect[2] to rect[3]
    }

    /** Sets x and y for this frame: where it was dragged to, or where the game puts it. */
    fun place(client: Minecraft) {
        if (placed) {
            resolveAnchor(client, client.window.guiScaledWidth, client.window.guiScaledHeight)
        } else {
            val rect = homeRect(client)
            x = rect[0]
            y = rect[1]
        }
    }

    /** How far it was moved from the game's spot; zero while Game HUD is off. */
    fun shiftX(client: Minecraft): Int {
        if (!moved()) return 0
        place(client)
        return x - homeRect(client)[0]
    }

    fun shiftY(client: Minecraft): Int {
        if (!moved()) return 0
        place(client)
        return y - homeRect(client)[1]
    }

    private fun moved() = placed && ModuleRegistry.get<GameHudModule>("game_hud")?.active == true

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Position"))
        list.add(ActionSetting("Back to default", "Reset") { resetPosition() })
        ModuleRegistry.get<GameHudModule>("game_hud")?.sizes(list)
    }

    /** What the editor draws in the box, for parts that are not on screen all the time. */
    override fun renderEditorPreview(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        val (w, h) = editorApproximateSize(client)
        // The hotbar is always there for real, so it needs no stand-in.
        if (id == "vanilla_hotbar") return
        graphics.fill(x, y, x + w, y + h, 0x40000000)
        val font = client.font
        // Named in a corner, so the real boss bar or title underneath stays readable.
        graphics.drawString(font, displayName, x + 3, y + 2, ClientUi.TEXT, true)
    }
}

object VanillaHud {
    private fun gameHud() = ModuleRegistry.get<GameHudModule>("game_hud")

    /** A box of [w] by [h] scaled about ([px], [py]), where the box's top left sits at ([left], [top]). */
    private fun scaled(px: Int, py: Int, left: Int, top: Int, w: Int, h: Int, scale: Float) = intArrayOf(
        (px + (left - px) * scale).toInt(), (py + (top - py) * scale).toInt(), (w * scale).toInt(), (h * scale).toInt()
    )

    @JvmField
    val HOTBAR = VanillaHudPart("hotbar", "Hotbar", { sw, sh -> intArrayOf(sw / 2 - 91, sh - 49, 182, 49) })

    @JvmField
    val BOSS = VanillaHudPart("boss", "Boss bar", { sw, _ ->
        scaled(sw / 2, 0, sw / 2 - 91, 2, 182, 20, gameHud()?.takeIf { it.active }?.bossSize() ?: 1f)
    }, { sizeSetting(it, "Size", "gh_boss_size") })

    @JvmField
    val ACTION_BAR = VanillaHudPart("action_bar", "Action bar", { sw, sh ->
        scaled(sw / 2, sh - 68, sw / 2 - 60, sh - 75, 120, 14, gameHud()?.takeIf { it.active }?.barSize() ?: 1f)
    }, { sizeSetting(it, "Size", "gh_bar_size") })

    @JvmField
    val TITLE = VanillaHudPart("title", "Title", { sw, sh ->
        scaled(sw / 2, sh / 2, sw / 2 - 70, sh / 2 - 42, 140, 66, gameHud()?.takeIf { it.active }?.titleSize() ?: 1f)
    }, { sizeSetting(it, "Size", "gh_title_size") })

    @JvmField
    val SCOREBOARD = VanillaHudPart("scoreboard", "Scoreboard", { sw, sh ->
        val scale = (ModuleRegistry.get<ScoreboardModule>("scoreboard")?.scalePct() ?: 100) / 100f
        scaled(sw, sh / 2, sw - 92, sh / 2 - 44, 90, 88, scale)
    })

    @JvmField
    val EFFECTS = VanillaHudPart("effects", "Effects", { sw, _ -> intArrayOf(sw - 101, 1, 100, 52) })

    @JvmField
    val TAB_LIST = VanillaHudPart("tab_list", "Tab list", { sw, _ ->
        scaled(sw / 2, 0, sw / 2 - 90, 10, 180, 60, gameHud()?.takeIf { it.active }?.tabSize() ?: 1f)
    }, { sizeSetting(it, "Size", "gh_tab_size") })

    // The tab list shares the top of the screen with the boss bar, so it goes underneath.
    val parts: List<VanillaHudPart> = listOf(TAB_LIST, HOTBAR, BOSS, ACTION_BAR, TITLE, SCOREBOARD, EFFECTS)

    /** The parts the editor shows: all of them while Game HUD is on, none otherwise. */
    fun editable(client: Minecraft): List<VanillaHudPart> {
        if (gameHud()?.active != true) return emptyList()
        parts.forEach { it.place(client) }
        return parts
    }

    /**
     * Moves what is drawn next by the part's offset. Returns true when it pushed a pose,
     * which the caller must then [pop].
     */
    @JvmStatic
    fun push(graphics: GuiGraphics, part: VanillaHudPart): Boolean {
        val client = Minecraft.getInstance()
        val dx = part.shiftX(client)
        val dy = part.shiftY(client)
        if (dx == 0 && dy == 0) return false
        val pose = graphics.pose()
//? if >=1.21.6 {
        pose.pushMatrix()
        pose.translate(dx.toFloat(), dy.toFloat())
//?} else {
/*        pose.pushPose()
        pose.translate(dx.toFloat(), dy.toFloat(), 0f)
*///?}
        return true
    }

    @JvmStatic
    fun pop(graphics: GuiGraphics) {
//? if >=1.21.6 {
        graphics.pose().popMatrix()
//?} else {
/*        graphics.pose().popPose()
*///?}
    }
}

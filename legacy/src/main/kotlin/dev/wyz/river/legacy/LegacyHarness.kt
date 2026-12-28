package dev.wyz.river.legacy

import dev.wyz.river.core.DevShot
import net.minecraft.client.MinecraftClient
import net.minecraft.client.gui.screen.TitleScreen
import net.minecraft.client.util.ScreenshotUtils
import net.minecraft.world.level.LevelGeneratorType
import net.minecraft.world.level.LevelInfo

/** Development screenshots only. */
object LegacyHarness : DevShot.Harness {
    private val mc get() = MinecraftClient.getInstance()
    private const val WORLD = "RiverDevShot"

    override val onTitle: Boolean get() = mc.currentScreen is TitleScreen
    override val inWorld: Boolean get() = mc.player != null && mc.currentScreen == null

    override fun enterWorld() {
        val info = LevelInfo(1L, LevelInfo.GameMode.CREATIVE, false, false, LevelGeneratorType.DEFAULT).enableCommands()
        mc.startIntegratedServer(WORLD, WORLD, info)
    }

    override fun dress() {
        val player = mc.player ?: return
        player.sendChatMessage("/replaceitem entity @p slot.armor.head minecraft:diamond_helmet")
        player.sendChatMessage("/replaceitem entity @p slot.armor.chest minecraft:iron_chestplate")
        player.sendChatMessage("/replaceitem entity @p slot.hotbar.0 minecraft:diamond_sword")
        player.sendChatMessage("/effect @p speed 600 1")
    }

    override fun screenshot(name: String) {
        ScreenshotUtils.saveScreenshot(mc.runDirectory, name, mc.width, mc.height, mc.framebuffer)
        println("[River] Saved screenshot as $name")
    }

    override fun close() = mc.setScreen(null)
    override fun quit() = mc.scheduleStop()
}

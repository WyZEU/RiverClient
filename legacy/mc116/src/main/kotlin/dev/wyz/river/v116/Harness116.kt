package dev.wyz.river.v116

import dev.wyz.river.core.DevShot
import net.minecraft.client.Minecraft
import net.minecraft.client.Screenshot
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.core.Registry
import net.minecraft.core.RegistryAccess
import net.minecraft.world.Difficulty
import net.minecraft.world.level.DataPackConfig
import net.minecraft.world.level.GameRules
import net.minecraft.world.level.GameType
import net.minecraft.world.level.LevelSettings
import net.minecraft.world.level.levelgen.WorldGenSettings

/** Development screenshots only. World creation is written for 1.16.5. */
object Harness116 : DevShot.Harness {
    private val mc get() = Minecraft.getInstance()
    private const val WORLD = "RiverDevShot"

    override val onTitle: Boolean get() = mc.screen is TitleScreen && mc.overlay == null
    override val inWorld: Boolean get() = mc.player != null && mc.screen == null

    override fun enterWorld() {
        if (mc.levelSource.levelExists(WORLD)) {
            mc.loadLevel(WORLD)
            return
        }
        val registries = RegistryAccess.builtin()
        val settings = LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, GameRules(), DataPackConfig.DEFAULT)
        val generation = WorldGenSettings.makeDefault(
            registries.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY),
            registries.registryOrThrow(Registry.BIOME_REGISTRY),
            registries.registryOrThrow(Registry.NOISE_GENERATOR_SETTINGS_REGISTRY)
        )
        mc.createLevel(WORLD, settings, registries, generation)
    }

    override fun dress() {
        val player = mc.player ?: return
        player.chat("/replaceitem entity @s armor.head minecraft:diamond_helmet")
        player.chat("/replaceitem entity @s armor.chest minecraft:iron_chestplate")
        player.chat("/replaceitem entity @s weapon.mainhand minecraft:diamond_sword")
        player.chat("/effect give @s minecraft:speed 600 1")
    }

    override fun screenshot(name: String) {
        Screenshot.grab(mc.gameDirectory, name, mc.window.width, mc.window.height, mc.mainRenderTarget) { println("[River] " + it.string) }
    }

    override fun close() = mc.setScreen(null)
    override fun quit() = mc.stop()
}

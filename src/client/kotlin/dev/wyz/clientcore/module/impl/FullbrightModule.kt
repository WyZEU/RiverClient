package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.BorrowedOption
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import net.minecraft.client.Minecraft

/**
 * Raises the gamma value past the vanilla slider cap — the same effect as editing
 * options.txt by hand, which vanilla accepts. Restores your previous brightness on disable.
 */
class FullbrightModule : Module("fullbright", "Fullbright", "Maximum brightness everywhere", ModuleCategory.VISUAL, "item:minecraft:torch", 8, 316, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    private val gamma = BorrowedOption { it.gamma() }
    private val intensity: Int get() = scalar("intensity", 10).coerceIn(2, 15)

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Brightness"))
        list.add(IntSetting("Intensity", 2, 15, { intensity }, { setScalar("intensity", it) }))
    }

    /** Called every tick regardless of enabled state so disabling restores the old gamma. */
    fun sync(client: Minecraft) {
        if (active) gamma.set(client.options, intensity.toDouble()) else gamma.release(client.options)
    }
}

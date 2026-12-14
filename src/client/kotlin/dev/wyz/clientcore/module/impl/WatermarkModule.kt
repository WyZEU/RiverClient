package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.ClientCore
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting

/**
 * The River watermark. Draws only over menus (pause, inventory, ...) — see
 * [dev.wyz.clientcore.hud.WatermarkRenderer]. This module just holds the toggle
 * and the corner choice; it has no in-world HUD element to place.
 */
class WatermarkModule : Module("watermark", "Watermark", "River logo in the corner of menus", ModuleCategory.VISUAL, "item:minecraft:white_banner", 0, 0) {

    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    private val corners = listOf("Top left", "Top right", "Bottom left", "Bottom right")

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Watermark"))
        list.add(ChoiceSetting(
            "Corner",
            corners,
            { corners.getOrElse(ClientCore.config.watermarkCorner) { corners.last() } },
            { ClientCore.config.watermarkCorner = corners.indexOf(it).coerceAtLeast(0) }
        ))
    }
}

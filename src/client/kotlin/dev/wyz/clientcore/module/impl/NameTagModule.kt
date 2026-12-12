package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.Setting

/** Retains legacy name tag profile data. */
class NameTagModule : Module(
    id = "nametag",
    displayName = "River Badge",
    description = "River badge next to your name",
    category = ModuleCategory.COSMETICS,
    icon = "item:minecraft:name_tag",
    defaultX = 0,
    defaultY = 0,
    defaultEnabled = false
) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override val showInMenu: Boolean = false

    fun textShadow(): Boolean = editorNameTag().textShadow

    override fun acceptsDraggablePosition(): Boolean = false

    override fun showPositionControlsInEditor(): Boolean = false

    override fun addModuleSettings(list: MutableList<Setting>) {
    }
}

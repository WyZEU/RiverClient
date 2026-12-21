package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.Setting

/**
 * Blends each frame of the world with the ones before it. The work is done by
 * [dev.wyz.clientcore.world.MotionBlur]; 1.21.6 and later.
 */
class MotionBlurModule : Module("motion_blur", "Motion Blur", "Smooths movement with a trail", ModuleCategory.VISUAL, "item:minecraft:feather", 0, 0, false) {

    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    fun strength() = scalar("strength", 2).coerceIn(1, 5)

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(IntSetting("Strength", 1, 5, { strength() }, { setScalar("strength", it) }, ""))
    }
}

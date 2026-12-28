package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile

/** Seconds left above lit TNT. Drawn only where the TNT itself is in view. */
class TntCountdownModule : Module("tnt_countdown", "TNT Countdown", "Time left above lit TNT", ModuleCategory.VISUAL, "item:minecraft:tnt", 0, 0, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false
}

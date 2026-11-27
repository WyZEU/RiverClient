package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.mixin.OptionInstanceAccessor
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import net.minecraft.client.Minecraft

/**
 * How much the camera shakes when you take damage. Drives the game's own Damage Tilt setting,
 * so it works the same on every version, and puts your old value back when it is turned off.
 */
class HurtCamModule : Module("hurt_cam", "Hurt Cam", "Less or no camera shake when you take damage", ModuleCategory.VISUAL, "item:minecraft:iron_sword", 8, 336, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    private var saved: Double? = null
    private var applied = false

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Camera"))
        list.add(IntSetting("Shake", 0, 100, { scalar("shake", 0) }, { setScalar("shake", it) }))
    }

    /** Called every tick, on or off, so turning it off restores the old value. */
    fun sync(client: Minecraft) {
        val tilt = client.options.damageTiltStrength()
        if (active) {
            if (!applied) {
                saved = tilt.get()
                applied = true
            }
            @Suppress("UNCHECKED_CAST")
            (tilt as OptionInstanceAccessor).setRawValue(scalar("shake", 0).coerceIn(0, 100) / 100.0)
        } else if (applied) {
            @Suppress("UNCHECKED_CAST")
            (tilt as OptionInstanceAccessor).setRawValue(saved ?: 1.0)
            applied = false
        }
    }
}

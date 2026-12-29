package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}

/**
 * ToggleSprint as Lunar and Feather have it: sprint stays on, the sprint key switches it
 * off and on again, and optionally the sneak key toggles sneaking the same way. Both only
 * hold the vanilla key down for you - identical to sitting on Ctrl or Shift, which is why
 * every server allows it.
 */
class ToggleSprintModule : Module("toggle_sprint", "Toggle Sprint", "Sprint and sneak without holding keys", ModuleCategory.GAMEPLAY, "item:minecraft:golden_boots", 8, 370, false) {
    override val styleOpts = setOf(StyleOpt.PADDING, StyleOpt.BORDER, StyleOpt.TEXT, StyleOpt.SHADOW)
    override val showsHudContent: Boolean get() = effectiveToggleSprint().showIndicator
    private var sprintOn = true
    private var sneakOn = false
    private var heldSprint = false
    private var heldSneak = false

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Sprint"))
        list.add(BoolSetting("Toggle sneak too", { mutableToggleSprint().toggleSneak }, { mutableToggleSprint().toggleSneak = it }))
        list.add(BoolSetting("Show status on screen", { mutableToggleSprint().showIndicator }, { mutableToggleSprint().showIndicator = it }))
    }

    /** Called every tick regardless of enabled state so the keys are released on disable. */
    fun sync(client: Minecraft) {
        val playing = active && client.player != null && client.screen == null
        val sprintKey = client.options.keySprint
        val sneakKey = client.options.keyShift
        // A press of the real key flips the toggle. consumeClick only counts presses of
        // the physical key; holding it down for the player below does not add any.
        if (playing) {
            while (sprintKey.consumeClick()) sprintOn = !sprintOn
            if (effectiveToggleSprint().toggleSneak) {
                while (sneakKey.consumeClick()) sneakOn = !sneakOn
            } else {
                while (sneakKey.consumeClick()) Unit
                sneakOn = false
            }
        }
        if (!active) {
            sprintOn = true
            sneakOn = false
            // Presses made while it is off would otherwise all count the moment it is switched on.
            while (sprintKey.consumeClick()) Unit
            while (sneakKey.consumeClick()) Unit
        }

        val holdSprint = playing && sprintOn
        if (holdSprint || heldSprint) hold(sprintKey, holdSprint)
        heldSprint = holdSprint

        val holdSneak = playing && sneakOn
        if (holdSneak || heldSneak) hold(sneakKey, holdSneak)
        heldSneak = holdSneak
    }

    /**
     * With Minecraft's own sprint or sneak option on Toggle, pressing a key switches it over and
     * releasing it does nothing. So only press when the key is not where it should be yet.
     */
    private fun hold(key: KeyMapping, down: Boolean) {
        if (key.isDown == down) return
        key.isDown = down
        if (key.isDown != down) key.isDown = true
    }

    override fun render(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        if (!effectiveToggleSprint().showIndicator) return
        val player = client.player ?: return
        when {
            sneakOn -> drawStat(client, graphics, "", "Sneaking (toggled)")
            sprintOn && player.isSprinting -> drawStat(client, graphics, "", "Sprinting (toggled)")
            sprintOn -> drawStat(client, graphics, "", "Sprint (toggled)")
        }
    }

    override fun renderEditorPreview(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        if (showsHudContent) drawStat(client, graphics, "", "Sprinting (toggled)")
    }
}

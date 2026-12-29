package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.pvp.HitTracker
import net.minecraft.client.Minecraft
import java.util.Locale
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}

/**
 * Shows the distance of your last landed hit. Purely informational — it measures,
 * it never extends. Standard on legit clients.
 */
class ReachDisplayModule : Module("reach_display", "Reach Display", "Distance of your last hit", ModuleCategory.HUD, "item:minecraft:fishing_rod", 8, 226, false) {
    override fun render(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        if (System.currentTimeMillis() - HitTracker.reachAt > 3000L) return
        drawStat(client, graphics, "Reach", "%.2fm".format(Locale.ROOT, HitTracker.reach))
    }

    override fun renderEditorPreview(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        drawStat(client, graphics, "Reach", "2.87m")
    }
}

package dev.wyz.clientcore.world

import net.minecraft.client.Minecraft
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.level.Level
import net.minecraft.world.level.material.FogType

/** Whether there is a sky to look at: not with the view in water, lava or powder snow, and not while blinded. */
fun seesSky(client: Minecraft): Boolean {
    val player = client.player ?: return false
    if (player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)) return false
//? if >=26.2 {
/*    val camera = client.gameRenderer.mainCamera()
*///?} else {
    val camera = client.gameRenderer.mainCamera
//?}
    return camera.fluidInCamera == FogType.NONE
}

/** How dark the sky is: 0 in daylight, up to 11 at night. Rain pushes it up a little by day. */
fun darkness(level: Level): Int {
//? if >=1.21.2 {
    return level.skyDarken
//?} else {
/*    // 1.21 and 1.21.1 only work this out on the server: a client's own value stays at what it was
    // when the world was joined. This is the same sum.
    val sun = net.minecraft.util.Mth.cos(level.dimensionType().timeOfDay(level.dayTime) * (Math.PI * 2).toFloat())
    val light = 0.5f + 2f * sun.coerceIn(-0.25f, 0.25f)
    return ((1f - light * (1f - level.getRainLevel(1f) * 5f / 16f) * (1f - level.getThunderLevel(1f) * 5f / 16f)) * 11f).toInt()
*///?}
}

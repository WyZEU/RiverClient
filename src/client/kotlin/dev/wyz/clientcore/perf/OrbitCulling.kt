package dev.wyz.clientcore.perf

import net.minecraft.client.Minecraft
import kotlin.math.abs

/**
 * Keeps the world drawn all round while River's own cameras swing away from where the player
 * faces (the pause menu's turntable and Freelook).
 *
 * The renderer keeps a list of the chunk sections it can see and refreshes it as you move or
 * turn your head. These cameras turn the view without the player turning, and the world behind
 * you could stay missing. Every 30 degrees of turn (at most four times a second) this asks the
 * renderer to work the list out again from the camera, which is what Sodium listens to as well.
 */
object OrbitCulling {
    private const val STEP_DEGREES = 30f
    private const val MIN_GAP_MS = 250L

    private var lastYaw = Float.NaN
    private var lastPitch = Float.NaN
    private var lastAt = 0L

    /** Called with the camera's angles each frame one of River's cameras sets them. */
    @JvmStatic
    fun turned(yaw: Float, pitch: Float) {
        val now = System.currentTimeMillis()
        if (!lastYaw.isNaN()) {
            val dy = abs(wrap(yaw - lastYaw))
            val dp = abs(pitch - lastPitch)
            if ((dy < STEP_DEGREES && dp < STEP_DEGREES) || now - lastAt < MIN_GAP_MS) return
        }
        lastYaw = yaw
        lastPitch = pitch
        lastAt = now
        val renderer = Minecraft.getInstance().levelRenderer
//? if >=26.2 {
        /*renderer.sectionOcclusionGraph().invalidate()
*///?} else {
        renderer.needsUpdate()
//?}
    }

    /** Forgets the last angles, so the next camera starts with a refresh. */
    @JvmStatic
    fun reset() {
        lastYaw = Float.NaN
    }

    private fun wrap(degrees: Float): Float {
        var d = degrees % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }
}

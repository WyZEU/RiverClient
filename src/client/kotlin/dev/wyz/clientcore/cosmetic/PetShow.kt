package dev.wyz.clientcore.cosmetic

import dev.wyz.clientcore.cosmetic.PetMesh.Move
import dev.wyz.clientcore.dev.DevClock

/** One pet in a menu: it stands there, and does something when it is asked to. */
class PetShow(val style: PetCosmetics.Style) {
    private val mesh = style.mesh
    val flies get() = mesh.flies

    // Its size while it just stands there, in blocks and turned as on its card, to fit it in.
    val low: Float; val high: Float; val wide: Float
    init {
        val p = mesh.pose(mesh.sample(Move.IDLE, 0.3f), 0f, 0f)
        fun reach(axis: Int) = (axis until p.size step 3).maxOf { p[it] } - (axis until p.size step 3).minOf { p[it] }
        low = (1 until p.size step 3).minOf { p[it] }
        high = reach(1) + reach(2) * 0.15f
        wide = reach(0) * 0.85f + reach(2) * 0.53f
    }
    private var move = Move.IDLE
    private var since = DevClock.millis()
    private var before: FloatArray? = null

    private fun seconds() = (DevClock.millis() - since) / 1000f

    fun play(next: Move) {
        if (next == move || mesh.clip(next) == null) return
        before = bones()
        move = next
        since = DevClock.millis()
    }

    private fun bones(): FloatArray {
        val now = mesh.sample(move, seconds())
        val from = before ?: return now
        val t = seconds() / 0.25f
        if (t >= 1f) { before = null; return now }
        return mesh.mix(from, now, t * t * (3 - 2 * t))
    }

    /** Every corner in blocks from its feet, with its head turned by so many degrees. */
    fun points(lookYaw: Float = 0f, lookPitch: Float = 0f): FloatArray {
        val clip = mesh.clip(move)
        if (clip != null && !clip.loop && seconds() >= clip.seconds) play(Move.IDLE)
        val looks = move == Move.IDLE
        return mesh.pose(bones(), if (looks) lookYaw else 0f, if (looks) lookPitch else 0f)
    }
}

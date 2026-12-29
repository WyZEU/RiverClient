package dev.wyz.clientcore.cosmetic

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.renderer.texture.OverlayTexture
import org.joml.Vector3f
import java.io.DataInputStream
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A pet: boxes on bones, and clips that move the bones. Each clip stores its bones frame by frame,
 * so two clips can be mixed into each other. Made by scripts/pets/build.py.
 */
class PetMesh private constructor(
    /** Blocks per model block: the pets are smaller than they are drawn. */
    val scale: Float,
    val flies: Boolean,
    private val bones: Array<Bone>,
    private val faces: Array<Face>,
    private val clips: Array<Clip?>
) {
    enum class Move { IDLE, WALK, RUN, SIT, SWIM, FLOAT, AIR, TRICK, HAPPY, DIVE }

    private class Bone(val parent: Int, val pivot: Vector3f, val rest: Vector3f, val look: Float, val drag: Float, val lag: Float)
    /** Every corner has its own bone: a joint is a quad between two of them, so it stretches instead of opening. */
    private class Face(val bones: IntArray, val glow: Boolean, val points: FloatArray, val uv: FloatArray)

    /** [stride] is how many blocks one loop walks, or 0 when the clip does not walk. */
    class Clip(val seconds: Float, val loop: Boolean, val stride: Float, val frames: Int, val slots: IntArray, val values: Array<ShortArray>)

    fun clip(move: Move): Clip? = clips[move.ordinal]

    /** The bones of one clip at [time] seconds: nine numbers each, for turn, move and size. */
    fun sample(move: Move, time: Float): FloatArray {
        val out = FloatArray(bones.size * 9)
        val clip = clips[move.ordinal] ?: clips[0]!!
        val at = if (clip.loop) (time / clip.seconds - floor(time / clip.seconds)) * clip.frames
            else (time / clip.seconds).coerceIn(0f, 1f) * (clip.frames - 1)
        val a = at.toInt().coerceAtMost(clip.frames - 1)
        val b = if (clip.loop) (a + 1) % clip.frames else minOf(a + 1, clip.frames - 1)
        val part = at - a
        for ((i, slot) in clip.slots.withIndex()) {
            val v = clip.values[i]
            val step = STEPS[slot % 9 / 3]
            out[slot] = if (v.size == 1) v[0] / step else (v[a] + (v[b] - v[a]) * part) / step
        }
        return out
    }

    /** Moves [from] towards [to]. Turns take the short way round, so ending a spin does not undo it. */
    fun mix(from: FloatArray, to: FloatArray, amount: Float): FloatArray = FloatArray(to.size) { i ->
        var d = to[i] - from[i]
        if (i % 9 < 3) d -= 360f * (d / 360f).roundToInt()
        from[i] + d * amount
    }

    /**
     * Where every corner is, in blocks from the pet's feet. The head turns by [lookYaw] and [lookPitch],
     * and [trail] tells how far the body has turned or tipped since that many seconds ago, for tails.
     */
    fun pose(v: FloatArray, lookYaw: Float, lookPitch: Float, trail: ((Float) -> Float)? = null, trailPitch: ((Float) -> Float)? = null): FloatArray {
        val at = FloatArray(bones.size * 12)
        val m = FloatArray(12)
        for ((i, bone) in bones.withIndex()) {
            val k = i * 9
            var x = bone.rest.x + v[k] + lookPitch * bone.look
            var y = bone.rest.y + v[k + 1] + lookYaw * bone.look
            val z = bone.rest.z + v[k + 2]
            if (bone.drag != 0f) {
                if (trail != null) y += trail(bone.lag) * bone.drag
                if (trailPitch != null) x += trailPitch(bone.lag) * bone.drag
            }
            val cx = cos(x * RAD); val sx = sin(x * RAD)
            val cy = cos(y * RAD); val sy = sin(y * RAD)
            val cz = cos(z * RAD); val sz = sin(z * RAD)
            val wide = 1f + v[k + 6]; val tall = 1f + v[k + 7]; val deep = 1f + v[k + 8]
            m[0] = cz * cy * wide; m[1] = (cz * sy * sx - sz * cx) * tall; m[2] = (cz * sy * cx + sz * sx) * deep
            m[4] = sz * cy * wide; m[5] = (sz * sy * sx + cz * cx) * tall; m[6] = (sz * sy * cx - cz * sx) * deep
            m[8] = -sy * wide; m[9] = cy * sx * tall; m[10] = cy * cx * deep
            val p = bone.pivot
            for (r in 0..2) m[r * 4 + 3] = p[r] + v[k + 3 + r] - (m[r * 4] * p.x + m[r * 4 + 1] * p.y + m[r * 4 + 2] * p.z)
            val o = i * 12
            if (bone.parent < 0) {
                m.copyInto(at, o)
                continue
            }
            val q = bone.parent * 12
            for (r in 0..2) {
                val a = at[q + r * 4]; val b = at[q + r * 4 + 1]; val c = at[q + r * 4 + 2]
                for (n in 0..3) at[o + r * 4 + n] = a * m[n] + b * m[4 + n] + c * m[8 + n]
                at[o + r * 4 + 3] += at[q + r * 4 + 3]
            }
        }
        val out = FloatArray(faces.size * 12)
        var n = 0
        val size = scale / 16f
        for (face in faces) {
            for (corner in 0..3) {
                val o = face.bones[corner] * 12
                val px = face.points[corner * 3]; val py = face.points[corner * 3 + 1]; val pz = face.points[corner * 3 + 2]
                for (r in 0..2) out[n++] = (at[o + r * 4] * px + at[o + r * 4 + 1] * py + at[o + r * 4 + 2] * pz + at[o + r * 4 + 3]) * size
            }
        }
        return out
    }

    fun drawSolid(pose: PoseStack.Pose, out: VertexConsumer, light: Int, points: FloatArray) {
        for ((i, face) in faces.withIndex()) {
            val o = i * 12
            val ax = points[o + 6] - points[o]; val ay = points[o + 7] - points[o + 1]; val az = points[o + 8] - points[o + 2]
            val bx = points[o + 9] - points[o + 3]; val by = points[o + 10] - points[o + 4]; val bz = points[o + 11] - points[o + 5]
            val nx = ay * bz - az * by; val ny = az * bx - ax * bz; val nz = ax * by - ay * bx
            val length = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
            if (length < 1e-7f) continue // squashed flat, so there is nothing to see
            quad(pose, out, light, face, points, o, true, nx / length, ny / length, nz / length)
        }
    }

    /** The parts that shine, drawn over the solid ones. */
    fun drawGlow(pose: PoseStack.Pose, out: VertexConsumer, points: FloatArray) {
        for ((i, face) in faces.withIndex()) {
            if (!face.glow) continue
            quad(pose, out, FULL_BRIGHT, face, points, i * 12, true, 0f, 1f, 0f)
//? if >=1.21.5 {
            // This render type hides the backs of quads, so a flat flame needs both sides.
            quad(pose, out, FULL_BRIGHT, face, points, i * 12, false, 0f, 1f, 0f)
//?}
        }
    }

    private fun quad(pose: PoseStack.Pose, out: VertexConsumer, light: Int, face: Face, points: FloatArray, o: Int, forward: Boolean, nx: Float, ny: Float, nz: Float) {
        for (step in 0..3) {
            val c = if (forward) step else 3 - step
            out.addVertex(pose, points[o + c * 3], points[o + c * 3 + 1], points[o + c * 3 + 2])
                .setColor(-1)
                .setUv(face.uv[c * 2], face.uv[c * 2 + 1])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz)
        }
    }

    companion object {
        const val DIRECTORY = "textures/cosmetics/pets"
        const val FULL_BRIGHT = 15728880
        private const val RAD = (Math.PI / 180.0).toFloat()
        private val STEPS = floatArrayOf(32f, 256f, 4096f)

        fun load(id: String): PetMesh {
            val source = checkNotNull(PetMesh::class.java.getResourceAsStream("/assets/clientcore/$DIRECTORY/$id.bin"))
            return DataInputStream(source.buffered()).use { input ->
                require(input.readInt() == 0x52504554)
                val scale = input.readFloat()
                val flies = input.readBoolean()
                fun vector() = Vector3f(input.readFloat(), input.readFloat(), input.readFloat())
                val bones = Array(input.readUnsignedShort()) {
                    Bone(input.readShort().toInt(), vector(), vector(), input.readFloat(), input.readFloat(), input.readFloat())
                }
                val faces = Array(input.readUnsignedShort()) {
                    val on = IntArray(4) { input.readUnsignedByte() }
                    val glow = input.readBoolean()
                    val points = FloatArray(12)
                    val uv = FloatArray(8)
                    for (c in 0..3) {
                        for (k in 0..2) points[c * 3 + k] = input.readFloat()
                        for (k in 0..1) uv[c * 2 + k] = input.readFloat()
                    }
                    Face(on, glow, points, uv)
                }
                val clips = arrayOfNulls<Clip>(Move.entries.size)
                repeat(input.readUnsignedByte()) {
                    val move = input.readUnsignedByte()
                    val seconds = input.readFloat()
                    val loop = input.readBoolean()
                    val stride = input.readFloat()
                    val frames = input.readUnsignedShort()
                    val slots = IntArray(input.readUnsignedShort())
                    val values = Array(slots.size) { i ->
                        slots[i] = input.readUnsignedShort()
                        ShortArray(if (input.readBoolean()) 1 else frames) { input.readShort() }
                    }
                    clips[move] = Clip(seconds, loop, stride, frames, slots, values)
                }
                PetMesh(scale, flies, bones, faces, clips)
            }
        }
    }
}

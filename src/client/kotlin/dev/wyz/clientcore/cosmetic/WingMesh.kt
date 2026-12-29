package dev.wyz.clientcore.cosmetic

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.renderer.texture.OverlayTexture
import org.joml.Vector3f
import java.io.DataInputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A pair of wings: bones that fold, open and flap, and quads that hang on one or two of them.
 * The pose is worked out while the game runs, so the wings can answer to what the player does.
 * Only one wing is stored, the other is its mirror image. Made by scripts/wings/build.py.
 */
class WingMesh private constructor(private val bones: Array<Bone>, private val faces: Array<Face>) {
    private class Bone(
        val parent: Int, val pivot: Vector3f, val fold: Vector3f, val spread: Vector3f, val flap: Vector3f,
        val lag: Float, val bob: Vector3f, val upright: Boolean
    )

    private class Face(
        val glow: Boolean, val phase: Float,
        /** Fire has several pictures under each other in the texture, [step] apart. Anything else has one. */
        val frames: Int, val step: Float,
        val points: Array<Vector3f>, val boneA: IntArray, val boneB: IntArray, val weight: FloatArray, val uv: FloatArray
    )

    /**
     * Where every corner is right now. [beat] counts wing beats, [spread] goes from 0 (folded) to
     * 1 (open), [strength] is how hard they flap, and [push] is air holding the tips up or down.
     * [lean] tips the flames over, in radians: 0 burns straight up and -PI / 2 straight back.
     */
    fun pose(beat: Float, spread: Float, strength: Float, push: Float, lean: Float = 0f): FloatArray {
        val at = FloatArray(bones.size * 12)
        for ((i, bone) in bones.withIndex()) {
            val turn = 2f * PI.toFloat() * (beat - bone.lag)
            // Down is faster than up, like a real wing beat.
            val swing = sin(turn + 0.4f * sin(turn)) * strength + push
            val x = bone.fold.x + (bone.spread.x - bone.fold.x) * spread + bone.flap.x * swing + if (bone.upright) lean else 0f
            val y = bone.fold.y + (bone.spread.y - bone.fold.y) * spread + bone.flap.y * swing
            val z = bone.fold.z + (bone.spread.z - bone.fold.z) * spread + bone.flap.z * swing
            val cx = cos(x); val sx = sin(x); val cy = cos(y); val sy = sin(y); val cz = cos(z); val sz = sin(z)
            val m = floatArrayOf(
                cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx, 0f,
                sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx, 0f,
                -sy, cy * sx, cy * cx, 0f
            )
            val p = bone.pivot
            val lift = sin(turn)
            for (r in 0..2) m[r * 4 + 3] = p[r] + bone.bob[r] * lift - (m[r * 4] * p.x + m[r * 4 + 1] * p.y + m[r * 4 + 2] * p.z)
            val o = i * 12
            if (bone.parent < 0) {
                m.copyInto(at, o)
                continue
            }
            val q = bone.parent * 12
            for (r in 0..2) {
                val a = at[q + r * 4]; val b = at[q + r * 4 + 1]; val c = at[q + r * 4 + 2]; val d = at[q + r * 4 + 3]
                if (bone.upright) {
                    // Goes where its parent goes but keeps standing straight, like a flame.
                    for (k in 0..3) at[o + r * 4 + k] = m[r * 4 + k]
                    at[o + r * 4 + 3] += a * p.x + b * p.y + c * p.z + d - p[r]
                } else {
                    for (k in 0..3) at[o + r * 4 + k] = a * m[k] + b * m[4 + k] + c * m[8 + k]
                    at[o + r * 4 + 3] += d
                }
            }
        }
        val out = FloatArray(faces.size * 12)
        var n = 0
        for (face in faces) for (corner in 0..3) {
            val p = face.points[corner]
            val a = face.boneA[corner] * 12
            val b = face.boneB[corner] * 12
            val w = face.weight[corner]
            for (r in 0..2) {
                fun on(o: Int) = at[o + r * 4] * p.x + at[o + r * 4 + 1] * p.y + at[o + r * 4 + 2] * p.z + at[o + r * 4 + 3]
                val v = on(a)
                out[n++] = (if (w == 0f) v else v + (on(b) - v) * w) / 16f
            }
        }
        return out
    }

    /** The wings as solid, lit pixels. */
    fun drawSolid(pose: PoseStack.Pose, out: VertexConsumer, light: Int, points: FloatArray) {
        val normal = Vector3f()
        for (side in SIDES) for ((i, face) in faces.withIndex()) {
            val o = i * 12
            if (face.frames > 1) {
                quad(pose, out, FULL_BRIGHT, -1, face, points, o, side, side > 0, UP)
                continue
            }
            val ax = (points[o + 6] - points[o]) * side; val ay = points[o + 7] - points[o + 1]; val az = points[o + 8] - points[o + 2]
            val bx = (points[o + 9] - points[o + 3]) * side; val by = points[o + 10] - points[o + 4]; val bz = points[o + 11] - points[o + 5]
            // Mirroring turns a quad inside out, so the mirrored one is wound the other way.
            normal.set(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx).mul(side)
            if (normal.lengthSquared() < 1e-12f) continue
            normal.normalize()
            quad(pose, out, light, -1, face, points, o, side, side > 0, normal)
        }
    }

    /** The parts that shine, drawn over the solid ones. [pulse] makes the light breathe. */
    fun drawGlow(pose: PoseStack.Pose, out: VertexConsumer, points: FloatArray, pulse: Float) {
        for (side in SIDES) for ((i, face) in faces.withIndex()) {
            if (!face.glow) continue
            val alpha = if (face.frames > 1) 1f else 0.62f + 0.38f * sin(2f * PI.toFloat() * (pulse - face.phase))
            val colour = ((alpha * 255f).toInt() shl 24) or 0xFFFFFF
            quad(pose, out, FULL_BRIGHT, colour, face, points, i * 12, side, true, UP)
//? if >=1.21.5 {
            // This render type hides the backs of quads, so a flat glow needs both sides.
            quad(pose, out, FULL_BRIGHT, colour, face, points, i * 12, side, false, UP)
//?}
        }
    }

    private fun quad(
        pose: PoseStack.Pose, out: VertexConsumer, light: Int, colour: Int,
        face: Face, points: FloatArray, o: Int, side: Float, forward: Boolean, normal: Vector3f
    ) {
        val down = if (face.frames == 1) 0f else picture(face) * face.step
        for (step in 0..3) {
            val c = if (forward) step else 3 - step
            out.addVertex(pose, points[o + c * 3] * side, points[o + c * 3 + 1], points[o + c * 3 + 2])
                .setColor(colour)
                .setUv(face.uv[c * 2], face.uv[c * 2 + 1] + down)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, normal.x, normal.y, normal.z)
        }
    }

    /** Which picture of the fire shows now. Every flame starts somewhere else in the loop. */
    private fun picture(face: Face): Int =
        ((dev.wyz.clientcore.dev.DevClock.millis() / PICTURE_MILLIS + (face.phase * face.frames).toLong()) % face.frames).toInt()

    companion object {
        private const val PICTURE_MILLIS = 60L
        const val DIRECTORY = "textures/cosmetics/wings"
        private const val FULL_BRIGHT = 15728880
        private val SIDES = floatArrayOf(1f, -1f)
        private val UP = Vector3f(0f, -1f, 0f)

        fun load(id: String): WingMesh {
            val source = checkNotNull(WingMesh::class.java.getResourceAsStream("/assets/clientcore/$DIRECTORY/$id.bin"))
            return DataInputStream(source.buffered()).use { input ->
                require(input.readInt() == 0x52574E32)
                fun vector() = Vector3f(input.readFloat(), input.readFloat(), input.readFloat())
                val bones = Array(input.readUnsignedShort()) {
                    Bone(input.readShort().toInt(), vector(), vector(), vector(), vector(), input.readFloat(), vector(), input.readBoolean())
                }
                val faces = Array(input.readUnsignedShort()) {
                    val kind = input.readUnsignedByte() // 0 is solid, 1 shines, more is fire with that many pictures
                    val phase = input.readFloat()
                    val step = if (kind > 1) input.readFloat() else 0f
                    val boneA = IntArray(4)
                    val boneB = IntArray(4)
                    val weight = FloatArray(4)
                    val uv = FloatArray(8)
                    val points = Array(4) { c ->
                        vector().also {
                            boneA[c] = input.readUnsignedByte()
                            boneB[c] = input.readUnsignedByte()
                            weight[c] = input.readFloat()
                            uv[c * 2] = input.readFloat()
                            uv[c * 2 + 1] = input.readFloat()
                        }
                    }
                    Face(kind > 0, phase, kind.coerceAtLeast(1), step, points, boneA, boneB, weight, uv)
                }
                WingMesh(bones, faces)
            }
        }
    }
}

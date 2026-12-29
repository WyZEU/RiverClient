package dev.wyz.clientcore.world

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.SkyEffectsModule
//? if >=26.1 {
/*import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
*///?} elif >=1.21.10 {
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents
//?} else {
/*import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
*///?}
import net.minecraft.client.Minecraft
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderTypes
//?} else {
/*import net.minecraft.client.renderer.RenderType
*///?}
import org.joml.Vector3f
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws SkyEffectsModule's aurora, shooting stars, rainbow, birds and fireflies. Everything is a translucent coloured quad
 * placed around the camera at a fixed distance, so it moves with you like a sky and never needs a
 * shader. The aurora is folded curtains that ring the whole sky around you, with a long band
 * arcing overhead, each a ribbon of short segments whose height, brightness and rays drift over time.
 *
 * Only `render` is written per game version, as in WaypointWorldRenderer: what differs between
 * versions is how a vertex consumer is obtained, not what is drawn with it.
 */
object SkyEffectsRenderer {

    /** Pieces each curtain is split into along its length. */
    private const val SEGMENTS = 300
    /** The most alpha an aurora row reaches, before the module's brightness scales it. */
    private const val PEAK_ALPHA = 230f
    /** Stars in the band and around it. */
    private const val FIELD = 520

    private var registered = false

    fun initialize() {
        if (registered) return
        registered = true
//? if >=26.1 {
/*        LevelRenderEvents.AFTER_SOLID_FEATURES.register { context -> render(context) }
*///?} else {
        WorldRenderEvents.AFTER_ENTITIES.register { context -> render(context) }
//?}
    }

    private fun module(client: Minecraft): SkyEffectsModule? {
        if (client.level == null || !seesSky(client)) return null
        val module = ModuleRegistry.get<SkyEffectsModule>("sky_effects") ?: return null
        return if (module.active) module else null
    }

//? if >=26.2 {
/*    private fun render(context: LevelRenderContext) {
        val client = Minecraft.getInstance()
        val module = module(client) ?: return
        if (!module.anythingToDraw()) return
        val poseStack = context.poseStack()
        val collector = context.submitNodeCollector()
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads()) { pose, consumer ->
            emit(pose, consumer, module, dev.wyz.clientcore.dev.DevClock.millis())
        }
    }
*///?} elif >=26.1 {
/*    private fun render(context: LevelRenderContext) {
        val client = Minecraft.getInstance()
        val module = module(client) ?: return
        if (!module.anythingToDraw()) return
        val poseStack = context.poseStack()
        val collector = context.submitNodeCollector()
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads()) { pose, consumer ->
            emit(pose, consumer, module, dev.wyz.clientcore.dev.DevClock.millis())
        }
    }
*///?} elif >=1.21.11 {
    private fun render(context: WorldRenderContext) {
        val client = Minecraft.getInstance()
        val module = module(client) ?: return
        if (!module.anythingToDraw()) return
        val poseStack = context.matrices()
        val consumers = context.consumers()
        emit(poseStack.last(), consumers.getBuffer(RenderTypes.debugQuads()), module, dev.wyz.clientcore.dev.DevClock.millis())
    }
//?} elif >=1.21.10 {
/*    private fun render(context: WorldRenderContext) {
        val client = Minecraft.getInstance()
        val module = module(client) ?: return
        if (!module.anythingToDraw()) return
        val poseStack = context.matrices()
        val consumers = context.consumers()
        emit(poseStack.last(), consumers.getBuffer(RenderType.debugQuads()), module, dev.wyz.clientcore.dev.DevClock.millis())
    }
*///?} else {
/*    private fun render(context: WorldRenderContext) {
        val client = Minecraft.getInstance()
        val module = module(client) ?: return
        if (!module.anythingToDraw()) return
        // Both are @Nullable in this Fabric API version's interface even though the event
        // always supplies them; non-null since there is nothing to draw without them.
        val poseStack = context.matrixStack()!!
        val consumers = context.consumers()!!
        emit(poseStack.last(), consumers.getBuffer(RenderType.debugQuads()), module, dev.wyz.clientcore.dev.DevClock.millis())
    }
*///?}

    private fun emit(pose: PoseStack.Pose, quads: VertexConsumer, module: SkyEffectsModule, nowMs: Long) {
        val rainbow = module.rainbowStrength()
        if (rainbow > 0.01f) drawRainbow(pose, quads, rainbow, module.rainbowSide())
        module.flock()?.let { drawFlock(pose, quads, it, nowMs) }
        // Behind the curtains, so it shows through them.
        val field = module.fieldStrength()
        if (field > 0.01f) drawField(pose, quads, field, nowMs / 1000.0)
        val strength = module.auroraStrength()
        if (strength > 0.01f) drawAurora(pose, quads, module, strength, nowMs / 1000.0 * module.speed())
        for (star in module.stars()) drawStar(pose, quads, star, nowMs, dev.wyz.clientcore.ui.RiverColor.resolve(module.starColor(), (star.bornMs % 1000L) / 1000f) and 0xFFFFFF, module.trail())
        if (module.fireflySwarm().isNotEmpty()) drawFireflies(pose, quads, module.fireflySwarm(), nowMs)
    }

    // ------------------------------------------------------------------ aurora

    /**
     * One curtain of light: a closed ribbon all the way around the camera, [radius] blocks out,
     * its lower edge [altitude] blocks up and [height] tall. An [overhead] one is instead a long
     * straight band through the sky above, [radius] blocks off centre, fading out at both ends: a
     * small ring up there looked like a flower with a hole in it. Further curtains come first so
     * the nearer ones are drawn over them.
     */
    private class Curtain(val radius: Float, val altitude: Float, val height: Float, val weight: Float, val phase: Float, val overhead: Boolean = false)

    private val CURTAINS = listOf(
        Curtain(165f, 62f, 70f, 0.75f, 2.1f),
        Curtain(95f, 82f, 95f, 1.0f, 0f),
        Curtain(14f, 105f, 85f, 0.8f, 4.3f, overhead = true)
    )

    /** Which curtains each Size setting shows: Small is the middle one only. */
    private val CURTAINS_1 = listOf(CURTAINS[1])
    private val CURTAINS_2 = listOf(CURTAINS[0], CURTAINS[1])
    private fun curtainsFor(count: Int): List<Curtain> = when (count) {
        1 -> CURTAINS_1
        2 -> CURTAINS_2
        else -> CURTAINS
    }

    /**
     * Rows up a curtain, as a fraction of its height, with how bright each is and how far it has
     * turned from the bottom colour to the top colour. As real aurora looks: a faint glow under
     * it, a coloured fringe, a thin bright lower edge, a strong body and a long fade upward.
     */
    private val ROW_AT = floatArrayOf(-0.13f, -0.035f, 0.012f, 0.09f, 0.3f, 0.62f, 1.12f)
    private val ROW_ALPHA = floatArrayOf(0f, 0.55f, 1f, 0.74f, 0.42f, 0.17f, 0f)
    private val ROW_TOP = floatArrayOf(0f, 0f, 0f, 0.05f, 0.3f, 0.75f, 1f)
    private val ROW_EDGE = floatArrayOf(0f, 0f, 0.5f, 0.06f, 0f, 0f, 0f)
    /** How many of the lowest rows take the fringe colour. */
    private const val FRINGE_ROWS = 2

    /** The thin band under each palette's lower edge. */
    private fun fringe(palette: Int, low: Int): Int = when (palette) {
        0, SkyEffectsModule.SHIFTING -> 0xFF4F9A
        1 -> 0x7FF0C8
        2 -> 0xFF7FC8
        3 -> 0xFFB36B
        else -> mix(low, 0xFFFFFF, 0.25f)
    }

    private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        val r = (((a shr 16) and 0xFF) * (1 - u) + ((b shr 16) and 0xFF) * u).toInt()
        val g = (((a shr 8) and 0xFF) * (1 - u) + ((b shr 8) and 0xFF) * u).toInt()
        val bl = ((a and 0xFF) * (1 - u) + (b and 0xFF) * u).toInt()
        return (r shl 16) or (g shl 8) or bl
    }

    /** Bottom and top colour of a palette (see SkyEffectsModule.PALETTES) at point [i] along a curtain, into [out]. */
    private fun colors(module: SkyEffectsModule, i: Int, out: IntArray) {
        when (module.palette()) {
            0 -> { out[0] = 0x2EF08A; out[1] = 0x9B4DFF }
            1 -> { out[0] = 0x36D8E8; out[1] = 0x3F6BFF }
            2 -> { out[0] = 0xA855FF; out[1] = 0xFF4FA3 }
            3 -> { out[0] = 0xFF5C9E; out[1] = 0x8A4DFF }
            SkyEffectsModule.SHIFTING -> {
                // Drifts through green, teal and violet, so stretches of the sky differ and change.
                val a = 0.5f + 0.5f * W1.value(i)
                val b = 0.5f + 0.5f * SHIFT.value(i)
                out[0] = mix(mix(0x2EF08A, 0x36D8E8, a), 0xA855FF, b * 0.7f)
                out[1] = mix(mix(0x9B4DFF, 0x3F6BFF, a), 0xFF4FA3, b * 0.6f)
            }
            else -> {
                // The same at both ends of the ribbon, so a rainbow custom colour has no seam.
                val around = W1.sin[i] * 0.15f
                out[0] = dev.wyz.clientcore.ui.RiverColor.resolve(module.customBottom(), around) and 0xFFFFFF
                out[1] = dev.wyz.clientcore.ui.RiverColor.resolve(module.customTop(), around + 0.3f) and 0xFFFFFF
            }
        }
    }

    /**
     * The same picture as before, for a fraction of the work. Every wave along a curtain is
     * sin(k * angle + drift), and sin(a + b) = sin a cos b + cos a sin b: the part that only
     * depends on where along the ribbon a point is (sin and cos of k * angle) is worked out once
     * into tables, and each frame only needs the sine and cosine of each wave's drift, a handful
     * of calls per curtain instead of about ten for every one of its 221 points. The rays'
     * power curve comes from a table too, the fixed palettes' colours are worked out once a frame,
     * and the arrays are kept between frames instead of being made again.
     */
    private class Wave(k: Int) {
        // The point's angle round the ribbon is (i * 2 / SEGMENTS - 1) * PI.
        val sin = FloatArray(SEGMENTS + 1) { i -> sin(k * (i * 2.0 / SEGMENTS - 1.0) * PI).toFloat() }
        val cos = FloatArray(SEGMENTS + 1) { i -> kotlin.math.cos(k * (i * 2.0 / SEGMENTS - 1.0) * PI).toFloat() }
        // This frame's drift, set by [at].
        private var sinPhase = 0f
        private var cosPhase = 1f

        fun at(phase: Double): Wave {
            sinPhase = sin(phase).toFloat()
            cosPhase = kotlin.math.cos(phase).toFloat()
            return this
        }

        /** sin(k * angle + phase) at point [i]. */
        fun value(i: Int): Float = sin[i] * cosPhase + cos[i] * sinPhase
    }

    private val SHIFT = Wave(2)
    private val W1 = Wave(1)
    private val W2 = Wave(2)
    private val W3 = Wave(3)
    private val W4 = Wave(4)
    private val W5 = Wave(5)
    private val W7 = Wave(7)
    private val W15 = Wave(15)
    private val W17 = Wave(17)
    private val W26 = Wave(26)
    private val W43 = Wave(43)
    private val W61 = Wave(61)

    /** x^0.7 for x in 0..1, in 1024 steps: the rays' curve without a pow per point. */
    private val POW07 = FloatArray(1025) { Math.pow(it / 1024.0, 0.7).toFloat() }

    private val xs = FloatArray(SEGMENTS + 1)
    private val zs = FloatArray(SEGMENTS + 1)
    private val ys = Array(ROW_AT.size) { FloatArray(SEGMENTS + 1) }
    private val cs = Array(ROW_AT.size) { IntArray(SEGMENTS + 1) }
    private val alphas = Array(ROW_AT.size) { FloatArray(SEGMENTS + 1) }
    private val pair = IntArray(2)

    private fun drawAurora(pose: PoseStack.Pose, quads: VertexConsumer, module: SkyEffectsModule, strength: Float, t: Double) {
        val rays = module.rays()
        val rows = ROW_AT.size
        val palette = module.palette()
        val fixed = palette in 0..3
        if (fixed) colors(module, 0, pair)
        // The shifting palette's two waves only drift with time, not per curtain.
        if (palette == SkyEffectsModule.SHIFTING) {
            W1.at(t * 0.05)
            SHIFT.at(-t * 0.037 + 2.0)
        }

        for (curtain in curtainsFor(module.curtains())) {
            val p = curtain.phase.toDouble()
            val fold3 = W3.at(0.11 * t + p)
            val fold7 = W7.at(-0.23 * t + 2 * p)
            val fold17 = W17.at(0.5 * t)
            val sway = W4.at(0.15 * t + p)
            val patch = W5.at(-0.07 * t + p)
            val rayA = W26.at(1.1 * t + p)
            val rayB = W15.at(-0.7 * t + 2 * p)
            val fineA = W43.at(-1.9 * t + p)
            val fineB = W61.at(2.6 * t + 3 * p)
            // Brightness that runs along the curtain, as a pulsing aurora does.
            val pulse = W2.at(-0.9 * t + p)
            for (i in 0..SEGMENTS) {
                // Every wave below repeats a whole number of times around the circle, so the
                // ribbon's two ends meet without a seam.
                val s = i * 2f / SEGMENTS - 1f
                // Folds: a long sway, a tighter ripple and small kinks, all drifting at different speeds.
                val fold = 26f * fold3.value(i) + 10f * fold7.value(i) + 3.5f * fold17.value(i)
                if (curtain.overhead) {
                    xs[i] = s * 300f
                    zs[i] = -curtain.radius + fold
                } else {
                    val out = curtain.radius + fold
                    xs[i] = out * W1.sin[i]
                    zs[i] = -out * W1.cos[i]
                }
                val bottom = curtain.altitude + 7f * sway.value(i)

                // Slow brighter and dimmer stretches along the length, never fully out.
                val patches = 0.45f + 0.55f * (0.5f + 0.5f * patch.value(i))
                // Rays: thin vertical streaks that brighten, stretch and slide sideways.
                val ray = if (rays) {
                    val a = 0.5f + 0.5f * rayA.value(i)
                    val b = 0.5f + 0.5f * rayB.value(i)
                    POW07[((a * b).coerceIn(0f, 1f) * 1024f).toInt()]
                } else 0.5f
                val ends = if (curtain.overhead) smooth(1f, 0.7f, kotlin.math.abs(s)) else 1f
                // Fine streaks inside the wider rays.
                val fine = if (rays) 0.72f + 0.28f * fineA.value(i) * fineB.value(i) else 1f
                val crest = 0.5f + 0.5f * pulse.value(i)
                val bright = strength * curtain.weight * ends * patches * fine * (0.4f + 0.6f * ray) *
                    (0.78f + 0.42f * crest * crest * crest) * PEAK_ALPHA
                // The brightest rays reach well above the rest, as pillars.
                val tall = curtain.height * (0.7f + 0.35f * ray + 0.45f * ray * ray * crest)

                if (!fixed) colors(module, i, pair)
                val low = pair[0]
                val high = pair[1]
                val edge = mix(low, 0xFFFFFF, 0.55f)
                val under = fringe(palette, low)
                for (r in 0 until rows) {
                    ys[r][i] = bottom + ROW_AT[r] * tall
                    alphas[r][i] = bright * ROW_ALPHA[r]
                    cs[r][i] = if (r < FRINGE_ROWS) under else mix(mix(low, high, ROW_TOP[r]), edge, ROW_EDGE[r])
                }
            }
            // Along the overhead band its folds are seen from the side, one behind the other, and each
            // ended in a hard upright line. A stretch fades out as it turns its edge to you.
            if (curtain.overhead) for (i in 1 until SEGMENTS) {
                val tx = xs[i + 1] - xs[i - 1]
                val tz = zs[i + 1] - zs[i - 1]
                val facing = kotlin.math.abs(tx * zs[i] - tz * xs[i]) /
                    kotlin.math.sqrt((tx * tx + tz * tz) * (xs[i] * xs[i] + zs[i] * zs[i])).coerceAtLeast(1e-3f)
                val seen = smooth(0f, 0.3f, facing)
                for (r in 0 until rows) alphas[r][i] *= seen
            }
            for (i in 0 until SEGMENTS) {
                val j = i + 1
                if (alphas[2][i] < 1f && alphas[2][j] < 1f) continue
                for (r in 0 until rows - 1) {
                    strip(pose, quads,
                        xs[i], zs[i], ys[r][i], cs[r][i], alphas[r][i], xs[j], zs[j], ys[r][j], cs[r][j], alphas[r][j],
                        ys[r + 1][i], cs[r + 1][i], alphas[r + 1][i], ys[r + 1][j], cs[r + 1][j], alphas[r + 1][j])
                }
            }
        }
    }

    /** One quad between two rows on columns i and j (each row has its own height, colour and alpha). */
    private fun strip(
        pose: PoseStack.Pose, quads: VertexConsumer,
        xi: Float, zi: Float, yBottomI: Float, colorBottomI: Int, alphaBottomI: Float,
        xj: Float, zj: Float, yBottomJ: Float, colorBottomJ: Int, alphaBottomJ: Float,
        yTopI: Float, colorTopI: Int, alphaTopI: Float,
        yTopJ: Float, colorTopJ: Int, alphaTopJ: Float
    ) {
        vertex(pose, quads, xi, yBottomI, zi, colorBottomI, alphaBottomI)
        vertex(pose, quads, xj, yBottomJ, zj, colorBottomJ, alphaBottomJ)
        vertex(pose, quads, xj, yTopJ, zj, colorTopJ, alphaTopJ)
        vertex(pose, quads, xi, yTopI, zi, colorTopI, alphaTopI)
    }

    private fun vertex(pose: PoseStack.Pose, quads: VertexConsumer, x: Float, y: Float, z: Float, color: Int, alpha: Float) {
        quads.addVertex(pose, x, y, z).setColor((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF, alpha.toInt().coerceIn(0, 255))
    }

    // ------------------------------------------------------------------ star band

    /** x, y, z, size and twinkle phase of every extra star, made once. */
    private val field: FloatArray by lazy {
        val random = java.util.Random(7341L)
        val out = FloatArray(FIELD * 5)
        var n = 0
        while (n < FIELD) {
            val x: Double
            val y: Double
            val z: Double
            if (n % 3 != 0) {
                // Two thirds sit in a tilted band across the sky, thickest along its middle.
                val along = random.nextDouble() * PI * 2
                val off = random.nextGaussian() * 0.11
                val bx = kotlin.math.cos(along)
                val bz = sin(along)
                x = bx * 0.85 - off * 0.35
                y = bz * 0.8 + off * 0.55 + 0.12
                z = bz * 0.55 - off * 0.75 + bx * 0.3
            } else {
                x = random.nextDouble() * 2 - 1
                y = random.nextDouble()
                z = random.nextDouble() * 2 - 1
            }
            val length = kotlin.math.sqrt(x * x + y * y + z * z)
            // Nothing near the horizon, where the ground and the haze are.
            if (length < 0.05 || y / length < 0.12) continue
            val o = n * 5
            out[o] = (x / length * 190).toFloat()
            out[o + 1] = (y / length * 190).toFloat()
            out[o + 2] = (z / length * 190).toFloat()
            // Mostly faint ones, a few that stand out.
            val big = random.nextFloat()
            out[o + 3] = 0.11f + 0.34f * big * big * big * big
            out[o + 4] = random.nextFloat() * (PI.toFloat() * 2f)
            n++
        }
        out
    }

    private fun drawField(pose: PoseStack.Pose, quads: VertexConsumer, strength: Float, seconds: Double) {
        val t = (seconds % 6283.0).toFloat()
        for (n in 0 until FIELD) {
            val o = n * 5
            val size = field[o + 3]
            val twinkle = 0.72f + 0.28f * sin(t * (0.8f + size * 5f) + field[o + 4])
            val alpha = strength * twinkle * (90f + 340f * size).coerceAtMost(235f)
            val color = when (n % 7) { 0 -> 0xBFD4FF; 1 -> 0xFFE9C9; else -> 0xF4F7FF }
            diamond(pose, quads, field[o], field[o + 1], field[o + 2], size, color, alpha)
        }
    }

    /** A small square turned on its corner, facing the camera, which is at the origin. */
    private fun diamond(pose: PoseStack.Pose, quads: VertexConsumer, x: Float, y: Float, z: Float, size: Float, color: Int, alpha: Float) {
        val length = sqrt(x * x + z * z)
        if (length < 1e-3f) return
        // Right is level and across the line of sight; up is across both.
        val rx = -z / length * size
        val rz = x / length * size
        val d = sqrt(x * x + y * y + z * z)
        val ux = -y * x / (length * d) * size
        val uy = length / d * size
        val uz = -y * z / (length * d) * size
        vertex(pose, quads, x - rx, y, z - rz, color, alpha)
        vertex(pose, quads, x - ux, y - uy, z - uz, color, alpha)
        vertex(pose, quads, x + rx, y, z + rz, color, alpha)
        vertex(pose, quads, x + ux, y + uy, z + uz, color, alpha)
    }

    // ------------------------------------------------------------------ shooting stars

    private fun drawStar(pose: PoseStack.Pose, quads: VertexConsumer, star: SkyEffectsModule.Star, nowMs: Long, color: Int, trail: Float) {
        val progress = ((nowMs - star.bornMs) / star.lifeMs.toFloat()).coerceIn(0f, 1f)
        // Flares up fast, holds, then burns out.
        val fade = (progress / 0.12f).coerceAtMost(1f) * (1f - smooth(0.6f, 1f, progress))
        if (fade < 0.02f) return
        val travel = 52f * trail * (0.7f + 0.3f * star.size)
        val head = progress * travel
        val tail = (progress - 0.5f).coerceAtLeast(0f) * travel
        val hx = star.startX + star.dirX * head
        val hy = star.startY + star.dirY * head
        val hz = star.startZ + star.dirZ * head
        val tx = star.startX + star.dirX * tail
        val ty = star.startY + star.dirY * tail
        val tz = star.startZ + star.dirZ * tail

        // A ribbon across the line of travel, turned to face the camera (the camera is the origin).
        var sx = star.dirY * hz - star.dirZ * hy
        var sy = star.dirZ * hx - star.dirX * hz
        var sz = star.dirX * hy - star.dirY * hx
        val length = sqrt(sx * sx + sy * sy + sz * sz)
        if (length < 1e-4f) return
        sx /= length; sy /= length; sz /= length

        val bright = fade * 235f
        val halo = mix(color, 0x7FB8FF, 0.6f)
        // A wide faint glow, the streak in its colour, and a thin white core.
        ribbon(pose, quads, tx, ty, tz, hx, hy, hz, sx * 1.5f * star.size, sy * 1.5f * star.size, sz * 1.5f * star.size, halo, bright * 0.2f)
        ribbon(pose, quads, tx, ty, tz, hx, hy, hz, sx * 0.55f * star.size, sy * 0.55f * star.size, sz * 0.55f * star.size, color, bright)
        ribbon(pose, quads, tx, ty, tz, hx, hy, hz, sx * 0.2f * star.size, sy * 0.2f * star.size, sz * 0.2f * star.size, 0xFFFFFF, bright)

        // The head: a glint, and a four pointed flare.
        diamond(pose, quads, hx, hy, hz, 1.5f * star.size, halo, bright * 0.3f)
        diamond(pose, quads, hx, hy, hz, 0.65f * star.size, 0xFFFFFF, bright)
        flare(pose, quads, hx, hy, hz, sx, sy, sz, 2.8f * star.size, color, bright * 0.8f)
        flare(pose, quads, hx, hy, hz, star.dirX, star.dirY, star.dirZ, 2.2f * star.size, color, bright * 0.6f)

        // Sparks shed behind, falling away as they cool.
        val seed = (star.bornMs % 997L).toInt()
        for (k in 1..9) {
            val at = head - (head - tail) * (k / 10f)
            val spread = (((seed * 31 + k * 57) % 100) / 100f - 0.5f) * 1.9f * (k / 10f)
            val drop = (k / 10f) * (k / 10f) * 2.4f
            val blink = if ((nowMs / 60 + k + seed) % 3L == 0L) 0.45f else 1f
            diamond(pose, quads,
                star.startX + star.dirX * at + sx * spread, star.startY + star.dirY * at + sy * spread - drop,
                star.startZ + star.dirZ * at + sz * spread, 0.2f * star.size, mix(color, 0xFFC873, k / 10f),
                bright * (1f - k / 10f) * blink)
        }
    }

    /** A thin spike through (x, y, z) along a unit direction, fading to nothing at both tips. */
    private fun flare(
        pose: PoseStack.Pose, quads: VertexConsumer, x: Float, y: Float, z: Float,
        ax: Float, ay: Float, az: Float, reach: Float, color: Int, alpha: Float
    ) {
        // Thin across the spike and across the line of sight.
        var bx = ay * z - az * y
        var by = az * x - ax * z
        var bz = ax * y - ay * x
        val length = sqrt(bx * bx + by * by + bz * bz)
        if (length < 1e-4f) return
        bx *= 0.13f / length; by *= 0.13f / length; bz *= 0.13f / length
        for (side in SIDES) {
            vertex(pose, quads, x - bx, y - by, z - bz, color, alpha)
            vertex(pose, quads, x + ax * reach * side, y + ay * reach * side, z + az * reach * side, color, 0f)
            vertex(pose, quads, x + bx, y + by, z + bz, color, alpha)
            vertex(pose, quads, x, y, z, color, alpha)
        }
    }

    private val SIDES = floatArrayOf(-1f, 1f)

    /** A streak that narrows to a point at its tail. */
    private fun ribbon(
        pose: PoseStack.Pose, quads: VertexConsumer,
        tx: Float, ty: Float, tz: Float, hx: Float, hy: Float, hz: Float,
        sx: Float, sy: Float, sz: Float, color: Int, headAlpha: Float
    ) {
        vertex(pose, quads, tx, ty, tz, color, 0f)
        vertex(pose, quads, tx, ty, tz, color, 0f)
        vertex(pose, quads, hx + sx, hy + sy, hz + sz, color, headAlpha)
        vertex(pose, quads, hx - sx, hy - sy, hz - sz, color, headAlpha)
    }

    // ------------------------------------------------------------------ rainbow

    /** How big one square of the rainbow is: about as big as a pixel of the game's own sun. */
    private const val CELL = 2.6f
    private const val RAINBOW_AWAY = 170f
    private val RAINBOW = intArrayOf(0x8E6BD8, 0x4D9DE0, 0x6BCB77, 0xF5D65B, 0xF2994B, 0xE8505B)

    /** Column, row and band of every square in the arch, worked out once. */
    private val arch: IntArray by lazy {
        val out = ArrayList<Int>()
        for (row in 0..46) for (column in -46..45) {
            val band = kotlin.math.floor(sqrt((column + 0.5f) * (column + 0.5f) + (row + 0.5f) * (row + 0.5f)) - 38f).toInt()
            if (band in RAINBOW.indices) { out += column; out += row; out += band }
        }
        out.toIntArray()
    }

    private fun drawRainbow(pose: PoseStack.Pose, quads: VertexConsumer, strength: Float, side: Float) {
        val a = side * PI.toFloat() / 180f
        // Straight ahead at that angle, and along the arch.
        val ax = -sin(a) * RAINBOW_AWAY; val az = kotlin.math.cos(a) * RAINBOW_AWAY
        val bx = kotlin.math.cos(a) * CELL; val bz = sin(a) * CELL
        for (n in arch.indices step 3) {
            val c = arch[n]; val y = arch[n + 1] * CELL - 14f
            // Its feet fade into the haze, and the outer and inner rim are fainter than the middle.
            val alpha = strength * 125f * smooth(0f, 34f, y + 6f) * (if (arch[n + 2] == 0 || arch[n + 2] == 5) 0.7f else 1f)
            if (alpha < 2f) continue
            val color = RAINBOW[arch[n + 2]]
            val x0 = ax + bx * c; val z0 = az + bz * c
            vertex(pose, quads, x0, y, z0, color, alpha)
            vertex(pose, quads, x0 + bx, y, z0 + bz, color, alpha)
            vertex(pose, quads, x0 + bx, y + CELL, z0 + bz, color, alpha)
            vertex(pose, quads, x0, y + CELL, z0, color, alpha)
        }
    }

    // ------------------------------------------------------------------ birds

    private fun drawFlock(pose: PoseStack.Pose, quads: VertexConsumer, flock: SkyEffectsModule.Flock, nowMs: Long) {
        val age = (nowMs - flock.bornMs) / 1000f
        val life = flock.lifeMs / 1000f
        val alpha = 240f * smooth(0f, 4f, age) * (1f - smooth(life - 4f, life, age))
        if (alpha < 2f) return
        val fx = flock.dirX; val fz = flock.dirZ
        val along = (age - life / 2f) * SkyEffectsModule.FLOCK_SPEED
        for (i in 0 until flock.birds) {
            // A loose V behind the first one, nobody quite in line.
            val rank = (i + 1) / 2
            val wing = if (i % 2 == 0) 1f else -1f
            val loose = sin(flock.seed + i * 2.4f)
            val back = along - rank * 3.4f + loose + 0.8f * sin(age * 0.5f + i)
            val out = wing * rank * (2.7f + 0.5f * loose) + 0.5f * sin(age * 0.7f + i * 1.7f)
            val x = flock.x + fx * back - fz * out
            val z = flock.z + fz * back + fx * out
            val y = flock.y + 0.9f * sin(age * 0.6f + i * 1.3f) + loose
            // A few beats, then a short glide on level wings.
            val beat = sin(age * 9f + i * 1.9f) * smooth(-0.55f, 0.1f, sin(age * 0.8f + i * 0.9f + flock.seed))
            drawBird(pose, quads, x, y, z, fx, fz, beat, alpha)
        }
    }

    /** A bird in five flat pieces: body, two wings of two, the outer ones trailing the beat. */
    private fun drawBird(pose: PoseStack.Pose, quads: VertexConsumer, x: Float, y: Float, z: Float, fx: Float, fz: Float, beat: Float, alpha: Float) {
        fun point(ahead: Float, out: Float, up: Float, color: Int) = vertex(pose, quads, x + fx * ahead - fz * out, y + up, z + fz * ahead + fx * out, color, alpha)
        point(0.95f, -0.17f, 0f, BIRD); point(0.95f, 0.17f, 0f, BIRD); point(-0.9f, 0.17f, 0f, BIRD); point(-0.9f, -0.17f, 0f, BIRD)
        val elbow = beat * 0.42f + 0.1f
        val tip = beat * 1.05f - 0.05f
        for (side in SIDES) {
            point(0.42f, side * 0.17f, 0f, BIRD_WING); point(-0.35f, side * 0.17f, 0f, BIRD_WING)
            point(-0.3f, side * 0.95f, elbow, BIRD_WING); point(0.5f, side * 0.95f, elbow, BIRD_WING)
            point(0.5f, side * 0.95f, elbow, BIRD_TIP); point(-0.3f, side * 0.95f, elbow, BIRD_TIP)
            point(-0.4f, side * 1.75f, tip, BIRD_TIP); point(0.05f, side * 1.75f, tip, BIRD_TIP)
        }
    }

    private const val BIRD = 0x33363F
    private const val BIRD_WING = 0x4A4F5C
    private const val BIRD_TIP = 0x272931

    // ------------------------------------------------------------------ fireflies

    private fun drawFireflies(pose: PoseStack.Pose, quads: VertexConsumer, swarm: List<SkyEffectsModule.Firefly>, nowMs: Long) {
        val camera = cameraPosition()
        val turn = cameraTurn()
        val right = turn.transform(Vector3f(PIXEL, 0f, 0f))
        val up = turn.transform(Vector3f(0f, PIXEL, 0f))
        for (fly in swarm) {
            val t = (nowMs - fly.bornMs) / 1000f
            val life = fly.lifeMs / 1000f
            // Lights up and goes dark again, as they do, and wanders a block or so around its place.
            val glow = smooth(-0.1f, 0.7f, sin(t * 1.7f + fly.seed)) * smooth(0f, 1.2f, t) * (1f - smooth(life - 1.2f, life, t))
            if (glow < 0.03f) continue
            val x = (fly.x - camera.x).toFloat() + sin(t * 0.6f + fly.seed) * 0.9f + sin(t * 1.9f + fly.seed * 3f) * 0.2f
            val y = (fly.y - camera.y).toFloat() + sin(t * 0.8f + fly.seed * 2f) * 0.35f
            val z = (fly.z - camera.z).toFloat() + sin(t * 0.5f + fly.seed * 1.7f) * 0.9f
            // One that drifts right up to your face would fill the screen.
            val light = glow * smooth(1.2f, 3f, sqrt(x * x + y * y + z * z))
            if (light < 0.03f) continue
            pixel(pose, quads, x, y, z, right, up, 3f, 1f, 0xC8E85A, light * 80f)
            pixel(pose, quads, x, y, z, right, up, 1f, 3f, 0xC8E85A, light * 80f)
            pixel(pose, quads, x, y, z, right, up, 1f, 1f, 0xF6FFB0, light * 255f)
        }
    }

    /** Half of one firefly pixel, in blocks. */
    private const val PIXEL = 0.028f

    /** A flat piece in line with the screen, [wide] by [high] firefly pixels. */
    private fun pixel(pose: PoseStack.Pose, quads: VertexConsumer, x: Float, y: Float, z: Float, right: Vector3f, up: Vector3f, wide: Float, high: Float, color: Int, alpha: Float) {
        val rx = right.x * wide; val ry = right.y * wide; val rz = right.z * wide
        val ux = up.x * high; val uy = up.y * high; val uz = up.z * high
        vertex(pose, quads, x - rx - ux, y - ry - uy, z - rz - uz, color, alpha)
        vertex(pose, quads, x + rx - ux, y + ry - uy, z + rz - uz, color, alpha)
        vertex(pose, quads, x + rx + ux, y + ry + uy, z + rz + uz, color, alpha)
        vertex(pose, quads, x - rx + ux, y - ry + uy, z - rz + uz, color, alpha)
    }

    private fun cameraTurn(): org.joml.Quaternionf {
        val renderer = Minecraft.getInstance().gameRenderer
//? if >=26.2 {
/*        return renderer.mainCamera().rotation()
*///?} else {
        return renderer.mainCamera.rotation()
//?}
    }

    private fun cameraPosition(): net.minecraft.world.phys.Vec3 {
        val renderer = Minecraft.getInstance().gameRenderer
//? if >=26.2 {
/*        return renderer.mainCamera().position()
*///?} elif >=1.21.10 {
        return renderer.mainCamera.position()
//?} else {
/*        return renderer.mainCamera.getPosition()
*///?}
    }
}

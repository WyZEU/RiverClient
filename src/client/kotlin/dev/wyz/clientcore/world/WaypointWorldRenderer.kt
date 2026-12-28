package dev.wyz.clientcore.world

import dev.wyz.clientcore.hud.HudRenderer
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import dev.wyz.clientcore.config.WaypointData
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.WaypointsModule
//? if >=26.1 {
/*import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
import net.minecraft.network.chat.Style
import net.minecraft.util.FormattedCharSequence
*///?} elif >=1.21.10 {
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents
//?} else {
/*import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents
*///?}
import net.minecraft.client.Camera
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderTypes
//?} else {
/*import net.minecraft.client.renderer.RenderType
*///?}
import net.minecraft.world.phys.Vec3
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Waypoint world markers: a translucent beacon-style beam rising from the spot,
 * plus a floating name + distance label that stays visible through walls
 * (SEE_THROUGH text, same technique as nametags). Far labels get pulled toward
 * the camera with distance-proportional scale so they keep a constant, readable
 * on-screen size. User-placed positions only, nothing is revealed.
 *
 * Render order matters: all beam geometry is emitted first, then all labels.
 * Text rendering ends the previous batch in the shared buffer source, so a
 * geometry consumer must never be reused after text has been drawn.
 *
 * Only `render` is written per game version. 26.1 replaced Fabric's world render events
 * with level render events, stopped handing out a buffer source in favour of a
 * submit-node collector, and deleted Font.drawInBatch; 26.2 then turned the camera
 * accessor from a field into a method. What changed across all of that is how a vertex
 * consumer and a text draw are obtained, not what gets drawn with them - so both are
 * passed into the two shared passes below, which every version runs unchanged.
 */
object WaypointWorldRenderer {

    private const val LABEL_CLAMP_DISTANCE = 24.0
    private const val LABEL_SCALE_PER_BLOCK = 0.0035f
    private const val FULL_BRIGHT = 15728880
    /** The beam's bright centre and the soft light around it, in blocks. */
    private const val BEAM_CORE = 0.16f
    private const val BEAM_GLOW = 0.42f
    private const val BEAM_HEIGHT = 200f
    /** Where the beam starts to fade out, above its base. */
    private const val BEAM_SOLID = 48f
    /** A far beam is pulled in to this distance, so it can still be seen in its direction. */
    private const val BEAM_CLAMP = 150.0

    /*
      Walking up to a waypoint, the beam, the tinted shell and the label fade out until
      only the block's outline is left - a marker you are standing next to has done its
      job, and the beam and label only get in the way of seeing the block. Fully drawn
      beyond FADE_FAR, fully faded inside FADE_NEAR. The outline never fades.
    */
    private const val FADE_FAR = 24.0
    private const val FADE_NEAR = 4.0
    private const val OUTLINE_HALF = 0.022f

    /** Text below this alpha is skipped: Font bumps near-zero alpha back up to opaque. */
    private const val MIN_TEXT_ALPHA = 8

    private var registered = false

    /** One label draw, issued against whichever text path the running version has. */
    private fun interface TextSink {
        fun draw(x: Float, y: Float, text: String, color: Int, mode: Font.DisplayMode, background: Int)
    }

    fun initialize() {
        if (registered) return
        registered = true
//? if >=26.1 {
/*        LevelRenderEvents.AFTER_SOLID_FEATURES.register { context -> render(context) }
*///?} else {
        WorldRenderEvents.AFTER_ENTITIES.register { context -> render(context) }
//?}
    }

    private fun shouldRender(client: Minecraft): Boolean {
        if (client.level == null || client.player == null || HudRenderer.inReplay()) return false
        return true
    }

    private fun shownWaypoints(client: Minecraft): List<WaypointData> {
        val module = ModuleRegistry.get<WaypointsModule>("waypoints") ?: return emptyList()
        if (!module.active || !module.editorWaypointSettings().showWorldMarkers) return emptyList()
        return module.visibleWaypoints(client)
    }

//? if >=26.2 {
/*    private fun render(context: LevelRenderContext) {
        val client = Minecraft.getInstance()
        if (!shouldRender(client)) return
        val waypoints = shownWaypoints(client)
        if (waypoints.isEmpty() && !WorldExtras.active()) return

        val camera = client.gameRenderer.mainCamera()
        val cameraPos = camera.position()
        val poseStack = context.poseStack()
        val collector = context.submitNodeCollector()

        // Geometry is handed over through a callback here rather than written into a
        // buffer fetched up front, so the whole beam pass runs inside it.
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads()) { pose, consumer ->
            emitBeams(waypoints, pose, consumer, cameraPos)
        }

        emitLabels(client, poseStack, camera, cameraPos, waypoints) { x, y, text, color, mode, background ->
            collector.submitText(
                poseStack, x, y, FormattedCharSequence.forward(text, Style.EMPTY),
                false, mode, FULL_BRIGHT, color, background, 0
            )
        }
    }
*///?} elif >=26.1 {
/*    private fun render(context: LevelRenderContext) {
        val client = Minecraft.getInstance()
        if (!shouldRender(client)) return
        val waypoints = shownWaypoints(client)
        if (waypoints.isEmpty() && !WorldExtras.active()) return

        val camera = client.gameRenderer.mainCamera
        val cameraPos = camera.position()
        val poseStack = context.poseStack()
        val collector = context.submitNodeCollector()

        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads()) { pose, consumer ->
            emitBeams(waypoints, pose, consumer, cameraPos)
        }

        emitLabels(client, poseStack, camera, cameraPos, waypoints) { x, y, text, color, mode, background ->
            collector.submitText(
                poseStack, x, y, FormattedCharSequence.forward(text, Style.EMPTY),
                false, mode, FULL_BRIGHT, color, background, 0
            )
        }
    }
*///?} elif >=1.21.11 {
    private fun render(context: WorldRenderContext) {
        val client = Minecraft.getInstance()
        if (!shouldRender(client)) return
        val waypoints = shownWaypoints(client)
        if (waypoints.isEmpty() && !WorldExtras.active()) return

        val camera = client.gameRenderer.mainCamera
        val cameraPos = camera.position()
        val poseStack = context.matrices()
        val consumers = context.consumers()

        emitBeams(waypoints, poseStack.last(), consumers.getBuffer(RenderTypes.debugQuads()), cameraPos)

        emitLabels(client, poseStack, camera, cameraPos, waypoints) { x, y, text, color, mode, background ->
            client.font.drawInBatch(
                text, x, y, color, false, poseStack.last().pose(), consumers, mode, background, FULL_BRIGHT
            )
        }
    }
//?} elif >=1.21.10 {
/*    private fun render(context: WorldRenderContext) {
        val client = Minecraft.getInstance()
        if (!shouldRender(client)) return
        val waypoints = shownWaypoints(client)
        if (waypoints.isEmpty() && !WorldExtras.active()) return

        val camera = client.gameRenderer.mainCamera
        val cameraPos = camera.position()
        val poseStack = context.matrices()
        val consumers = context.consumers()

        emitBeams(waypoints, poseStack.last(), consumers.getBuffer(RenderType.debugQuads()), cameraPos)

        emitLabels(client, poseStack, camera, cameraPos, waypoints) { x, y, text, color, mode, background ->
            client.font.drawInBatch(
                text, x, y, color, false, poseStack.last().pose(), consumers, mode, background, FULL_BRIGHT
            )
        }
    }
*///?} else {
/*    private fun render(context: WorldRenderContext) {
        val client = Minecraft.getInstance()
        if (!shouldRender(client)) return
        val waypoints = shownWaypoints(client)
        if (waypoints.isEmpty() && !WorldExtras.active()) return

        val camera = client.gameRenderer.mainCamera
        val cameraPos = camera.getPosition()
        // Both are @Nullable in this Fabric API version's interface even though the
        // event always supplies them; non-null since there's nothing sane to draw without them.
        val poseStack = context.matrixStack()!!
        val consumers = context.consumers()!!

        emitBeams(waypoints, poseStack.last(), consumers.getBuffer(RenderType.debugQuads()), cameraPos)

        emitLabels(client, poseStack, camera, cameraPos, waypoints) { x, y, text, color, mode, background ->
            client.font.drawInBatch(
                text, x, y, color, false, poseStack.last().pose(), consumers, mode, background, FULL_BRIGHT
            )
        }
    }
*///?}

    /** Pass 1: every beam and block highlight, one consumer, no text in between. */
    private fun emitBeams(
        waypoints: List<WaypointData>,
        pose: PoseStack.Pose,
        quads: VertexConsumer,
        cameraPos: Vec3
    ) {
        val beams = ModuleRegistry.get<WaypointsModule>("waypoints")?.beam() != false
        val viewDistance = Minecraft.getInstance().options.renderDistance().get() * 16.0 - 8.0
        val reach = viewDistance.coerceIn(48.0, BEAM_CLAMP)
        val seconds = (dev.wyz.clientcore.dev.DevClock.millis() % 3_600_000L) / 1000f
        waypoints.forEach { wp ->
            val color = WaypointsModule.colorOf(wp)
            val fade = fadeAt(blockDistance(wp, cameraPos))
            val bx = (wp.x - cameraPos.x).toFloat()
            val by = (wp.y - 1.0 - cameraPos.y).toFloat()
            val bz = (wp.z - cameraPos.z).toFloat()
            // Fully faded geometry is not emitted at all rather than sent at alpha 0.
            if (fade > 0.01f) {
                if (beams) {
                    var cx = wp.x + 0.5 - cameraPos.x
                    var cz = wp.z + 0.5 - cameraPos.z
                    val flat = sqrt(cx * cx + cz * cz)
                    var wide = 1f
                    var base = by
                    if (flat > reach) {
                        cx *= reach / flat
                        cz *= reach / flat
                        // Far away the beam has to reach well below the horizon to read as one.
                        base = -40f
                    }
                    // Thicker with distance, or it thins to nothing.
                    wide = (sqrt(cx * cx + cz * cz).toFloat() / 40f).coerceIn(1f, 3.2f)
                    drawBeam(pose, quads, cx.toFloat(), base, cz.toFloat(), color, fade, wide, seconds)
                }
                // Same base height as the beam, so the highlighted block reads as the thing
                // the beam is standing on rather than floating a block off it.
                drawBlockHighlight(pose, quads, bx, by, bz, color, fade)
                drawPing(pose, quads, bx + 0.5f, by + 1.02f, bz + 0.5f, color, fade, seconds)
            }
            drawBlockOutline(pose, quads, bx, by, bz, color)
        }
        WorldExtras.quads(pose, quads, cameraPos)
    }

    /** Pass 2: labels. */
    private fun emitLabels(
        client: Minecraft,
        poseStack: PoseStack,
        camera: Camera,
        cameraPos: Vec3,
        waypoints: List<WaypointData>,
        text: TextSink
    ) {
        val font = client.font
        waypoints.forEach { wp ->
            val fade = fadeAt(blockDistance(wp, cameraPos))
            if ((0xFF * fade).toInt() < MIN_TEXT_ALPHA) return@forEach
            val color = WaypointsModule.colorOf(wp)
            val dx = wp.x + 0.5 - cameraPos.x
            val dy = (wp.y + 1.9) - cameraPos.y
            val dz = wp.z + 0.5 - cameraPos.z
            val dist = sqrt(dx * dx + dy * dy + dz * dz)
            if (dist < 0.75) return@forEach

            val clamp = if (dist > LABEL_CLAMP_DISTANCE) LABEL_CLAMP_DISTANCE / dist else 1.0
            val scale = LABEL_SCALE_PER_BLOCK * (dist * clamp).toFloat().coerceAtLeast(2f)

            poseStack.pushPose()
            poseStack.translate((dx * clamp).toFloat(), (dy * clamp).toFloat(), (dz * clamp).toFloat())
//? if >=26.3 {
            /*poseStack.rotate(camera.rotation())
*///?} else {
            poseStack.mulPose(camera.rotation())
//?}
            // Looking straight at a marker makes it a little bigger and adds where it is.
            val look = client.player?.getViewVector(1f)
            val aimed = look != null && (dx * look.x + dy * look.y + dz * look.z) / dist > 0.996
            val grow = if (aimed) 1.2f else 1f
            poseStack.scale(scale * grow, -scale * grow, scale * grow)

            val distText = if (dist >= 1000.0) "${(dist / 100).roundToInt() / 10.0}km" else "${dist.roundToInt()}m"

            // Soft pass visible through terrain, then a crisp pass where in view. Every
            // alpha, background included, scales with the fade.
            val soft = scaled(0xAA, fade)
            val crisp = scaled(0xFF, fade)
            val background = scaled(0x60, fade) shl 24
            fun line(value: String, y: Float, rgb: Int, behind: Int) {
                val x = -font.width(value) / 2f
                if (soft >= MIN_TEXT_ALPHA) text.draw(x, y, value, withAlpha(rgb, soft), Font.DisplayMode.SEE_THROUGH, behind)
                text.draw(x, y, value, withAlpha(rgb, crisp), Font.DisplayMode.NORMAL, 0)
            }
            line("\u25C6", -23f, color, 0)
            line(wp.name, -12f, 0xFFFFFF, background)
            line(distText, -1f, 0xDDE1EA, background)
            if (aimed) line("${wp.x} ${wp.y} ${wp.z}", 10f, 0xC3C8D4, background)
            poseStack.popPose()
        }
        WorldExtras.labels(client, cameraPos) { x, y, z, label, color ->
            poseStack.pushPose()
            poseStack.translate((x - cameraPos.x).toFloat(), (y - cameraPos.y).toFloat(), (z - cameraPos.z).toFloat())
//? if >=26.3 {
            /*poseStack.rotate(camera.rotation())
*///?} else {
            poseStack.mulPose(camera.rotation())
//?}
            poseStack.scale(0.025f, -0.025f, 0.025f)
            text.draw(-font.width(label) / 2f, -10f, label, color, Font.DisplayMode.NORMAL, 0x60000000)
            poseStack.popPose()
        }
    }

    /**
     * A slowly turning beam: a bright thin core inside a soft outer light, steady for the first
     * stretch and fading out high above, with short brighter bands travelling up it.
     */
    private fun drawBeam(
        pose: PoseStack.Pose,
        consumer: VertexConsumer,
        x: Float,
        y: Float,
        z: Float,
        color: Int,
        fade: Float,
        wide: Float,
        seconds: Float
    ) {
        val turn = seconds * 0.9f
        val solid = y + BEAM_SOLID
        val top = y + BEAM_HEIGHT
        val core = BEAM_CORE * wide
        val glow = BEAM_GLOW * wide
        val white = lighten(color)

        tube(pose, consumer, x, z, core, turn, y, solid, white, scaled(230, fade), scaled(185, fade))
        tube(pose, consumer, x, z, core, turn, solid, top, white, scaled(185, fade), 0)
        tube(pose, consumer, x, z, glow, -turn * 0.6f, y, solid, color, scaled(105, fade), scaled(70, fade))
        tube(pose, consumer, x, z, glow, -turn * 0.6f, solid, top, color, scaled(70, fade), 0)

        for (n in 0 until 3) {
            val at = y + ((seconds * 9f + n * 16f) % BEAM_SOLID)
            val strength = 1f - (at - y) / BEAM_SOLID
            val alpha = scaled((150 * strength).roundToInt(), fade)
            tube(pose, consumer, x, z, glow * 0.8f, turn, at, at + 1.1f, white, 0, alpha)
            tube(pose, consumer, x, z, glow * 0.8f, turn, at + 1.1f, at + 2.2f, white, alpha, 0)
        }
    }

    /** Four faces round a vertical line, turned by [angle], with an alpha at each end. */
    private fun tube(
        pose: PoseStack.Pose, consumer: VertexConsumer, x: Float, z: Float, radius: Float, angle: Float,
        y0: Float, y1: Float, color: Int, alpha0: Int, alpha1: Int
    ) {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        var ax = kotlin.math.cos(angle) * radius
        var az = kotlin.math.sin(angle) * radius
        repeat(4) {
            // The next corner is a quarter turn on.
            val nx = -az
            val nz = ax
            consumer.addVertex(pose, x + ax, y0, z + az).setColor(r, g, b, alpha0)
            consumer.addVertex(pose, x + nx, y0, z + nz).setColor(r, g, b, alpha0)
            consumer.addVertex(pose, x + nx, y1, z + nz).setColor(r, g, b, alpha1)
            consumer.addVertex(pose, x + ax, y1, z + az).setColor(r, g, b, alpha1)
            ax = nx
            az = nz
        }
    }

    /** A square ring that spreads from the top of the block and fades, to draw the eye to it. */
    private fun drawPing(
        pose: PoseStack.Pose, consumer: VertexConsumer, x: Float, y: Float, z: Float,
        color: Int, fade: Float, seconds: Float
    ) {
        val t = (seconds / 1.8f) % 1f
        val outer = 0.5f + t * 1.4f
        val inner = outer - 0.09f
        val alpha = scaled((200 * (1f - t)).roundToInt(), fade)
        if (alpha <= 0) return
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        fun quad(x0: Float, z0: Float, x1: Float, z1: Float) {
            consumer.addVertex(pose, x + x0, y, z + z0).setColor(r, g, b, alpha)
            consumer.addVertex(pose, x + x1, y, z + z0).setColor(r, g, b, alpha)
            consumer.addVertex(pose, x + x1, y, z + z1).setColor(r, g, b, alpha)
            consumer.addVertex(pose, x + x0, y, z + z1).setColor(r, g, b, alpha)
        }
        quad(-outer, -outer, outer, -inner)
        quad(-outer, inner, outer, outer)
        quad(-outer, -inner, -inner, inner)
        quad(inner, -inner, outer, inner)
    }

    private fun lighten(color: Int): Int {
        fun up(shift: Int): Int {
            val channel = (color shr shift) and 0xFF
            return channel + (255 - channel) / 5
        }
        return (up(16) shl 16) or (up(8) shl 8) or up(0)
    }

    /**
     * Translucent shell around the exact block the waypoint sits on, so the spot is
     * identifiable when you are standing next to it - the beam alone tells you roughly
     * where to walk, but not which block.
     *
     * Inflated by a hair because a box drawn flush with the block's own faces z-fights
     * with them and flickers as the camera moves.
     */
    private fun drawBlockHighlight(
        pose: PoseStack.Pose,
        consumer: VertexConsumer,
        x: Float,
        y: Float,
        z: Float,
        color: Int,
        fade: Float
    ) {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val alpha = scaled(70, fade)
        val bulge = 0.006f

        val x0 = x - bulge
        val y0 = y - bulge
        val z0 = z - bulge
        val x1 = x + 1f + bulge
        val y1 = y + 1f + bulge
        val z1 = z + 1f + bulge

        fun quad(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            dx: Float, dy: Float, dz: Float
        ) {
            consumer.addVertex(pose, ax, ay, az).setColor(r, g, b, alpha)
            consumer.addVertex(pose, bx, by, bz).setColor(r, g, b, alpha)
            consumer.addVertex(pose, cx, cy, cz).setColor(r, g, b, alpha)
            consumer.addVertex(pose, dx, dy, dz).setColor(r, g, b, alpha)
        }

        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1) // bottom
        quad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0) // top
        quad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0) // north
        quad(x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1) // south
        quad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0) // west
        quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1) // east
    }

    /**
     * The twelve edges of the waypoint's block, solid and in the waypoint's colour - the
     * one part that stays at full opacity however close you get. Built from thin boxes
     * rather than lines so it goes into the same quad pass as everything else and looks
     * the same on every version, where line rendering does not.
     */
    private fun drawBlockOutline(
        pose: PoseStack.Pose,
        consumer: VertexConsumer,
        x: Float,
        y: Float,
        z: Float,
        color: Int
    ) {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        val t = OUTLINE_HALF
        // Same bulge as the shell, so the edges sit exactly on its corners.
        val o = 0.006f
        val x0 = x - o
        val y0 = y - o
        val z0 = z - o
        val x1 = x + 1f + o
        val y1 = y + 1f + o
        val z1 = z + 1f + o

        fun quad(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            dx: Float, dy: Float, dz: Float
        ) {
            consumer.addVertex(pose, ax, ay, az).setColor(r, g, b, 255)
            consumer.addVertex(pose, bx, by, bz).setColor(r, g, b, 255)
            consumer.addVertex(pose, cx, cy, cz).setColor(r, g, b, 255)
            consumer.addVertex(pose, dx, dy, dz).setColor(r, g, b, 255)
        }

        // Culling is off for these quads, so faces need no particular winding.
        fun box(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) {
            quad(ax, ay, az, bx, ay, az, bx, ay, bz, ax, ay, bz)
            quad(ax, by, az, ax, by, bz, bx, by, bz, bx, by, az)
            quad(ax, ay, az, ax, by, az, bx, by, az, bx, ay, az)
            quad(ax, ay, bz, bx, ay, bz, bx, by, bz, ax, by, bz)
            quad(ax, ay, az, ax, ay, bz, ax, by, bz, ax, by, az)
            quad(bx, ay, az, bx, by, az, bx, by, bz, bx, ay, bz)
        }

        // Four edges along each axis.
        for (ey in floatArrayOf(y0, y1)) for (ez in floatArrayOf(z0, z1)) box(x0 - t, ey - t, ez - t, x1 + t, ey + t, ez + t)
        for (ex in floatArrayOf(x0, x1)) for (ez in floatArrayOf(z0, z1)) box(ex - t, y0 - t, ez - t, ex + t, y1 + t, ez + t)
        for (ex in floatArrayOf(x0, x1)) for (ey in floatArrayOf(y0, y1)) box(ex - t, ey - t, z0 - t, ex + t, ey + t, z1 + t)
    }

    /** Distance from the camera to the centre of the waypoint's block. */
    private fun blockDistance(wp: WaypointData, cameraPos: Vec3): Double {
        val dx = wp.x + 0.5 - cameraPos.x
        val dy = wp.y - 0.5 - cameraPos.y
        val dz = wp.z + 0.5 - cameraPos.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    /**
     * How much of the marker to draw: 1 at FADE_FAR and beyond, 0 at FADE_NEAR and closer.
     * Smoothstepped so it eases in and out rather than ramping linearly, which makes the
     * fade read as gradual instead of starting and stopping abruptly.
     */
    private fun fadeAt(dist: Double): Float {
        val t = ((dist - FADE_NEAR) / (FADE_FAR - FADE_NEAR)).coerceIn(0.0, 1.0).toFloat()
        return t * t * (3f - 2f * t)
    }

    private fun scaled(alpha: Int, fade: Float): Int = (alpha * fade).roundToInt().coerceIn(0, 255)

    private fun withAlpha(color: Int, alpha: Int): Int = (alpha shl 24) or (color and 0xFFFFFF)
}

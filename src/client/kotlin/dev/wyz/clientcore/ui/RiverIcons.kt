package dev.wyz.clientcore.ui

import dev.wyz.clientcore.compat.McId
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
//? if >=1.21.6 {
import net.minecraft.client.renderer.RenderPipelines
//?} else {
/*import net.minecraft.client.renderer.RenderType
*///?}
import net.minecraft.client.renderer.texture.DynamicTexture
//? if >=1.21.11 {
import net.minecraft.resources.Identifier
//?} else {
/*import net.minecraft.resources.ResourceLocation
*///?}
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.ItemStack
import kotlin.math.roundToInt
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import dev.wyz.clientcore.compat.riverBlit

/**
 * UI icons. Primary path: a mix of Lucide (ISC, https://lucide.dev) and Phosphor (MIT,
 * https://phosphoricons.com) icons shipped as white PNGs inside the jar, shrunk to the screen
 * pixels each use covers and uploaded as dynamic textures — loaded via the
 * classloader, NOT the resource-pack system, so they work under agent injection where
 * clientcore is not a Fabric mod. Tinting happens at draw time via the blit color.
 * If a texture is missing/unreadable, the old procedural shapes draw as a fallback.
 */
object RiverIcons {

//? if >=1.21.11 {
    private val textures = HashMap<String, Pair<Identifier, Int>?>()
//?} else {
/*    private val textures = HashMap<String, Pair<ResourceLocation, Int>?>()
*///?}

    /**
     * The icon at exactly [px] screen pixels wide, so one texel lands on one pixel. The game
     * samples without smoothing: a bigger picture squeezed on the way to the screen loses
     * whole rows and the shapes come out lumpy. Returns the texture and its width.
     */
//? if >=1.21.11 {
    private fun textureFor(icon: String, px: Int): Pair<Identifier, Int>? = textures.getOrPut("$icon@$px") {
//?} else {
/*    private fun textureFor(icon: String, px: Int): Pair<ResourceLocation, Int>? = textures.getOrPut("$icon@$px") {
*///?}
        runCatching {
            val stream = RiverIcons::class.java.getResourceAsStream(
                "/assets/clientcore/textures/ui/icons/$icon.png"
            ) ?: return@runCatching null
            val master = stream.use { ImageIO.read(it) }
            val width = px.coerceIn(1, master.width)
            val png = ByteArrayOutputStream()
            ImageIO.write(shrink(master, width), "png", png)
            val image = NativeImage.read(ByteArrayInputStream(png.toByteArray()))
//? if >=1.21.5 {
            val id = McId.fromNamespaceAndPath("clientcore", "river_ui_icon_${icon}_$width")
            Minecraft.getInstance().textureManager.register(id, DynamicTexture({ "river-icon-$icon-$width" }, image))
//?} else {
/*            val id = ResourceLocation.fromNamespaceAndPath("clientcore", "river_ui_icon_${icon}_$width")
            Minecraft.getInstance().textureManager.register(id, DynamicTexture(image))
*///?}
            id to width
        }.getOrNull()
    }

    /** White icon [source] averaged down to [width] pixels, partial source pixels counted by area. */
    private fun shrink(source: BufferedImage, width: Int): BufferedImage {
        val from = source.width
        val pixels = source.getRGB(0, 0, from, from, null, 0, from)
        val step = from.toDouble() / width
        val out = BufferedImage(width, width, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until width) for (x in 0 until width) {
            var sum = 0.0
            var sy = (y * step).toInt()
            while (sy < from && sy < (y + 1) * step) {
                val high = minOf((y + 1) * step, sy + 1.0) - maxOf(y * step, sy.toDouble())
                var sx = (x * step).toInt()
                while (sx < from && sx < (x + 1) * step) {
                    val wide = minOf((x + 1) * step, sx + 1.0) - maxOf(x * step, sx.toDouble())
                    sum += (pixels[sy * from + sx] ushr 24) * wide * high
                    sx++
                }
                sy++
            }
            val alpha = (sum / (step * step)).roundToInt().coerceIn(0, 255)
            out.setRGB(x, y, (alpha shl 24) or 0xFFFFFF)
        }
        return out
    }

    /*
      "item:<id>" draws that Minecraft item instead of a line icon. Module cards use it
      wherever the game already has a picture of the thing - a totem for Totem Counter,
      a chestplate for Armor HUD - because a player recognises those at a glance and a
      generic outline icon has to be read.
    */
    private val items = HashMap<String, ItemStack>()

    private fun itemFor(id: String): ItemStack {
        items[id]?.let { return it }
        val key = McId.tryParse(id) ?: return ItemStack.EMPTY
//? if >=1.21.2 {
        val stack = RiverItems.stack(BuiltInRegistries.ITEM.getValue(key))
//?} else {
/*        val stack = RiverItems.stack(BuiltInRegistries.ITEM.get(key))
*///?}
        // Only remembered once it exists: before a world is loaded the game cannot build
        // one (see RiverItems), and it should appear as soon as it can.
        if (!stack.isEmpty) items[id] = stack
        return stack
    }

    /** False when there is no stack to draw yet, so the caller can draw something else. */
    private fun drawItem(g: GuiGraphics, id: String, x: Int, y: Int, size: Int): Boolean {
        val stack = itemFor(id)
        if (stack.isEmpty) return false
        val scale = size / 16f
        val pose = g.pose()
//? if >=1.21.6 {
        pose.pushMatrix()
        pose.translate(x.toFloat(), y.toFloat())
        pose.scale(scale, scale)
//?} else {
/*        pose.pushPose()
        pose.translate(x.toFloat(), y.toFloat(), 0f)
        pose.scale(scale, scale, 1f)
*///?}
        g.renderItem(stack, 0, 0)
//? if >=1.21.6 {
        pose.popMatrix()
//?} else {
/*        pose.popPose()
*///?}
        return true
    }

    /*
      Before a world is loaded the game cannot build some items, so the item's own picture is
      drawn instead: its item texture, or its block texture. Looked up once per item.
    */
//? if >=1.21.11 {
    private val flatItems = HashMap<String, Pair<Identifier, IntArray>?>()
//?} else {
/*    private val flatItems = HashMap<String, Pair<ResourceLocation, IntArray>?>()
*///?}

    private fun drawFlatItem(g: GuiGraphics, id: String, x: Int, y: Int, size: Int): Boolean {
        if (!flatItems.containsKey(id)) {
            flatItems[id] = runCatching {
                val key = McId.tryParse(id) ?: return@runCatching null
                val resources = Minecraft.getInstance().resourceManager
                listOf("item", "block").firstNotNullOfOrNull { kind ->
                    val texture = McId.fromNamespaceAndPath(key.namespace, "textures/$kind/${key.path}.png")
                    resources.getResource(texture).orElse(null)?.let { resource ->
                        val image = resource.open().use { NativeImage.read(it) }
                        val dims = intArrayOf(image.width, image.height)
                        image.close()
                        texture to dims
                    }
                }
            }.getOrNull()
        }
        val (texture, dims) = flatItems[id] ?: return false
        // Animated textures are a strip of frames; only the first square is drawn.
        g.riverBlit(texture, x, y, 0f, 0f, size, size, dims[0], dims[0], dims[0], dims[1], -1)
        return true
    }

    fun draw(g: GuiGraphics, icon: String, x: Int, y: Int, size: Int, color: Int) {
        if (icon.startsWith("item:")) {
            if (drawItem(g, icon.removePrefix("item:"), x, y, size)) return
            if (drawFlatItem(g, icon.removePrefix("item:"), x, y, size)) return
            draw(g, "box", x, y, size, color)
            return
        }
        // River's menus draw at the window's own GUI scale, so this is the size on screen.
        val px = (size * Minecraft.getInstance().window.guiScale.toDouble()).roundToInt()
        val texture = textureFor(icon, px)
        if (texture != null) {
            val (id, width) = texture
            g.riverBlit(
                id,
                x, y, 0f, 0f, size, size,
                width, width, width, width,
                color
            )
            return
        }
        drawFallback(g, icon, x, y, size, color)
    }

    private fun drawFallback(g: GuiGraphics, icon: String, x: Int, y: Int, size: Int, color: Int) {
        val s = size / 12f
        fun px(v: Float): Int = (v * s).roundToInt()
        fun rect(x0: Float, y0: Float, w: Float, h: Float) {
            g.fill(x + px(x0), y + px(y0), x + px(x0) + px(w).coerceAtLeast(1), y + px(y0) + px(h).coerceAtLeast(1), color)
        }
        fun frame(x0: Float, y0: Float, w: Float, h: Float) {
            rect(x0, y0, w, 1f)
            rect(x0, y0 + h - 1f, w, 1f)
            rect(x0, y0 + 1f, 1f, h - 2f)
            rect(x0 + w - 1f, y0 + 1f, 1f, h - 2f)
        }

        when (icon) {
            "music" -> {
                rect(4f, 2f, 1f, 7f)
                rect(8f, 1f, 1f, 7f)
                rect(4f, 1f, 5f, 2f)
                rect(2f, 8f, 3f, 2f)
                rect(6f, 7f, 3f, 2f)
            }
            // --- categories
            "monitor" -> { frame(1f, 2f, 10f, 7f); rect(4f, 10f, 4f, 1f); rect(5.5f, 9f, 1f, 1f) }
            "eye" -> { rect(2f, 5f, 8f, 3f); rect(3f, 4f, 6f, 5f); rect(5f, 5.5f, 2f, 2f) }
            "compass" -> { frame(1.5f, 1.5f, 9f, 9f); rect(5f, 4f, 2f, 4f); rect(4f, 5f, 4f, 2f) }
            "wrench" -> { rect(7f, 2f, 3f, 3f); rect(6f, 4f, 2f, 2f); rect(5f, 5f, 2f, 2f); rect(4f, 6f, 2f, 2f); rect(2f, 7f, 3f, 3f) }
            "sparkle" -> { rect(5f, 1f, 2f, 10f); rect(1f, 5f, 10f, 2f); rect(3f, 3f, 1f, 1f); rect(8f, 3f, 1f, 1f); rect(3f, 8f, 1f, 1f); rect(8f, 8f, 1f, 1f) }
            "gear" -> { frame(3f, 3f, 6f, 6f); rect(5f, 1f, 2f, 2f); rect(5f, 9f, 2f, 2f); rect(1f, 5f, 2f, 2f); rect(9f, 5f, 2f, 2f) }
            "star" -> { rect(5f, 1f, 2f, 3f); rect(2f, 4f, 8f, 2f); rect(3f, 6f, 6f, 2f); rect(2.5f, 8f, 2f, 2f); rect(7.5f, 8f, 2f, 2f) }
            "search" -> { frame(2f, 2f, 6f, 6f); rect(8f, 8f, 3f, 1.4f) }
            "layout" -> { frame(1f, 1f, 10f, 10f); rect(2f, 4f, 8f, 1f); rect(5f, 5f, 1f, 5f) }
            "shield" -> { rect(3f, 1.5f, 6f, 1f); rect(2f, 2.5f, 8f, 4f); rect(3f, 6.5f, 6f, 2f); rect(4f, 8.5f, 4f, 1.5f); rect(5f, 10f, 2f, 1f) }
            "folder" -> { rect(1f, 3f, 4f, 1.4f); frame(1f, 4f, 10f, 6f) }

            // --- module icons
            "gauge" -> { frame(1.5f, 2f, 9f, 8f); rect(5.5f, 5f, 1.4f, 3f); rect(6.5f, 4f, 1.6f, 1.4f) }
            "pointer" -> { rect(4f, 1f, 4f, 5f); frame(3f, 3f, 6f, 8f); rect(5.4f, 2f, 1.2f, 3f) }
            "wifi" -> { rect(2f, 4f, 8f, 1.2f); rect(3.5f, 6f, 5f, 1.2f); rect(5f, 8f, 2f, 1.2f); rect(5.4f, 10f, 1.2f, 1.2f) }
            "keys" -> { frame(1f, 3f, 10f, 6f); rect(3f, 5f, 1.4f, 1.4f); rect(5.4f, 5f, 1.4f, 1.4f); rect(7.8f, 5f, 1.4f, 1.4f) }
            "location" -> { rect(4f, 1.5f, 4f, 1f); rect(3f, 2.5f, 6f, 4f); rect(4f, 6.5f, 4f, 2f); rect(5f, 8.5f, 2f, 2f) ; rect(5.2f, 3.8f, 1.6f, 1.6f)}
            "speed" -> { rect(1.5f, 7f, 9f, 1.2f); rect(2.5f, 4.5f, 7f, 1.2f); rect(4f, 2f, 4f, 1.2f); rect(8.5f, 1.5f, 2f, 2f) }
            "tool" -> { rect(2f, 2f, 3f, 3f); rect(4.5f, 4.5f, 2f, 2f); rect(6f, 6f, 2f, 2f); rect(7.5f, 7.5f, 2.5f, 2.5f) }
            "clock" -> { frame(1.5f, 1.5f, 9f, 9f); rect(5.5f, 3.5f, 1.2f, 3f); rect(6f, 6f, 2.4f, 1.2f) }
            "hourglass" -> { rect(3f, 1.5f, 6f, 1.2f); rect(4f, 3f, 4f, 2f); rect(5f, 5f, 2f, 2f); rect(4f, 7f, 4f, 2f); rect(3f, 9.3f, 6f, 1.2f) }
            "chip" -> { frame(3f, 3f, 6f, 6f); rect(5f, 1f, 2f, 2f); rect(5f, 9f, 2f, 2f); rect(1f, 5f, 2f, 2f); rect(9f, 5f, 2f, 2f); rect(5f, 5f, 2f, 2f) }
            "shirt" -> { rect(2f, 2f, 3f, 2f); rect(7f, 2f, 3f, 2f); rect(4f, 2f, 4f, 3f); rect(3f, 4f, 6f, 6f) }
            "flask" -> { rect(4.5f, 1.5f, 3f, 1.2f); rect(5f, 2.5f, 2f, 3f); rect(4f, 5.5f, 4f, 1.5f); rect(3f, 7f, 6f, 3f) }
            "grid" -> { frame(1f, 1f, 10f, 10f); rect(2f, 5.4f, 8f, 1.2f); rect(5.4f, 2f, 1.2f, 8f) }
            "list" -> { rect(2f, 2.5f, 1.4f, 1.4f); rect(4.5f, 2.5f, 5.5f, 1.4f); rect(2f, 5.4f, 1.4f, 1.4f); rect(4.5f, 5.4f, 5.5f, 1.4f); rect(2f, 8.3f, 1.4f, 1.4f); rect(4.5f, 8.3f, 5.5f, 1.4f) }
            "swords" -> { rect(2f, 2f, 2f, 2f); rect(3.5f, 3.5f, 2f, 2f); rect(5f, 5f, 2f, 2f); rect(8f, 2f, 2f, 2f); rect(6.5f, 3.5f, 2f, 2f); rect(3f, 8f, 6f, 1.4f); rect(5.3f, 6.8f, 1.4f, 3.6f) }
            "target" -> { frame(1.5f, 1.5f, 9f, 9f); frame(3.5f, 3.5f, 5f, 5f); rect(5.4f, 5.4f, 1.4f, 1.4f) }
            "pearl" -> { frame(2.5f, 2.5f, 7f, 7f); rect(4f, 4f, 2f, 2f) }
            "totem" -> { rect(4f, 1.5f, 4f, 3f); rect(1.5f, 4.5f, 9f, 2f); rect(4f, 6.5f, 4f, 4f); rect(5f, 4.7f, 0.8f, 1f); rect(6.4f, 4.7f, 0.8f, 1f) }
            "apple" -> { rect(5.4f, 1f, 1.2f, 2f); rect(3f, 3f, 6f, 1.5f); rect(2f, 4.5f, 8f, 4f); rect(3f, 8.5f, 6f, 1.5f) }
            "burst" -> { rect(5f, 1f, 2f, 3f); rect(5f, 8f, 2f, 3f); rect(1f, 5f, 3f, 2f); rect(8f, 5f, 3f, 2f); rect(3f, 3f, 1.5f, 1.5f); rect(7.5f, 3f, 1.5f, 1.5f); rect(3f, 7.5f, 1.5f, 1.5f); rect(7.5f, 7.5f, 1.5f, 1.5f) }
            "crosshair" -> { rect(5.4f, 1f, 1.2f, 3.4f); rect(5.4f, 7.6f, 1.2f, 3.4f); rect(1f, 5.4f, 3.4f, 1.2f); rect(7.6f, 5.4f, 3.4f, 1.2f) }
            "zoom" -> { frame(2f, 2f, 6f, 6f); rect(8f, 8f, 3f, 1.4f); rect(4f, 4.4f, 2f, 1.2f) }
            "sun" -> { frame(4f, 4f, 4f, 4f); rect(5.4f, 1f, 1.2f, 2f); rect(5.4f, 9f, 1.2f, 2f); rect(1f, 5.4f, 2f, 1.2f); rect(9f, 5.4f, 2f, 1.2f); rect(2.2f, 2.2f, 1.2f, 1.2f); rect(8.6f, 2.2f, 1.2f, 1.2f); rect(2.2f, 8.6f, 1.2f, 1.2f); rect(8.6f, 8.6f, 1.2f, 1.2f) }
            "box" -> { frame(2f, 3f, 8f, 7f); rect(2f, 3f, 8f, 1f); rect(4f, 1.5f, 4f, 1.5f) }
            "border" -> { frame(1f, 1f, 10f, 10f); rect(3f, 3f, 1.2f, 1.2f); rect(5.4f, 5.4f, 1.2f, 1.2f); rect(7.8f, 7.8f, 1.2f, 1.2f) }
            "flame" -> { rect(5f, 1f, 2f, 2f); rect(4f, 3f, 4f, 2f); rect(3f, 5f, 6f, 3f); rect(4f, 8f, 4f, 2f) }
            "run" -> { rect(6f, 1.5f, 2f, 2f); rect(5f, 4f, 3f, 2f); rect(3f, 5f, 2f, 1.4f); rect(8f, 5.4f, 2f, 1.4f); rect(4f, 6.5f, 2f, 2f); rect(2.5f, 8.5f, 2f, 2f); rect(7f, 7f, 1.4f, 3f) }
            "orbit" -> { frame(4f, 4f, 4f, 4f); rect(1f, 1f, 2f, 2f); rect(9f, 9f, 2f, 2f); rect(2.5f, 5.4f, 1.2f, 1.2f); rect(8.3f, 5.4f, 1.2f, 1.2f) }
            "flag" -> { rect(3f, 1f, 1.4f, 10f); rect(4.4f, 1.5f, 5f, 4f) }
            // Two figures, the back one smaller and offset so they read as a pair at 11px.
            "users" -> {
                rect(2.5f, 2f, 3f, 3f); rect(1.5f, 6f, 5f, 4f)
                rect(7.5f, 2.5f, 2.5f, 2.5f); rect(7f, 6f, 4f, 3.5f)
            }
            "camera" -> { frame(1f, 3f, 10f, 7f); rect(4f, 1.8f, 4f, 1.4f); frame(4.5f, 5f, 3f, 3f) }
            "tag" -> { rect(1.5f, 1.5f, 5f, 5f); rect(4f, 4f, 5f, 5f); rect(3f, 3f, 1.4f, 1.4f) }

            // --- controls
            "x" -> { rect(2.5f, 2.5f, 2f, 2f); rect(4.2f, 4.2f, 1.6f, 1.6f); rect(5.6f, 5.6f, 1f, 1f); rect(7.5f, 2.5f, 2f, 2f); rect(5.8f, 4.2f, 1.6f, 1.6f); rect(2.5f, 7.5f, 2f, 2f); rect(4.2f, 5.8f, 1.6f, 1.6f); rect(7.5f, 7.5f, 2f, 2f); rect(5.8f, 5.8f, 1.6f, 1.6f) }
            "plus" -> { rect(5.2f, 2f, 1.6f, 8f); rect(2f, 5.2f, 8f, 1.6f) }
            "copy" -> { frame(1.5f, 1.5f, 6.5f, 6.5f); frame(4f, 4f, 6.5f, 6.5f) }
            "trash" -> { rect(2.5f, 2.5f, 7f, 1.2f); rect(4.5f, 1.2f, 3f, 1.3f); rect(3f, 4f, 6f, 6.5f); }
            "edit" -> { rect(7.5f, 1.5f, 3f, 3f); rect(6f, 4f, 2.5f, 2.5f); rect(4.5f, 5.5f, 2.5f, 2.5f); rect(3f, 7f, 2.5f, 2.5f); rect(1.5f, 8.5f, 2f, 2f) }
            "reset" -> { rect(2f, 2f, 1.4f, 4f); rect(2f, 2f, 4f, 1.4f); rect(3f, 3.5f, 2f, 2f); rect(4.5f, 5f, 3f, 3f); rect(6.5f, 3f, 3.5f, 1.4f); rect(8.6f, 4f, 1.4f, 4f); rect(5f, 8.6f, 5f, 1.4f) }
            "check" -> { rect(2f, 6f, 1.6f, 1.6f); rect(3.4f, 7.4f, 1.6f, 1.6f); rect(5f, 6f, 1.6f, 1.6f); rect(6.6f, 4.4f, 1.6f, 1.6f); rect(8.2f, 2.8f, 1.6f, 1.6f) }
            "chevron_down" -> { rect(2.5f, 4f, 2f, 2f); rect(4.2f, 5.5f, 1.8f, 1.8f); rect(6f, 5.5f, 1.8f, 1.8f); rect(7.5f, 4f, 2f, 2f) }
            "keyboard" -> { frame(1f, 3f, 10f, 6f); rect(3f, 5f, 1.2f, 1.2f); rect(5.4f, 5f, 1.2f, 1.2f); rect(7.8f, 5f, 1.2f, 1.2f); rect(4f, 7f, 4f, 1f) }
            "palette" -> { frame(1.5f, 1.5f, 9f, 9f); rect(3.5f, 3.5f, 1.6f, 1.6f); rect(7f, 3.5f, 1.6f, 1.6f); rect(3.5f, 7f, 1.6f, 1.6f); rect(7f, 7f, 1.6f, 1.6f) }

            // Spotify: disc with three stacked waves. Drawn by hand as well as shipped as a
            // PNG, because the generic else-branch square is what this module used to render.
            "spotify" -> {
                frame(1f, 1f, 10f, 10f)
                rect(3f, 3.4f, 6f, 1.2f)
                rect(3.6f, 5.4f, 4.8f, 1.1f)
                rect(4.2f, 7.2f, 3.6f, 1f)
            }
            else -> { frame(2f, 2f, 8f, 8f) }
        }
    }
}

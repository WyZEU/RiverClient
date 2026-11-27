package dev.wyz.clientcore.ui.menu

import com.mojang.blaze3d.platform.NativeImage
import dev.wyz.clientcore.compat.McId
import dev.wyz.clientcore.compat.riverBlit
import dev.wyz.clientcore.config.ConfigService
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.math.roundToInt

/**
 * Your own picture behind River's main menu: the newest .png or .jpg in
 * config/river-client/backgrounds. Read again when that file changes, and cover-fit to the
 * screen (cropped, never stretched). Nothing in the folder means the usual slideshow.
 */
object MenuBackground {
    private const val NAME = "river_menu_bg_custom"
    private val id: McId = McId.fromNamespaceAndPath("clientcore", NAME)
    private var loadedFile: Path? = null
    private var loadedStamp = 0L
    private var width = 0
    private var height = 0
    private var lastCheck = 0L

    fun folder(): Path = ConfigService.riverDirectory().resolve("backgrounds")

    /** Opens the folder in the file manager, creating it first. */
    fun openFolder() {
        val dir = folder()
        runCatching { Files.createDirectories(dir) }
        val os = System.getProperty("os.name").lowercase()
        val opener = if ("win" in os) "explorer" else if ("mac" in os) "open" else "xdg-open"
        runCatching { ProcessBuilder(opener, dir.toAbsolutePath().toString()).start() }
    }

    private fun newest(): Path? = runCatching {
        Files.list(folder()).use { files ->
            files.filter { Files.isRegularFile(it) && it.fileName.toString().lowercase().matches(Regex(".*\\.(png|jpe?g)$")) }
                .max(compareBy { Files.getLastModifiedTime(it).toMillis() })
                .orElse(null)
        }
    }.getOrNull()

    /** Draws the picture over the whole screen. False when there is none, so the caller draws its own. */
    fun draw(g: GuiGraphics, w: Int, h: Int): Boolean {
        refresh()
        if (loadedFile == null || width <= 0 || height <= 0) return false
        // Cover-fit: crop the longer side to the screen's shape around the centre.
        var srcW = width.toFloat()
        var srcH = height.toFloat()
        val screen = w.toFloat() / h.toFloat()
        if (srcW / srcH > screen) srcW = srcH * screen else srcH = srcW / screen
        val u = (width - srcW) / 2f
        val v = (height - srcH) / 2f
        g.riverBlit(id, 0, 0, u, v, w, h, srcW.roundToInt(), srcH.roundToInt(), width, height)
        return true
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        if (now - lastCheck < 2000L) return
        lastCheck = now
        val file = newest()
        if (file == null) {
            loadedFile = null
            return
        }
        val stamp = runCatching { Files.getLastModifiedTime(file).toMillis() }.getOrDefault(0L)
        if (file == loadedFile && stamp == loadedStamp) return
        val image = read(file) ?: return
        width = image.width
        height = image.height
//? if >=1.21.5 {
        Minecraft.getInstance().textureManager.register(id, DynamicTexture({ NAME }, image))
//?} else {
/*        Minecraft.getInstance().textureManager.register(id, DynamicTexture(image))
*///?}
        loadedFile = file
        loadedStamp = stamp
    }

    /** NativeImage only reads PNG, so anything else goes through ImageIO and back out as PNG. */
    private fun read(file: Path): NativeImage? = runCatching {
        val bytes = Files.readAllBytes(file)
        runCatching { NativeImage.read(bytes) }.getOrNull() ?: run {
            val buffered = ImageIO.read(bytes.inputStream()) ?: return@runCatching null
            val png = ByteArrayOutputStream()
            ImageIO.write(buffered, "png", png)
            NativeImage.read(png.toByteArray())
        }
    }.getOrNull()
}

package dev.wyz.river.core

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** The one entry point a version calls into: [init] once, then [tick], [hud] and [zoom]. */
object River {
    lateinit var platform: Platform
        private set

    val fps = Fps()
    val cps = Cps()
    val coords = Coordinates()
    val zoomModule = Zoom()
    val fullbright = Fullbright()

    val modules: List<Module> = listOf(
        fps, cps, Ping(), coords, Keystrokes(), ArmorHud(), PotionHud(), ServerAddress(), Clock(),
        ToggleSprint(), zoomModule, fullbright
    )
    val hudModules: List<HudModule> = modules.filterIsInstance<HudModule>()

    private lateinit var file: File
    private var menuWasDown = false
    private var failed = false

    fun init(platform: Platform) {
        this.platform = platform
        file = File(platform.gameDir, "config/river.json")
        load()
        println("[River] River Client for Minecraft ${platform.minecraftVersion} loaded")
    }

    private fun load() {
        val root = try {
            if (file.isFile) JsonParser().parse(file.readText(Charsets.UTF_8)).asJsonObject else JsonObject()
        } catch (e: Exception) {
            // Keep the unreadable file for the player instead of writing over it.
            println("[River] Could not read ${file.name}: $e")
            file.copyTo(File(file.path + ".broken"), overwrite = true)
            JsonObject()
        }
        modules.forEach { module ->
            module.data = root.get(module.id)?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()
        }
    }

    fun save() {
        val root = JsonObject()
        modules.forEach { root.add(it.id, it.data) }
        try {
            file.parentFile.mkdirs()
            file.writeText(GsonBuilder().setPrettyPrinting().create().toJson(root), Charsets.UTF_8)
        } catch (e: Exception) {
            println("[River] Could not save ${file.name}: $e")
        }
    }

    fun tick() = guard { modules.forEach { it.tick(platform) } }

    /** Every frame the game HUD is drawn: also where keys are read, so short presses are not missed. */
    fun hud(d: Draw) = guard {
        cps.sample(platform, System.currentTimeMillis())
        coords.poll(platform)

        val menuDown = !platform.screenOpen && platform.keyDown(platform.menuKey)
        if (menuDown && !menuWasDown) platform.open(MenuScreen())
        menuWasDown = menuDown

        // The editor draws the boxes itself, so they are not drawn twice.
        if (!HudEditorScreen.showing && !platform.debugOpen) drawHud(d, sample = false)
    }

    /** Size of the screen last drawn on, in GUI pixels. */
    var width = 0
        private set
    var height = 0
        private set

    fun drawHud(d: Draw, sample: Boolean) {
        width = d.width
        height = d.height
        hudModules.forEach { module ->
            if (!module.enabled) return@forEach
            val (w, h) = module.size(platform, d, sample) ?: return@forEach
            d.at(module.left(d, w), module.top(d, h), module.scale) { module.draw(platform, d, sample) }
        }
    }

    fun zoom(fov: Float): Float = if (failed) fov else fov / zoomModule.divisor(platform)

    /** A fault in River must not take the game down with it; it is reported once. */
    private inline fun guard(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            if (!failed) {
                failed = true
                println("[River] Stopped after an error:")
                e.printStackTrace()
            }
        }
    }
}

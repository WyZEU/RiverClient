package dev.wyz.clientcore.ui.menu

import dev.wyz.clientcore.compat.McId
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import dev.wyz.clientcore.compat.riverBlit
import dev.wyz.clientcore.ui.Seasons
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What a season adds to the title screen, drawn behind the buttons.
 *
 * Halloween: a moon with a soft glow, flapping bats, mist rolling along the water and jack
 * o'lanterns flickering in the corners. Christmas: snow coming down, a pine garland and
 * string lights across the top, a bank of snow along the bottom and a tree and a candy cane
 * in the corners. The sprites are pixel art in assets/clientcore/textures/season.
 */
object SeasonalFx {


    // Sprites from assets/clientcore/textures/season, loaded the first time they are drawn.
    private var loaded = false
    private var batTex: McId? = null
    private var glowTex: McId? = null
    private var mistTex: McId? = null
    private var webLeftTex: McId? = null
    private var webRightTex: McId? = null
    private var spiderTex: McId? = null
    private var pumpkinTex: McId? = null
    private var pumpkinLightTex: McId? = null
    private var candyTex: McId? = null
    private var treeTex: McId? = null
    private var baubleTex: McId? = null
    private var lightsTex: McId? = null
    private var driftTex: McId? = null
    private var garlandLeftTex: McId? = null
    private var garlandRightTex: McId? = null

    private const val BAT_W = 96
    private const val BAT_H = 60
    private const val BAT_FRAMES = 8
    private const val MIST_W = 512
    private const val MIST_H = 96
    private const val LIGHTS_W = 256
    private const val LIGHTS_H = 80

    private fun ensureTextures() {
        if (loaded) return
        loaded = true
        val dir = "/assets/clientcore/textures/season"
        batTex = RiverMainMenu.loadTexture("$dir/bat.png", "season_bat")?.first
        glowTex = RiverMainMenu.loadTexture("$dir/moon_glow.png", "season_moon_glow")?.first
        mistTex = RiverMainMenu.loadTexture("$dir/mist.png", "season_mist")?.first
        webLeftTex = RiverMainMenu.loadTexture("$dir/web_left.png", "season_web_left")?.first
        webRightTex = RiverMainMenu.loadTexture("$dir/web_right.png", "season_web_right")?.first
        spiderTex = RiverMainMenu.loadTexture("$dir/spider.png", "season_spider")?.first
        pumpkinTex = RiverMainMenu.loadTexture("$dir/pumpkin.png", "season_pumpkin")?.first
        pumpkinLightTex = RiverMainMenu.loadTexture("$dir/pumpkin_light.png", "season_pumpkin_light")?.first
        candyTex = RiverMainMenu.loadTexture("$dir/candy_cane.png", "season_candy_cane")?.first
        treeTex = RiverMainMenu.loadTexture("$dir/tree.png", "season_tree")?.first
        baubleTex = RiverMainMenu.loadTexture("$dir/bauble.png", "season_bauble")?.first
        lightsTex = RiverMainMenu.loadTexture("$dir/lights.png", "season_lights")?.first
        driftTex = RiverMainMenu.loadTexture("$dir/snow_drift.png", "season_snow_drift")?.first
        garlandLeftTex = RiverMainMenu.loadTexture("$dir/garland_left.png", "season_garland_left")?.first
        garlandRightTex = RiverMainMenu.loadTexture("$dir/garland_right.png", "season_garland_right")?.first
    }

    private var seasonLogoTex: McId? = null
    private var seasonLogoFor: String? = null

    /**
     * The River logo in the season's colour (orange for Halloween, candy red for Christmas),
     * else null so callers keep the blue one. Used by the title screen and the watermark.
     */
    fun seasonLogo(): McId? {
        val id = seasonId() ?: return null
        if (seasonLogoFor != id) {
            seasonLogoFor = id
            seasonLogoTex = RiverMainMenu.loadTexture(
                "/assets/clientcore/textures/watermark_logo_$id.png", "river_logo_$id"
            )?.first
        }
        return seasonLogoTex
    }

    /**
     * The watermark file the window icon should be branded with. The icon is set before the
     * config is necessarily loaded, so this reads it if needed and predicts the one-time
     * switch that [Seasons.offerOnce] makes for players still on the default theme.
     */
    @JvmStatic
    fun seasonAtBoot(): String = runCatching {
        val season = Seasons.active()
        val cfg = dev.wyz.clientcore.RiverRuntime.configOrNull() ?: dev.wyz.clientcore.config.ConfigService.load()
        val theme = cfg.theme ?: "river"
        // Outside a season's window only somebody who earned it for good still has it.
        if (season == null) {
            val kept = Seasons.all.firstOrNull { it.paletteKey == theme && dev.wyz.clientcore.ui.SeasonEvent.kept(it.id) }
            return if (kept != null) "watermark_logo_${kept.id}.png" else "watermark_logo.png"
        }
        val on = theme == season.paletteKey || (theme == "river" && cfg.seasonOffered != season.id)
        if (on) "watermark_logo_${season.id}.png" else "watermark_logo.png"
    }.getOrDefault("watermark_logo.png")

    /** The season whose theme is in use, or null. Everything seasonal hangs off this. */
    fun seasonId(): String? = dev.wyz.clientcore.ui.RiverTheme.current.key
        .takeIf { key -> Seasons.all.any { it.paletteKey == key } }

    /** True while the Halloween theme is the one in use. */
    fun halloween(): Boolean = seasonId() == "halloween"

    /** True while the Christmas theme is the one in use. */
    fun christmas(): Boolean = seasonId() == "christmas"

    /** True while any season is dressing the UI, for the decorations the seasons share. */
    fun decorated(): Boolean = seasonId() != null

    /** Drawn right after the title background's own vignette. */
    fun renderBackdrop(g: GuiGraphics, w: Int, h: Int) {
        // Seconds within the hour. Milliseconds since 1970 are too large for a Float, so
        // anything moved by them only advanced every few minutes and the mist stood still.
        val now = System.currentTimeMillis()
        val t = (now % 3_600_000L) / 1000f
        when (seasonId()) {
            "halloween" -> halloweenBackdrop(g, w, h, now, t)
            "christmas" -> christmasBackdrop(g, w, h, now, t)
        }
    }

    private fun halloweenBackdrop(g: GuiGraphics, w: Int, h: Int, now: Long, t: Float) {
        // The night itself is in the background art (menu_background_halloween.png): moon
        // and stars sit in the sky, behind the trees. Here only a warm glow low down,
        // where the lanterns are.
        g.fillGradient(0, (h * 0.7f).toInt(), w, h, 0x00000000, 0x44B4500C)

        ensureTextures()

        // A low pumpkin glow behind the RIVER title, at the title's own resting place.
        glowTex?.let { tex ->
            val titleW = (w * 0.26f).roundToInt().coerceIn(150, 260)
            val titleH = titleW * 551 / 2048
            val gw = (titleW * 1.7f).roundToInt()
            val gh = (titleH * 3.2f).roundToInt()
            val gy = (h * 0.11f).roundToInt() + titleH / 2 - gh / 2
            val pulse = (0.55f + 0.1f * sin(t * 1.3f)) * 255f
            g.riverBlit(tex, w / 2 - gw / 2, gy, 0f, 0f, gw, gh, 128, 128, 128, 128, (pulse.roundToInt() shl 24) or 0xFF8A3C)
        }


        // Bats: five shadows sized to the screen, each at its own height and speed.
        batTex?.let { tex ->
            for (i in 0 until 5) {
                val size = when (i) { 0 -> 1f; 3 -> 0.8f; else -> 0.62f }
                val bw = (w * 0.055f * size).roundToInt().coerceAtLeast(12)
                val bh = bw * BAT_H / BAT_W
                val speed = w * (0.03f + 0.012f * i)
                val span = w + bw * 2f
                val travel = ((t * speed + i * 211f) % span) - bw
                val x = if (i % 2 == 1) w - travel - bw else travel
                val y = h * (0.06f + 0.075f * i) + sin(t * 1.4f + i * 2.1f) * h * 0.012f
                val frame = ((now / 70L + i * 3) % BAT_FRAMES).toInt()
                // Shadows: see-through, and fainter the smaller (further away) they are.
                val shade = (255 * (0.32f + 0.38f * size)).roundToInt().coerceIn(0, 255)
                g.riverBlit(
                    tex, x.toInt(), y.toInt(), (frame * BAT_W).toFloat(), 0f,
                    bw, bh, BAT_W, BAT_H, BAT_W * BAT_FRAMES, BAT_H, (shade shl 24) or 0xFFFFFF
                )
            }
        }

        // Mist: two layers of the same soft strip, tiled and drifting at different speeds.
        mistTex?.let { tex ->
            drawStrip(g, tex, w, (h * 0.8f).toInt(), (h * 0.2f).toInt(), MIST_W, MIST_H, t * w * 0.018f, 0x66FFFFFF)
        }

        // Cobwebs in the top corners, and a spider letting itself down from the right one.
        val webSize = (h * 0.3f).roundToInt().coerceAtLeast(48)
        webLeftTex?.let { g.riverBlit(it, 0, 0, 0f, 0f, webSize, webSize, 256, 256, 256, 256, 0xB4FFFFFF.toInt()) }
        webRightTex?.let { g.riverBlit(it, w - webSize, 0, 0f, 0f, webSize, webSize, 256, 256, 256, 256, 0xB4FFFFFF.toInt()) }
        spiderTex?.let { tex ->
            val spiderSize = (h * 0.045f).roundToInt().coerceAtLeast(9)
            val anchorX = w - (webSize * 0.42f).roundToInt()
            val anchorY = (webSize * 0.22f).roundToInt()
            // Lowers itself, pauses, climbs back: a slow wave with a flat bottom.
            val drop = (h * 0.1f + h * 0.07f * sin(t * 0.45f).coerceAtLeast(-0.4f)).roundToInt()
            val sy = anchorY + drop
            // A barely-there thread and a shadow of a spider, like the bats: it should be
            // something you notice, not something pasted on.
            g.fill(anchorX, anchorY, anchorX + 1, sy + spiderSize / 3, 0x3CCFD0E6)
            g.riverBlit(tex, anchorX - spiderSize / 2, sy, 0f, 0f, spiderSize, spiderSize, 32, 32, 32, 32, 0xC8FFFFFF.toInt())
        }

        // Two jack o'lanterns in the bottom corners, above the corner labels. Whole-number
        // scale only, so the pixel art stays square.
        val k = (h * 0.085f / 32f).roundToInt().coerceAtLeast(1)
        val size = 32 * k
        drawLantern(g, (w * 0.06f).toInt(), h - size - 24, size, now, 0)
        drawLantern(g, w - (w * 0.06f).toInt() - size, h - size - 24, size, now, 1)
    }

    private fun christmasBackdrop(g: GuiGraphics, w: Int, h: Int, now: Long, t: Float) {
        // Cold blue in the top half, where the snow falls, and the warmth of the lights
        // along the very top. The snowy night itself is the background art.
        g.fillGradient(0, 0, w, (h * 0.45f).toInt(), 0x3A0E1A33, 0x00000000)

        ensureTextures()

        // A cool glow behind the RIVER title, like a lamp through falling snow.
        glowTex?.let { tex ->
            val titleW = (w * 0.26f).roundToInt().coerceIn(150, 260)
            val titleH = titleW * 551 / 2048
            val gw = (titleW * 1.8f).roundToInt()
            val gh = (titleH * 3.4f).roundToInt()
            val gy = (h * 0.11f).roundToInt() + titleH / 2 - gh / 2
            val pulse = (0.4f + 0.06f * sin(t * 0.7f)) * 255f
            g.riverBlit(tex, w / 2 - gw / 2, gy, 0f, 0f, gw, gh, 128, 128, 128, 128, (pulse.roundToInt() shl 24) or 0xBFD8FF)
        }

        // Snow on the ground: the same tiling trick as the mist, drifting much more slowly.
        driftTex?.let { tex ->
            val bandH = (h * 0.16f).roundToInt().coerceAtLeast(12)
            drawStrip(g, tex, w, h - bandH, bandH, MIST_W, MIST_H, t * w * 0.004f, 0xD2FFFFFF.toInt())
        }

        // String lights along the top edge, tiled, with the bulbs breathing in and out.
        lightsTex?.let { tex ->
            val stripH = (h * 0.13f).roundToInt().coerceAtLeast(16)
            val glow = (0.78f + 0.22f * sin(t * 0.9f))
            val a = (255 * glow).roundToInt().coerceIn(0, 255)
            drawStrip(g, tex, w, -(stripH / 6), stripH, LIGHTS_W, LIGHTS_H, 0f, (a shl 24) or 0xFFFFFF)
        }

        // Garland in both top corners, over the ends of the light string.
        val garland = (h * 0.34f).roundToInt().coerceAtLeast(56)
        garlandLeftTex?.let { g.riverBlit(it, 0, 0, 0f, 0f, garland, garland, 256, 256, 256, 256, 0xE6FFFFFF.toInt()) }
        garlandRightTex?.let { g.riverBlit(it, w - garland, 0, 0f, 0f, garland, garland, 256, 256, 256, 256, 0xE6FFFFFF.toInt()) }

        // A decorated spruce on the left and a candy cane on the right, above the corner
        // labels. Whole-number scale only, so the pixel art stays square.
        val k = (h * 0.095f / 32f).roundToInt().coerceAtLeast(1)
        val size = 32 * k
        treeTex?.let { g.riverBlit(it, (w * 0.055f).toInt(), h - size - 24, 0f, 0f, size, size, 32, 32, 32, 32) }
        candyTex?.let { g.riverBlit(it, w - (w * 0.055f).toInt() - size, h - size - 24, 0f, 0f, size, size, 32, 32, 32, 32) }

        drawSnowfall(g, w, h, t)
    }

    /*
      Falling snow. Drawn as small squares rather than from the sprite sheet: a flake has to
      be two or three pixels across to sit right behind the menu, and scaling a 16 px sprite
      that far down smears it. Squares stay crisp at any GUI scale.

      Every flake is worked out from its index, so there is no state and no allocation per
      frame, and the same screen looks the same on every machine.
    */
    private const val SNOW_COUNT = 90

    /** A stable 0..1 from a flake index and a channel, so each flake keeps its own look. */
    private fun rand(i: Int, salt: Int): Float {
        var x = i * 374761393 + salt * 668265263
        x = (x xor (x shr 13)) * 1274126177
        return ((x xor (x shr 16)) and 0x7FFFFFFF) / 2147483647f
    }

    private fun drawSnowfall(g: GuiGraphics, w: Int, h: Int, t: Float) {
        for (i in 0 until SNOW_COUNT) {
            // Depth: the near flakes are bigger, brighter and fall faster.
            val depth = rand(i, 1)
            val px = (1 + (depth * 2.6f).toInt()).coerceAtMost(3)
            val fall = h * (0.035f + 0.075f * depth)
            val span = h + 40f
            val y = ((t * fall + rand(i, 2) * span) % span) - 20f
            // Sideways drift, each flake on its own slow wave, so nothing falls dead straight.
            val sway = sin(t * (0.35f + 0.5f * rand(i, 3)) + rand(i, 4) * 6.283f) * w * 0.012f
            val x = (rand(i, 5) * w + sway).toInt()
            val a = (90 + 130 * depth).roundToInt().coerceIn(0, 255)
            g.fill(x, y.toInt(), x + px, y.toInt() + px, (a shl 24) or 0xF2F8FF)
        }
    }

    /** One tiling strip of a sprite across the screen, offset by [shift] pixels. */
    private fun drawStrip(
        g: GuiGraphics, tex: McId, w: Int, y: Int, layerH: Int,
        texW: Int, texH: Int, shift: Float, tint: Int
    ) {
        val tileW = (layerH * texW.toFloat() / texH).roundToInt().coerceAtLeast(1)
        val offset = (shift % tileW).toInt()
        var x = -offset
        while (x < w) {
            g.riverBlit(tex, x, y, 0f, 0f, tileW, layerH, texW, texH, texW, texH, tint)
            x += tileW
        }
    }

    /** A filled circle built from [step]-sized squares, so it stays pixelated at any scale. */
    private fun disc(g: GuiGraphics, cx: Int, cy: Int, r: Int, color: Int, step: Int) {
        if (r <= 0) return
        var y = -r
        while (y <= r) {
            val half = sqrt((r * r - y * y).toDouble()).toInt() / step * step
            if (half > 0) g.fill(cx - half, cy + y, cx + half, cy + y + step, color)
            y += step
        }
    }

    private fun drawLantern(g: GuiGraphics, x: Int, y: Int, size: Int, now: Long, seed: Int) {
        // Flicker: two waves out of step, so the candle never looks like a loop.
        val flicker = (0.78f + 0.14f * sin((now / 170.0 + seed * 3).toFloat()) + 0.08f * sin((now / 53.0 + seed).toFloat()))
            .coerceIn(0f, 1f)
        val cx = x + size / 2
        val cy = y + size * 21 / 32
        glowTex?.let { tex ->
            val gs = (size * 3.2f).roundToInt()
            val a = (flicker * 200f).roundToInt().coerceIn(0, 255)
            g.riverBlit(tex, cx - gs / 2, cy - gs / 2, 0f, 0f, gs, gs, 128, 128, 128, 128, (a shl 24) or 0xFF7A1E)
        }
        pumpkinTex?.let { g.riverBlit(it, x, y, 0f, 0f, size, size, 32, 32, 32, 32) }
        pumpkinLightTex?.let {
            val a = (flicker * 255f).roundToInt().coerceIn(0, 255)
            g.riverBlit(it, x, y, 0f, 0f, size, size, 32, 32, 32, 32, (a shl 24) or 0xFFFFFF)
        }
    }

    /** A faint web, or a sprig of garland, in the top right corner of a panel. */
    fun drawPanelWeb(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int) {
        ensureTextures()
        val size = (h * 0.16f).roundToInt().coerceIn(40, 96)
        val tex = if (christmas()) garlandRightTex else webRightTex
        val tint = if (christmas()) 0x66FFFFFF else 0x40FFFFFF
        tex?.let { g.riverBlit(it, x + w - size - 1, y + 1, 0f, 0f, size, size, 256, 256, 256, 256, tint) }
    }

    /** Decoration in both top corners of a full screen, for screens with no panel of their own. */
    fun drawScreenDecor(g: GuiGraphics, w: Int, h: Int) {
        if (!decorated()) return
        ensureTextures()
        val size = (h * 0.22f).roundToInt().coerceAtLeast(48)
        val left = if (christmas()) garlandLeftTex else webLeftTex
        val right = if (christmas()) garlandRightTex else webRightTex
        val tint = if (christmas()) 0x8CFFFFFF.toInt() else 0x70FFFFFF
        left?.let { g.riverBlit(it, 0, 0, 0f, 0f, size, size, 256, 256, 256, 256, tint) }
        right?.let { g.riverBlit(it, w - size, 0, 0f, 0f, size, size, 256, 256, 256, 256, tint) }
    }

    /** The season's small icon for UI labels: a pumpkin, or a candy cane at Christmas. */
    fun drawSeasonIcon(g: GuiGraphics, x: Int, y: Int, size: Int) {
        ensureTextures()
        if (christmas()) {
            candyTex?.let { g.riverBlit(it, x, y, 0f, 0f, size, size, 32, 32, 32, 32) }
            return
        }
        pumpkinTex?.let { g.riverBlit(it, x, y, 0f, 0f, size, size, 32, 32, 32, 32) }
        pumpkinLightTex?.let { g.riverBlit(it, x, y, 0f, 0f, size, size, 32, 32, 32, 32) }
    }

    /** Short lines for the title splash while a season is on. No em dashes, like the others. */
    fun splashes(): List<String> = when (seasonId()) {
        "halloween" -> listOf(
            "Boo!",
            "Spooky season!",
            "Trick or treat!",
            "Beware of creepers!",
            "Stay spooky!",
            "Pumpkins everywhere!",
            "Watch your totems!",
            "Something is in the water!",
            "Happy Halloween!",
            "Bats included!",
            "Carve a pumpkin!"
        )
        "christmas" -> listOf(
            "Let it snow!",
            "Merry Christmas!",
            "Snow included!",
            "Mind the ice!",
            "Warm drinks only!",
            "The river froze over!",
            "Candy canes everywhere!",
            "Happy holidays!",
            "Build a snow golem!",
            "Powder snow is a trap!",
            "Sleigh bells!",
            "Cosy season!"
        )
        else -> emptyList()
    }
}

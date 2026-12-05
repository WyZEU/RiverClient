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
 * o'lanterns flickering in the corners. Christmas: snow coming down and string lights across the top, a bank of snow along the bottom and a tree and a candy cane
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
        val now = dev.wyz.clientcore.dev.DevClock.millis()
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
        // The background picture carries the colour; this only keeps the top calm enough
        // for the title and the lights to read over the fireworks.
        g.fillGradient(0, 0, w, (h * 0.3f).toInt(), 0x330A1226, 0x00000000)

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

        // String lights along the top edge, each bulb glowing on its own slow beat.
        lightsTex?.let { tex ->
            val stripH = (h * 0.13f).roundToInt().coerceAtLeast(16)
            drawLights(g, tex, w, -(stripH / 6), stripH, t)
        }

        // No tree, candy cane or snow bank here: the background picture is already a whole
        // village with its characters in the bottom half, and they would sit on top of it.

        drawSnowfall(g, w, h, t, count = 150)
    }

    // Where the four bulbs hang in one tile of lights.png (256 x 80): x, y and their colour.
    private val BULBS = intArrayOf(32, 32, 0xFFD27A, 96, 46, 0x7BD88C, 160, 46, 0xFF6B6B, 224, 32, 0x9CCBF5)

    /**
     * The string of lights, tiled across [w]. Each bulb has a soft glow of its own colour behind
     * it that swells and fades on its own beat, so the string twinkles instead of the whole
     * strip dimming at once.
     */
    private fun drawLights(g: GuiGraphics, tex: McId, w: Int, y: Int, stripH: Int, t: Float) {
        val tileW = (stripH * LIGHTS_W.toFloat() / LIGHTS_H).roundToInt().coerceAtLeast(1)
        val glowSize = (stripH * 1.15f).roundToInt().coerceAtLeast(8)
        var x = 0
        var tile = 0
        while (x < w) {
            glowTex?.let { glow ->
                for (b in 0 until 4) {
                    val n = tile * 4 + b
                    val bx = x + BULBS[b * 3] * tileW / LIGHTS_W
                    val by = y + (BULBS[b * 3 + 1] + 4) * stripH / LIGHTS_H
                    val level = 0.5f + 0.5f * sin(t * (0.5f + 0.8f * rand(n, 22)) + rand(n, 21) * 6.283f)
                    val ga = (50 + 205 * level).roundToInt().coerceIn(0, 255)
                    g.riverBlit(glow, bx - glowSize / 2, by - glowSize / 2, 0f, 0f, glowSize, glowSize, 128, 128, 128, 128, (ga shl 24) or BULBS[b * 3 + 2])
                }
            }
            g.riverBlit(tex, x, y, 0f, 0f, tileW, stripH, LIGHTS_W, LIGHTS_H, LIGHTS_W, LIGHTS_H, 0xFFFFFFFF.toInt())
            x += tileW
            tile++
        }
    }

    /**
     * Snow lying on the top edge of a button or a panel at Christmas: a white ridge in uneven
     * lumps, a pale blue underside where it sits on the edge, and a drip or two hanging over.
     * Worked out from [seed], so each button keeps its own shape from frame to frame.
     *
     * Its pixels are about three screen pixels whatever the GUI scale (River's own screens
     * run at a smaller one than the title screen), so it is the same chunky pixel snow
     * everywhere, and the lumps rise and fall a step at a time so the ridge reads as snow
     * rather than as a broken line.
     */
    fun drawSnowCap(g: GuiGraphics, x: Int, y: Int, w: Int, seed: Int, alpha: Float = 1f, big: Boolean = false, radius: Int = 5) {
        if (!christmas() || w < 16 || alpha <= 0.02f) return
        val window = net.minecraft.client.Minecraft.getInstance().window
        val scale = window.width.toFloat() / window.guiScaledWidth.coerceAtLeast(1)
        val u = (3f / scale).roundToInt().coerceAtLeast(1)
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        val body = (a shl 24) or 0xF4F8FF
        val under = (a shl 24) or 0xC3D2E8
        val maxUp = if (big) 3 else 2
        // Kept off the rounded corners, where a straight ridge would float off the edge.
        val x0 = x + radius
        val x1 = x + w - radius
        var cx = x0
        var up = 1
        var i = 0
        while (cx < x1) {
            val segW = ((if (big) 5 else 4) + (rand(seed + i * 7, 11) * if (big) 9f else 6f).toInt()) * u
            val segEnd = (cx + segW).coerceAtMost(x1)
            // One step up or down at most from the lump before, and down to the edge at the ends.
            val step = (rand(seed + i * 7, 12) * 3f).toInt() - 1
            up = if (cx == x0 || segEnd >= x1) 1 else (up + step).coerceIn(1, maxUp)
            g.fill(cx, y - up * u, segEnd, y + 1, body)
            g.fill(cx, y + 1, segEnd, y + 1 + u, under)
            cx = segEnd
            i++
        }
        // A few drips over a panel's edge. None on buttons, where they ran into the label.
        if (!big) return
        val drips = 3 + (rand(seed, 13) * 3f).toInt()
        for (d in 0 until drips) {
            val span = (x1 - x0 - 8 * u).coerceAtLeast(1)
            val dx = x0 + 4 * u + (rand(seed + d * 13, 15) * span).toInt() / u * u
            val len = (1 + (rand(seed + d * 13, 16) * 2f).toInt()) * u
            g.fill(dx, y + 1 + u, dx + 2 * u, y + 1 + u + len, body)
            g.fill(dx, y + 1 + u + len, dx + 2 * u, y + 1 + 2 * u + len, under)
        }
    }

    /**
     * The pause menu's share of the season, drawn under its buttons: at Christmas the string
     * of lights and a lighter snowfall than the title screen's, so the world behind still
     * reads. Nothing in other seasons, which keep the pause menu as it is.
     */
    fun drawPauseFx(g: GuiGraphics, w: Int, h: Int) {
        if (!christmas()) return
        ensureTextures()
        val t = (dev.wyz.clientcore.dev.DevClock.millis() % 3_600_000L) / 1000f
        lightsTex?.let { tex ->
            val stripH = (h * 0.11f).roundToInt().coerceAtLeast(14)
            drawLights(g, tex, w, -(stripH / 6), stripH, t)
        }
        drawSnowfall(g, w, h, t, count = 70)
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

    private fun drawSnowfall(g: GuiGraphics, w: Int, h: Int, t: Float, count: Int = SNOW_COUNT) {
        // A slow breeze over the whole fall: everything leans one way for half a minute, then
        // the other, the near flakes more than the far ones.
        val breeze = sin(t * 0.1f) * w * 0.035f
        for (i in 0 until count) {
            // Three depths: far specks, middle flakes, and a few near ones drawn as little
            // crosses so they read as snowflakes rather than dust.
            val depth = rand(i, 1)
            val fall = h * (0.03f + 0.07f * depth)
            val span = h + 40f
            val y = (((t * fall + rand(i, 2) * span) % span) - 20f).toInt()
            // Sideways drift, each flake on its own slow wave, so nothing falls dead straight.
            val sway = sin(t * (0.35f + 0.5f * rand(i, 3)) + rand(i, 4) * 6.283f) * w * 0.012f
            val x = (rand(i, 5) * w + sway + breeze * depth).toInt()
            when {
                depth > 0.86f -> {
                    val a = 230
                    g.fill(x - 1, y, x + 2, y + 1, (a shl 24) or 0xF2F8FF)
                    g.fill(x, y - 1, x + 1, y, (a shl 24) or 0xF2F8FF)
                    g.fill(x, y + 1, x + 1, y + 2, (a shl 24) or 0xF2F8FF)
                }
                depth > 0.45f -> g.fill(x, y, x + 2, y + 2, (((120 + 90 * depth).roundToInt()) shl 24) or 0xF2F8FF)
                else -> g.fill(x, y, x + 1, y + 1, (((80 + 120 * depth).roundToInt()) shl 24) or 0xF2F8FF)
            }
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

    /** A faint web in the top right corner of a panel (Halloween only). */
    fun drawPanelWeb(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int) {
        if (!halloween()) return
        ensureTextures()
        val size = (h * 0.16f).roundToInt().coerceIn(40, 96)
        webRightTex?.let { g.riverBlit(it, x + w - size - 1, y + 1, 0f, 0f, size, size, 256, 256, 256, 256, 0x40FFFFFF) }
    }

    /** Cobwebs in both top corners of a full screen, for screens with no panel of their own (Halloween only). */
    fun drawScreenDecor(g: GuiGraphics, w: Int, h: Int) {
        if (!halloween()) return
        ensureTextures()
        val size = (h * 0.22f).roundToInt().coerceAtLeast(48)
        webLeftTex?.let { g.riverBlit(it, 0, 0, 0f, 0f, size, size, 256, 256, 256, 256, 0x70FFFFFF) }
        webRightTex?.let { g.riverBlit(it, w - size, 0, 0f, 0f, size, size, 256, 256, 256, 256, 0x70FFFFFF) }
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

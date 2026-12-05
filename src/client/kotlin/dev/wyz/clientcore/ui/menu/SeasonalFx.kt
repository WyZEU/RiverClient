package dev.wyz.clientcore.ui.menu

import dev.wyz.clientcore.compat.McId
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import dev.wyz.clientcore.compat.riverBlit
import dev.wyz.clientcore.ui.Seasons
import kotlin.math.abs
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
     * Snow lying on the top edge of a button or a panel at Christmas. On a button it is live
     * (see drawPile). On a panel ([big]) it is a fixed white ridge in uneven lumps, a pale blue
     * underside where it sits on the edge, and a drip or two hanging over, worked out from
     * [seed] so it keeps its shape from frame to frame.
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
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        // Buttons get live snow: it settles from the snowfall and the cursor knocks it off.
        if (!big) {
            drawPile(g, x, y, w, seed, a, radius)
            return
        }
        val u = (3f / scale).roundToInt().coerceAtLeast(1)
        val body = (a shl 24) or 0xF4F8FF
        val under = (a shl 24) or 0xC3D2E8
        val maxUp = 3
        // Kept off the rounded corners, where a straight ridge would float off the edge.
        val x0 = x + radius
        val x1 = x + w - radius
        var cx = x0
        var up = 1
        var i = 0
        while (cx < x1) {
            val segW = (5 + (rand(seed + i * 7, 11) * 9f).toInt()) * u
            val segEnd = (cx + segW).coerceAtMost(x1)
            // One step up or down at most from the lump before, and down to the edge at the ends.
            val step = (rand(seed + i * 7, 12) * 3f).toInt() - 1
            up = if (cx == x0 || segEnd >= x1) 1 else (up + step).coerceIn(1, maxUp)
            g.fill(cx, y - up * u, segEnd, y + 1, body)
            g.fill(cx, y + 1, segEnd, y + 1 + u, under)
            cx = segEnd
            i++
        }
        // A few drips over the panel's edge.
        val drips = 3 + (rand(seed, 13) * 3f).toInt()
        for (d in 0 until drips) {
            val span = (x1 - x0 - 8 * u).coerceAtLeast(1)
            val dx = x0 + 4 * u + (rand(seed + d * 13, 15) * span).toInt() / u * u
            val len = (1 + (rand(seed + d * 13, 16) * 2f).toInt()) * u
            g.fill(dx, y + 1 + u, dx + 2 * u, y + 1 + u + len, body)
            g.fill(dx, y + 1 + u + len, dx + 2 * u, y + 1 + 2 * u + len, under)
        }
    }

    /*
      Live snow on the buttons.

      Worked on the real screen's pixels, not the GUI's: a button keeps one column of snow per
      screen pixel (two on a 4K screen), so the snow has fine detail at any GUI scale. Flakes
      from the snowfall that reach a button's top settle into it (drawSnowfall), rolling down to
      a lower neighbour so the surface keeps a natural slope, and never above a few GUI pixels,
      lower towards the rounded ends. The cursor over the snow pushes it off: what it clears
      breaks into loose chunks that hop away from the cursor and fall off the screen, drawn on
      top of everything by drawLooseSnow. Fine snow tops a bare patch back up to the level the
      button started with, drifting in from the sides; only real flakes add more than that.

      Kept cheap: the surface is drawn as runs of equal height, a few fills each; the snow keeps
      to gentle drifts so the runs stay long; nothing allocates per frame.

      Piles live for the whole game, so snow you leave alone is still there next time.
    */

    /** Set by screens that draw their buttons scaled (the pause menu), so the snow lines up. */
    @JvmField var pileScale = 1f

    private class Pile(val cols: Int, val seed: Int, val cap: Int, val dome: Boolean) {
        val h = IntArray(cols)
        val rest: Int
        // In window pixels: the left end, the button's top edge, the size of one snow pixel,
        // the button border it covers, and window pixels per screen GUI pixel.
        var x0 = 0
        var y = 0
        var px = 1
        var edge = 1
        var gs = 1f
        var seenAt = 0L
        var fine = 0f

        /** Rounded off at the ends: a slope on a long button, a dome on a small square one. */
        fun capAt(c: Int): Int {
            if (dome) {
                val d = (c + 0.5f - cols / 2f) / (cols / 2f)
                return (cap * sqrt((1f - d * d).coerceAtLeast(0f))).roundToInt().coerceAtLeast(1)
            }
            return minOf(cap, 1 + minOf(c, cols - 1 - c))
        }

        init {
            if (dome) {
                for (c in 0 until cols) h[c] = (capAt(c) * 2 / 3).coerceAtLeast(1)
            } else {
                // Gentle drifts: a new resting height every so often, climbed a pixel per column
                // and left more slowly, as wind leaves it. Room is left on top for real flakes.
                var cur = 1
                var target = cap / 2
                var next = 0
                var i = 0
                for (c in 0 until cols) {
                    if (c >= next) {
                        target = (cap * (0.3f + 0.35f * rand(seed + i * 7, 12))).roundToInt().coerceAtLeast(1)
                        next = c + 12 + (rand(seed + i * 7, 11) * 36f).toInt()
                        i++
                    }
                    if (cur < target) cur++ else if (cur > target && c % 2 == 0) cur--
                    h[c] = minOf(cur, capAt(c))
                }
            }
            rest = h.sum()
        }
    }

    private val piles = HashMap<Long, Pile>()

    // Loose chunks knocked off, in window pixels: x, y, vx, vy, width, height.
    private const val MAX_LOOSE = 900
    private val loose = FloatArray(MAX_LOOSE * 6)
    private var looseCount = 0
    private var looseAt = 0L
    private var chunkSalt = 0

    // The cursor in screen space, and how fast it is moving sideways.
    private var cursorX = -10_000f
    private var cursorY = -10_000f
    private var cursorVX = 0f
    private var cursorAt = 0L
    private var sweepFrom = 0L

    /**
     * Where the cursor is this frame, in the screen's own GUI coordinates. Called by the screens
     * with snow before they draw their buttons.
     */
    fun mouse(x: Int, y: Int) {
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        var mx = x.toFloat()
        var my = y.toFloat()
        // Devshots only: a scripted sweep "x0,x1,y,fromSec,toSec" (x and y as fractions of the
        // screen) so a capture can show the cursor clearing snow. Off screen outside the sweep.
        System.getProperty("river.devshot.snowsweep")?.split(',')?.mapNotNull { it.trim().toFloatOrNull() }
            ?.takeIf { it.size == 5 }?.let { s ->
                // Timed from the start of a recording (-Driver.devshot.record), the only time
                // the clock is stepped; until then the cursor stays off screen.
                if (dev.wyz.clientcore.dev.DevClock.fixedMs == 0L) sweepFrom = 0L
                else if (sweepFrom == 0L) sweepFrom = now
                val win = net.minecraft.client.Minecraft.getInstance().window
                val since = if (sweepFrom == 0L) -1f else (now - sweepFrom) / 1000f - s[3]
                val k = if (since < 0f) -1f else since / (s[4] - s[3])
                if (k in 0f..1f) {
                    mx = (s[0] + (s[1] - s[0]) * k) * win.guiScaledWidth
                    my = s[2] * win.guiScaledHeight
                } else { mx = -10_000f; my = -10_000f }
            }
        val dt = (now - cursorAt) / 1000f
        cursorVX = if (dt in 0.001f..0.25f && cursorX > -9_000f && mx > -9_000f)
            cursorVX * 0.5f + (mx - cursorX) / dt * 0.5f else 0f
        cursorX = mx
        cursorY = my
        cursorAt = now
    }

    /** Draws in window pixels from here on, whatever scale the screen draws at. */
    private fun pushScaled(g: GuiGraphics, k: Float) {
//? if >=1.21.6 {
        g.pose().pushMatrix()
        g.pose().scale(k, k)
//?} else {
/*        g.pose().pushPose()
        g.pose().scale(k, k, 1f)
*///?}
    }

    private fun popScaled(g: GuiGraphics) {
//? if >=1.21.6 {
        g.pose().popMatrix()
//?} else {
/*        g.pose().popPose()
*///?}
    }

    private fun drawPile(g: GuiGraphics, x: Int, y: Int, w: Int, seed: Int, a: Int, buttonRadius: Int) {
        val window = net.minecraft.client.Minecraft.getInstance().window
        val gs = window.width.toFloat() / window.guiScaledWidth.coerceAtLeast(1)
        // Window pixels per GUI pixel of this button, and the size of one snow pixel: a single
        // screen pixel, two on a 4K screen.
        val f = gs * pileScale
        val px = (window.height / 1440f).roundToInt().coerceAtLeast(1)
        // A small square button gets a cushion over nearly its whole top, rounded like a dome,
        // rather than a short flat strip between its corners, which read as a lid.
        val small = w < 40
        val radius = if (small) 1 else buttonRadius
        val wx0 = ((x + radius) * f).roundToInt()
        val wx1 = ((x + w - radius) * f).roundToInt()
        val cols = (wx1 - wx0) / px
        if (cols < 6) return
        val cap = ((if (small) 4.5f else 6.5f) * f / px).roundToInt().coerceAtLeast(3)
        val key = seed.toLong() * 1_000_003L + cols * 131L + cap * 7L + px
        val p = piles.getOrPut(key) {
            if (piles.size > 96) piles.clear()
            Pile(cols, seed, cap, small)
        }
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        val dt = ((now - p.seenAt) / 1000f).coerceIn(0f, 0.25f)
        p.x0 = wx0 + ((wx1 - wx0) - cols * px) / 2
        p.y = (y * f).roundToInt()
        p.px = px
        p.edge = f.roundToInt().coerceAtLeast(1)
        p.gs = gs
        p.seenAt = now

        // Fine snow, a few dozen pixels a second, never past where it started. It drifts in from
        // the sides of a bare patch, the most sheltered spot, so a gap closes up smoothly instead
        // of filling with lone specks.
        p.fine += dt * 24f
        var fineSteps = 0
        while (p.fine >= 1f && fineSteps < 8) {
            p.fine -= 1f
            fineSteps++
            if (p.h.sum() >= p.rest) { p.fine = 0f; break }
            var best = -1
            var bestScore = Int.MIN_VALUE
            val jitter = (now / 7L).toInt() + fineSteps * 101
            for (c in 0 until cols) {
                if (p.h[c] >= p.capAt(c)) continue
                val nb = maxOf(if (c > 0) p.h[c - 1] else 0, if (c < cols - 1) p.h[c + 1] else 0)
                val score = (nb - p.h[c]) * 8 - p.h[c] * 2 + (rand(jitter + c, 44) * 3f).toInt()
                if (score > bestScore) { bestScore = score; best = c }
            }
            if (best >= 0) p.h[best]++
        }

        knock(p, f)

        pushScaled(g, 1f / f)
        // Runs of equal height. Each has a one-pixel top, white where the snow faces up and to
        // the left and a touch greyer where it falls away to the right, over a body that cools
        // from white to pale blue with depth. A pale blue lip hangs over the button's edge under
        // every stretch of real snow; a lone flake just sits there.
        val lit = (a shl 24) or 0xFFFFFF
        val shaded = (a shl 24) or 0xDCE6F4
        val deep = 0xD0DDF0
        val under = ((a * 0.92f).roundToInt() shl 24) or 0xA8BDDB
        val bottom = p.y + p.edge
        val lip = (p.edge * 0.75f).roundToInt().coerceAtLeast(px)
        var spanFrom = -1
        var c = 0
        while (c < cols) {
            val n = p.h[c]
            var e = c + 1
            while (e < cols && p.h[e] == n) e++
            val rx0 = p.x0 + c * px
            val rx1 = p.x0 + e * px
            if (n > 0) {
                if (spanFrom < 0) spanFrom = c
                val ty = p.y - n * px
                val prev = if (c > 0) p.h[c - 1] else 0
                g.fill(rx0, ty, rx1, ty + px, if (prev > n) shaded else lit)
                val topTint = mixRgb(deep, 0xF1F6FD, n.toFloat() / p.cap)
                g.fillGradient(rx0, ty + px, rx1, bottom, (a shl 24) or topTint, (a shl 24) or deep)
            }
            if ((n == 0 || e >= cols) && spanFrom >= 0) {
                val end = if (n == 0) c else e
                if (end - spanFrom > 3) g.fill(p.x0 + spanFrom * px, bottom, p.x0 + end * px, bottom + lip, under)
                spanFrom = -1
            }
            c = e
        }

        // A glint now and then on top of the snow, as light catches a crystal.
        val t = (now % 3_600_000L) / 1000f
        for (k in 0 until cols) {
            if (p.h[k] < 2 || rand(p.seed + k, 31) > 0.015f) continue
            val glint = sin(t * (1.2f + 2f * rand(p.seed + k, 32)) + rand(p.seed + k, 33) * 6.283f)
            if (glint < 0.9f) continue
            val gx = p.x0 + k * px
            val gy = p.y - p.h[k] * px
            val ga = (a * (glint - 0.9f) / 0.1f).roundToInt().coerceIn(0, 255)
            val ray = (ga shl 24) or 0xFFFFFF
            g.fill(gx, gy, gx + px, gy + px, (a shl 24) or 0xFFFFFF)
            g.fill(gx - px, gy, gx, gy + px, ray)
            g.fill(gx + px, gy, gx + 2 * px, gy + px, ray)
            g.fill(gx, gy - px, gx + px, gy, ray)
        }
        popScaled(g)
    }

    private fun mixRgb(c0: Int, c1: Int, k: Float): Int {
        val t = k.coerceIn(0f, 1f)
        fun ch(s: Int) = (((c0 shr s) and 0xFF) + (((c1 shr s) and 0xFF) - ((c0 shr s) and 0xFF)) * t).roundToInt() shl s
        return ch(16) or ch(8) or ch(0)
    }

    /** One pixel of snow settling at column [start], rolling to a lower neighbour first. */
    private fun place(p: Pile, start: Int, salt: Int) {
        var c = start.coerceIn(0, p.cols - 1)
        for (step in 0 until 48) {
            val here = p.h[c]
            val full = here >= p.capAt(c)
            val lh = if (c > 0 && p.h[c - 1] < p.capAt(c - 1)) p.h[c - 1] else Int.MAX_VALUE
            val rh = if (c < p.cols - 1 && p.h[c + 1] < p.capAt(c + 1)) p.h[c + 1] else Int.MAX_VALUE
            val lowest = minOf(lh, rh)
            if (lowest != Int.MAX_VALUE && (lowest < here || (full && lowest <= here))) {
                c = when {
                    lh == rh -> if (rand(salt + step, 43) < 0.5f) c - 1 else c + 1
                    lh < rh -> c - 1
                    else -> c + 1
                }
            } else {
                // A full pile takes no more: the flake just melts into it.
                if (!full) p.h[c]++
                return
            }
        }
    }

    /** The cursor over the snow pushes it off, broken into chunks thrown away from it. */
    private fun knock(p: Pile, f: Float) {
        if (cursorX < -9_000f) return
        val mx = cursorX * p.gs
        val my = cursorY * p.gs
        val px = p.px
        if (my < p.y - p.cap * px - 4f * f || my > p.y + 3f * f) return
        // A wider reach the faster the cursor sweeps, like a hand brushing it off.
        val reach = 7f * f + (abs(cursorVX) * p.gs * 0.02f).coerceAtMost(10f * f)
        if (mx < p.x0 - reach || mx > p.x0 + p.cols * px + reach) return
        var c = 0
        while (c < p.cols) {
            val cx = p.x0 + (c + 0.5f) * px
            if (p.h[c] == 0 || abs(cx - mx) > reach) { c++; continue }
            // A block of a few columns at a time, broken into lumps a few pixels high, so the
            // snow comes away as chunks of different sizes rather than as single pixels.
            val bw = 3 + (rand(chunkSalt, 53) * 4f).toInt()
            var top = 0
            var e = c
            while (e < minOf(c + bw, p.cols) && abs(p.x0 + (e + 0.5f) * px - mx) <= reach) {
                top = maxOf(top, p.h[e])
                p.h[e] = 0
                e++
            }
            val dir = if (cx >= mx) 1f else -1f
            var k = 0
            while (k < top) {
                val bh = minOf(3 + (rand(chunkSalt, 54) * 3f).toInt(), top - k)
                val i = chunkSalt++
                spawnLoose(
                    (p.x0 + c * px).toFloat(), (p.y - (k + bh) * px).toFloat(),
                    p.gs * (dir * (14f + 48f * rand(i, 51)) + (cursorVX * 0.35f).coerceIn(-160f, 160f)),
                    -p.gs * (18f + 46f * rand(i, 52)) - k * px * 4f,
                    ((e - c) * px).toFloat(), (bh * px).toFloat()
                )
                k += bh
            }
            c = e
        }
    }

    private fun spawnLoose(x: Float, y: Float, vx: Float, vy: Float, w: Float, h: Float) {
        if (looseCount >= MAX_LOOSE) return
        val o = looseCount * 6
        loose[o] = x; loose[o + 1] = y; loose[o + 2] = vx; loose[o + 3] = vy; loose[o + 4] = w; loose[o + 5] = h
        looseCount++
    }

    /**
     * The chunks knocked off the buttons, falling off the screen. Called once a frame at the
     * end of the screen's drawing, outside any scaling, so they fall in front of everything.
     */
    fun drawLooseSnow(g: GuiGraphics) {
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        val dt = ((now - looseAt) / 1000f).coerceIn(0f, 0.05f)
        looseAt = now
        if (looseCount == 0) return
        val window = net.minecraft.client.Minecraft.getInstance().window
        val gs = window.width.toFloat() / window.guiScaledWidth.coerceAtLeast(1)
        val bottom = window.height + 8f
        pushScaled(g, 1f / gs)
        var i = 0
        while (i < looseCount) {
            val o = i * 6
            loose[o + 3] += 520f * gs * dt
            loose[o + 2] *= 1f - 0.5f * dt
            loose[o] += loose[o + 2] * dt
            loose[o + 1] += loose[o + 3] * dt
            if (loose[o + 1] > bottom) {
                // Gone off the bottom: the last chunk takes its place.
                looseCount--
                System.arraycopy(loose, looseCount * 6, loose, o, 6)
                continue
            }
            val x = loose[o].roundToInt()
            val y = loose[o + 1].roundToInt()
            val w = loose[o + 4].roundToInt().coerceAtLeast(1)
            val h = loose[o + 5].roundToInt().coerceAtLeast(1)
            g.fill(x, y, x + w, y + h, 0xFFF4F8FF.toInt())
            // Shaded underneath, so a chunk reads as a lump of snow rather than a white dot.
            if (h >= 3) g.fill(x, y + h - 1, x + w, y + h, 0xFFC3D3EA.toInt())
            i++
        }
        popScaled(g)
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
        // The buttons drawn in the last moment, which the nearer flakes can land on.
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        val targets = piles.values.filter { now - it.seenAt in 0L..300L }
        for (i in 0 until count.coerceAtMost(MAX_FLAKES)) {
            // Three depths: far specks, middle flakes, and a few near ones drawn as little
            // crosses so they read as snowflakes rather than dust.
            val depth = rand(i, 1)
            val fall = h * (0.03f + 0.07f * depth)
            val span = h + 40f
            val travelled = t * fall + rand(i, 2) * span
            val cycle = (travelled / span).toInt()
            val y = ((travelled % span) - 20f).toInt()
            // Sideways drift, each flake on its own slow wave, so nothing falls dead straight.
            val sway = sin(t * (0.35f + 0.5f * rand(i, 3)) + rand(i, 4) * 6.283f) * w * 0.012f
            val x = (rand(i, 5) * w + sway + breeze * depth).toInt()
            // Settled on a button: gone until it comes round from the top again.
            if (landedCycle[i] == cycle) continue
            val before = flakeY[i]
            flakeY[i] = y.toFloat()
            if (depth > 0.45f && !before.isNaN() && before < y && settle(targets, i, cycle, x, before, y, if (depth > 0.86f) 3 else 2)) {
                landedCycle[i] = cycle
                continue
            }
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

    private const val MAX_FLAKES = 256
    private val landedCycle = IntArray(MAX_FLAKES) { Int.MIN_VALUE }
    private val flakeY = FloatArray(MAX_FLAKES) { Float.NaN }

    /**
     * Whether flake [i], which fell from [before] to [y] this frame at [x] (screen GUI pixels),
     * came down on the snow of a button. Not every flake that crosses a button lands on it: the
     * snow falls in depth, and some pass behind, so the lower buttons get snow too and not only
     * the top one.
     */
    private fun settle(targets: List<Pile>, i: Int, cycle: Int, x: Int, before: Float, y: Int, size: Int): Boolean {
        for (p in targets) {
            val wx = x * p.gs - p.x0
            if (wx < 0f || wx >= p.cols * p.px) continue
            val c = (wx / p.px).toInt()
            val surface = p.y - p.h[c] * p.px
            if (before * p.gs >= surface || y * p.gs < surface) continue
            if (rand(i * 31 + cycle * 7 + p.y, 41) > 0.6f) continue
            // As wide as the flake was, in snow pixels, and a little heaped in the middle.
            val wide = (size * p.gs / p.px).roundToInt().coerceIn(1, 12)
            for (k in 0 until wide) place(p, c - wide / 2 + k, i * 17 + cycle + k)
            if (wide >= 3) place(p, c, i * 19 + cycle)
            return true
        }
        return false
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

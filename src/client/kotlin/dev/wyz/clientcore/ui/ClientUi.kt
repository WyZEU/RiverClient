package dev.wyz.clientcore.ui

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.screens.Screen
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import dev.wyz.clientcore.compat.riverBlit

object ClientUi {
    private val animationValues = hashMapOf<String, Float>()
    private val cornerInsetCache = hashMapOf<Long, IntArray>()
    private var lastFrameNanos = System.nanoTime()

    // Surfaces are opaque and near-neutral, and they step in brightness rather than in
    // translucency: shell -> panel body -> card. The old palette leaned on alpha over the
    // world, so every surface took a different colour depending on what you were standing
    // in front of, and the whole menu sat at low contrast.
    //
    // With the Halloween theme the same ramp leans a touch toward violet, matching the
    // launcher's Halloween surfaces, so orange sits on night rather than on grey. Christmas
    // does the same toward pine green, so the candy red sits on it.
    private val halloweenUi: Boolean get() = RiverTheme.current.key == "halloween"
    private val christmasUi: Boolean get() = RiverTheme.current.key == "christmas"
    private val seasonUi: Boolean get() = halloweenUi || christmasUi

    /**
     * River's dark surface, nudged toward the season's own night. Text colours pass
     * [tint] = false: pulled toward pine green they turned dark and the menus went unreadable.
     */
    private fun seasonalDark(riverDark: Int, halloween: Int, tint: Boolean = true): Int = when {
        halloweenUi -> halloween
        christmasUi && tint -> mix(riverDark, 0xFF0A3423.toInt(), 0.8f)
        else -> riverDark
    }

    /**
     * True while a River menu is drawing. The interface themes apply only then: HUD modules use
     * these same colours over the world, where dark "light theme" text could not be read.
     */
    var menuFrame = false

    private val interfaceStyle: String get() = dev.wyz.clientcore.RiverRuntime.configOrNull()?.interfaceStyle ?: "river-dark"
    val minecraftUi: Boolean get() = menuFrame && interfaceStyle.startsWith("minecraft")
    val lightUi: Boolean get() = menuFrame && interfaceStyle.endsWith("light")

    /**
     * River's own screens draw without the game's text shadow on the light themes (a dark
     * shadow under dark text smears it) and with the smooth interface font, where a hard
     * 1px shadow reads as a blur. The Minecraft dark style keeps it, like the game.
     */
    @JvmStatic
    fun textShadow(shadow: Boolean): Boolean =
        shadow && !((lightUi || (menuFrame && !minecraftUi)) && Minecraft.getInstance().screen?.javaClass?.name?.startsWith("dev.wyz.clientcore.") == true)

    /** The surface for this frame: River's normal one unless a menu has picked another theme. */
    private fun surface(riverDark: Int, halloween: Int, riverLight: Int, minecraftDark: Int, minecraftLight: Int, tint: Boolean = true): Int = when {
        !menuFrame -> seasonalDark(riverDark, halloween, tint)
        interfaceStyle == "river-light" -> riverLight
        interfaceStyle == "minecraft-dark" -> minecraftDark
        interfaceStyle == "minecraft-light" -> minecraftLight
        else -> seasonalDark(riverDark, halloween, tint)
    }

    val BG: Int get() = surface(0xF00B0C10.toInt(), 0xF00D0B10.toInt(), 0xF2E9ECF2.toInt(), 0xF21A1A1A.toInt(), 0xF2C6C6C6.toInt())
    val PANEL: Int get() = surface(0xFF15171D.toInt(), 0xFF16131B.toInt(), 0xFFF3F5F9.toInt(), 0xFF262626.toInt(), 0xFFC6C6C6.toInt())
    val PANEL_SOFT: Int get() = surface(0xFF1B1E26.toInt(), 0xFF1D1923.toInt(), 0xFFE8EBF1.toInt(), 0xFF313131.toInt(), 0xFFB9B9B9.toInt())
    val PANEL_ALT: Int get() = surface(0xFF23262F.toInt(), 0xFF272230.toInt(), 0xFFDCE0E8.toInt(), 0xFF3C3C3C.toInt(), 0xFFA9A9A9.toInt())
    val BORDER: Int get() = surface(0xFF2F333D.toInt(), 0xFF342D3D.toInt(), 0xFFC3C8D2.toInt(), 0xFF555555.toInt(), 0xFF6F6F6F.toInt())
    // Near-white, not pure white. Pure #FFFFFF on a dark panel glares and is the
    // single fastest way to make a dark UI look like a first draft.
    val TEXT: Int get() = surface(0xFFF0F2F5.toInt(), 0xFFF0F2F5.toInt(), 0xFF1B1E26.toInt(), 0xFFF0F0F0.toInt(), 0xFF1E1E1E.toInt(), tint = false)
    val MUTED: Int get() = surface(0xFF9BA0AB.toInt(), 0xFF9BA0AB.toInt(), 0xFF565C69.toInt(), 0xFFB0B0B0.toInt(), 0xFF404040.toInt(), tint = false)
    val DIM: Int get() = surface(0xFF6E7481.toInt(), 0xFF6E7481.toInt(), 0xFF7C8290.toInt(), 0xFF808080.toInt(), 0xFF5A5A5A.toInt(), tint = false)
    const val POSITIVE = 0xFF72F1B8.toInt()
    const val DANGER = 0xFFFF8F9B.toInt()
    private const val DANGER_FILL = 0xFF3B1F26.toInt()
    const val WARNING = 0xFFFFD46B.toInt()

    /**
     * Corner radii. Square, like the game and like the launcher.
     *
     * These were 6/4/4, which put rounded, shadowed cards in front of a world made
     * entirely of hard-edged blocks - it read as a web dashboard floating in
     * Minecraft rather than part of the client. The launcher's own design system is
     * "sharp, flat, restrained" with radius 0, so the in-game UI was also the odd
     * one out inside River itself.
     *
     * Kept as named constants rather than removing the parameter: a future surface
     * that genuinely wants a soft corner can opt in without touching every call.
     */
    // Soft corners only where RiverShapes can draw them smoothly (1.21.11); stepped pixel
    // corners elsewhere looked worse than square ones.
    val RADIUS_PANEL: Int get() = if (RiverShapes.available && !minecraftUi) 8 else 0
    val RADIUS_CARD: Int get() = if (RiverShapes.available && !minecraftUi) 6 else 0
    val RADIUS_BUTTON: Int get() = if (RiverShapes.available && !minecraftUi) 5 else 0

    /** Hover/selection lift, composited over a surface instead of an accent wash. */
    val LIFT: Int get() = if (lightUi) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()

    // Accents follow the active theme (see RiverTheme).
    val ACCENT_A: Int get() = RiverTheme.current.accentA
    val ACCENT_B: Int get() = RiverTheme.current.accentB
    val ACCENT_SOFT: Int get() = alpha(ACCENT_A, 0.4f)
    val BORDER_STRONG: Int get() = alpha(ACCENT_B, 0.84f)

    /**
     * True once the screen being drawn has put a glass panel down this frame. Cards and
     * rows drawn on top then go translucent too, so they read as part of the glass instead
     * of as opaque blocks sitting on it.
     */
    var glassFrame = false
        private set

    fun beginFrame() {
        glassFrame = false
        menuFrame = true
        UiFont.applyToOpenScreen()
        // A parent screen drawn as a backdrop runs its own render, and with it this. The
        // frame's clock may only advance once, or every animation in front of it stalls.
        if (parentDepth > 0) return
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000_000.0f).coerceIn(0f, 0.1f)
        frameDelta = dt
        lastFrameNanos = now
    }

    private var frameDelta = 1f / 60f

    private var parentDepth = 0
    private val brokenParents = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Screen, Boolean>())

    /**
     * Draws [parent] - the screen a River screen was opened from - behind it: its own
     * background and then the screen itself, with the mouse kept off it. A River screen
     * then sits over the menu it came from (the title screen, the pause menu, the River
     * menu under Cosmetics) instead of replacing it, and see-through panels show it.
     *
     * Call it from renderBackground in place of the default. The parent's background is
     * the one background drawn this frame, so the world is still blurred only once, which
     * the game insists on. False when there is no parent or it could not be drawn, and the
     * caller draws its usual background.
     */
    fun drawParentScreen(g: GuiGraphics, parent: Screen?, width: Int, height: Int, partialTick: Float): Boolean {
        if (parent == null || parent in brokenParents) return false
//? if >=26.1 {
/*        return false
*///?} else {
        parentDepth++
        return try {
            // River screens run at their own GUI scale, so the parent is laid out again for
            // this one. It is laid out once more for its own scale when it is returned to.
            if (parent.width != width || parent.height != height) {
//? if >=1.21.11 {
                parent.init(width, height)
//?} else {
/*                return false
*///?}
            }
            parent.renderBackground(g, -1, -1, partialTick)
            parent.render(g, -1, -1, partialTick)
            true
        } catch (_: Throwable) {
            // A screen that cannot be drawn this way is not tried again.
            brokenParents.add(parent)
            false
        } finally {
            parentDepth--
        }
//?}
    }

    fun animate(key: String, target: Float, speed: Float = 10f): Float {
        if (menuFrame && dev.wyz.clientcore.RiverRuntime.configOrNull()?.uiAnimations == false) return target
        val current = animationValues[key] ?: target
        val alpha = (1f - exp((-speed * frameDelta).toDouble())).toFloat()
        val next = current + (target - current) * alpha
        animationValues[key] = next
        return next
    }

    fun hover(key: String, hovered: Boolean, speed: Float = 12f): Float =
        easeOutCubic(animate(key, if (hovered) 1f else 0f, speed))

    /**
     * HSV to a 0xRRGGBB int (no alpha). Lives here because two modules now walk a hue:
     * the biome colour in Coordinates, and the Block Outline rainbow.
     */
    fun hsvToRgb(h: Float, s: Float, v: Float): Int {
        val i = (h * 6f).toInt()
        val f = h * 6f - i
        val p = v * (1f - s)
        val q = v * (1f - f * s)
        val t = v * (1f - (1f - f) * s)
        val (r, g, b) = when (i % 6) {
            0 -> Triple(v, t, p)
            1 -> Triple(q, v, p)
            2 -> Triple(p, v, t)
            3 -> Triple(p, q, v)
            4 -> Triple(t, p, v)
            else -> Triple(v, p, q)
        }
        return ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
    }

    fun alpha(color: Int, multiplier: Float): Int {
        val a = (((color ushr 24) and 0xFF) * multiplier).roundToInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    /**
     * Composites [src] over opaque [dst] and returns an opaque colour. Used to step a
     * surface up in brightness (hover, selection, enabled) without stacking translucent
     * quads over the world, which is what made the old panels take on the colour of
     * whatever was behind them.
     */
    fun over(src: Int, dst: Int): Int {
        val sa = ((src ushr 24) and 0xFF) / 255f
        val r = lerp((dst ushr 16) and 0xFF, (src ushr 16) and 0xFF, sa)
        val g = lerp((dst ushr 8) and 0xFF, (src ushr 8) and 0xFF, sa)
        val b = lerp(dst and 0xFF, src and 0xFF, sa)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun mix(from: Int, to: Int, tRaw: Float): Int {
        val t = tRaw.coerceIn(0f, 1f)
        val a = lerp((from ushr 24) and 0xFF, (to ushr 24) and 0xFF, t)
        val r = lerp((from ushr 16) and 0xFF, (to ushr 16) and 0xFF, t)
        val g = lerp((from ushr 8) and 0xFF, (to ushr 8) and 0xFF, t)
        val b = lerp(from and 0xFF, to and 0xFF, t)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun drawBackdrop(g: GuiGraphics, width: Int, height: Int) {
        // Flat scrim, like vanilla's screen dim. The panel supplies the colour; the
        // backdrop only has to push the world back.
        g.fill(0, 0, width, height, when {
            halloweenUi -> 0xD00B0812.toInt()
            christmasUi -> 0xCC04120D.toInt()
            else -> 0xC8090A0D.toInt()
        })
        // Halloween: webs in the top corners, and a low violet-orange haze at the bottom.
        if (halloweenUi) {
            g.fillGradient(0, (height * 0.7f).toInt(), width, height, 0x00000000, 0x30B4500C)
            dev.wyz.clientcore.ui.menu.SeasonalFx.drawScreenDecor(g, width, height)
        }
        // Christmas: cold blue falling away from the top.
        if (christmasUi) g.fillGradient(0, 0, width, (height * 0.4f).toInt(), 0x2E0F3A2A, 0x00000000)
    }

    /**
     * The shell every River screen sits in: solid body, one crisp border, no wash.
     *
     * No drop shadow. Elevation comes from the border and the step in surface brightness,
     * the same way it does in the launcher. A soft shadow under a hard-edged panel was the
     * one thing still making these screens look like a web dashboard placed over the world.
     */
    /**
     * [seeThrough] is for a panel with another menu behind it: the blurred world would hide
     * that menu, so the panel is a see-through tint over it instead.
     */
    fun drawPanel(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, radius: Int = RADIUS_PANEL, seeThrough: Boolean = false, shadowSize: Float = 22f) {
        // A soft shadow lifts the glass off the world where the shape shader can draw one.
        if (RiverShapes.available) RiverShapes.shadow(g, x, y, w, h, radius, 0x8C000000.toInt(), shadowSize)
        if (!seeThrough && Glass.backdrop(g, x, y, w, h, radius)) {
            // The blurred world under a tint, as Glass.surface draws it. No light band along the
            // top: a straight highlight poked out past the rounded corners and read as a stray line.
            fillRounded(g, x, y, w, h, radius, alpha(PANEL_SOFT, 0.7f))
            glassFrame = true
        } else if (Glass.enabled()) {
            /*
              Glass is on but there is nothing to blur - the title screen - or another menu is
              behind. The panel stays partly see-through instead of turning solid, so what is
              behind it still shows. Turning the glass effect off is still how to get the
              solid look.
            */
            fillRounded(g, x, y, w, h, radius, alpha(PANEL_SOFT, 0.72f))
            glassFrame = true
        } else {
            fillRounded(g, x, y, w, h, radius, PANEL_SOFT)
        }
        // No outline round panels (0.2.8): surfaces are told apart by their fill alone.
        // A faint web in the corner of every large panel at Halloween (not the small cards).
        if (w >= 300 && h >= 170 && halloweenUi) dev.wyz.clientcore.ui.menu.SeasonalFx.drawPanelWeb(g, x, y, w, h)
        // And snow along the top edge of every large panel at Christmas.
        if (w >= 300 && h >= 170 && christmasUi && !lightUi) dev.wyz.clientcore.ui.menu.SeasonalFx.drawSnowCap(g, x, y, w, w * 31 + h, big = true, radius = max(radius, 6))
    }

    /** A card's fill, see-through when it sits on glass. */
    private fun onGlass(color: Int, glassAlpha: Float = 0.55f): Int = if (glassFrame) alpha(color, glassAlpha) else color

    fun drawSectionCard(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, hovered: Float = 0f, selected: Boolean = false) {
        val base = if (selected) over(alpha(ACCENT_A, 0.20f), PANEL_ALT) else PANEL_ALT
        val fill = onGlass(mix(base, over(alpha(LIFT, 0.06f), base), hovered))
        fillRounded(g, x, y, w, h, RADIUS_CARD, fill)
        // Only the selected card is outlined; the rest have no border.
        if (selected) drawRoundedBorder(g, x, y, w, h, RADIUS_CARD, alpha(ACCENT_B, 0.90f))
    }

    fun drawListRow(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, hovered: Float = 0f, selected: Boolean = false) {
        val base = if (selected) over(alpha(ACCENT_A, 0.20f), PANEL_ALT) else PANEL
        val fill = onGlass(mix(base, over(alpha(LIFT, 0.06f), base), hovered))
        fillRounded(g, x, y, w, h, RADIUS_CARD, fill)
        if (selected) drawRoundedBorder(g, x, y, w, h, RADIUS_CARD, alpha(ACCENT_B, 0.85f))
    }

    fun drawModuleCard(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, hovered: Float = 0f, selected: Boolean = false, enabled: Boolean = false) {
        // Enabled reads as a brighter card rather than a glow: Essential's tiles differ by
        // surface value, which survives being seen against a bright world.
        // Orange at 14% over a dark card turns to mud, so the warm accent gets half as much.
        // No glow and no light running round the border (2026-11-14): a page with five
        // modules on was five things moving. The switch says "on"; the card only steps up
        // a shade, and the open card gets a hairline.
        val base = if (enabled) over(alpha(ACCENT_A, if (seasonUi) 0.05f else 0.08f), PANEL_ALT) else PANEL_ALT
        val fill = onGlass(mix(base, over(alpha(LIFT, 0.06f), base), hovered))
        fillRounded(g, x, y, w, h, RADIUS_CARD, fill)
        if (selected) drawRoundedBorder(g, x, y, w, h, RADIUS_CARD, alpha(ACCENT_B, 0.80f))
    }

    fun drawButton(g: GuiGraphics, font: Font, x: Int, y: Int, w: Int, h: Int, label: String, hovered: Boolean, primary: Boolean = false) {
        val hoverAnim = hover("btn:$x:$y:$label", hovered)
        val base = if (primary) ACCENT_A else PANEL_ALT
        val fill = mix(base, over(alpha(LIFT, if (primary) 0.14f else 0.08f), base), hoverAnim)
        val border = if (primary) ACCENT_B else mix(BORDER, over(alpha(LIFT, 0.18f), BORDER), hoverAnim)
        fillRounded(g, x, y, w, h, RADIUS_BUTTON, fill)
        drawRoundedBorder(g, x, y, w, h, RADIUS_BUTTON, border)
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - font.lineHeight) / 2, TEXT, true)
    }

    fun drawFlatButton(
        g: GuiGraphics,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        label: String,
        hovered: Boolean,
        primary: Boolean = false,
        danger: Boolean = false
    ) {
        val hoverAnim = hover("flatbtn:$x:$y:$label", hovered)
        val base = when {
            danger -> DANGER_FILL
            primary -> ACCENT_A
            else -> PANEL_ALT
        }
        val fill = mix(base, over(alpha(LIFT, if (primary) 0.14f else 0.08f), base), hoverAnim)
        fillRounded(g, x, y, w, h, RADIUS_BUTTON, fill)
        // A destructive action says so before it is clicked, not after: red text on a
        // red-tinted surface, with an outline that only firms up under the cursor.
        if (danger) {
            drawRoundedBorder(g, x, y, w, h, RADIUS_BUTTON, alpha(DANGER, 0.45f + 0.5f * hoverAnim))
        }
        val labelColor = if (danger) DANGER else TEXT
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - font.lineHeight) / 2, labelColor, true)
    }

    // [id] must be a value that is STABLE for a given toggle across frames (e.g. a
    // module id), NOT its screen position. Keying the knob animation on x/y makes it
    // reset and re-slide every time the toggle scrolls to a new y, which reads as the
    // toggle "moving" while you scroll. Callers in scrolling lists must pass an id.
    fun drawToggle(g: GuiGraphics, x: Int, y: Int, on: Boolean, hovered: Boolean, id: String = "$x:$y") {
        drawTexturedToggle(g, "toggle:$id", x, y + 1, 36, 16, 13, on, hovered)
    }

    fun drawMinimalToggle(g: GuiGraphics, x: Int, y: Int, on: Boolean, hovered: Boolean, id: String = "$x:$y") {
        drawTexturedToggle(g, "mintoggle:$id", x, y, 34, 14, 11, on, hovered)
    }

    fun drawCompactToggle(g: GuiGraphics, x: Int, y: Int, on: Boolean, hovered: Boolean, id: String) {
        drawTexturedToggle(g, "compact:" + id, x, y, 26, 12, 9, on, hovered)
    }

    private fun drawTexturedToggle(g: GuiGraphics, key: String, x: Int, y: Int, trackW: Int, trackH: Int, knobSize: Int, on: Boolean, hovered: Boolean) {
        val anim = animate(key, if (on) 1f else 0f, 14f)
        val hoverAnim = hover("$key:hover", hovered)
        val track = RiverTextures.get("widgets/toggle_track")
        val knob = RiverTextures.get("widgets/toggle_knob")

        val idle = if (lightUi) mix(0xFFC3C8D2.toInt(), 0xFFAFB5C1.toInt(), hoverAnim) else mix(0xFF2B2F39.toInt(), 0xFF3A3F4B.toInt(), hoverAnim)
        val active = mix(ACCENT_A, over(alpha(LIFT, 0.12f), ACCENT_A), hoverAnim)
        val trackTint = mix(idle, active, anim)
        val pad = 2
        val knobX = x + pad + ((trackW - knobSize - pad * 2) * anim).roundToInt()
        val knobY = y + (trackH - knobSize) / 2

        if (RiverShapes.available) {
            // Smooth pill and round knob from the shape shader, with a soft accent glow when on.
            if (anim > 0.01f) RiverShapes.shadow(g, x, y, trackW, trackH, trackH / 2, alpha(ACCENT_A, 0.35f * anim), 6f)
            RiverShapes.fill(g, x, y, trackW, trackH, trackH / 2, trackTint)
            RiverShapes.outline(g, x, y, trackW, trackH, trackH / 2, alpha(LIFT, 0.08f))
            candyTrack(g, x, y, trackW, trackH, anim)
            val kx = x + pad + (trackW - knobSize - pad * 2) * anim
            RiverShapes.shadow(g, kx.roundToInt(), knobY, knobSize, knobSize, knobSize / 2, 0x66000000, 3f)
            RiverShapes.circle(g, kx, knobY.toFloat(), knobSize.toFloat(), 0xFFF5F7FB.toInt())
        } else if (track != null && knob != null) {
//? if >=1.21.6 {
            g.riverBlit(track, x, y, 0f, 0f, trackW, trackH, 136, 56, 136, 56, trackTint)
            candyTrack(g, x, y, trackW, trackH, anim)
            g.riverBlit(knob, knobX, knobY, 0f, 0f, knobSize, knobSize, 48, 48, 48, 48, 0xFFFFFFFF.toInt())
//?} else {
/*            g.riverBlit(track, x, y, 0f, 0f, trackW, trackH, 136, 56, 136, 56, trackTint)
            candyTrack(g, x, y, trackW, trackH, anim)
            g.riverBlit(knob, knobX, knobY, 0f, 0f, knobSize, knobSize, 48, 48, 48, 48, 0xFFFFFFFF.toInt())
*///?}
        } else {
            fillRounded(g, x, y, trackW, trackH, trackH / 2, trackTint)
            candyTrack(g, x, y, trackW, trackH, anim)
            fillRounded(g, knobX, knobY, knobSize, knobSize, knobSize / 2, 0xFFF5F7FB.toInt())
        }
    }

    /**
     * At Christmas a switch that is on is a candy cane: pale stripes over the whole red track,
     * rounded ends included, drawn before the knob so the knob sits on top.
     */
    private fun candyTrack(g: GuiGraphics, x: Int, y: Int, trackW: Int, trackH: Int, anim: Float) {
        if (christmasUi && anim > 0.01f) candyStripes(g, x, y, trackW, trackH, 0.34f * anim)
    }

    /** Diagonal pale stripes over a pill [w] x [h] at x, y, whole pixels, clipped to its rounded ends. */
    private fun candyStripes(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, strength: Float) {
        val color = alpha(0xFFFFFFFF.toInt(), strength)
        val period = 6
        val stripe = 3
        val r = h / 2f
        for (row in 0 until h) {
            // How far the rounded end cuts into this row.
            val dy = row + 0.5f - r
            val inset = Math.ceil((r - kotlin.math.sqrt(max(0f, r * r - dy * dy))).toDouble()).toInt()
            val x0 = x + inset
            val x1 = x + w - inset
            // Leaning like "/": each row starts its stripes one pixel further right.
            var sx = x0 - Math.floorMod(x0 + (h - row), period)
            while (sx < x1) {
                val a = max(sx, x0)
                val b = min(sx + stripe, x1)
                if (b > a) g.fill(a, y + row, b, y + row + 1, color)
                sx += period
            }
        }
    }

    fun drawSlider(g: GuiGraphics, x0: Int, x1: Int, y: Int, valueT: Float, hovered: Boolean) {
        val hoverAnim = hover("slider:$x0:$y:$x1", hovered)
        val trackH = 8
        fillRounded(g, x0, y, x1 - x0, trackH, if (RiverShapes.available) 4 else 3, if (lightUi) 0xFFC9CDD6.toInt() else 0xFF101218.toInt())
        val fillW = ((x1 - x0) * valueT.coerceIn(0f, 1f)).roundToInt().coerceAtLeast(6)
        fillRounded(g, x0, y, fillW, trackH, if (RiverShapes.available) 4 else 3, ACCENT_A)
        drawRoundedBorder(g, x0, y, x1 - x0, trackH, if (RiverShapes.available) 4 else 3, mix(BORDER, over(alpha(LIFT, 0.18f), BORDER), hoverAnim))
        if (RiverShapes.available) {
            // Round knob with a soft shadow on the smooth track.
            val cx = x0 + fillW - 6
            RiverShapes.shadow(g, cx, y - 2, 12, 12, 6, 0x80000000.toInt(), 4f)
            RiverShapes.circle(g, cx.toFloat(), (y - 2).toFloat(), 12f, mix(0xFFD5D9E2.toInt(), 0xFFFFFFFF.toInt(), hoverAnim))
            return
        }
        // Square-ish knob: vanilla's slider handle is a rectangle, not a pill.
        val knob = x0 + fillW - 4
        fillRounded(g, knob, y - 3, 8, 14, 2, mix(0xFFD5D9E2.toInt(), 0xFFFFFFFF.toInt(), hoverAnim))
        drawRoundedBorder(g, knob, y - 3, 8, 14, 2, 0xFF0C0D11.toInt())
    }

    /**
     * Runs [body] moved by (dx, dy) and scaled about the screen origin. Used to draw a
     * HUD element that renders at its own screen position inside a small preview box,
     * without every module needing to know it is being previewed.
     */
    fun withTransform(g: GuiGraphics, dx: Float, dy: Float, scale: Float, body: () -> Unit) {
        val pose = g.pose()
//? if >=1.21.6 {
        pose.pushMatrix()
        pose.translate(dx, dy)
        pose.scale(scale, scale)
//?} else {
/*        pose.pushPose()
        pose.translate(dx, dy, 0f)
        pose.scale(scale, scale, 1f)
*///?}
        body()
//? if >=1.21.6 {
        pose.popMatrix()
//?} else {
/*        pose.popPose()
*///?}
    }

    /**
     * Draws [body] as a layer in front of everything drawn earlier this frame.
     *
     * Before 1.21.6 the GUI still used the depth buffer, and text is drawn a hair in
     * front of z=0. Anything drawn later at plain z=0 fails the depth test wherever that
     * text is - which is why module labels from the grid showed straight through the
     * settings panel on the 1.21 builds. Pushing the overlay forward in z fixes it.
     * From 1.21.6 the GUI is flat 2D where draw order is all that counts, so there this
     * just runs [body].
     */
    fun withOverlayLayer(g: GuiGraphics, body: () -> Unit) {
//? if >=1.21.6 {
        // From 1.21.6 text is drawn after every fill of its stratum, so without a new one the
        // grid's text showed through a popup drawn on top of it.
        g.nextStratum()
        body()
//?} else {
/*        val pose = g.pose()
        pose.pushPose()
        pose.translate(0f, 0f, 250f)
        body()
        pose.popPose()
*///?}
    }

    fun drawGradientTitle(g: GuiGraphics, font: Font, text: String, x: Int, y: Int) {
        // The drop shadow suits the pixel font; under the smooth one it reads as a ghost copy.
        if (!lightUi && !UiFont.isSmooth(font)) g.drawString(font, RiverText.bold(text), x + 2, y + 2, 0xA0000000.toInt(), false)
        RiverText.drawBoldGradient(g, font, text, x, y, ACCENT_A, ACCENT_B)
    }

    fun drawTag(g: GuiGraphics, font: Font, x: Int, y: Int, text: String, color: Int) {
        val w = font.width(text) + 12
        fillRounded(g, x, y, w, 16, 3, over(alpha(color, 0.18f), PANEL))
        drawRoundedBorder(g, x, y, w, 16, 3, alpha(color, 0.55f))
        g.drawString(font, text, x + 6, y + 4, color or (0xFF shl 24), false)
    }

    fun <T> withScissor(g: GuiGraphics, x0: Int, y0: Int, x1: Int, y1: Int, block: () -> T): T {
        g.enableScissor(x0, y0, x1, y1)
        return try {
            block()
        } finally {
            g.disableScissor()
        }
    }

    fun fillRounded(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, radius: Int, color: Int) {
        if (w <= 0 || h <= 0) return
        val r = min(radius, min(w, h) / 2).coerceAtLeast(0)
        if (r <= 0) {
            g.fill(x, y, x + w, y + h, color)
            return
        }
        if (RiverShapes.available) {
            RiverShapes.fill(g, x, y, w, h, r, color)
            return
        }
        /*
          One rectangle per run of rows with the same inset, not one per row. Only the few
          rows inside the corners differ, so a 40px panel is about seven fills instead of
          forty - and every fill is an element the GUI renderer allocates and checks for
          overlap with everything drawn before it, which made the HUD the single biggest
          cost River added to a frame.
        */
        val insets = cornerInsets(h, r)
        var start = 0
        while (start < h) {
            val inset = insets[start]
            var end = start + 1
            while (end < h && insets[end] == inset) end++
            g.fill(x + inset, y + start, x + w - inset, y + end, color)
            start = end
        }
    }

    fun fillRoundedGradient(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, radius: Int, topColor: Int, bottomColor: Int) {
        if (w <= 0 || h <= 0) return
        val r = min(radius, min(w, h) / 2).coerceAtLeast(0)
        val insets = cornerInsets(h, r)
        for (row in 0 until h) {
            val inset = insets[row]
            val color = mix(topColor, bottomColor, row.toFloat() / max(1, h - 1).toFloat())
            g.fill(x + inset, y + row, x + w - inset, y + row + 1, color)
        }
    }

    fun drawRoundedBorder(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, radius: Int, color: Int) {
        if (w <= 1 || h <= 1) return
        if (RiverShapes.available && radius > 0) {
            RiverShapes.outline(g, x, y, w, h, radius, color)
            return
        }
        val right = x + w
        val bottom = y + h
        fillRounded(g, x, y, w, 1, radius, color)
        fillRounded(g, x, bottom - 1, w, 1, radius, color)
        g.fill(x, y + 1, x + 1, bottom - 1, color)
        g.fill(right - 1, y + 1, right, bottom - 1, color)
    }

    /**
     * Separation from the world behind, not a raised card.
     *
     * This used to run at 0.38 alpha over a 3px spread, which is a CSS drop shadow -
     * on rounded corners it made every panel look like it was hovering above the
     * game. Halved and tightened so a panel reads as sitting flat against the world
     * with a defined edge, the way the game's own inventory does.
     */
    fun drawShadow(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, radius: Int, color: Int, spread: Int) {
        if (RiverShapes.available) {
            RiverShapes.shadow(g, x, y, w, h, radius, alpha(color, 0.45f), spread * 6f)
            return
        }
        val limitedSpread = spread.coerceIn(1, 2)
        for (i in limitedSpread downTo 1) {
            val alpha = i.toFloat() / limitedSpread.toFloat() * 0.18f
            fillRounded(g, x - i, y - i, w + i * 2, h + i * 2, radius, this.alpha(color, alpha))
        }
    }

    fun drawScrollbar(g: GuiGraphics, x: Int, y: Int, h: Int, contentH: Int, viewH: Int, scroll: Int) {
        if (contentH <= viewH) return
        fillRounded(g, x, y, 5, h, 2, if (lightUi) 0xFFC9CDD6.toInt() else 0xFF101218.toInt())
        val thumbH = (viewH.toFloat() / contentH * h).roundToInt().coerceAtLeast(24)
        val maxScroll = max(1, contentH - viewH)
        val thumbY = y + ((scroll.toFloat() / maxScroll.toFloat()) * (h - thumbH)).roundToInt()
        fillRounded(g, x, thumbY, 5, thumbH, 2, ACCENT_A)
    }

    fun iconForCategory(id: String): String = when (id.lowercase()) {
        "hud" -> "HUD"
        "pvp" -> "PVP"
        "utility" -> "UTIL"
        else -> "MOD"
    }

    /** HSV (all 0..1) to 0xRRGGBB. */
    fun hsbToRgb(h: Float, s: Float, v: Float): Int {
        val hh = ((h % 1f) + 1f) % 1f
        val i = (hh * 6f).toInt()
        val f = hh * 6f - i
        val p = v * (1f - s)
        val q = v * (1f - f * s)
        val t = v * (1f - (1f - f) * s)
        val (r, g, b) = when (i % 6) {
            0 -> Triple(v, t, p)
            1 -> Triple(q, v, p)
            2 -> Triple(p, v, t)
            3 -> Triple(p, q, v)
            4 -> Triple(t, p, v)
            else -> Triple(v, p, q)
        }
        return ((r * 255).roundToInt() shl 16) or ((g * 255).roundToInt() shl 8) or (b * 255).roundToInt()
    }

    /** 0xRRGGBB to HSV floats [h, s, v], each 0..1. */
    fun rgbToHsb(rgb: Int): FloatArray {
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val d = max - min
        var h = 0f
        if (d > 0.00001f) {
            h = when (max) {
                r -> ((g - b) / d) % 6f
                g -> (b - r) / d + 2f
                else -> (r - g) / d + 4f
            } / 6f
            if (h < 0f) h += 1f
        }
        return floatArrayOf(h, if (max <= 0f) 0f else d / max, max)
    }

    private fun easeOutCubic(value: Float): Float = 1f - (1f - value).pow(3)

    private fun lerp(a: Int, b: Int, t: Float): Int = (a + ((b - a) * t)).roundToInt()

    private fun cornerInset(row: Int, h: Int, radius: Int): Int {
        if (radius <= 0) return 0
        val top = row
        val bottom = h - 1 - row
        val edgeDist = min(top, bottom)
        if (edgeDist >= radius) return 0
        val dy = radius - edgeDist - 0.5f
        val dx = radius - kotlin.math.sqrt((radius * radius - dy * dy).coerceAtLeast(0f))
        return dx.roundToInt().coerceIn(0, radius)
    }

    /** Per-row corner insets for a rounded shape, shared with Glass so both cut the same corners. */
    internal fun cornerInsetsFor(h: Int, radius: Int): IntArray = cornerInsets(h, radius)

    private fun cornerInsets(h: Int, radius: Int): IntArray {
        if (h <= 0 || radius <= 0) return IntArray(max(0, h))
        val key = (h.toLong() shl 32) or (radius.toLong() and 0xFFFF_FFFFL)
        return cornerInsetCache.getOrPut(key) {
            IntArray(h) { row -> cornerInset(row, h, radius) }
        }
    }
}

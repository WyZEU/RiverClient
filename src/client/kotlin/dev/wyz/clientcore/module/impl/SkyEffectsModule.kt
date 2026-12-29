package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.ColorSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.world.darkness
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.util.Mth
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.levelgen.Heightmap
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Things in the sky: aurora curtains and the odd shooting star at night, birds by day, a rainbow
 * when the rain stops, and fireflies over the grass in the dark. All are drawn as plain coloured
 * shapes by SkyEffectsRenderer, so no shader is involved and it behaves the same on every game
 * version. They fade in and out with the light, stay away in rain unless asked, and only ever
 * appear in the overworld. Client-side and purely visual.
 */
class SkyEffectsModule : Module("sky_effects", "Sky Effects", "Aurora, rainbows, birds and fireflies", ModuleCategory.VISUAL, "item:minecraft:nether_star", 8, 0, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    /** A shooting star: where it starts (a point on the sky, in blocks from the camera) and which way it goes. */
    class Star(
        val startX: Float, val startY: Float, val startZ: Float,
        val dirX: Float, val dirY: Float, val dirZ: Float,
        val bornMs: Long, val lifeMs: Long,
        /** 1 for most; a fireball is bigger. */
        val size: Float = 1f
    )

    /** Birds crossing the sky together: the middle of their way (from the camera), where they head, and how many. */
    class Flock(val x: Float, val y: Float, val z: Float, val dirX: Float, val dirZ: Float, val birds: Int, val seed: Int, val bornMs: Long, val lifeMs: Long)

    /** One firefly: the place in the world it wanders around. */
    class Firefly(val x: Double, val y: Double, val z: Double, val seed: Float, val bornMs: Long, val lifeMs: Long)

    companion object {
        val PALETTES = listOf("Classic", "Arctic", "Violet", "Rose", "Shifting", "Custom")
        const val CUSTOM = 5
        const val SHIFTING = 4
        private val SIZES = listOf("Small", "Wide", "Whole sky")
        private val MOVEMENT = listOf("Calm", "Normal", "Lively")
        private val TRAILS = listOf("Short", "Medium", "Long")
        private const val SKY_RADIUS = 100f
        private const val MAX_STARS = 4
        private const val TICKS_PER_MINUTE = 1200f
        private const val RAINBOW_MS = 100_000L
        const val FLOCK_SPEED = 8.5f
        private const val FIREFLIES = 45
    }

    private val stars = ArrayList<Star>()
    private var smoothed = 0f
    private var demoUntil = 0L
    private var lastDemoStar = 0L

    private var flock: Flock? = null
    private var nextFlock = 0L
    private val flies = ArrayList<Firefly>()
    private var rained = false
    private var rainbowUntil = 0L
    private var rainbow = 0f
    private var rainbowSide = 0f

    // ------------------------------------------------------------------ settings

    fun aurora(): Boolean = flag("sky_aurora", true)
    fun shootingStars(): Boolean = flag("sky_stars", true)
    private fun onlyAtNight(): Boolean = flag("sky_night", true)
    private fun inRain(): Boolean = flag("sky_rain", false)
    private fun brightness(): Int = scalar("sky_bright", 70).coerceIn(20, 100)
    private fun rate(): Int = scalar("sky_rate", 4).coerceIn(1, 10)

    private fun starBand(): Boolean = flag("sky_field", true)
    private fun rainbows(): Boolean = flag("sky_rainbow", true)
    private fun birds(): Boolean = flag("sky_birds", true)
    private fun fireflies(): Boolean = flag("sky_fireflies", true)

    /** How strongly the extra stars should draw right now. */
    fun fieldStrength(): Float = if (active && starBand()) smoothed else 0f

    fun anythingToDraw(): Boolean = auroraStrength() > 0.01f || fieldStrength() > 0.01f || stars().isNotEmpty() ||
        rainbowStrength() > 0.01f || flock() != null || fireflySwarm().isNotEmpty()

    /** Index into [PALETTES]. */
    fun palette(): Int = scalar("sky_palette", 0).coerceIn(0, PALETTES.size - 1)
    fun customBottom(): Int = scalar("sky_c_bottom", 0x2EF08A) and 0xFFFFFF
    fun customTop(): Int = scalar("sky_c_top", 0x9B4DFF) and 0xFFFFFF
    /** 1 to 3 curtains. */
    fun curtains(): Int = scalar("sky_size", 1).coerceIn(0, 2) + 1
    /** How fast the curtains fold and drift: 0.5, 1 or 1.8. */
    fun speed(): Float = when (scalar("sky_speed", 1).coerceIn(0, 2)) { 0 -> 0.5f; 2 -> 1.8f; else -> 1f }
    fun rays(): Boolean = flag("sky_rays", true)
    fun starColor(): Int = scalar("sky_star_color", 0xFFFFFF) and 0xFFFFFF
    /** Streak length multiplier: 0.6, 1 or 1.6. */
    fun trail(): Float = when (scalar("sky_trail", 1).coerceIn(0, 2)) { 0 -> 0.6f; 2 -> 1.6f; else -> 1f }

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Aurora"))
        list.add(BoolSetting("Aurora", { aurora() }, { setFlag("sky_aurora", it) }))
        if (aurora()) {
            list.add(ChoiceSetting("Colors", PALETTES, { PALETTES[palette()] }, { setScalar("sky_palette", PALETTES.indexOf(it).coerceAtLeast(0)) }))
            if (palette() == CUSTOM) {
                list.add(ColorSetting("Bottom color", false, { customBottom() or 0xFF000000.toInt() }, { setScalar("sky_c_bottom", it and 0xFFFFFF) }))
                list.add(ColorSetting("Top color", false, { customTop() or 0xFF000000.toInt() }, { setScalar("sky_c_top", it and 0xFFFFFF) }))
            }
            list.add(IntSetting("Brightness", 20, 100, { brightness() }, { setScalar("sky_bright", it) }, "%"))
            list.add(ChoiceSetting("Size", SIZES, { SIZES[curtains() - 1] }, { setScalar("sky_size", SIZES.indexOf(it).coerceAtLeast(0)) }))
            list.add(ChoiceSetting("Movement", MOVEMENT, { MOVEMENT[scalar("sky_speed", 1).coerceIn(0, 2)] }, { setScalar("sky_speed", MOVEMENT.indexOf(it).coerceAtLeast(0)) }))
            list.add(BoolSetting("Light rays", { rays() }, { setFlag("sky_rays", it) }))
        }
        list.add(SectionSetting("Stars"))
        list.add(BoolSetting("Star band", { starBand() }, { setFlag("sky_field", it) }))
        list.add(SectionSetting("Shooting stars"))
        list.add(BoolSetting("Shooting stars", { shootingStars() }, { setFlag("sky_stars", it) }))
        if (shootingStars()) {
            list.add(IntSetting("How often", 1, 10, { rate() }, { setScalar("sky_rate", it) }))
            list.add(ChoiceSetting("Trail", TRAILS, { TRAILS[scalar("sky_trail", 1).coerceIn(0, 2)] }, { setScalar("sky_trail", TRAILS.indexOf(it).coerceAtLeast(0)) }))
            list.add(ColorSetting("Star color", false, { starColor() or 0xFF000000.toInt() }, { setScalar("sky_star_color", it and 0xFFFFFF) }))
        }
        list.add(SectionSetting("Day"))
        list.add(BoolSetting("Rainbow after rain", { rainbows() }, { setFlag("sky_rainbow", it) }))
        list.add(BoolSetting("Birds", { birds() }, { setFlag("sky_birds", it) }))
        list.add(SectionSetting("Around you"))
        list.add(BoolSetting("Fireflies at night", { fireflies() }, { setFlag("sky_fireflies", it) }))
        if (!aurora() && !shootingStars() && !starBand()) return
        list.add(SectionSetting("When the aurora and stars show"))
        list.add(BoolSetting("Only at night", { onlyAtNight() }, { setFlag("sky_night", it) }))
        list.add(BoolSetting("Show in rain", { inRain() }, { setFlag("sky_rain", it) }))
    }

    // ------------------------------------------------------------------ state

    /** 0 to 1: how dark it is (and clear), eased so dusk fades the aurora in instead of switching it on. */
    private fun target(level: Level): Float {
        if (level.dimension() != Level.OVERWORLD) return 0f
        val clear = if (inRain()) 1f else 1f - level.getRainLevel(1f)
        if (!onlyAtNight()) return clear
        val dark = ((darkness(level) - 4) / 7f).coerceIn(0f, 1f)
        return dark * clear
    }

    /** How strongly the aurora should draw right now, 0 when it should not draw at all. */
    fun auroraStrength(): Float = if (active && aurora()) smoothed * brightness() / 100f else 0f

    override fun tick(client: Minecraft) {
        val level = client.level ?: return
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        val inDemo = now < demoUntil
        smoothed += ((if (inDemo) 1f else target(level)) - smoothed) * 0.08f
        tickDay(client, level, now)
        tickFireflies(client, level, now)

        stars.removeAll { now - it.bornMs > it.lifeMs }
        if (!shootingStars() || stars.size >= MAX_STARS) return
        if (inDemo) {
            if (now - lastDemoStar > 450L) {
                lastDemoStar = now
                val look = client.player?.getViewVector(1f)
                spawnStar(now, look?.let { Math.atan2(it.z, it.x) })
            }
        } else if (smoothed > 0.5f && Random.nextFloat() < rate() * 2f / TICKS_PER_MINUTE) {
            spawnStar(now)
        }
    }

    /** The rainbow comes out as the rain lets up, and birds cross a clear sky. */
    private fun tickDay(client: Minecraft, level: Level, now: Long) {
        val rain = level.getRainLevel(1f)
        val day = level.dimension() == Level.OVERWORLD && darkness(level) < 4
        if (rain > 0.7f) rained = true
        else if (rained && rain < 0.35f) {
            rained = false
            if (day) startRainbow(client, now)
        }
        rainbow += ((if (rainbows() && day && now < rainbowUntil && rain < 0.5f) 1f else 0f) - rainbow) * 0.02f

        if (flock?.let { now - it.bornMs > it.lifeMs } == true) flock = null
        if (flock != null || !birds() || !day || rain > 0.2f || now < nextFlock) return
        // The first ones come soon after joining, later ones every minute or two.
        if (nextFlock != 0L) flock = newFlock(now, Random.nextDouble() * Math.PI * 2)
        nextFlock = now + (if (flock == null) 15_000L else 70_000L) + Random.nextLong(60_000L)
    }

    private fun startRainbow(client: Minecraft, now: Long) {
        rainbowUntil = now + RAINBOW_MS
        // Across from the sun, which is east before noon: as near to where you look as that allows.
//? if >=26.1 {
/*        val time = client.level?.overworldClockTime ?: 0L
*///?} else {
        val time = client.level?.dayTime ?: 0L
//?}
        val across = if (time % 24_000L < 6_000L) 90f else -90f
        rainbowSide = across + Mth.wrapDegrees((client.player?.yRot ?: 0f) - across).coerceIn(-55f, 55f)
    }

    /** They pass by at [towards] (an angle around the camera) and fly across it. */
    private fun newFlock(now: Long, towards: Double): Flock {
        val away = 55f + Random.nextFloat() * 35f
        val side = if (Random.nextBoolean()) 1f else -1f
        val turn = (Random.nextDouble() - 0.5) * 0.7
        return Flock(
            cos(towards).toFloat() * away, 28f + Random.nextFloat() * 22f, sin(towards).toFloat() * away,
            -sin(towards + turn).toFloat() * side, cos(towards + turn).toFloat() * side,
            3 + Random.nextInt(5), Random.nextInt(1000), now, 30_000L
        )
    }

    /** Fireflies float over grass at night, where it is neither cold nor dry. */
    private fun tickFireflies(client: Minecraft, level: Level, now: Long) {
        val player = client.player ?: return
        flies.removeAll { now - it.bornMs > it.lifeMs || darkness(level) < 4 || player.distanceToSqr(it.x, it.y, it.z) > 24.0 * 24.0 }
        if (!fireflies() || level.dimension() != Level.OVERWORLD || darkness(level) < 8 || level.getRainLevel(1f) > 0.2f || flies.size >= FIREFLIES) return
        val angle = Random.nextDouble() * Math.PI * 2
        val away = 3.0 + Random.nextDouble() * 13.0
        val x = player.x + cos(angle) * away
        val z = player.z + sin(angle) * away
        val ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, player.y, z))
        if (kotlin.math.abs(ground.y - player.y) > 8 || !level.getBlockState(ground.below()).`is`(Blocks.GRASS_BLOCK)) return
        if (level.getBiome(ground).value().baseTemperature !in 0.4f..1.2f) return
        flies += Firefly(x, ground.y + 0.5 + Random.nextDouble() * 1.8, z, Random.nextFloat() * 100f, now, 7_000L + Random.nextLong(7_000L))
    }

    fun rainbowStrength(): Float = if (active) rainbow else 0f
    /** Which way the rainbow stands, as a yaw. */
    fun rainbowSide(): Float = rainbowSide
    fun flock(): Flock? = if (active) flock else null
    fun fireflySwarm(): List<Firefly> = if (active) flies else emptyList()

    /** [aim] puts the star in front of a direction (an angle around the camera); only the demo uses it. */
    private fun spawnStar(now: Long, aim: Double? = null) {
        val azimuth = if (aim != null) aim + (Random.nextDouble() - 0.5) * 0.9 else Random.nextDouble() * Math.PI * 2
        val elevation = if (aim != null) 0.45 + Random.nextDouble() * 0.3 else 0.3 + Random.nextDouble() * 0.7
        val heading = Random.nextDouble() * Math.PI * 2
        val flat = cos(elevation)
        val dx = cos(heading).toFloat()
        val dz = sin(heading).toFloat()
        val length = Math.sqrt((dx * dx + 0.35 * 0.35 + dz * dz).toDouble()).toFloat()
        // One in seven is a fireball: bigger, and it burns longer.
        val big = Random.nextInt(7) == 0
        stars += Star(
            (flat * cos(azimuth)).toFloat() * SKY_RADIUS, sin(elevation).toFloat() * SKY_RADIUS, (flat * sin(azimuth)).toFloat() * SKY_RADIUS,
            dx / length, -0.35f / length, dz / length,
            now, (1100L + Random.nextLong(600L)) * (if (big) 3 else 2) / 2, if (big) 1.7f else 0.8f + Random.nextFloat() * 0.4f
        )
    }

    /** The stars to draw this frame. */
    fun stars(): List<Star> = if (active) stars else emptyList()

    /** The sky effects forced on for a few seconds, for the hidden screenshot runs. Never used in a normal game. */
    fun startDemo() {
        enableForDevShot()
        demoUntil = dev.wyz.clientcore.dev.DevClock.millis() + 60_000L
    }

    /** Birds right in front of you, for a screenshot run. */
    fun startDayDemo(client: Minecraft) {
        enabled = true
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        flock = newFlock(now - 1_000L, Math.toRadians((client.player?.yRot ?: 0f) + 90.0))
    }

    /** On at full brightness but following the real darkness, for a screenshot run where the time changes. */
    fun enableForDevShot() {
        enabled = true
        setScalar("sky_bright", 100)
        setScalar("sky_size", 2)
    }
}

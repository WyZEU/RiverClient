package dev.wyz.clientcore.ui

//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import dev.wyz.clientcore.RiverRuntime
import dev.wyz.clientcore.config.ConfigService
import it.unimi.dsi.fastutil.ints.IntList
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.item.component.FireworkExplosion
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Midnight on New Year's Eve: fireworks around the player and a greeting on screen, once a
 * year, in the first quarter hour of January 1 by the computer's clock. All of it is drawn
 * by this client only, so no server and no other player sees anything.
 *
 * Before it, a countdown: a small clock from 23:55, big numbers for the last ten seconds.
 *
 * For testing, -Driver.newyear=now plays the show as soon as a world is open, and
 * -Driver.newyear=countdown counts down from 30 seconds first.
 */
object NewYear {
    private const val SHOW_MS = 30_000L
    private const val TITLE_MS = 8_000L

    private const val COUNTDOWN_FROM_MS = 5 * 60_000L

    private val test = System.getProperty("river.newyear")
    private val forced = test == "now" || test == "countdown"
    private var testMidnight = 0L
    private var lastBeep = 0L
    private var playedForced = false
    private var startedAt = 0L
    private var year = 0
    private var ticks = 0

    private val colors = intArrayOf(0xFFD84A, 0x6FE4FF, 0xFF79C2, 0x9DFF6A, 0xFF5A3C, 0xB7A4FF)

    fun tick(client: Minecraft) {
        val level = client.level
        val player = client.player
        if (level == null || player == null) {
            startedAt = 0L
            return
        }
        val left = msLeft()
        if (left != null && left > 0) {
            beep(client, left)
            return
        }
        if (startedAt == 0L) start()
        if (startedAt == 0L || System.currentTimeMillis() - startedAt > SHOW_MS) return
        if (ticks++ % 9 != 0) return
        val angle = Random.nextDouble(Math.PI * 2)
        val reach = Random.nextDouble(12.0, 26.0)
        val color = colors.random()
        val shape = listOf(
            FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.LARGE_BALL,
            FireworkExplosion.Shape.STAR, FireworkExplosion.Shape.BURST
        ).random()
        val x = player.x + cos(angle) * reach
        val y = player.y + Random.nextDouble(8.0, 18.0)
        val z = player.z + sin(angle) * reach
        val burst = listOf(FireworkExplosion(shape, IntList.of(color), IntList.of(0xFFFFFF), true, Random.nextBoolean()))
//? if >=26.3 {
        /*level.createFireworks(x, y, z, 0.0, 0.0, 0.0, burst, true)
*///?} else {
        level.createFireworks(x, y, z, 0.0, 0.0, 0.0, burst)
//?}
    }

    /** Milliseconds to midnight while the countdown is on, else null. */
    private fun msLeft(): Long? {
        if (test == "countdown") {
            if (testMidnight == 0L) testMidnight = System.currentTimeMillis() + 30_000L
            return (testMidnight - System.currentTimeMillis()).takeIf { it > 0 }
        }
        val now = LocalDateTime.now()
        if (now.monthValue != 12 || now.dayOfMonth != 31) return null
        val left = Duration.between(now, LocalDate.of(now.year + 1, 1, 1).atStartOfDay()).toMillis()
        return left.takeIf { it in 1..COUNTDOWN_FROM_MS }
    }

    /** A click for each of the last ten seconds, higher for the last three. */
    private fun beep(client: Minecraft, left: Long) {
        val second = (left + 999) / 1000
        if (second > 10 || second == lastBeep) return
        lastBeep = second
        client.soundManager.play(
            SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), if (second <= 3) 1.6f else 1.0f, 0.5f)
        )
    }

    private fun start() {
        val now = LocalDateTime.now()
        val config = RiverRuntime.config
        if (forced) {
            if (playedForced) return
            playedForced = true
        } else {
            if (now.monthValue != 1 || now.dayOfMonth != 1 || now.hour != 0 || now.minute >= 15) return
            if (config.newYearSeen == now.year) return
            config.newYearSeen = now.year
            ConfigService.save(config)
        }
        year = if (now.monthValue == 12) now.year + 1 else now.year
        startedAt = System.currentTimeMillis()
        ticks = 0
    }

    private fun renderCountdown(client: Minecraft, g: GuiGraphics, left: Long) {
        val font = client.font
        val second = (left + 999) / 1000
        if (second > 10) {
            val clock = "%d:%02d".format(second / 60, second % 60)
            line(g, font, "New Year in $clock", 6f, 1f, 0xFFFFFFFF.toInt())
            return
        }
        // Each number lands large and settles, once a second.
        val into = (second * 1000 - left) / 1000f
        val scale = if (into < 0.12f) 9f - into / 0.12f else 8f
        line(g, font, second.toString(), g.guiHeight() / 4f - 8f, scale, if (second <= 3) 0xFFFFD84A.toInt() else 0xFFFFFFFF.toInt())
    }

    fun render(client: Minecraft, g: GuiGraphics) {
        msLeft()?.let { renderCountdown(client, g, it); return }
        if (startedAt == 0L) return
        val age = System.currentTimeMillis() - startedAt
        if (age >= TITLE_MS) return
        // Fades in over a quarter second and out over the last second.
        val alpha = minOf(age / 250f, (TITLE_MS - age) / 1000f, 1f)
        val a = (alpha * 255).toInt()
        if (a < 8) return
        val font = client.font
        line(g, font, "Happy New Year!", g.guiHeight() / 4f, 3f, (a shl 24) or 0xFFD84A)
        line(g, font, year.toString(), g.guiHeight() / 4f + 34f, 2f, (a shl 24) or 0xFFFFFF)
        line(g, font, "from River Client", g.guiHeight() / 4f + 58f, 2f, (a shl 24) or 0xFFFFFF)
    }

    private fun line(g: GuiGraphics, font: net.minecraft.client.gui.Font, text: String, y: Float, scale: Float, color: Int) {
        ClientUi.withTransform(g, g.guiWidth() / 2f, y, scale) {
            g.drawString(font, text, -font.width(text) / 2, 0, color, true)
        }
    }
}

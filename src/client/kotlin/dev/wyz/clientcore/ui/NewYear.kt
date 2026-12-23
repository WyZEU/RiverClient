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
import net.minecraft.world.item.component.FireworkExplosion
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Midnight on New Year's Eve: fireworks around the player and a greeting on screen, once a
 * year, in the first quarter hour of January 1 by the computer's clock. All of it is drawn
 * by this client only, so no server and no other player sees anything.
 *
 * -Driver.newyear=now plays it as soon as a world is open, for testing.
 */
object NewYear {
    private const val SHOW_MS = 30_000L
    private const val TITLE_MS = 8_000L

    private val forced = System.getProperty("river.newyear") == "now"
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
        year = if (forced && now.monthValue == 12) now.year + 1 else now.year
        startedAt = System.currentTimeMillis()
        ticks = 0
    }

    fun render(client: Minecraft, g: GuiGraphics) {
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

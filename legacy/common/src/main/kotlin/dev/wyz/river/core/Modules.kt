package dev.wyz.river.core

import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.floor
import kotlin.math.roundToInt

class Fps : TextModule("fps", "FPS", true, 0.01f, 0.02f) {
    override fun lines(p: Platform, sample: Boolean) = listOf("${p.fps} FPS")
}

class Cps : TextModule("cps", "CPS", true, 0.01f, 0.09f) {
    private val clicks = arrayOf(ArrayList<Long>(), ArrayList<Long>())
    private val wasDown = booleanArrayOf(false, false)

    /** Per frame rather than per tick: a click can be shorter than a tick. */
    fun sample(p: Platform, now: Long) {
        for (i in 0..1) {
            val down = !p.screenOpen && p.held(if (i == 0) Input.ATTACK else Input.USE)
            if (down && !wasDown[i]) clicks[i].add(now)
            wasDown[i] = down
            while (clicks[i].isNotEmpty() && now - clicks[i][0] > 1000) clicks[i].removeAt(0)
        }
    }

    override fun lines(p: Platform, sample: Boolean) = listOf("${clicks[0].size} | ${clicks[1].size} CPS")
}

class Ping : TextModule("ping", "Ping", true, 0.01f, 0.16f) {
    override fun lines(p: Platform, sample: Boolean): List<String> {
        val ping = p.ping ?: if (sample) 42 else return emptyList()
        return listOf("$ping ms")
    }
}

class ServerAddress : TextModule("server", "Server Address", false, 0.01f, 0.23f) {
    override fun lines(p: Platform, sample: Boolean): List<String> {
        val server = p.server ?: if (sample) "mc.example.net" else return emptyList()
        return listOf(server)
    }
}

class Clock : TextModule("clock", "Clock", false, 0.99f, 0.02f) {
    private val twelve = setting(Setting.Toggle("twelve", "12-hour", false))

    override fun lines(p: Platform, sample: Boolean) =
        listOf(SimpleDateFormat(if (on(twelve)) "h:mm a" else "HH:mm").format(Date()))
}

class Coordinates : TextModule("coords", "Coordinates", true, 0.01f, 0.98f) {
    private val facing = setting(Setting.Toggle("facing", "Direction", true))
    val copyKey = setting(Setting.Keybind("copyKey", "Copy position", -1))
    private var wasDown = false

    private fun position(p: Platform) = "${floor(p.x).toInt()} ${floor(p.y).toInt()} ${floor(p.z).toInt()}"

    fun poll(p: Platform) {
        val down = enabled && !p.screenOpen && p.keyDown(code(copyKey))
        if (down && !wasDown) {
            p.copy(position(p))
            p.notify("Copied " + position(p))
        }
        wasDown = down
    }

    override fun lines(p: Platform, sample: Boolean): List<String> {
        val xyz = "XYZ " + position(p)
        if (!on(facing)) return listOf(xyz)
        // Yaw 0 looks toward +Z, which is south.
        val names = listOf("South +Z", "West -X", "North -Z", "East +X")
        val index = ((p.yaw / 90f).roundToInt() % 4 + 4) % 4
        return listOf(xyz, names[index])
    }
}

class PotionHud : TextModule("potions", "Potion Effects", true, 0.99f, 0.25f) {
    override fun lines(p: Platform, sample: Boolean): List<String> {
        val effects = p.effects.ifEmpty { if (sample) listOf(Effect("Speed", 2, 1800)) else emptyList() }
        return effects.map { e ->
            val seconds = e.ticks / 20
            val level = if (e.level > 1) " " + e.level else ""
            // A beacon or a command effect can run for hours; a clock would only be noise.
            val time = if (seconds >= 3600) "" else " %d:%02d".format(seconds / 60, seconds % 60)
            e.name + level + time
        }
    }
}

class ArmorHud : HudModule("armor", "Armor", true, 0.99f, 0.75f) {
    private val percent = setting(Setting.Toggle("percent", "Show percent", false))
    private val hand = setting(Setting.Toggle("hand", "Include held item", true))

    private fun pieces(p: Platform, sample: Boolean): List<ArmorPiece> {
        val worn = p.armor.filter { it.slot < 4 || on(hand) }
        return if (worn.isEmpty() && sample) listOf(ArmorPiece(0, 120, 165), ArmorPiece(1, 200, 240)) else worn
    }

    private fun label(piece: ArmorPiece) = when {
        piece.max <= 0 -> ""
        on(percent) -> "${piece.left * 100 / piece.max}%"
        else -> "${piece.left}"
    }

    override fun size(p: Platform, d: Draw, sample: Boolean): Pair<Int, Int>? {
        val pieces = pieces(p, sample)
        if (pieces.isEmpty()) return null
        return 16 + 4 + pieces.maxOf { d.textWidth(label(it)) } + 8 to pieces.size * 17 + 7
    }

    override fun draw(p: Platform, d: Draw, sample: Boolean) {
        val (w, h) = size(p, d, sample) ?: return
        if (on(background)) d.fill(0, 0, w, h, Theme.HUD_BACK)
        pieces(p, sample).forEachIndexed { i, piece ->
            d.armorIcon(piece.slot, 4, 4 + i * 17)
            d.text(label(piece), 24, 8 + i * 17, Theme.TEXT)
        }
    }
}

class Keystrokes : HudModule("keystrokes", "Keystrokes", false, 0.01f, 0.45f) {
    private val mouse = setting(Setting.Toggle("mouse", "Mouse buttons", true))
    private val space = setting(Setting.Toggle("space", "Space bar", true))

    override fun size(p: Platform, d: Draw, sample: Boolean): Pair<Int, Int> =
        64 to 42 + (if (on(mouse)) 22 else 0) + (if (on(space)) 14 else 0)

    private fun key(p: Platform, d: Draw, input: Input, label: String, x: Int, y: Int, w: Int, h: Int) {
        val down = p.held(input)
        if (down) d.fill(x, y, w, h, Theme.ACCENT) else if (on(background)) d.fill(x, y, w, h, Theme.HUD_BACK)
        d.text(label, x + (w - d.textWidth(label)) / 2, y + (h - 8) / 2, Theme.TEXT)
    }

    override fun draw(p: Platform, d: Draw, sample: Boolean) {
        key(p, d, Input.FORWARD, "W", 22, 0, 20, 20)
        key(p, d, Input.LEFT, "A", 0, 22, 20, 20)
        key(p, d, Input.BACK, "S", 22, 22, 20, 20)
        key(p, d, Input.RIGHT, "D", 44, 22, 20, 20)
        var y = 44
        if (on(mouse)) {
            key(p, d, Input.ATTACK, "LMB", 0, y, 31, 20)
            key(p, d, Input.USE, "RMB", 33, y, 31, 20)
            y += 22
        }
        if (on(space)) key(p, d, Input.JUMP, "Space", 0, y, 64, 12)
    }
}

class ToggleSprint : Module("sprint", "Toggle Sprint", false) {
    private var sprinting = false
    private var wasDown = false

    override fun tick(p: Platform) {
        if (!enabled) {
            if (sprinting) p.setSprinting(false)
            sprinting = false
            return
        }
        // The physical key, not the game's binding: the binding is what this module holds down.
        val down = !p.screenOpen && p.keyDown(p.sprintKey)
        if (down && !wasDown) sprinting = !sprinting
        wasDown = down
        if (!p.screenOpen) p.setSprinting(sprinting || down)
    }
}

class Zoom : Module("zoom", "Zoom", true) {
    val zoomKey = setting(Setting.Keybind("zoomKey", "Hold to zoom", 0))
    private val amount = setting(Setting.Choice("amount", "Amount", listOf("2x", "3x", "4x", "6x"), 2))

    /** What to divide the field of view by right now. */
    fun divisor(p: Platform): Float {
        val code = data.get(zoomKey.key)?.asInt ?: p.zoomKey
        if (!enabled || p.screenOpen || code == 0 || !p.keyDown(code)) return 1f
        return floatArrayOf(2f, 3f, 4f, 6f)[choice(amount)]
    }
}

class Fullbright : Module("fullbright", "Fullbright", false) {
    /*
      The gamma the player had is kept in the config, not in memory: the game saves its
      options with the raised value, so it has to be restorable after a restart.
    */
    override fun tick(p: Platform) {
        if (enabled) {
            if (p.gamma < BRIGHT) {
                data.addProperty("before", p.gamma)
                p.gamma = BRIGHT
                River.save()
            }
        } else if (data.has("before")) {
            p.gamma = data.get("before").asDouble
            data.remove("before")
            River.save()
        }
    }

    private companion object {
        const val BRIGHT = 16.0
    }
}

package dev.wyz.river.core

import com.google.gson.JsonObject

/*
  A module keeps its own settings in one JSON object, so a setting is just a key with a
  default: nothing to register and nothing to migrate when one is added.
*/

sealed class Setting(val key: String, val label: String) {
    class Toggle(key: String, label: String, val default: Boolean) : Setting(key, label)
    class Choice(key: String, label: String, val options: List<String>, val default: Int = 0) : Setting(key, label)
    class Keybind(key: String, label: String, val default: Int) : Setting(key, label)
}

abstract class Module(val id: String, val title: String, private val onByDefault: Boolean) {
    val settings = ArrayList<Setting>()
    var data = JsonObject()

    var enabled: Boolean
        get() = flag("on", onByDefault)
        set(value) = data.addProperty("on", value)

    fun flag(key: String, default: Boolean): Boolean = data.get(key)?.asBoolean ?: default
    fun number(key: String, default: Double): Double = data.get(key)?.asDouble ?: default

    fun on(setting: Setting.Toggle) = flag(setting.key, setting.default)
    fun choice(setting: Setting.Choice) = (data.get(setting.key)?.asInt ?: setting.default).coerceIn(0, setting.options.size - 1)
    fun code(setting: Setting.Keybind) = data.get(setting.key)?.asInt ?: setting.default

    protected fun <T : Setting> setting(value: T): T {
        settings.add(value)
        return value
    }

    /** Every client tick, whether or not the module is on, so turning it off can undo things. */
    open fun tick(p: Platform) {}
}

/** A module with a box on the HUD. Position is a fraction of the free space, so it survives a resize. */
abstract class HudModule(id: String, title: String, onByDefault: Boolean, private val defaultX: Float, private val defaultY: Float) :
    Module(id, title, onByDefault) {

    val background = setting(Setting.Toggle("background", "Background", true))

    var fx: Float
        get() = number("x", defaultX.toDouble()).toFloat()
        set(value) = data.addProperty("x", value.coerceIn(0f, 1f))
    var fy: Float
        get() = number("y", defaultY.toDouble()).toFloat()
        set(value) = data.addProperty("y", value.coerceIn(0f, 1f))
    var scale: Float
        get() = number("scale", 1.0).toFloat()
        set(value) = data.addProperty("scale", value.coerceIn(0.5f, 2f))

    fun resetPosition() {
        data.remove("x")
        data.remove("y")
        data.remove("scale")
    }

    /** Unscaled size, or null when there is nothing to show. [sample] asks for placeholder content. */
    abstract fun size(p: Platform, d: Draw, sample: Boolean): Pair<Int, Int>?
    abstract fun draw(p: Platform, d: Draw, sample: Boolean)

    fun left(d: Draw, width: Int) = fx * maxOf(0f, d.width - width * scale)
    fun top(d: Draw, height: Int) = fy * maxOf(0f, d.height - height * scale)
}

/** The common HUD box: a few lines of text. */
abstract class TextModule(id: String, title: String, onByDefault: Boolean, x: Float, y: Float) :
    HudModule(id, title, onByDefault, x, y) {

    abstract fun lines(p: Platform, sample: Boolean): List<String>

    override fun size(p: Platform, d: Draw, sample: Boolean): Pair<Int, Int>? {
        val lines = lines(p, sample)
        if (lines.isEmpty()) return null
        return lines.map { d.textWidth(it) }.maxOf { it } + PAD * 2 to lines.size * LINE - 2 + PAD * 2
    }

    override fun draw(p: Platform, d: Draw, sample: Boolean) {
        val (w, h) = size(p, d, sample) ?: return
        if (on(background)) d.fill(0, 0, w, h, Theme.HUD_BACK)
        lines(p, sample).forEachIndexed { i, line -> d.text(line, PAD, PAD + i * LINE, Theme.TEXT) }
    }

    companion object {
        const val PAD = 4
        const val LINE = 10
    }
}

object Theme {
    const val ACCENT = 0xFF3E80EA.toInt()
    const val PANEL = 0xF20D0E11.toInt()
    const val ROW = 0xFF15171D.toInt()
    const val ROW_HOVER = 0xFF1B1E26.toInt()
    const val BORDER = 0xFF2F333D.toInt()
    const val TEXT = 0xFFF0F2F5.toInt()
    const val MUTED = 0xFF9BA0AB.toInt()
    const val OFF = 0xFF2B2F39.toInt()
    const val SCRIM = 0xA0000000.toInt()
    const val HUD_BACK = 0x90101216.toInt()
}

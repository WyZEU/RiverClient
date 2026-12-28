package dev.wyz.river.core

import java.io.File

/*
  Everything the shared code needs from a Minecraft version. 1.8.9 and 1.16 each implement
  this once; the modules, menu and HUD editor never touch a Minecraft class.
*/

/** Drawing in scaled GUI pixels. */
interface Draw {
    val width: Int
    val height: Int
    fun fill(x: Int, y: Int, w: Int, h: Int, color: Int)
    fun text(text: String, x: Int, y: Int, color: Int, shadow: Boolean = true)
    fun textWidth(text: String): Int

    /** Draws [block] with (x, y) as its origin, scaled by [scale]. */
    fun at(x: Float, y: Float, scale: Float, block: () -> Unit)

    /** The item icon in armor slot [slot] (0 helmet to 3 boots, 4 main hand). */
    fun armorIcon(slot: Int, x: Int, y: Int)
}

class ArmorPiece(val slot: Int, val left: Int, val max: Int)

class Effect(val name: String, val level: Int, val ticks: Int)

enum class Input { FORWARD, LEFT, BACK, RIGHT, JUMP, ATTACK, USE }

interface Platform {
    val gameDir: File
    val minecraftVersion: String

    val fps: Int
    val screenOpen: Boolean

    /** The F3 screen is up; the HUD would sit on top of it. */
    val debugOpen: Boolean

    /** Milliseconds, or null when there is no server to ping. */
    val ping: Int?
    val server: String?
    val x: Double
    val y: Double
    val z: Double
    val yaw: Float
    val armor: List<ArmorPiece>
    val effects: List<Effect>

    /** Whether the game's own binding for [input] is held. */
    fun held(input: Input): Boolean

    /** Raw key state. Codes are this version's own (LWJGL 2 or GLFW). */
    fun keyDown(code: Int): Boolean
    fun keyName(code: Int): String
    val menuKey: Int
    val zoomKey: Int

    /** The key bound to sprint in the game's controls. */
    val sprintKey: Int
    fun setSprinting(held: Boolean)

    var gamma: Double
    fun copy(text: String)

    /** A line in chat that only the player sees. */
    fun notify(text: String)
    fun open(screen: RiverScreen)
}

/** A River screen. The version wraps it in one of its own GUI screens. */
abstract class RiverScreen {
    abstract fun draw(d: Draw, mouseX: Int, mouseY: Int)
    open fun click(mouseX: Int, mouseY: Int, button: Int) {}
    open fun drag(mouseX: Int, mouseY: Int) {}
    open fun release() {}

    /** [direction] is 1 for wheel up and -1 for wheel down. */
    open fun scroll(mouseX: Int, mouseY: Int, direction: Int) {}

    /** True when the key was used; otherwise the game handles it (Esc closes the screen). */
    open fun key(code: Int, escape: Boolean): Boolean = false
    open fun closed() {}
}

package dev.wyz.river.legacy

import com.mojang.blaze3d.platform.GlStateManager
import dev.wyz.river.core.ArmorPiece
import dev.wyz.river.core.Draw
import dev.wyz.river.core.Effect
import dev.wyz.river.core.Input
import dev.wyz.river.core.Platform
import dev.wyz.river.core.RiverScreen
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.MinecraftClient
import net.minecraft.client.gui.DrawableHelper
import net.minecraft.client.gui.screen.Screen
import net.minecraft.client.option.KeyBinding
import net.minecraft.client.render.DiffuseLighting
import net.minecraft.client.resource.language.I18n
import net.minecraft.client.util.Window
import net.minecraft.entity.effect.StatusEffect
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.item.Items
import net.minecraft.text.LiteralText
import org.lwjgl.input.Keyboard
import org.lwjgl.input.Mouse
import java.io.File

private val mc: MinecraftClient get() = MinecraftClient.getInstance()

/** 1.8.9 stores mouse buttons in key bindings as button - 100. */
private const val MOUSE = -100

private fun stack(slot: Int): ItemStack? {
    val inventory = mc.player?.inventory ?: return null
    // Vanilla keeps armor boots first.
    return if (slot < 4) inventory.armor[3 - slot] else inventory.mainHandStack
}

object LegacyPlatform : Platform {
    override val gameDir: File get() = FabricLoader.getInstance().gameDir.toFile()
    override val minecraftVersion: String get() = "1.8.9"

    override val fps: Int get() = MinecraftClient.getCurrentFps()
    override val screenOpen: Boolean get() = mc.currentScreen != null
    override val debugOpen: Boolean get() = mc.options.debugEnabled
    override val ping: Int?
        get() {
            if (mc.isInSingleplayer) return null
            val player = mc.player ?: return null
            return mc.networkHandler?.getPlayerListEntry(player.uuid)?.latency
        }
    override val server: String? get() = if (mc.isInSingleplayer) null else mc.currentServerEntry?.address
    override val x: Double get() = mc.player?.x ?: 0.0
    override val y: Double get() = mc.player?.y ?: 0.0
    override val z: Double get() = mc.player?.z ?: 0.0
    override val yaw: Float get() = mc.player?.yaw ?: 0f

    override val armor: List<ArmorPiece>
        get() = (0..4).mapNotNull { slot ->
            val item = stack(slot) ?: return@mapNotNull null
            when {
                item.isDamageable -> ArmorPiece(slot, item.maxDamage - item.damage, item.maxDamage)
                // Held blocks and food have no durability to report.
                slot < 4 -> ArmorPiece(slot, 0, 0)
                else -> null
            }
        }

    override val effects: List<Effect>
        get() = mc.player?.statusEffectInstances?.map {
            val name = I18n.translate(StatusEffect.STATUS_EFFECTS[it.effectId].translationKey)
            Effect(name, it.amplifier + 1, it.duration)
        } ?: emptyList()

    override fun held(input: Input): Boolean {
        val o = mc.options
        return when (input) {
            Input.FORWARD -> o.forwardKey
            Input.LEFT -> o.leftKey
            Input.BACK -> o.backKey
            Input.RIGHT -> o.rightKey
            Input.JUMP -> o.jumpKey
            Input.ATTACK -> o.attackKey
            Input.USE -> o.useKey
        }.isPressed
    }

    override fun keyDown(code: Int): Boolean = when {
        code in 1..255 -> Keyboard.isKeyDown(code)
        code in MOUSE..MOUSE + 15 -> Mouse.isButtonDown(code - MOUSE)
        else -> false
    }

    override fun keyName(code: Int): String = when {
        code in 1..255 -> Keyboard.getKeyName(code) ?: "Key $code"
        code in MOUSE..MOUSE + 15 -> "Mouse ${code - MOUSE + 1}"
        else -> "None"
    }

    override val menuKey: Int get() = Keyboard.KEY_RSHIFT
    override val zoomKey: Int get() = Keyboard.KEY_C
    override val sprintKey: Int get() = mc.options.sprintKey.code
    override fun setSprinting(held: Boolean) = KeyBinding.setKeyPressed(mc.options.sprintKey.code, held)

    override var gamma: Double
        get() = mc.options.gamma.toDouble()
        set(value) {
            mc.options.gamma = value.toFloat()
        }

    override fun copy(text: String) = Screen.setClipboard(text)

    override fun notify(text: String) {
        mc.player?.addMessage(LiteralText(text))
    }

    override fun open(screen: RiverScreen) = mc.setScreen(ScreenHost(screen))
}

object LegacyDraw : Draw {
    override val width: Int get() = Window(mc).width
    override val height: Int get() = Window(mc).height

    override fun fill(x: Int, y: Int, w: Int, h: Int, color: Int) = DrawableHelper.fill(x, y, x + w, y + h, color)

    override fun text(text: String, x: Int, y: Int, color: Int, shadow: Boolean) {
        if (shadow) mc.textRenderer.drawWithShadow(text, x.toFloat(), y.toFloat(), color)
        else mc.textRenderer.draw(text, x, y, color)
    }

    override fun textWidth(text: String): Int = mc.textRenderer.getStringWidth(text)

    override fun at(x: Float, y: Float, scale: Float, block: () -> Unit) {
        GlStateManager.pushMatrix()
        GlStateManager.translate(x, y, 0f)
        GlStateManager.scale(scale, scale, 1f)
        block()
        GlStateManager.popMatrix()
    }

    override fun armorIcon(slot: Int, x: Int, y: Int) {
        // The editor shows sample armor when none is worn.
        val item = stack(slot) ?: ItemStack(sample(slot))
        GlStateManager.enableRescaleNormal()
        GlStateManager.enableDepthTest()
        DiffuseLighting.enableNormally()
        mc.itemRenderer.renderInGuiWithOverrides(item, x, y)
        DiffuseLighting.disable()
        GlStateManager.disableDepthTest()
        GlStateManager.disableRescaleNormal()
        GlStateManager.color(1f, 1f, 1f, 1f)
    }

    private fun sample(slot: Int): Item = if (slot == 0) Items.DIAMOND_HELMET else Items.DIAMOND_CHESTPLATE
}

class ScreenHost(private val river: RiverScreen) : Screen() {
    override fun render(mouseX: Int, mouseY: Int, tickDelta: Float) = river.draw(LegacyDraw, mouseX, mouseY)

    override fun mouseClicked(mouseX: Int, mouseY: Int, button: Int) = river.click(mouseX, mouseY, button)

    override fun mouseDragged(mouseX: Int, mouseY: Int, button: Int, heldFor: Long) = river.drag(mouseX, mouseY)

    override fun mouseReleased(mouseX: Int, mouseY: Int, button: Int) = river.release()

    override fun handleMouse() {
        super.handleMouse()
        val wheel = Mouse.getEventDWheel()
        if (wheel == 0) return
        val mouseX = Mouse.getEventX() * width / client.width
        val mouseY = height - Mouse.getEventY() * height / client.height - 1
        river.scroll(mouseX, mouseY, if (wheel > 0) 1 else -1)
    }

    override fun keyPressed(character: Char, code: Int) {
        if (!river.key(code, code == Keyboard.KEY_ESCAPE)) super.keyPressed(character, code)
    }

    override fun removed() = river.closed()
    override fun shouldPauseGame(): Boolean = false
}

package dev.wyz.river.v116

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import dev.wyz.river.core.ArmorPiece
import dev.wyz.river.core.Draw
import dev.wyz.river.core.Effect
import dev.wyz.river.core.Input
import dev.wyz.river.core.Platform
import dev.wyz.river.core.RiverScreen
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiComponent
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.TextComponent
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW
import java.io.File

private val mc get() = Minecraft.getInstance()

/** Mouse buttons are stored below zero, so one Int covers both kinds of binding. */
private const val MOUSE = -100

private fun stack(slot: Int): ItemStack {
    val inventory = mc.player?.inventory ?: return ItemStack.EMPTY
    // Vanilla keeps armor boots first.
    return if (slot < 4) inventory.armor[3 - slot] else mc.player!!.mainHandItem
}

private fun code(mapping: KeyMapping): Int {
    val key = InputConstants.getKey(mapping.saveString())
    return if (key.type == InputConstants.Type.MOUSE) MOUSE + key.value else key.value
}

object Platform116 : Platform {
    override val gameDir: File get() = FabricLoader.getInstance().gameDir.toFile()
    override val minecraftVersion: String
        get() = FabricLoader.getInstance().getModContainer("minecraft").get().metadata.version.friendlyString

    override val fps: Int get() = mc.fpsString.substringBefore(' ').toIntOrNull() ?: 0
    override val screenOpen: Boolean get() = mc.screen != null
    override val debugOpen: Boolean get() = mc.options.renderDebug
    override val ping: Int?
        get() {
            if (mc.hasSingleplayerServer()) return null
            val player = mc.player ?: return null
            return mc.connection?.getPlayerInfo(player.uuid)?.latency
        }
    override val server: String? get() = if (mc.hasSingleplayerServer()) null else mc.currentServer?.ip
    override val x: Double get() = mc.player?.x ?: 0.0
    override val y: Double get() = mc.player?.y ?: 0.0
    override val z: Double get() = mc.player?.z ?: 0.0
    override val yaw: Float get() = mc.player?.yRot ?: 0f

    override val armor: List<ArmorPiece>
        get() = (0..4).mapNotNull { slot ->
            val item = stack(slot)
            when {
                item.isEmpty -> null
                item.isDamageableItem -> ArmorPiece(slot, item.maxDamage - item.damageValue, item.maxDamage)
                // Held blocks and food have no durability to report.
                slot < 4 -> ArmorPiece(slot, 0, 0)
                else -> null
            }
        }

    override val effects: List<Effect>
        get() = mc.player?.activeEffects?.map { Effect(it.effect.displayName.string, it.amplifier + 1, it.duration) } ?: emptyList()

    override fun held(input: Input): Boolean {
        val o = mc.options
        return when (input) {
            Input.FORWARD -> o.keyUp
            Input.LEFT -> o.keyLeft
            Input.BACK -> o.keyDown
            Input.RIGHT -> o.keyRight
            Input.JUMP -> o.keyJump
            Input.ATTACK -> o.keyAttack
            Input.USE -> o.keyUse
        }.isDown
    }

    override fun keyDown(code: Int): Boolean {
        val window = mc.window.window
        return when {
            code >= 32 -> InputConstants.isKeyDown(window, code)
            code <= MOUSE + 7 && code >= MOUSE -> GLFW.glfwGetMouseButton(window, code - MOUSE) == GLFW.GLFW_PRESS
            else -> false
        }
    }

    override fun keyName(code: Int): String = when {
        code >= 32 -> InputConstants.Type.KEYSYM.getOrCreate(code).displayName.string
        code >= MOUSE && code <= MOUSE + 7 -> InputConstants.Type.MOUSE.getOrCreate(code - MOUSE).displayName.string
        else -> "None"
    }

    override val menuKey: Int get() = GLFW.GLFW_KEY_RIGHT_SHIFT
    override val zoomKey: Int get() = GLFW.GLFW_KEY_C
    override val sprintKey: Int get() = code(mc.options.keySprint)

    override fun setSprinting(held: Boolean) {
        // With vanilla's own toggle on, every "pressed" flips the state; leave it to vanilla.
        if (!mc.options.toggleSprint) mc.options.keySprint.setDown(held)
    }

    override var gamma: Double
        get() = mc.options.gamma
        set(value) {
            mc.options.gamma = value
        }

    override fun copy(text: String) {
        mc.keyboardHandler.clipboard = text
    }

    override fun notify(text: String) {
        mc.player?.displayClientMessage(TextComponent(text), false)
    }

    override fun open(screen: RiverScreen) = mc.setScreen(ScreenHost(screen))
}

class Draw116(private val pose: PoseStack) : Draw {
    override val width: Int get() = mc.window.guiScaledWidth
    override val height: Int get() = mc.window.guiScaledHeight

    override fun fill(x: Int, y: Int, w: Int, h: Int, color: Int) = GuiComponent.fill(pose, x, y, x + w, y + h, color)

    override fun text(text: String, x: Int, y: Int, color: Int, shadow: Boolean) {
        if (shadow) mc.font.drawShadow(pose, text, x.toFloat(), y.toFloat(), color)
        else mc.font.draw(pose, text, x.toFloat(), y.toFloat(), color)
    }

    override fun textWidth(text: String): Int = mc.font.width(text)

    /*
      Through the GL matrix, not the PoseStack: 1.16 draws item icons with the GL matrix only,
      so a PoseStack transform would move the text and leave the icons behind.
    */
    override fun at(x: Float, y: Float, scale: Float, block: () -> Unit) {
        RenderSystem.pushMatrix()
        RenderSystem.translatef(x, y, 0f)
        RenderSystem.scalef(scale, scale, 1f)
        block()
        RenderSystem.popMatrix()
    }

    override fun armorIcon(slot: Int, x: Int, y: Int) {
        val item = stack(slot).takeUnless { it.isEmpty } ?: sample(slot)
        mc.itemRenderer.renderAndDecorateItem(item, x, y)
        RenderSystem.enableBlend()
    }

    /** Stands in while the HUD editor shows armor the player is not wearing. */
    private fun sample(slot: Int) = ItemStack(
        if (slot == 0) net.minecraft.world.item.Items.DIAMOND_HELMET else net.minecraft.world.item.Items.DIAMOND_CHESTPLATE
    )
}

class ScreenHost(private val river: RiverScreen) : Screen(TextComponent("River")) {
    override fun render(pose: PoseStack, mouseX: Int, mouseY: Int, partialTick: Float) =
        river.draw(Draw116(pose), mouseX, mouseY)

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        river.click(mouseX.toInt(), mouseY.toInt(), button)
        return true
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        river.drag(mouseX.toInt(), mouseY.toInt())
        return true
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        river.release()
        return true
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, amount: Double): Boolean {
        if (amount != 0.0) river.scroll(mouseX.toInt(), mouseY.toInt(), if (amount > 0) 1 else -1)
        return true
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean =
        river.key(keyCode, keyCode == GLFW.GLFW_KEY_ESCAPE) || super.keyPressed(keyCode, scanCode, modifiers)

    override fun removed() = river.closed()
    override fun isPauseScreen(): Boolean = false
}

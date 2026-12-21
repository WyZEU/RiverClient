package dev.wyz.clientcore.phone

import dev.globalphone.client.GlobalPhoneClient
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import net.minecraft.client.Minecraft
//? if >=26.2 {
/*import dev.wyz.clientcore.compat.*
*///?}
//? if >=26.3 {
/*import dev.wyz.clientcore.compat.GLFW
*///?} else {
import org.lwjgl.glfw.GLFW
//?}

/** The phone as a River module: on by default, its key opens it. Off means no phone and no calls. */
class PhoneModule : Module("phone", "Phone", "Calls and texts with River friends", ModuleCategory.UTILITY, "item:minecraft:echo_shard", 0, 0, true) {

    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override val keybindLabel: String = "Open phone"
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    // The key never toggles the module, it only opens the phone.
    override fun onKeybindPressed(client: Minecraft): Boolean {
        if (active && client.screen == null) GlobalPhoneClient.openPhone()
        return true
    }

    /** G until the player picks another key, or none. Called each tick, so a new profile gets it too. */
    fun defaultKey() {
        if (flag("key_set", false)) return
        keybind = GLFW.GLFW_KEY_G
        setFlag("key_set", true)
    }

    override fun resetModuleSettings() {
        super.resetModuleSettings()
        keybind = GLFW.GLFW_KEY_G
    }
}

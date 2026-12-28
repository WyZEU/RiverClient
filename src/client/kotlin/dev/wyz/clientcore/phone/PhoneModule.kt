package dev.wyz.clientcore.phone

import dev.globalphone.client.GlobalPhoneClient
import dev.globalphone.client.Textures
import dev.globalphone.client.Theme
import dev.globalphone.client.ui.PhoneOS
import dev.globalphone.client.ui.PhoneScreen
import dev.globalphone.core.PhoneConfig
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.ActionSetting
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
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

    // The same settings the phone has in its own Settings app, kept in the same file.
    override fun addModuleSettings(list: MutableList<Setting>) {
        val phone = GlobalPhoneClient.phone ?: return
        val config = phone.config

        fun change(edit: PhoneConfig.() -> Unit) {
            config.edit()
            config.clamp()
            config.save()
            PhoneOS.applyLook(config)
        }
        fun toggle(label: String, get: () -> Boolean, set: PhoneConfig.(Boolean) -> Unit) =
            list.add(BoolSetting(label, get, { value -> change { set(value) } }))
        fun choice(label: String, options: List<String>, get: () -> Int, set: PhoneConfig.(Int) -> Unit) =
            list.add(ChoiceSetting(label, options, { options[get().coerceIn(0, options.size - 1)] },
                { value -> change { set(options.indexOf(value).coerceAtLeast(0)) } }))
        fun percent(label: String, max: Int, get: () -> Float, set: PhoneConfig.(Float) -> Unit) =
            list.add(IntSetting(label, 0, max, { Math.round(get() * 100f) }, { value -> change { set(value / 100f) } }, "%"))

        list.add(SectionSetting("Look"))
        choice("Case", PhoneScreen.CASE_NAMES.toList(), { config.caseColor }, { caseColor = it })
        choice("Color", Theme.ACCENT_NAMES.toList(), { config.accent }, { accent = it })
        toggle("Dark mode", { config.darkMode }, { darkMode = it })
        choice("Home widget", listOf("Music", "World", "Off"), { config.homeWidget }, { homeWidget = it })
        choice("Clock", listOf("Large", "Small", "Off"), { config.clockStyle }, { clockStyle = it })
        choice("Icons", listOf("Rounded", "Circle", "Square"), { config.iconShape }, { iconShape = it })
        list.add(IntSetting("Size", 70, 130, { Math.round(config.uiScale * 100f) }, { value -> change { uiScale = value / 100f } }, "%"))
        toggle("Animations", { config.animations }, { animations = it })

        list.add(SectionSetting("In the game"))
        toggle("Hold it in your hand", { config.phoneInHand }, { phoneInHand = it })
        choice("Hand", listOf("Right", "Left"), { dev.globalphone.client.PhoneHand.shownHand() }, { phoneHand = it + 1 })
        toggle("Stay out during calls", { config.showCallPip }, { showCallPip = it })
        toggle("Friends see your phone", { config.showFriends }, { showFriends = it })

        list.add(SectionSetting("Notifications"))
        toggle("Notifications", { config.notifications }, { notifications = it })
        toggle("Do not disturb", { config.doNotDisturb }, { doNotDisturb = it })
        toggle("Message previews", { config.notificationPreviews }, { notificationPreviews = it })
        toggle("Friend online alerts", { config.contactOnlineAlerts }, { contactOnlineAlerts = it })
        percent("Notification volume", 100, { config.notificationVolume }, { notificationVolume = it })
        percent("Ringtone volume", 100, { config.ringtoneVolume }, { ringtoneVolume = it })
        percent("Call volume", 200, { config.callVolume }, { callVolume = it })

        list.add(SectionSetting("More"))
        list.add(ActionSetting("Wallpaper, sounds and devices", "Open") {
            GlobalPhoneClient.openPhone()
            if (config.betaNoticeAccepted) PhoneOS.get(phone).openApp(Textures.AppIcon.SETTINGS)
        })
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

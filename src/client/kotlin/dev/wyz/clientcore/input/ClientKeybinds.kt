package dev.wyz.clientcore.input

import dev.wyz.clientcore.RiverRuntime
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.ZoomModule
import dev.wyz.clientcore.safety.ServerSafety
import dev.wyz.clientcore.ui.screen.RiverFriendsScreen
import dev.wyz.clientcore.ui.screen.RiverHudEditorScreen
import dev.wyz.clientcore.ui.screen.RiverMenuScreen
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
//? if >=26.3 {
/*import dev.wyz.clientcore.compat.GLFW
*///?} else {
import org.lwjgl.glfw.GLFW
//?}
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?}

object ClientKeybinds {
    /** The key that opens the River menu: the one chosen under Keybinds, or Right Shift. */
    fun menuKey(): Int = RiverRuntime.config.menuKey.let { if (it >= 0) it else GLFW.GLFW_KEY_RIGHT_SHIFT }

    /**
     * Called when a River screen was closed with the menu key. The key is still down on the
     * next tick, and without this its release would open the menu again.
     */
    fun swallowMenuKey() {
        menuWasDown = true
        menuArmed = false
    }

    private const val socialKey = GLFW.GLFW_KEY_TAB
    private val moduleKeyState = HashMap<String, Boolean>()

    private var menuWasDown = false
    private var menuArmed = false
    private var socialTriggeredWhileMenuHeld = false
    /** The zoom key the frame reader was last set up for, so it is only rebuilt when it changes. */
    private var zoomKeyBound = Int.MIN_VALUE
    private var socialWasDown = false
    private var cinematicWasDown = false
    private var copyWasDown = false
    private var markWasDown = false
    private var profileWasDown = false

    fun initialize() = Unit

    /**
     * Switches to the profile after the active one, wrapping around, for a PvP setup and a
     * casual one on one key. Each profile is a whole config, so the key is carried into the
     * next profile when that one has none: otherwise the switch would be one way.
     */
    private fun nextProfile(client: Minecraft, key: Int) {
        val profiles = dev.wyz.clientcore.config.ConfigService.listProfiles()
        if (profiles.size < 2) {
            say(client, "Make a second profile in the River menu first")
            return
        }
        val active = dev.wyz.clientcore.config.ConfigService.activeProfile()
        val next = profiles[(profiles.indexOf(active) + 1).mod(profiles.size)]
        if (!RiverRuntime.switchProfile(next)) return
        if (RiverRuntime.config.profileKey < 0) {
            RiverRuntime.config.profileKey = key
            RiverRuntime.saveConfig()
        }
        say(client, "Profile: $next")
    }

    private fun say(client: Minecraft, text: String) {
        client.gui.chat.addMessage(
            Component.literal("[River] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(text).withStyle(ChatFormatting.GRAY))
        )
    }

    fun openMenu(client: Minecraft) {
        client.setScreen(RiverMenuScreen(client.screen))
    }

    fun openHudEditor(client: Minecraft) {
        client.setScreen(RiverHudEditorScreen(client.screen))
    }

    fun openFriends(client: Minecraft) {
        // Pressed while a message popup is up, it opens that conversation: the popup says
        // this is how to reply.
        client.setScreen(RiverFriendsScreen(client.screen, initialFriend = dev.wyz.clientcore.ui.FriendMessageToasts.recentSender()))
    }

    /**
     * Whether Left Shift + Tab is live right now. Split by context because that chord is
     * also sneak + player list: leaving it untouched on servers is a reasonable thing to
     * want, and wanting it in singleplayer where the list is useless is equally reasonable.
     */
    fun friendsKeyEnabled(client: Minecraft): Boolean {
        val config = RiverRuntime.config
        // Treat "no level yet" as singleplayer-ish; the main menu has no player list to clash with.
        val onServer = client.level != null && client.singleplayerServer == null
        return if (onServer) config.friendsKeyOnServers else config.friendsKeyInSingleplayer
    }

    fun tick(client: Minecraft) {
        PauseMenuLayout.tick(client)
        CursorGuard.tick(client)
//? if >=1.21.9 {
        val window = client.window.handle()
//?} else {
/*        val window = client.window.getWindow()
*///?}
        // Never react to raw keys while another screen is capturing input (chat, menus...).
        val typing = client.screen != null

        val menuDown = !typing && GLFW.glfwGetKey(window, menuKey()) == GLFW.GLFW_PRESS
        if (menuDown && !menuWasDown) {
            menuArmed = true
            socialTriggeredWhileMenuHeld = false
        }
        if (!menuDown && menuWasDown) {
            if (menuArmed && !socialTriggeredWhileMenuHeld) {
                openMenu(client)
            }
            menuArmed = false
            socialTriggeredWhileMenuHeld = false
        }
        menuWasDown = menuDown

        // Left Shift + Tab. Note this is sneak + player list, so on a server it fires
        // during ordinary play - that is what the per-context toggles below exist for.
        val leftShiftDown = !typing && GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
        val friendsKey = RiverRuntime.config.friendsKey.let { if (it >= 0) it else socialKey }
        val socialDown = leftShiftDown && GLFW.glfwGetKey(window, friendsKey) == GLFW.GLFW_PRESS
        if (socialDown && !socialWasDown) {
            // If Right Shift happens to be held too, don't also open the main menu on top
            // of the friends screen when it is released.
            if (menuDown) {
                socialTriggeredWhileMenuHeld = true
                menuArmed = false
            }
            if (friendsKeyEnabled(client)) {
                openFriends(client)
            }
        }
        socialWasDown = socialDown

        val cinematicKey = RiverRuntime.config.cinematicKey
        val cinematicDown = !typing && cinematicKey >= 0 && GLFW.glfwGetKey(window, cinematicKey) == GLFW.GLFW_PRESS
        if (cinematicDown && !cinematicWasDown) {
            ServerSafety.cinematicMode = !ServerSafety.cinematicMode
            RiverRuntime.saveConfig()
            val state = if (ServerSafety.cinematicMode) "on" else "off"
            client.gui.chat.addMessage(
                Component.literal("[River] ").withStyle(ChatFormatting.AQUA)
                    .append(Component.literal("Cinematic mode $state").withStyle(ChatFormatting.GRAY))
            )
        }
        cinematicWasDown = cinematicDown

        val profileKey = RiverRuntime.config.profileKey
        val profileDown = !typing && profileKey >= 0 && GLFW.glfwGetKey(window, profileKey) == GLFW.GLFW_PRESS
        if (profileDown && !profileWasDown) nextProfile(client, profileKey)
        profileWasDown = profileDown

        ModuleRegistry.all.forEach { module ->
            val keybind = module.keybind
            if (keybind < 0 || typing) {
                moduleKeyState[module.id] = false
                return@forEach
            }
            val down = GLFW.glfwGetKey(window, keybind) == GLFW.GLFW_PRESS
            val wasDown = moduleKeyState[module.id] == true
            if (down && !wasDown) {
                if (!module.onKeybindPressed(client)) {
                    module.enabled = !module.enabled
                }
            }
            moduleKeyState[module.id] = down
        }

        val coords = ModuleRegistry.get<dev.wyz.clientcore.module.impl.CoordinatesModule>("coordinates")
        val copyKey = coords?.copyKey() ?: -1
        val copyDown = !typing && copyKey >= 0 && GLFW.glfwGetKey(window, copyKey) == GLFW.GLFW_PRESS
        if (copyDown && !copyWasDown) coords?.copyPosition(client)
        copyWasDown = copyDown

        val waypoints = ModuleRegistry.get<dev.wyz.clientcore.module.impl.WaypointsModule>("waypoints")
        val markKey = if (waypoints?.active == true) waypoints.markKey() else -1
        val markDown = !typing && markKey >= 0 && GLFW.glfwGetKey(window, markKey) == GLFW.GLFW_PRESS
        if (markDown && !markWasDown) waypoints?.markLookedAt(client)
        markWasDown = markDown

        val zoom = ModuleRegistry.get<ZoomModule>("zoom")
        if (zoom != null && zoom.active) {
            val cfg = zoom.settingsNow()
            ZoomController.zoomFov = zoom.zoomFov()
            ZoomController.smooth = cfg.smooth
            ZoomController.scrollToZoom = cfg.scrollToZoom
            ZoomController.reduceSensitivity = cfg.reduceSensitivity
            ZoomController.toggle = cfg.toggle
            // The key itself is read every frame by ZoomController, not here at 20 ticks a second.
            val key = zoom.holdKey()
            if (key != zoomKeyBound) {
                zoomKeyBound = key
                ZoomController.keyDown = { client.screen == null && GLFW.glfwGetKey(window, key) == GLFW.GLFW_PRESS }
            }
            ZoomController.enabled = true
            // Opening a screen ends a toggled zoom, as it would a held one.
            if (typing && cfg.toggle) ZoomController.zooming = false
        } else {
            ZoomController.enabled = false
            ZoomController.zooming = false
        }
    }
}

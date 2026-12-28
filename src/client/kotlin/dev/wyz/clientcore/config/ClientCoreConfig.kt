package dev.wyz.clientcore.config

data class ClientCoreConfig(
    val modules: MutableMap<String, ModuleConfig> = mutableMapOf(),
    /** Accent theme key (see RiverTheme presets), or "custom". */
    var theme: String? = "river",
    /** The season whose theme was last switched on for this player, so it is only ever done once. */
    var seasonOffered: String? = null,
    /** The last year whose midnight fireworks were shown. */
    var newYearSeen: Int = 0,
    /** Gradient start hex (0xRRGGBB) used when [theme] is "custom". */
    var themeCustom: Int = 0x7A8CFF,
    /** Gradient end hex (0xRRGGBB) used when [theme] is "custom". Default matches
     *  the color the old single-color custom theme auto-derived from the start. */
    var themeCustomB: Int = 0xAD85FF,
    /** The menus' look: river-dark, river-light, minecraft-dark or minecraft-light. */
    var interfaceStyle: String? = "river-dark",
    /** Smooth hover and open animations in River's menus. */
    var uiAnimations: Boolean = true,
    /** The To-Do module's tasks. */
    var todo: MutableList<TodoItem>? = null,
    /** The Chat Window module's words. */
    var chatWords: MutableList<String>? = null,
    /** The Custom Text module's lines. */
    var customText: MutableList<String>? = null,
    /** The name Nick Hider shows instead of yours: a list of at most one, for its editor. */
    var nick: MutableList<String>? = null,
    /** Minecraft's exclusive full screen instead of River's borderless one, for recorders that need it. */
    var trueFullscreen: Boolean = false,
    /** River's main menu in place of vanilla's. */
    var riverMainMenu: Boolean = true,
    /** River's pause menu (your player in third person beside it) instead of vanilla's. */
    var riverPauseMenu: Boolean = true,
    /** Your own picture (config/river-client/backgrounds) behind River's main menu instead of the slideshow. */
    var customMenuBackground: Boolean = false,
    /** The pause menu swings the camera round to show your player. */
    var pauseCamera: Boolean = true,
    /** Inventory Tools buttons, each "/command" or "Label=/command". */
    var inventoryButtons: MutableList<String>? = null,
    /** Frosted glass behind River's panels, HUD and popups (see ui.Glass). */
    var glassEffect: Boolean = true,
    /** Right Shift uses the split module list unless this profile opts into preview cards. */
    var moduleCards: Boolean = false,
    /** Cinematic mode: hides every module and the watermark for clean footage. */
    var cinematicMode: Boolean = false,
    /** Watermark screen corner: 0=top-left, 1=top-right, 2=bottom-left, 3=bottom-right. */
    var watermarkCorner: Int = 3,
    /** GLFW key that toggles cinematic mode without opening the menu, -1 = unbound. */
    var cinematicKey: Int = -1,
    /** GLFW key that opens the River menu. -1 uses the default (Right Shift). */
    var menuKey: Int = -1,
    /** GLFW key that switches to the next profile (all modules and the HUD at once), -1 = unbound. */
    var profileKey: Int = -1,
    /** The one-time "how this menu works" note at the top of the River menu was closed. */
    var menuHintSeen: Boolean = false,
    /**
     * Left Shift + Tab opens the friends menu. Separately switchable per context because
     * that is also sneak + player list: on a server it fires during ordinary play, while
     * in singleplayer the player list is meaningless and the shortcut is free.
     */
    var friendsKeyInSingleplayer: Boolean = true,
    var friendsKeyOnServers: Boolean = true,
    /** GLFW key for the friends menu, held with Left Shift. -1 uses the default (Tab). */
    var friendsKey: Int = -1,
    /** Toast when a friend messages you while you are playing. */
    var friendsMessageToasts: Boolean = true,
    /** Let friends see which server you are on. Off by default - presence hashes it otherwise. */
    var friendsShareServer: Boolean = false,
    /** Module ids starred in the menu. */
    var favorites: MutableList<String>? = null,
    /** Server key -> client-side waypoints saved for that server/world. */
    var waypoints: MutableMap<String, MutableList<WaypointData>>? = null,
    /** Key-bound chat lines and commands. Shared across servers, like every client does it. */
    var macros: MutableList<MacroData>? = null
) {
    fun favoritesList(): MutableList<String> {
        if (favorites == null) favorites = mutableListOf()
        return favorites!!
    }

    fun waypointsMap(): MutableMap<String, MutableList<WaypointData>> {
        if (waypoints == null) waypoints = mutableMapOf()
        return waypoints!!
    }

    fun todoList(): MutableList<TodoItem> {
        if (todo == null) todo = mutableListOf()
        return todo!!
    }

    fun inventoryButtonList(): MutableList<String> {
        if (inventoryButtons == null) inventoryButtons = mutableListOf()
        return inventoryButtons!!
    }

    fun customTextList(): MutableList<String> {
        if (customText == null) customText = mutableListOf("FPS: {fps}", "Ping: {ping} ms")
        return customText!!
    }

    fun nickList(): MutableList<String> {
        if (nick == null) nick = mutableListOf()
        return nick!!
    }

    fun chatWordList(): MutableList<String> {
        if (chatWords == null) chatWords = mutableListOf()
        return chatWords!!
    }

    fun macrosList(): MutableList<MacroData> {
        if (macros == null) macros = mutableListOf()
        return macros!!
    }
}

data class TodoItem(var text: String = "", var done: Boolean = false, var fromLitematica: Boolean = false)

data class MacroData(
    /** GLFW key that fires it, -1 = not bound yet (added but still inert). */
    var key: Int = -1,
    /** What to send. A leading / makes it a command; " | " separates lines. */
    var text: String = "",
    /**
     * Off keeps the macro and its key in the list but stops it firing, so a bind can be
     * parked for a session without retyping it later.
     */
    var enabled: Boolean = true
)

data class WaypointData(
    var name: String = "Waypoint",
    var x: Int = 0,
    var y: Int = 64,
    var z: Int = 0,
    var dimension: String = "minecraft:overworld",
    /** Index into the shared waypoint color palette. */
    var color: Int = 0,
    /**
     * Hidden waypoints keep their position and stay in the manager, they just stop
     * rendering in the world - so you can silence a marker without losing the spot.
     * Defaults false so every existing saved waypoint stays visible after updating.
     */
    var hidden: Boolean = false
)

data class SharedHudStyle(
    var showBackground: Boolean = true,
    var backgroundOpacity: Int = 130,
    var showBorder: Boolean = false,
    var borderOpacity: Int = 160,
    var borderThickness: Int = 1,
    var padding: Int = 5,
    var spacing: Int = 2,
    var textShadow: Boolean = true,
    var layoutHorizontal: Boolean = true,
    /** Custom text color as 0xRRGGBB, or -1 to use the theme default. */
    var textColor: Int = -1,
    /** Custom accent color as 0xRRGGBB, or -1 to use the theme default. */
    var accentColor: Int = -1,
    /** Blurred world behind the background (needs the Glass effect setting on). */
    var glass: Boolean = true,
    /** Background color as 0xRRGGBB, or -1 for River's panel color. */
    var backgroundColor: Int = -1,
    /** Corner rounding in pixels, 0 for square. */
    var cornerRadius: Int = 0,
    /** Label color (the "FPS" in "FPS 240") as 0xRRGGBB, or -1 for the default. */
    var labelColor: Int = -1,
    var boldText: Boolean = false,
    /** Text in small capitals (see RiverText.small). */
    var smallCaps: Boolean = false
)

data class CrosshairSettings(
    var hideVanillaCrosshair: Boolean = true,
    var swapOnTarget: Boolean = false,
    var normalPreset: String = "cross_dot",
    var targetPreset: String = "classic",
    var showTop: Boolean = true,
    var showBottom: Boolean = true,
    var showLeft: Boolean = true,
    var showRight: Boolean = true,
    var showCenterDot: Boolean = true,
    var useOutline: Boolean = true,
    var dynamicAttackGap: Boolean = false,
    var tShape: Boolean = false,
    var gap: Int = 2,
    var length: Int = 4,
    var thickness: Int = 1,
    var dotSize: Int = 1,
    var outlineThickness: Int = 1,
    /** The drawn crosshair: 15x15 cells row by row, '1' filled. Empty until one is drawn. */
    var pixels: String = "",
    /** The drawing used while aiming at a player or mob, same layout as [pixels]. */
    var targetPixels: String = "",
    /** Vanilla's look: the crosshair inverts whatever is behind it instead of a set colour. */
    var invertColors: Boolean = false,
    var red: Int = 255,
    var green: Int = 255,
    var blue: Int = 255,
    var alpha: Int = 255,
    var outlineRed: Int = 18,
    var outlineGreen: Int = 18,
    var outlineBlue: Int = 18,
    var outlineAlpha: Int = 210,
    /**
     * Recolour while the crosshair is over a living entity - the "dynamic" colour every
     * other client has, and the one that actually tells you something mid-fight.
     */
    var targetColorEnabled: Boolean = true,
    var targetRed: Int = 255,
    var targetGreen: Int = 76,
    var targetBlue: Int = 76,
    var targetAlpha: Int = 255
)

data class CombatVisualsSettings(
    var lowFire: Boolean = true,
    var lowShield: Boolean = true
)

data class InventoryHudSettings(
    var showTitle: Boolean = true,
    var slotScalePercent: Int = 100,
    var showSlotBackgrounds: Boolean = true,
    var compactCountText: Boolean = false
)

data class ArmorHudSettings(
    var slotSize: Int = 20,
    var slotSpacing: Int = 1,
    var slotBackgroundOpacity: Int = 200,
    var borderOpacity: Int = 200,
    var borderThickness: Int = 1,
    var cornerRadius: Int = 0,
    var showDurability: Boolean = true,
    var durabilityThickness: Int = 2,
    /** Small remaining-durability number above the bar (hotbar-style HUD). */
    var showDurabilityNumbers: Boolean = true,
    /** Draw the durability numbers on the left side of the icons instead of the right. */
    var durabilityNumbersLeft: Boolean = true,
    /** "gold" = solid RuneScape-style gold (red when critical); "durability" = colour-graded by remaining %. */
    var numberStyle: String = "gold",
    /** Also list what is in your hands, after the four armour pieces. */
    var showHeldItems: Boolean = true,
    /** "70/324" instead of "70" - the remaining number alone hides how worn a piece is. */
    var showMaxDurability: Boolean = false,
    var showEmptySlots: Boolean = true,
    var showOuterBackground: Boolean = true,
    var outerBackgroundOpacity: Int = 100,
    var itemIconScalePercent: Int = 100,
    /** When remaining durability is at or below this percent, show a strong visual warning. */
    var warnDurabilityPercent: Int = 20,
    var warnVisual: Boolean = true,
    /** Play a short UI sound while any armor piece is in the warn zone (see interval). */
    var warnSound: Boolean = false,
    /** Minimum ticks between warning sounds while still low (20 = 1s). */
    var warnSoundIntervalTicks: Int = 35
)

data class NameTagSettings(
    var textShadow: Boolean = false
)

data class ZoomSettings(
    /** GLFW key held to zoom. Default: C. */
//? if >=26.3 {
    /*var holdKey: Int = 6,
*///?} else {
    var holdKey: Int = 67,
//?}
    var zoomFov: Int = 30,
    /** Ease in and out instead of snapping. */
    var smooth: Boolean = true,
    /** Scroll while zoomed to go further in or back out; resets when you let go. */
    var scrollToZoom: Boolean = true,
    /** Slow the mouse in step with the zoom so aim stays steady. */
    var reduceSensitivity: Boolean = true,
    /** Press once to zoom, again to stop, instead of holding. */
    var toggle: Boolean = false
)

data class FreelookSettings(
    /** GLFW key held to freelook. Default: Left Alt. */
//? if >=26.3 {
    /*var holdKey: Int = 226,
*///?} else {
    var holdKey: Int = 342,
//?}
    /** Press once to start looking around, again to stop, instead of holding. */
    var toggle: Boolean = false
)

data class ToggleSprintSettings(
    var showIndicator: Boolean = true,
    /** Tapping the sneak key toggles sneaking on and off. */
    var toggleSneak: Boolean = false
)

data class WaypointModuleSettings(
    var showWorldMarkers: Boolean = true,
    var deathWaypoints: Boolean = true,
)

data class ScoreboardSettings(
    var hideAll: Boolean = false,
    var hideNumbers: Boolean = true,
    var scalePercent: Int = 100
)

data class ChatTweaksSettings(
    var timestamps: Boolean = true,
    var mentionSound: Boolean = true,
    var longerHistory: Boolean = true,
    /** "gg" twice shows once as "gg [2x]" instead of two identical lines. */
    var stackRepeats: Boolean = true,
    /** The sender's face in front of their message (1.21.10 and later). */
    var chatHeads: Boolean = true,
    /** Keep chat and sent-message history when leaving a server (Chat Patches). */
    var keepBetweenServers: Boolean = true,
    /** Drops a line already shown in the last 30 seconds, even with other lines in between. */
    var hideSpam: Boolean = false,
    /** Drops lines with an invite link, a web address or a server IP. */
    var hideAds: Boolean = false,
    /** Drops lines with swearing or abuse. */
    var hideToxic: Boolean = false
)

data class PingSettings(
    var showInTab: Boolean = true
)

data class PotionHudSettings(
    /** "icons" (vanilla effect sprites + timer) or "text" (name + timer list). */
    var displayMode: String = "icons",
    var showTimer: Boolean = true,
    var showAmplifier: Boolean = true,
    /** Hide the vanilla effect icons in the top-right corner while this module runs. */
    var hideVanilla: Boolean = true,
    /** Blink expiring effects — faster the closer they are to running out. */
    var blinkExpiring: Boolean = true
)

data class ModuleConfig(
    var enabled: Boolean = true,
    var x: Int = 8,
    var y: Int = 8,
    /** False = position is managed by the auto-stacking HUD layout; true = user placed it. */
    var placed: Boolean = false,
    /**
     * Anchored position for placed elements: which screen third the element belongs to
     * (0 = left/top, 1 = center, 2 = right/bottom; -1 = not captured yet, legacy absolute
     * x/y) plus the offset from that anchor. Anchors make dragged layouts survive
     * resolution and GUI-scale changes - raw x/y did not.
     */
    var anchorH: Int = -1,
    var anchorV: Int = -1,
    var offsetX: Int = 0,
    var offsetY: Int = 0,
    var keybind: Int = -1,
    var scalePercent: Int = 100,
    var style: SharedHudStyle? = null,
    var armorHud: ArmorHudSettings? = null,
    var nameTag: NameTagSettings? = null,
    var crosshair: CrosshairSettings? = null,
    var combatVisuals: CombatVisualsSettings? = null,
    var inventoryHud: InventoryHudSettings? = null,
    var zoom: ZoomSettings? = null,
    var freelook: FreelookSettings? = null,
    var toggleSprint: ToggleSprintSettings? = null,
    var waypointsCfg: WaypointModuleSettings? = null,
    var potionHud: PotionHudSettings? = null,
    var scoreboard: ScoreboardSettings? = null,
    var chatTweaks: ChatTweaksSettings? = null,
    var ping: PingSettings? = null,
    /** Generic per-module scalar slots for simple modules (ints; bools stored as 0/1). */
    var scalars: MutableMap<String, Int>? = null
) {
    fun scalarMap(): MutableMap<String, Int> {
        if (scalars == null) scalars = mutableMapOf()
        return scalars!!
    }

    fun effectiveStyle(): SharedHudStyle = style ?: SharedHudStyle()
    fun effectiveArmorHud(): ArmorHudSettings = armorHud ?: ArmorHudSettings()
    fun effectiveNameTag(): NameTagSettings = nameTag ?: NameTagSettings()
    fun effectiveCrosshair(): CrosshairSettings = crosshair ?: CrosshairSettings()
    fun effectiveCombatVisuals(): CombatVisualsSettings = combatVisuals ?: CombatVisualsSettings()
    fun effectiveInventoryHud(): InventoryHudSettings = inventoryHud ?: InventoryHudSettings()
    fun effectiveZoom(): ZoomSettings = zoom ?: ZoomSettings()
    fun effectiveFreelook(): FreelookSettings = freelook ?: FreelookSettings()
    fun effectiveToggleSprint(): ToggleSprintSettings = toggleSprint ?: ToggleSprintSettings()
    fun effectiveWaypoints(): WaypointModuleSettings = waypointsCfg ?: WaypointModuleSettings()
    fun effectivePotionHud(): PotionHudSettings = potionHud ?: PotionHudSettings()
    fun effectiveScoreboard(): ScoreboardSettings = scoreboard ?: ScoreboardSettings()
    fun effectiveChatTweaks(): ChatTweaksSettings = chatTweaks ?: ChatTweaksSettings()
    fun effectivePing(): PingSettings = ping ?: PingSettings()
}

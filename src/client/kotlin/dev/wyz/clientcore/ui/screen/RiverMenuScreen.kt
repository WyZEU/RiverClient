package dev.wyz.clientcore.ui.screen

import dev.wyz.clientcore.RiverRuntime
import dev.wyz.clientcore.config.ConfigService
import dev.wyz.clientcore.config.ServerProfiles
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.net.RiverSocial
import dev.wyz.clientcore.safety.ServerSafety
import dev.wyz.clientcore.ui.ClientUi
import dev.wyz.clientcore.ui.PlayerHeads
import dev.wyz.clientcore.ui.RiverIcons
import dev.wyz.clientcore.ui.RiverText
import dev.wyz.clientcore.ui.RiverScreen
import dev.wyz.clientcore.ui.RiverTheme
import dev.wyz.clientcore.ui.Seasons
import dev.wyz.clientcore.ui.menu.RiverMainMenu
import dev.wyz.clientcore.ui.widget.SettingsPanel
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
//? if >=1.21.9 {
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
//?} else {
/**///?}
import net.minecraft.network.chat.Component
//? if >=26.3 {
/*import dev.wyz.clientcore.compat.GLFW
*///?} else {
import org.lwjgl.glfw.GLFW
//?}
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Right Shift: category tabs, a searchable list and an inline editor. */
class RiverMenuScreen(private val parent: Screen?, focusModule: Module? = null, openSettings: Boolean = false) : Screen(Component.literal("River Client")), RiverScreen {

    private enum class Page(val label: String, val icon: String, val category: ModuleCategory?) {
        FAVORITES("Favorites", "star", null),
        ALL("All modules", "grid", null),
        HUD("HUD", "monitor", ModuleCategory.HUD),
        VISUAL("Visual", "eye", ModuleCategory.VISUAL),
        GAMEPLAY("Gameplay", "compass", ModuleCategory.GAMEPLAY),
        UTILITY("Utility", "wrench", ModuleCategory.UTILITY),
        SETTINGS("Settings", "gear", null),
        KEYS("Keybinds", "keyboard", null)
    }

    private enum class ProfileEdit { NONE, CREATE, RENAME }

    private var page = when {
        openSettings -> Page.SETTINGS
        focusModule != null -> Page.entries.firstOrNull { it.category == focusModule.category } ?: Page.ALL
        else -> lastPage ?: Page.HUD
    }
    /** Filter the current category without affecting global search. */
    private var onlyOn = false
    private var contentHeight = 0
    private var scrollStep = 0
    private var browserColumns = 1

    private var searchText = ""
        set(value) {
            if (value != field) {
                scrollByPage[page] = 0
                resultIndex = 0
                showDetail = false
                revealResult = true
            }
            field = value
        }
    private var searchFocused = false
    private var resultIndex = 0
    private var revealResult = focusModule != null
    private var singlePane = false
    private var showDetail = focusModule != null
    private var resetUntil = 0L

    private var selectedModule: Module? = focusModule

    /** Whether the screen this was opened from was drawn behind it this frame. */
    private var parentShown = false

    /** The frame's partial tick, so a preview animates at the same rate as the HUD. */
    private var previewPartialTick = 0f
    private val settingsPanel = SettingsPanel { selectedModule?.settings() ?: emptyList() }

    private var profileEdit = ProfileEdit.NONE
    private var profileInput = ""
    private var profileRenameTarget = ""
    private var deleteArmedFor = ""
    private var deleteArmedAt = 0L
    private var capturingCinematicKey = false
    private var capturingFriendsKey = false
    private var profileFlash = ""
    private var profileFlashAt = 0L
    private var themeHexFocused = false
    private var themeHexInput = ""
    /** Which custom gradient stop the hex box + typing edits: 0 = start, 1 = end. */
    private var themeHexTarget = 0

    private class Hit(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val onClick: () -> Unit)

    private val hits = ArrayList<Hit>()
    private var panelRect: IntArray? = null

    private var panelBodyTop = 0
    private var panelBodyBottom = 0
    private var contentRect: IntArray = intArrayOf(0, 0, 0, 0)

    private fun hit(x: Int, y: Int, w: Int, h: Int, onClick: () -> Unit) {
        hits.add(Hit(x, y, x + w, y + h, onClick))
    }

    /** Hit region clipped to the scrollable content area so scrolled-out cards can't shadow the top bar. */
    private fun contentHit(x: Int, y: Int, w: Int, h: Int, onClick: () -> Unit) {
        val y1 = y.coerceAtLeast(contentRect[1])
        val y2 = (y + h).coerceAtMost(contentRect[3])
        if (y2 <= y1) return
        hits.add(Hit(x, y1, x + w, y2, onClick))
    }

//? if >=26.1 {
/*    override fun extractRenderState(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
*///?} else {
    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
//?}
        ClientUi.beginFrame()
        hits.clear()
        panelRect = null

        previewPartialTick = partialTick
        scrollStep = 0
        val compact = height < 400 || width < 610
        val pad = if (compact) 6 else 18
        val gap = if (compact) 5 else 8
        val w = min(896, width - 2 * pad)
        val h = min(494, height - 2 * pad)
        val x = (width - w) / 2
        val y = (height - h) / 2
        val topH = if (compact) 32 else 40
        val dockH = if (compact) 30 else 36
        val bodyY = y + topH + gap
        val bodyH = h - topH - dockH - gap * 2
        singlePane = w < 506
        drawTabs(g, x, y, w, topH, mouseX, mouseY)
        drawDock(g, x, y + h - dockH, w, dockH, mouseX, mouseY)
        if (page == Page.KEYS || page == Page.SETTINGS && searchText.isBlank()) {
            ClientUi.drawPanel(g, x, bodyY, w, bodyH, seeThrough = parentShown)
            RiverText.drawBold(g, font, page.label, x + 14, bodyY + 13, ClientUi.TEXT)
            drawSearch(g, x + w - min(w / 2, 214) - 10, bodyY + 5, min(w / 2, 214), mouseX, mouseY)
            val cy = bodyY + 34
            val ch = bodyH - 42
            contentRect = intArrayOf(x + 10, cy, x + w - 10, cy + ch)
            ClientUi.withScissor(g, x + 8, cy, x + w - 8, cy + ch) {
                if (page == Page.KEYS) drawKeysPage(g, x + 12, cy, w - 20, mouseX, mouseY)
                else drawSettingsPage(g, x + 12, cy, w - 20, ch, mouseX, mouseY)
            }
            drawScroll(g, x + w - 9, cy, ch)
            return
        }

        // A direct link can target settings nested inside another module (e.g. Lyrics).
        val linked = selectedModule?.takeIf { !it.showInMenu && searchText.isBlank() && !onlyOn }
        val modules = if (linked == null) visibleModules() else listOf(linked) + visibleModules()
        val current = when {
            modules.isEmpty() -> null
            searchFocused && searchText.isNotBlank() -> modules.getOrNull(resultIndex)?.takeUnless { it.comingSoon } ?: modules.firstOrNull { !it.comingSoon }
            selectedModule in modules -> selectedModule
            else -> modules.firstOrNull { !it.comingSoon }
        }
        if (current !== selectedModule) selectModule(current)
        if (current == null) showDetail = false
        // Preserve room for editing settings even when a third list column fits.
        val listW = when {
            singlePane || current == null -> w
            w >= 800 -> min(520, w - 312)
            w >= 596 -> min(w - 292, w * 56 / 100)
            else -> (w * 41 / 100).coerceAtLeast(192)
        }
        if (!singlePane || !showDetail) {
            drawBrowser(g, modules, x, bodyY, listW, bodyH, mouseX, mouseY)
        } else {
            contentRect = intArrayOf(0, 0, 0, 0)
        }
        if (current != null && (!singlePane || showDetail)) {
            val offset = if (singlePane) 0 else listW + gap
            drawEditor(g, current, x + offset, bodyY, w - offset, bodyH, mouseX, mouseY)
        }
    }

    private fun drawScroll(g: GuiGraphics, x: Int, y: Int, h: Int) {
        if (contentHeight <= h || h < 20) return
        val maxScroll = contentHeight - h
        val scroll = scrollByPage.getOrDefault(page, 0).coerceIn(0, maxScroll)
        scrollByPage[page] = scroll
        val thumb = maxOf(14, h * h / contentHeight)
        val top = y + (h - thumb) * scroll / maxScroll
        ClientUi.fillRounded(g, x, top, 2, thumb, 1, ClientUi.alpha(ClientUi.MUTED, 0.6f))
    }

    /** A text field's or keycap's well: darker than what it sits on. */
    private fun wellBg(): Int = if (ClientUi.lightUi) ClientUi.alpha(0xFF000000.toInt(), 0.06f)
    else if (ClientUi.glassFrame) ClientUi.alpha(0xFF000000.toInt(), 0.38f)
        else ClientUi.over(ClientUi.alpha(0xFF000000.toInt(), 0.32f), ClientUi.PANEL)

    private val categories = listOf(Page.ALL, Page.HUD, Page.VISUAL, Page.GAMEPLAY, Page.UTILITY, Page.FAVORITES)

    private fun drawTabs(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, mx: Int, my: Int) {
        ClientUi.drawPanel(g, x, y, w, h, seeThrough = parentShown)
        val mid = y + h / 2
        val brand = w >= 570
        val icons = w >= 496
        val start = x + if (brand) 112 else 34
        RiverMainMenu.drawBrand(g, x + 10, mid - 9, 18)
        if (brand) RiverText.drawBold(g, font, "River Client", x + 34, mid - 4, ClientUi.TEXT)
        val space = w - (start - x) - 34
        val tabW = min(94, space / categories.size)
        val left = start + (space - tabW * categories.size) / 2
        categories.forEachIndexed { index, entry ->
            val tx = left + index * tabW
            val selected = entry == page && searchText.isBlank()
            val over = mx in tx until tx + tabW && my in y until y + h
            val label = if (entry == Page.ALL) "All" else entry.label
            val textW = font.width(label)
            val useIcon = icons && textW + 22 <= tabW || textW + 4 > tabW
            val useText = textW + 4 <= tabW
            val group = (if (useText) textW else 0) + (if (!useIcon) 0 else if (useText) 16 else 11)
            var cursor = tx + (tabW - group) / 2
            val ink = if (selected || over) ClientUi.TEXT else ClientUi.MUTED
            if (selected || over) {
                ClientUi.fillRounded(g, tx + 1, y + 5, tabW - 2, h - 10, ClientUi.RADIUS_BUTTON,
                    if (selected) ClientUi.alpha(ClientUi.ACCENT_A, 0.28f) else ClientUi.alpha(ClientUi.LIFT, 0.08f))
            }
            if (useIcon) {
                RiverIcons.draw(g, entry.icon, cursor, mid - 5, 11, if (selected) ClientUi.ACCENT_B else ink)
                cursor += 16
            }
            if (useText) g.drawString(font, label, cursor, mid - 4, ink, false)
            hit(tx, y + 2, tabW - 1, h - 4) { switchPage(entry) }
        }
        val closeX = x + w - 30
        val closeOver = mx in closeX..closeX + 24 && my in mid - 12..mid + 12
        if (closeOver) ClientUi.fillRounded(g, closeX, mid - 12, 24, 24, ClientUi.RADIUS_BUTTON, ClientUi.PANEL_ALT)
        RiverIcons.draw(g, "x", closeX + 7, mid - 5, 10, if (closeOver) ClientUi.TEXT else ClientUi.MUTED)
        hit(closeX, mid - 12, 24, 24) { onClose() }
    }

    private fun drawDock(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, mx: Int, my: Int) {
        val showProfile = w >= 570
        val profileW = if (showProfile) 104 else 0
        val cell = min(90, (w - profileW - 12) / 5)
        val dockW = cell * 5 + profileW + 12
        val left = x + (w - dockW) / 2
        val mid = y + h / 2
        ClientUi.drawPanel(g, left, y, dockW, h, seeThrough = parentShown)
        if (showProfile) {
            val me = RiverSocial.selfName.ifEmpty { minecraft?.user?.name ?: "" }
            PlayerHeads.draw(g, RiverSocial.selfUuid, me, left + 10, mid - 9, 18)
            g.drawString(font, trim(me, 65), left + 34, mid - 9, ClientUi.TEXT, false)
            g.drawString(font, trim(ConfigService.activeProfile(), 65), left + 34, mid + 2, ClientUi.MUTED, false)
            g.fill(left + 103, y + 7, left + 104, y + h - 7, ClientUi.BORDER)
            hit(left + 2, y + 2, profileW, h - 4) { switchPage(Page.SETTINGS) }
        }
        fun action(i: Int, icon: String, label: String, active: Boolean = false, click: () -> Unit) {
            val bx = left + profileW + 6 + i * cell
            val hover = mx in bx until bx + cell && my in y until y + h
            if (hover || active || i == 0) ClientUi.fillRounded(g, bx + 1, y + 4, cell - 2, h - 8, ClientUi.RADIUS_BUTTON,
                ClientUi.alpha(if (active || i == 0) ClientUi.ACCENT_A else ClientUi.LIFT, if (active || hover) 0.24f else 0.14f))
            val iconW = if (font.width(label) + 22 <= cell) 17 else 0
            val text = trim(label, cell - iconW - 5)
            val tx = bx + (cell - font.width(text) - iconW) / 2
            val fg = if (active || hover || i == 0) ClientUi.TEXT else ClientUi.MUTED
            if (iconW > 0) RiverIcons.draw(g, icon, tx, mid - 5, 11, if (i == 0 || active) ClientUi.ACCENT_B else fg)
            g.drawString(font, text, tx + iconW, mid - 4, fg, false)
            if (i == 1 && (RiverSocial.unreadTotal > 0 || RiverSocial.requests.isNotEmpty()))
                ClientUi.fillRounded(g, bx + cell - 7, y + 5, 4, 4, 2, ClientUi.ACCENT_B)
            hit(bx, y + 2, cell - 1, h - 4, click)
        }
        action(0, "layout", "HUD Editor") { minecraft?.setScreen(RiverHudEditorScreen(this)) }
        action(1, "users", "Friends") { minecraft?.setScreen(RiverFriendsScreen(this)) }
        action(2, "shirt", "Cosmetics") { minecraft?.setScreen(RiverCosmeticsScreen(this)) }
        action(3, "keyboard", "Keybinds", page == Page.KEYS) { switchPage(Page.KEYS) }
        action(4, "gear", "Settings", page == Page.SETTINGS && searchText.isBlank()) { switchPage(Page.SETTINGS) }
    }

    private fun switchPage(target: Page) {
        selectModule(null)
        showDetail = false
        capturingCinematicKey = false
        capturingFriendsKey = false
        page = target
        onlyOn = false
        scrollByPage[target] = 0
        lastPage = target
        searchText = ""
        searchFocused = false
        profileEdit = ProfileEdit.NONE
        capturingKeyId = null
    }

    private fun drawSearch(g: GuiGraphics, sx: Int, sy: Int, searchW: Int, mouseX: Int, mouseY: Int) {
        val hovered = mouseX in sx..sx + searchW && mouseY in sy..sy + 24
        val line = if (searchFocused) ClientUi.ACCENT_B else if (hovered) ClientUi.MUTED else ClientUi.BORDER
        ClientUi.fillRounded(g, sx, sy, searchW, 24, ClientUi.RADIUS_BUTTON, wellBg())
        ClientUi.drawRoundedBorder(g, sx, sy, searchW, 24, ClientUi.RADIUS_BUTTON, line)
        RiverIcons.draw(g, "search", sx + 8, sy + 7, 10, if (searchFocused) ClientUi.ACCENT_B else ClientUi.MUTED)
        hit(sx, sy, searchW, 24) { searchFocused = true; revealResult = true }
        if (searchText.isEmpty() && !searchFocused) {
            val label = when {
                searchW < 124 -> "Search"
                page == Page.KEYS -> "Search keybinds"
                else -> "Search modules"
            }
            g.drawString(font, label, sx + 24, sy + 8, ClientUi.MUTED, false)
            if (searchW >= 160) {
                val shortcut = "Ctrl F"
                g.drawString(font, shortcut, sx + searchW - font.width(shortcut) - 9, sy + 8, ClientUi.MUTED, false)
            }
        } else {
            val shown = tail(searchText, max(10, searchW - 50))
            g.drawString(font, shown, sx + 24, sy + 8, ClientUi.TEXT, false)
            if (searchFocused && System.currentTimeMillis() / 530 % 2 == 0L) {
                val caretX = sx + 24 + font.width(shown) + 1
                g.fill(caretX, sy + 6, caretX + 1, sy + 18, ClientUi.TEXT)
            }
            if (searchText.isNotEmpty()) {
                val clearX = sx + searchW - 21
                RiverIcons.draw(g, "x", clearX + 5, sy + 8, 8, if (hovered && mouseX >= clearX) ClientUi.TEXT else ClientUi.MUTED)
                hit(clearX, sy, 21, 24) { searchText = ""; searchFocused = true }
            }
        }
    }

    private val catalog by lazy {
        ModuleRegistry.all.sortedWith(compareByDescending<Module> { it.id == "stats" }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName })
    }

    private fun pageModules(): List<Module> = catalog.filter { module ->
        module.showInMenu && when (page) {
            Page.FAVORITES -> module.favorite
            Page.ALL -> true
            Page.SETTINGS, Page.KEYS -> false
            else -> module.category == page.category
        }
    }

    private var lastQuery = ""
    private var matches = emptyList<Module>()

    private fun visibleModules(): List<Module> {
        val query = searchText.trim()
        if (query.isEmpty()) return if (onlyOn) pageModules().filter { it.enabled } else pageModules()
        if (query != lastQuery) {
            lastQuery = query
            val results = ModuleRegistry.search(query).toMutableSet()
            catalog.filterTo(results) { it.showInMenu && cardCaption(it).contains(query, ignoreCase = true) }
            matches = results.sortedWith(
                compareByDescending<Module> { it.displayName.equals(query, true) }
                    .thenByDescending { it.displayName.startsWith(query, true) }
                    .thenByDescending { it.displayName.contains(query, true) }
                    .thenBy { it.displayName.lowercase() }
            )
        }
        return matches
    }

    private fun selectModule(module: Module?) {
        if (selectedModule === module) return
        selectedModule = module
        settingsPanel.scrollToTop()
        settingsPanel.resetTransientState()
        resetUntil = 0L
    }

    private fun openPanelFor(module: Module) {
        selectModule(module)
        showDetail = true
        searchFocused = false
    }

    private fun drawBrowser(g: GuiGraphics, modules: List<Module>, x: Int, y: Int, w: Int, h: Int, mx: Int, my: Int) {
        ClientUi.drawPanel(g, x, y, w, h, seeThrough = parentShown)
        val searching = searchText.isNotBlank()
        val filter = when {
            searching -> if (modules.size == 1) "1 result" else modules.size.toString() + " results"
            onlyOn -> "Show all"
            w < 280 -> "Enabled"
            else -> "Enabled only"
        }
        val filterW = font.width(filter) + 18
        val fx = x + w - filterW - 8
        drawSearch(g, x + 8, y + 7, fx - x - 14, mx, my)
        val overFilter = !searching && mx in fx until fx + filterW && my in y + 7 until y + 31
        if (!searching) {
            val tint = if (onlyOn || overFilter) ClientUi.alpha(ClientUi.ACCENT_A, 0.24f) else ClientUi.alpha(ClientUi.LIFT, 0.07f)
            ClientUi.fillRounded(g, fx, y + 7, filterW, 24, ClientUi.RADIUS_BUTTON, tint)
            hit(fx, y + 7, filterW, 24) { onlyOn = !onlyOn; scrollByPage[page] = 0 }
        }
        g.drawString(font, filter, fx + 9, y + 15, if (overFilter || onlyOn) ClientUi.TEXT else ClientUi.MUTED, false)

        // Aim for whole rows. Only use three columns when two would need scrolling.
        val top = y + 37
        val available = h - 45
        val capacity = max(1, available / if (available < 150) 18 else 21)
        val cols = when {
            w >= 500 && modules.size > capacity * 2 -> 3
            w >= 304 -> 2
            else -> 1
        }
        browserColumns = cols
        val totalRows = (modules.size + cols - 1) / cols
        val rowH = min(28, available / totalRows.coerceIn(1, capacity))
        val viewH = available / rowH * rowH
        scrollStep = rowH
        val left = x + 6
        val gap = 7
        val rowW = (w - 15 - (cols - 1) * gap) / cols
        contentRect = intArrayOf(x, top, x + w, top + viewH)
        contentHeight = totalRows * rowH
        if (modules.isEmpty()) {
            val empty = when {
                searching -> "No matching modules"
                onlyOn -> "No enabled modules"
                else -> "Star a module to add it here"
            }
            val tx = x + (w - font.width(empty)) / 2
            g.drawString(font, empty, tx, top + viewH / 2 - 4, ClientUi.MUTED, false)
            return
        }
        val limit = max(0, contentHeight - viewH)
        var scroll = (scrollByPage.getOrDefault(page, 0) / rowH * rowH).coerceIn(0, limit)
        if (revealResult) {
            val selectedY = modules.indexOf(selectedModule).coerceAtLeast(0) / cols * rowH
            scroll = scroll.coerceIn(selectedY + rowH - viewH, selectedY).coerceIn(0, limit)
            revealResult = false
        }
        scrollByPage[page] = scroll
        val first = scroll / rowH * cols
        val end = min(modules.size, first + viewH / rowH * cols)
        for (col in 1 until cols) {
            val divider = left + col * (rowW + gap) - 4
            g.fill(divider, top + 2, divider + 1, top + min(viewH, contentHeight) - 2, ClientUi.alpha(ClientUi.MUTED, 0.16f))
        }
        ClientUi.withScissor(g, left, top, x + w - 7, top + viewH) {
            for (index in first until end) {
                val module = modules[index]
                val rowX = left + index % cols * (rowW + gap)
                val rowY = top + index / cols * rowH - scroll
                val mid = rowY + rowH / 2
                val over = mx in rowX until rowX + rowW && my in rowY until rowY + rowH && my in top until top + viewH
                val selected = selectedModule === module
                val tint = ClientUi.hover("browser:" + module.id, over)
                if (selected || tint > 0.01f) {
                    val bg = if (selected) ClientUi.alpha(ClientUi.ACCENT_A, 0.22f) else ClientUi.alpha(ClientUi.LIFT, 0.08f * tint)
                    ClientUi.fillRounded(g, rowX, rowY + 1, rowW, rowH - 2, ClientUi.RADIUS_BUTTON, bg)
                }
                if (selected) ClientUi.fillRounded(g, rowX, mid - 7, 2, 14, 1, ClientUi.ACCENT_B)
                val ink = when {
                    module.comingSoon -> ClientUi.DIM
                    module.enabled && !ServerSafety.allows(module) -> ClientUi.WARNING
                    selected || over || module.enabled -> ClientUi.TEXT
                    else -> ClientUi.MUTED
                }
                RiverIcons.draw(g, module.icon, rowX + 7, mid - 6, 12, if (selected) ClientUi.ACCENT_B else ink)
                val toggleX = rowX + rowW - 33
                val nameX = rowX + 24
                val name = trim(module.displayName, toggleX - 6 - nameX - if (module.favorite) 15 else 0)
                g.drawString(font, name, nameX, mid - 4, ink, false)
                if (module.favorite) RiverIcons.draw(g, "star", nameX + font.width(name) + 5, mid - 5, 10, 0xFFFFC14B.toInt())
                if (module.comingSoon) {
                    g.drawString(font, "Soon", toggleX, mid - 4, ClientUi.DIM, false)
                } else {
                    contentHit(rowX, rowY, rowW - 1, rowH - 1) { resultIndex = index; openPanelFor(module) }
                    ClientUi.drawCompactToggle(g, toggleX, mid - 6, module.enabled, over && mx >= toggleX - 4, module.id)
                    contentHit(toggleX - 4, rowY, 36, rowH - 1) { module.enabled = !module.enabled }
                }
            }
        }
        drawScroll(g, x + w - 6, top, viewH)
    }

    // Short alternatives for the narrow editor header.
    private fun cardCaption(module: Module): String = when (module.id) {
        "armor_hud" -> "Gear and durability"
        "chat_window" -> "Chat filtered by keyword"
        "cooldowns" -> "Item timers"
        "coordinates" -> "Position, biome and speed"
        "counters" -> "Item and combat counts"
        "custom_text" -> "Text with live values"
        "day_counter" -> "World age in days"
        "inventory_hud" -> "Live inventory preview"
        "keystrokes" -> "Keys and mouse clicks"
        "pack_display" -> "Active resource packs"
        "server_address" -> "Current server IP"
        "now_playing" -> "Song and lyrics"
        "totem_counter" -> "Totems and pops"
        "chat_tweaks" -> "Mentions and chat filters"
        "combat_visuals" -> "Fire and shield height"
        "auto_reconnect" -> "Rejoin after disconnects"
        "coords_copy" -> "Copy your position"
        "crosshair" -> "Pick or draw a crosshair"
        "fog" -> "Fog and color intensity"
        "freelook" -> "Look around while moving"
        "game_hud" -> "Style vanilla HUD elements"
        "hit_color" -> "Change the damage flash"
        "hurt_cam" -> "Reduce camera shake"
        "inventory_tools" -> "Slot animations and tools"
        "lyrics" -> "Live song lyrics"
        "macros" -> "Chat and command keys"
        "particles" -> "Hit effects and filters"
        "perspective" -> "Front view on a key"
        "sky_effects" -> "Aurora and shooting stars"
        "time_changer" -> "Local time of day"
        "performance" -> "Performance settings"
        "toggle_sprint" -> "Toggle sprint and sneak"
        "view_model" -> "Move held items"
        "watermark" -> "River logo in menus"
        "zoom" -> "Smooth scroll zoom"
        "block_outline" -> "Block highlight color"
        "container_preview" -> "Peek inside shulker boxes"
        "tiers" -> "Ranks on names and in tab"
        else -> module.description
    }

    private fun drawEditor(g: GuiGraphics, module: Module, x: Int, y: Int, w: Int, h: Int, mx: Int, my: Int) {
        ClientUi.drawPanel(g, x, y, w, h, seeThrough = parentShown)
        if (ClientUi.glassFrame) ClientUi.fillRounded(g, x, y, w, h, ClientUi.RADIUS_PANEL, ClientUi.alpha(ClientUi.PANEL_SOFT, 0.38f))
        panelRect = intArrayOf(x, y, x + w, y + h)
        val left = x + 14
        val tx = left + 31
        val switchX = x + w - 50
        val starX = switchX - 25
        val overStar = mx in starX - 5..starX + 16 && my in y + 14..y + 36
        val starInk = if (module.favorite) 0xFFFFC14B.toInt() else if (overStar) ClientUi.TEXT else ClientUi.MUTED
        RiverIcons.draw(g, "star", starX, y + 19, 12, starInk)
        hit(starX - 5, y + 14, 21, 22) { module.favorite = !module.favorite }
        ClientUi.drawMinimalToggle(g, switchX, y + 18, module.enabled, mx in switchX - 4..switchX + 38 && my in y + 14..y + 36, "detail:" + module.id)
        hit(switchX - 4, y + 14, 42, 22) { module.enabled = !module.enabled }

        RiverIcons.draw(g, module.icon, left, y + 15, 20, ClientUi.ACCENT_B)
        RiverText.drawBold(g, font, trim(module.displayName, starX - tx - 16), tx, y + 14, ClientUi.TEXT)
        val blocked = module.enabled && !ServerSafety.allows(module)
        val caption = when {
            blocked && ServerSafety.cinematicMode -> "Paused by cinematic mode"
            blocked -> "Disabled on this server"
            font.width(module.description) > starX - tx - 10 -> cardCaption(module)
            else -> module.description
        }
        g.drawString(font, trim(caption, starX - tx - 10), tx, y + 27, if (blocked) ClientUi.WARNING else ClientUi.MUTED, false)

        var cy = y + 49
        val client = minecraft
        val bounds = client?.let { module.previewBounds(it) }
        if (bounds != null && client != null && h >= 212) {
            val previewH = (h / 4).coerceIn(47, 96)
            drawModulePreview(g, client, module, bounds, left, cy, w - 28, previewH)
            cy += previewH + 8
        } else {
            g.fill(left, cy - 1, x + w - 14, cy, ClientUi.BORDER)
        }

        val footer = y + h - 33
        panelBodyTop = cy
        panelBodyBottom = footer - 3
        g.fill(left, footer, x + w - 14, footer + 1, ClientUi.alpha(ClientUi.BORDER, 0.8f))
        val armed = System.currentTimeMillis() < resetUntil
        val label = if (armed) "Confirm reset" else "Reset"
        val bw = font.width(label) + 18
        val bx = x + w - bw - 11
        val overReset = mx in bx..bx + bw && my in footer + 6..footer + 26
        ClientUi.drawFlatButton(g, font, bx, footer + 6, bw, 20, label, overReset, danger = armed)
        hit(bx, footer + 6, bw, 20) {
            if (System.currentTimeMillis() < resetUntil) {
                resetUntil = 0L
                module.resetModuleSettings()
                settingsPanel.resetTransientState()
                saveNow()
            } else resetUntil = System.currentTimeMillis() + 3000
        }
        if (singlePane) {
            ClientUi.drawFlatButton(g, font, left, footer + 6, 62, 20, "Back", mx in left..left + 62 && my in footer + 6..footer + 26)
            hit(left, footer + 6, 62, 20) { showDetail = false; settingsPanel.resetTransientState() }
        } else if (module.keybind >= 0) {
            RiverIcons.draw(g, "keyboard", left, footer + 11, 12, ClientUi.MUTED)
            val key = dev.wyz.clientcore.ui.widget.InputNames.keyName(module.keybind)
            g.drawString(font, key, left + 18, footer + 12, ClientUi.MUTED, false)
        }
        settingsPanel.render(g, font, x + 4, cy, w - 8, panelBodyBottom - cy, mx, my, y + 3, y + h - 3)
    }

    private fun insideEditor(mx: Double, my: Double): Boolean {
        val rect = panelRect ?: return false
        return mx >= rect[0] && mx < rect[2] && my >= rect[1] && my < rect[3]
    }

    private fun drawModulePreview(
        g: GuiGraphics,
        client: Minecraft,
        module: Module,
        bounds: IntArray,
        x: Int,
        y: Int,
        w: Int,
        h: Int
    ) {
        ClientUi.fillRoundedGradient(g, x, y, w, h, ClientUi.RADIUS_CARD,
            ClientUi.over(ClientUi.alpha(ClientUi.ACCENT_A, 0.16f), ClientUi.PANEL), ClientUi.PANEL)
        val dot = ClientUi.alpha(ClientUi.MUTED, 0.18f)
        for (dy in 8 until h - 4 step 12) {
            for (dx in 8 until w - 4 step 12) g.fill(x + dx, y + dy, x + dx + 1, y + dy + 1, dot)
        }

        val bw = bounds[2].coerceAtLeast(1)
        val bh = bounds[3].coerceAtLeast(1)
        // Fits what is there, then stays inside a range: a one-pixel crosshair blown up
        // to fill the box would be a lie about its size, and so would a shrunken HUD.
        val fit = min((w - 14).toFloat() / bw, (h - 14).toFloat() / bh)
        // Whole-number scale and a whole-pixel offset when enlarging: at 1.7x a one-pixel
        // line lands on one screen pixel here and two there, which is what made the
        // crosshair preview look mangled.
        val scale = if (fit >= 1f) floor(fit.coerceAtMost(2.5f)) else fit.coerceAtLeast(0.4f)
        val dx = ((x + w / 2f) - (bounds[0] + bw / 2f) * scale).roundToInt().toFloat()
        val dy = ((y + h / 2f) - (bounds[1] + bh / 2f) * scale).roundToInt().toFloat()

        ClientUi.withScissor(g, x + 1, y + 1, x + w - 1, y + h - 1) {
            ClientUi.withTransform(g, dx, dy, scale) {
                val wasMenu = ClientUi.menuFrame
                ClientUi.menuFrame = false
                try {
                    module.renderScaled(g) { module.renderEditorPreview(client, g, previewPartialTick) }
                } finally {
                    ClientUi.menuFrame = wasMenu
                }
            }
        }
    }

    // ------------------------------------------------------------------ settings page

    /*
      Every card on this page used to invent its own geometry: toggles on 20px rows in one
      card and 22px in the next, labels sitting at +4 or +5 depending on who wrote them,
      hit regions stopping at w - 60 in some rows and running the full width in others.
      Nothing lined up vertically, which is what made the page look untidy even though each
      card on its own was fine.

      These are the numbers SettingsPanel already uses for module settings, so the two
      surfaces now share one vocabulary rather than drifting apart.
    */
    private object Metrics {
        /** Card inner padding. Content spans x + PAD to x + w - PAD. */
        const val PAD = 12
        /** A card's header: icon tile, title and the hairline under them. */
        const val HEADER_ROW = 36
        /** A label-plus-toggle row, matching SettingsPanel's BoolSetting. */
        const val TOGGLE_ROW = 20
        /** A row holding a boxed control (keybind, hex field, dropdown). */
        const val CONTROL_ROW = 22
        /** Height of a boxed control inside a CONTROL_ROW. */
        const val BOX_H = 18
        /** Distance from the content's right edge to a toggle's left edge. */
        const val TOGGLE_INSET = 34
        /** A line of explanatory text under a section header. */
        const val NOTE_ROW = 18
        /** Gap between cards. */
        const val CARD_GAP = 8
        /** Below this width the page is one column of cards rather than two. */
        const val TWO_COLUMNS_FROM = 600
    }

    private fun drawSettingsPage(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int) {
        val scroll = scrollByPage.getOrDefault(page, 0)
        val top = y + 4 - scroll

        /*
          Ordered by how often it is reached rather than by when it was written, so profiles
          no longer sit between the user and the settings they actually came here to change.
          On a wide window the cards sit in two columns - the look of the client on the
          left, how it behaves on the right - instead of one column of cards stretched
          to twice the width their rows need.
        */
        if (w >= Metrics.TWO_COLUMNS_FROM) {
            val colW = (w - 10 - Metrics.CARD_GAP) / 2
            var left = drawThemeCard(g, x, top, colW, mouseX, mouseY)
            left = drawCinematicCard(g, x, left + Metrics.CARD_GAP, colW, mouseX, mouseY)
            val rightX = x + colW + Metrics.CARD_GAP
            var right = drawFriendsCard(g, rightX, top, colW, mouseX, mouseY)
            right = drawProfilesCard(g, rightX, right + Metrics.CARD_GAP, colW, mouseX, mouseY)
            contentHeight = max(left, right) - top + 12
        } else {
            val cardW = w - 10
            var cy = drawThemeCard(g, x, top, cardW, mouseX, mouseY)
            cy = drawCinematicCard(g, x, cy + Metrics.CARD_GAP, cardW, mouseX, mouseY)
            cy = drawFriendsCard(g, x, cy + Metrics.CARD_GAP, cardW, mouseX, mouseY)
            cy = drawProfilesCard(g, x, cy + Metrics.CARD_GAP, cardW, mouseX, mouseY)
            contentHeight = cy - top + 12
        }
    }

    /** A card's header: the icon, the title, and a hairline across the card. */
    private fun sectionHeader(g: GuiGraphics, icon: String, title: String, x: Int, y: Int, w: Int): Int {
        val tileX = x + Metrics.PAD
        val tileY = y + 8
        RiverIcons.draw(g, icon, tileX, tileY + 4, 10, ClientUi.ACCENT_B)
        RiverText.drawBold(g, font, title, tileX + 16, y + 13, ClientUi.TEXT)
        g.fill(x + 1, y + 31, x + w - 1, y + 32, ClientUi.alpha(ClientUi.BORDER, 0.8f))
        return y + Metrics.HEADER_ROW
    }

    /** Explanatory line under a header. Trimmed to the card so long copy cannot overhang it. */
    private fun noteLine(g: GuiGraphics, x: Int, cy: Int, w: Int, text: String): Int {
        g.drawString(font, trim(text, w - Metrics.PAD * 2), x + Metrics.PAD, cy + 2, ClientUi.DIM, false)
        return cy + Metrics.NOTE_ROW
    }

    /** A button on a card: outlined, since a filled one in the card's own colour disappears. */
    private fun outlineButton(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, label: String, hovered: Boolean, primary: Boolean = false) {
        val anim = ClientUi.hover("obtn:$label", hovered)
        if (primary) {
            g.fill(x, y, x + w, y + h, ClientUi.mix(ClientUi.ACCENT_A, ClientUi.over(ClientUi.alpha(ClientUi.LIFT, 0.14f), ClientUi.ACCENT_A), anim))
            g.fill(x, y, x + w, y + 1, ClientUi.alpha(ClientUi.LIFT, 0.14f))
        } else {
            g.fill(x, y, x + w, y + h, ClientUi.alpha(ClientUi.LIFT, 0.03f + 0.05f * anim))
            ClientUi.drawRoundedBorder(g, x, y, w, h, 0, ClientUi.mix(ClientUi.BORDER, ClientUi.over(ClientUi.alpha(ClientUi.LIFT, 0.18f), ClientUi.BORDER), anim))
        }
        val shown = trim(label, w - 6)
        g.drawString(font, shown, x + (w - font.width(shown)) / 2, y + (h - 8) / 2, if (primary || hovered) ClientUi.TEXT else ClientUi.MUTED, false)
    }

    /** The lift a settings row takes under the cursor, the same one the friends list uses. */
    private fun rowHover(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, anim: Float) {
        if (anim > 0.01f) g.fill(x, y, x + w, y + h, ClientUi.alpha(ClientUi.LIFT, 0.04f * anim))
    }

    /**
     * Label on the left, toggle on the right, the whole row clickable.
     *
     * The row being clickable end to end is the reason this is shared: the cards used to
     * cut their hit regions at various widths, so on some rows the gap between the label
     * and the toggle did nothing when clicked and on others it worked.
     */
    private fun toggleRow(
        g: GuiGraphics,
        x: Int,
        cy: Int,
        w: Int,
        mouseX: Int,
        mouseY: Int,
        label: String,
        value: Boolean,
        id: String,
        onToggle: () -> Unit
    ): Int {
        val rowX = x + Metrics.PAD
        val rowW = w - Metrics.PAD * 2
        val hovered = mouseX in rowX..(rowX + rowW) && mouseY in cy..(cy + Metrics.TOGGLE_ROW - 2)
        rowHover(g, rowX - 4, cy - 1, rowW + 8, Metrics.TOGGLE_ROW, ClientUi.hover("row:$id", hovered))
        g.drawString(
            font,
            trim(label, rowW - 44),
            rowX,
            cy + 5,
            if (value || hovered) ClientUi.TEXT else ClientUi.MUTED,
            false
        )
        ClientUi.drawMinimalToggle(g, rowX + rowW - Metrics.TOGGLE_INSET, cy + 2, value, hovered, id = id)
        contentHit(rowX, cy, rowW, Metrics.TOGGLE_ROW - 2) { onToggle() }
        return cy + Metrics.TOGGLE_ROW
    }

    /** Label on the left, a keycap on the right that listens for the next key when clicked. */
    private fun keybindRow(
        g: GuiGraphics,
        x: Int,
        cy: Int,
        w: Int,
        mouseX: Int,
        mouseY: Int,
        label: String,
        keyLabel: String,
        capturing: Boolean,
        id: String,
        onClick: () -> Unit
    ): Int {
        val rowX = x + Metrics.PAD
        val rowW = w - Metrics.PAD * 2
        val boxW = 78
        val boxX = rowX + rowW - boxW
        // While it waits for a key, the row says how to leave it empty.
        val caption = if (capturing) "Esc clears" else label
        g.drawString(font, trim(caption, rowW - boxW - 8), rowX, cy + 5, if (capturing) ClientUi.ACCENT_B else ClientUi.TEXT, false)
        val hovered = mouseX in boxX..(boxX + boxW) && mouseY in cy..(cy + Metrics.BOX_H)
        val anim = ClientUi.hover(id, hovered)
        g.fill(boxX, cy, boxX + boxW, cy + Metrics.BOX_H, wellBg())
        ClientUi.drawRoundedBorder(
            g, boxX, cy, boxW, Metrics.BOX_H, 0,
            if (capturing) ClientUi.alpha(ClientUi.ACCENT_B, 0.85f)
            else ClientUi.mix(ClientUi.BORDER, ClientUi.over(ClientUi.alpha(ClientUi.LIFT, 0.16f), ClientUi.BORDER), anim)
        )
        val shown = trim(keyLabel, boxW - 12)
        g.drawString(
            font,
            shown,
            boxX + (boxW - font.width(shown)) / 2,
            cy + 5,
            if (capturing) ClientUi.ACCENT_B else ClientUi.TEXT,
            false
        )
        contentHit(boxX, cy, boxW, Metrics.BOX_H) { onClick() }
        return cy + Metrics.CONTROL_ROW
    }

    // ------------------------------------------------------------------ keybinds page

    /** One rebindable key. [fallback] is what an unset (-1) one does, -1 when that is nothing. */
    private class KeyRow(val id: String, val label: String, val fallback: Int, val get: () -> Int, val set: (Int) -> Unit) {
        fun key(): Int = get().let { if (it >= 0) it else fallback }
    }

    private var capturingKeyId: String? = null
    /** The key just bound also arrives as a typed letter; that letter must not start a search. */
    private var swallowChar = false

    private fun clientKeyRows(): List<KeyRow> {
        val c = RiverRuntime.config
        return listOf(
            KeyRow("menu", "Open menu", GLFW.GLFW_KEY_RIGHT_SHIFT, { c.menuKey }, { c.menuKey = it }),
            KeyRow("friends", "Friends, with Left Shift", GLFW.GLFW_KEY_TAB, { c.friendsKey }, { c.friendsKey = it }),
            KeyRow("cinematic", "Cinematic mode", -1, { c.cinematicKey }, { c.cinematicKey = it }),
            KeyRow("profile", "Next profile", -1, { c.profileKey }, { c.profileKey = it })
        )
    }

    /** Every key a module has: its toggle key and any other (the zoom key, the freelook key). */
    private val moduleKeyRows: List<KeyRow> by lazy {
        ModuleRegistry.all.filter { it.showInMenu }.sortedBy { it.displayName }.flatMap { m ->
            val binds = m.settings().filterIsInstance<dev.wyz.clientcore.module.settings.KeybindSetting>()
            binds.mapIndexed { i, setting ->
                val label = when {
                    setting.label == "Toggle key" -> if (binds.size == 1) m.displayName else "Toggle " + m.displayName
                    setting.label.startsWith(m.displayName, ignoreCase = true) -> setting.label
                    else -> m.displayName + ": " + setting.label
                }
                KeyRow("m:" + m.id + ":" + i, label, -1, setting.get, setting.set)
            }
        }
    }

    private fun drawKeysPage(g: GuiGraphics, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int) {
        val top = y + 4 - scrollByPage.getOrDefault(page, 0)
        val cardW = w - 10
        val client = clientKeyRows()
        // How many binds sit on each key, so the ones that clash can be marked. The friends
        // key is a chord with Left Shift and does not clash with a plain key.
        val used = HashMap<Int, Int>()
        for (row in client + moduleKeyRows) {
            val k = row.key()
            if (row.id != "friends" && k >= 0) used.merge(k, 1, Int::plus)
        }
        val cols = if (w >= Metrics.TWO_COLUMNS_FROM) 2 else 1
        val query = searchText.trim()
        fun matches(row: KeyRow): Boolean = query.isEmpty() || row.label.contains(query, ignoreCase = true) ||
            (row.key() >= 0 && dev.wyz.clientcore.ui.widget.InputNames.keyName(row.key()).equals(query, ignoreCase = true))
        val general = client.filter(::matches)
        val modules = moduleKeyRows.filter(::matches)
        var cy = top
        if (general.isNotEmpty()) cy = keyCard(g, "gear", "River", general, x, cy, cardW, 1, used, mouseX, mouseY)
        if (modules.isNotEmpty()) {
            if (cy != top) cy += Metrics.CARD_GAP
            cy = keyCard(g, "grid", "Modules", modules, x, cy, cardW, cols, used, mouseX, mouseY)
        }
        if (cy == top) {
            val empty = "No matching keybinds"
            g.drawString(font, empty, x + (w - font.width(empty)) / 2, y + 32, ClientUi.MUTED, false)
        }
        contentHeight = cy - top + 12
    }

    private fun keyCard(
        g: GuiGraphics, icon: String, title: String, rows: List<KeyRow>, x: Int, y: Int, w: Int, cols: Int,
        used: Map<Int, Int>, mouseX: Int, mouseY: Int
    ): Int {
        val perCol = max(1, (rows.size + cols - 1) / cols)
        val cardH = Metrics.HEADER_ROW + perCol * Metrics.CONTROL_ROW + 8
        ClientUi.drawSectionCard(g, x, y, w, cardH)
        val bodyY = sectionHeader(g, icon, title, x, y, w)
        val colW = w / cols
        rows.forEachIndexed { i, row ->
            val cy = bodyY + (i % perCol) * Metrics.CONTROL_ROW
            // The module list is long: rows scrolled out of view are not drawn.
            if (cy + Metrics.CONTROL_ROW < contentRect[1] || cy > contentRect[3]) return@forEachIndexed
            keyRow(g, row, x + (i / perCol) * colW, cy, colW, used, mouseX, mouseY)
        }
        return y + cardH
    }

    private fun keyRow(g: GuiGraphics, row: KeyRow, x: Int, cy: Int, w: Int, used: Map<Int, Int>, mouseX: Int, mouseY: Int) {
        val rowX = x + Metrics.PAD
        val rowW = w - Metrics.PAD * 2
        val boxW = 78
        val boxX = rowX + rowW - boxW
        val capturing = capturingKeyId == row.id
        val key = row.key()
        val clash = row.id != "friends" && key >= 0 && (used[key] ?: 0) > 1
        val label = if (capturing) row.label + (if (row.fallback >= 0) " (Esc resets)" else " (Esc clears)") else row.label
        val ink = if (capturing) ClientUi.ACCENT_B else if (key >= 0) ClientUi.TEXT else ClientUi.MUTED
        g.drawString(font, trim(label, rowW - boxW - 8), rowX, cy + 5, ink, false)
        val hovered = mouseX in boxX..(boxX + boxW) && mouseY in cy..(cy + Metrics.BOX_H) && mouseY in contentRect[1]..contentRect[3]
        val anim = ClientUi.hover("key:${row.id}", hovered)
        g.fill(boxX, cy, boxX + boxW, cy + Metrics.BOX_H, wellBg())
        ClientUi.drawRoundedBorder(
            g, boxX, cy, boxW, Metrics.BOX_H, 0,
            if (capturing) ClientUi.alpha(ClientUi.ACCENT_B, 0.85f)
            else if (clash) ClientUi.alpha(ClientUi.WARNING, 0.7f)
            else ClientUi.mix(ClientUi.BORDER, ClientUi.over(ClientUi.alpha(ClientUi.LIFT, 0.16f), ClientUi.BORDER), anim)
        )
        val shown = trim(if (capturing) "press a key" else dev.wyz.clientcore.ui.widget.InputNames.keyName(key), boxW - 12)
        g.drawString(
            font, shown, boxX + (boxW - font.width(shown)) / 2, cy + 5,
            if (capturing) ClientUi.ACCENT_B else if (key < 0) ClientUi.DIM else ClientUi.TEXT, false
        )
        contentHit(boxX, cy, boxW, Metrics.BOX_H) { capturingKeyId = if (capturing) null else row.id }
    }

    private fun drawProfilesCard(g: GuiGraphics, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int): Int {
        val profiles = ConfigService.listProfiles()
        val editing = profileEdit != ProfileEdit.NONE
        val rows = profiles.size + 1 + (if (editing) 1 else 0)
        val cardH = Metrics.HEADER_ROW + rows * 24 + 23
        ClientUi.drawSectionCard(g, x, y, w, cardH)
        var cy = sectionHeader(g, "folder", "Profiles", x, y, w)

        val active = ConfigService.activeProfile()
        profiles.forEach { name ->
            val rowX = x + 10
            val rowW = w - 20
            val isActive = name == active
            val hovered = mouseX in rowX..(rowX + rowW) && mouseY in cy..(cy + 20)
            // The active profile reads like the selected friend: an accent wash with a bar on
            // its edge. Washes rather than solid rows, so they sit on the card's glass.
            val rowAnim = ClientUi.hover("prow:$name", hovered)
            if (isActive) {
                g.fill(rowX, cy, rowX + rowW, cy + 20, ClientUi.alpha(ClientUi.ACCENT_A, 0.18f + 0.06f * rowAnim))
                g.fill(rowX, cy, rowX + 2, cy + 20, ClientUi.ACCENT_A)
                g.fill(rowX + 7, cy + 8, rowX + 11, cy + 12, ClientUi.POSITIVE)
            } else {
                rowHover(g, rowX, cy, rowW, 20, rowAnim)
            }
            g.drawString(font, trim(name, rowW - 150), rowX + 16, cy + 6, if (isActive) ClientUi.TEXT else ClientUi.MUTED, isActive)
            // Servers this profile switches in on, after the name.
            val hosts = ServerProfiles.hostsFor(name)
            if (hosts.isNotEmpty()) {
                val hx = rowX + 16 + font.width(trim(name, rowW - 150)) + 8
                g.drawString(font, trim(hosts.joinToString(", "), rowX + rowW - 124 - hx), hx, cy + 6, ClientUi.DIM, false)
            }

            var bx = rowX + rowW - 18
            // delete (not for active / last)
            if (!isActive && profiles.size > 1) {
                val armed = deleteArmedFor == name && System.currentTimeMillis() - deleteArmedAt < 3000
                RiverIcons.draw(g, "trash", bx, cy + 4, 11, if (armed) 0xFFFF6B6B.toInt() else ClientUi.DIM)
                if (armed) g.drawString(font, "sure?", bx - 30, cy + 6, 0xFFFF6B6B.toInt(), true)
                val bxx = bx
                contentHit(bxx - 2, cy + 2, 16, 16) {
                    if (deleteArmedFor == name && System.currentTimeMillis() - deleteArmedAt < 3000) {
                        ConfigService.deleteProfile(name)
                        deleteArmedFor = ""
                    } else {
                        deleteArmedFor = name
                        deleteArmedAt = System.currentTimeMillis()
                    }
                }
                bx -= 20
            }
            // duplicate
            RiverIcons.draw(g, "copy", bx, cy + 4, 11, ClientUi.DIM)
            run {
                val bxx = bx
                contentHit(bxx - 2, cy + 2, 16, 16) {
                    var i = 2
                    var candidate = ConfigService.sanitizeName("$name $i")
                    while (ConfigService.listProfiles().contains(candidate)) {
                        i += 1
                        candidate = ConfigService.sanitizeName("$name $i")
                    }
                    ConfigService.duplicateProfile(name, candidate)
                }
            }
            bx -= 20
            // rename
            RiverIcons.draw(g, "edit", bx, cy + 4, 11, ClientUi.DIM)
            run {
                val bxx = bx
                contentHit(bxx - 2, cy + 2, 16, 16) {
                    profileEdit = ProfileEdit.RENAME
                    profileRenameTarget = name
                    profileInput = name
                    searchFocused = false
                }
            }
            bx -= 20
            // link the server you are on to this profile
            val here = ServerProfiles.currentHost()
            val linkedHere = here != null && ServerProfiles.hostsFor(name).contains(here)
            val linkHovered = mouseX in (bx - 2)..(bx + 14) && mouseY in (cy + 2)..(cy + 18)
            RiverIcons.draw(g, "wifi", bx, cy + 4, 11, when {
                linkedHere -> ClientUi.ACCENT_B
                linkHovered -> ClientUi.TEXT
                else -> ClientUi.DIM
            })
            run {
                val bxx = bx
                contentHit(bxx - 2, cy + 2, 16, 16) {
                    profileFlash = ServerProfiles.toggleCurrent(name)
                    profileFlashAt = System.currentTimeMillis()
                }
            }
            bx -= 20
            // use
            if (!isActive) {
                RiverIcons.draw(g, "check", bx, cy + 4, 11, ClientUi.POSITIVE)
                val bxx = bx
                contentHit(bxx - 2, cy + 2, 16, 16) { RiverRuntime.switchProfile(name) }
            }

            contentHit(rowX, cy, rowW - 110, 20) { if (!isActive) RiverRuntime.switchProfile(name) }
            cy += 24
        }

        if (editing) {
            val rowX = x + 10
            val rowW = w - 20
            ClientUi.drawListRow(g, rowX, cy, rowW - 54, 20, 0f, true)
            val caret = if (System.currentTimeMillis() / 500 % 2 == 0L) "_" else ""
            g.drawString(font, trim(profileInput, rowW - 90) + caret, rowX + 8, cy + 6, ClientUi.TEXT, true)
            val okX = rowX + rowW - 48
            val okHovered = mouseX in okX..(okX + 22) && mouseY in cy..(cy + 20)
            outlineButton(g, okX, cy, 22, 20, "OK", okHovered, primary = true)
            contentHit(okX, cy, 22, 20) { commitProfileEdit() }
            val cancelX = rowX + rowW - 22
            RiverIcons.draw(g, "x", cancelX + 4, cy + 5, 11, ClientUi.DIM)
            contentHit(cancelX, cy, 20, 20) { profileEdit = ProfileEdit.NONE }
            cy += 24
        }

        // New profile / export / import row
        val newHovered = mouseX in (x + 10)..(x + 110) && mouseY in cy..(cy + 20)
        outlineButton(g, x + 10, cy, 100, 20, "+ New profile", newHovered)
        contentHit(x + 10, cy, 100, 20) {
            profileEdit = ProfileEdit.CREATE
            profileInput = ""
            searchFocused = false
        }
        val exportX = x + 116
        val exportHovered = mouseX in exportX..(exportX + 64) && mouseY in cy..(cy + 20)
        outlineButton(g, exportX, cy, 64, 20, "Export", exportHovered)
        contentHit(exportX, cy, 64, 20) {
            saveNow()
            minecraft?.keyboardHandler?.clipboard = ConfigService.exportActive(RiverRuntime.config)
            profileFlash = "Copied ${ConfigService.activeProfile()} to clipboard"
            profileFlashAt = System.currentTimeMillis()
        }
        val importX = exportX + 70
        val importHovered = mouseX in importX..(importX + 64) && mouseY in cy..(cy + 20)
        outlineButton(g, importX, cy, 64, 20, "Import", importHovered)
        contentHit(importX, cy, 64, 20) {
            val clip = runCatching { minecraft?.keyboardHandler?.clipboard }.getOrNull()
            val name = clip?.let { ConfigService.importProfile(it) }
            profileFlash = if (name != null) "Imported $name" else "No River profile on the clipboard"
            profileFlashAt = System.currentTimeMillis()
        }
        val flash = System.currentTimeMillis() - profileFlashAt < 2500
        val message = if (flash) profileFlash else ServerProfiles.currentHost()?.let { "Signal icon: use on " + it }
            ?: "Import and export use the clipboard."
        g.drawString(font, trim(message, w - 20), x + 10, cy + 26, if (flash) ClientUi.POSITIVE else ClientUi.MUTED, false)

        return y + cardH
    }

    private fun commitProfileEdit() {
        val name = ConfigService.sanitizeName(profileInput)
        if (name.isBlank()) {
            profileEdit = ProfileEdit.NONE
            return
        }
        when (profileEdit) {
            ProfileEdit.CREATE -> {
                if (ConfigService.createProfile(name)) {
                    RiverRuntime.switchProfile(name)
                }
            }
            ProfileEdit.RENAME -> ConfigService.renameProfile(profileRenameTarget, name)
            ProfileEdit.NONE -> Unit
        }
        profileEdit = ProfileEdit.NONE
    }

    private fun drawCinematicCard(g: GuiGraphics, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int): Int {
        val cardH = Metrics.HEADER_ROW + Metrics.NOTE_ROW + Metrics.TOGGLE_ROW + Metrics.CONTROL_ROW + 8
        ClientUi.drawSectionCard(g, x, y, w, cardH)
        var cy = sectionHeader(g, "camera", "Cinematic mode", x, y, w)

        /*
          This explanation used to sit to the right of the keybind box on the same line, at
          a hard-coded offset that ran past the card edge on a narrow window or a large GUI
          scale. It reads as a note under the header like every other card's does.
        */
        cy = noteLine(g, x, cy, w, "Hides modules and the watermark.")

        val on = ServerSafety.cinematicMode
        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            label = "Cinematic mode",
            value = on,
            id = "cinematic"
        ) {
            ServerSafety.cinematicMode = !ServerSafety.cinematicMode
            saveNow()
        }

        cy = keybindRow(
            g, x, cy, w, mouseX, mouseY,
            label = "Toggle key",
            keyLabel = if (capturingCinematicKey) "press a key"
                else dev.wyz.clientcore.ui.widget.InputNames.keyName(RiverRuntime.config.cinematicKey),
            capturing = capturingCinematicKey,
            id = "cinkey"
        ) { capturingCinematicKey = !capturingCinematicKey }

        return y + cardH
    }

    /**
     * Left Shift + Tab, switchable per context. That chord is also sneak + player list, so
     * wanting the shortcut out of the way on a server while keeping it in singleplayer is
     * legitimate - hence two toggles rather than one.
     */
    private fun drawFriendsCard(g: GuiGraphics, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int): Int {
        val cardH = Metrics.HEADER_ROW + Metrics.CONTROL_ROW + Metrics.TOGGLE_ROW * 4 + 8
        ClientUi.drawSectionCard(g, x, y, w, cardH)
        var cy = sectionHeader(g, "users", "Friends", x, y, w)

        // Rebindable second key; Left Shift is always the modifier.
        cy = keybindRow(
            g, x, cy, w, mouseX, mouseY,
            label = "Open with Left Shift +",
            keyLabel = if (capturingFriendsKey) "press a key"
                else dev.wyz.clientcore.ui.widget.InputNames.keyName(
                    RiverRuntime.config.friendsKey.let { if (it >= 0) it else GLFW.GLFW_KEY_TAB }
                ),
            capturing = capturingFriendsKey,
            id = "friendskey"
        ) { capturingFriendsKey = !capturingFriendsKey }

        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "Shortcut in singleplayer", RiverRuntime.config.friendsKeyInSingleplayer, "friendskey-sp"
        ) {
            RiverRuntime.config.friendsKeyInSingleplayer = !RiverRuntime.config.friendsKeyInSingleplayer
            saveNow()
        }

        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "Shortcut on servers", RiverRuntime.config.friendsKeyOnServers, "friendskey-mp"
        ) {
            RiverRuntime.config.friendsKeyOnServers = !RiverRuntime.config.friendsKeyOnServers
            saveNow()
        }

        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "Message alerts", RiverRuntime.config.friendsMessageToasts, "friends-toasts"
        ) {
            RiverRuntime.config.friendsMessageToasts = !RiverRuntime.config.friendsMessageToasts
            saveNow()
        }

        // Off by default: presence hashes server addresses, so sharing yours is a choice.
        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "Show friends my server", RiverRuntime.config.friendsShareServer, "friends-share"
        ) {
            RiverRuntime.config.friendsShareServer = !RiverRuntime.config.friendsShareServer
            saveNow()
        }

        return y + cardH
    }

    private class StyleCard(val key: String, val label: String, val back: Int, val side: Int, val line: Int)

    private val STYLE_CARD_H = 56
    private val STYLE_CARDS = listOf(
        StyleCard("river-dark", "River Dark", 0xFF15171D.toInt(), 0xFF23262F.toInt(), 0xFF6E7481.toInt()),
        StyleCard("river-light", "River Light", 0xFFF3F5F9.toInt(), 0xFFDCE0E8.toInt(), 0xFF7C8290.toInt()),
        StyleCard("minecraft-dark", "Minecraft Dark", 0xFF262626.toInt(), 0xFF3C3C3C.toInt(), 0xFF808080.toInt()),
        StyleCard("minecraft-light", "Minecraft Light", 0xFFC6C6C6.toInt(), 0xFFA9A9A9.toInt(), 0xFF5A5A5A.toInt())
    )

    /** For the dev screenshots. */
    fun showSettingsPage() {
        page = Page.SETTINGS
    }

    internal fun showSearchForDevShot(query: String) {
        searchText = query
        searchFocused = true
    }

    fun showKeysPage() {
        page = Page.KEYS
    }

    private fun drawThemeCard(g: GuiGraphics, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int): Int {
        val activeKey = RiverTheme.current.key
        val customActive = activeKey == RiverTheme.CUSTOM_KEY
        val custom = RiverTheme.customPalette(
            RiverRuntime.config.themeCustom and 0xFFFFFF,
            RiverRuntime.config.themeCustomB and 0xFFFFFF
        )

        /*
          Chips were laid out on one unbroken row, so the seven of them ran off the right
          edge of the card on a narrow window or at a large GUI scale - the last themes were
          simply unreachable. The rows are measured first so the card can be sized to fit
          however many they wrap onto, rather than the height being a guess that only held
          while every label stayed short.
        */
        val chipRowH = 26
        val contentW = w - Metrics.PAD * 2
        val presets = RiverTheme.pickable
        val labels = presets.map { it.label } + "Custom"
        val chipWidths = labels.map { font.width(it) + 28 }
        val rowsOfChips = ArrayList<MutableList<Int>>()
        run {
            var row = ArrayList<Int>()
            var used = 0
            chipWidths.forEachIndexed { index, cw ->
                if (row.isNotEmpty() && used + cw > contentW) {
                    rowsOfChips.add(row)
                    row = ArrayList()
                    used = 0
                }
                row.add(index)
                used += cw + 6
            }
            if (row.isNotEmpty()) rowsOfChips.add(row)
        }

        // Glass, Animations, River main menu, River pause menu, its camera (only while the
        // pause menu is on) and Exclusive full screen. The card is as tall as what is drawn.
        fun themeToggleCount() = 5 + (if (RiverRuntime.config.riverPauseMenu) 1 else 0) + (if (RiverRuntime.config.riverMainMenu) 1 else 0)
        val styleCols = if (contentW < 300) 2 else 4
        val styleRows = 4 / styleCols
        val cardH = Metrics.HEADER_ROW + Metrics.NOTE_ROW + rowsOfChips.size * chipRowH +
            styleRows * (STYLE_CARD_H + 6) + (if (customActive) 70 else 0) + Metrics.TOGGLE_ROW * themeToggleCount() + 4
        ClientUi.drawSectionCard(g, x, y, w, cardH)
        var cy = sectionHeader(g, "palette", "Theme", x, y, w)
        cy = drawStyleCards(g, x + Metrics.PAD, cy, contentW, styleCols, mouseX, mouseY)
        cy = noteLine(
            g, x, cy, w,
            dev.wyz.clientcore.ui.SeasonEvent.menuLine()
                ?: "Accent color"
        )

        rowsOfChips.forEach { row ->
            var chipX = x + Metrics.PAD
            row.forEach { index ->
                val chipW = chipWidths[index]
                val isCustom = index == presets.size
                val key = if (isCustom) RiverTheme.CUSTOM_KEY else presets[index].key
                val selected = key == activeKey
                val hovered = mouseX in chipX..(chipX + chipW) && mouseY in cy..(cy + 20)
                ClientUi.drawListRow(g, chipX, cy, chipW, 20, ClientUi.hover("theme:$key", hovered), selected)
                if (isCustom) {
                    // Custom chip shows the picked two-stop gradient as its swatch.
                    ClientUi.fillRoundedGradient(g, chipX + 7, cy + 6, 8, 8, 4, custom.accentA, custom.accentB)
                } else {
                    ClientUi.fillRounded(g, chipX + 7, cy + 6, 8, 8, 4, presets[index].hudAccent)
                }
                g.drawString(
                    font, labels[index], chipX + 20, cy + 6,
                    if (selected) ClientUi.TEXT else ClientUi.MUTED, true
                )
                val cx = chipX
                contentHit(cx, cy, chipW, 20) {
                    RiverRuntime.config.theme = key
                    if (isCustom && !themeHexFocused) {
                        themeHexInput = "%06X".format(RiverRuntime.config.themeCustom and 0xFFFFFF)
                    }
                    saveNow()
                }
                chipX += chipW + 6
            }
            cy += chipRowH
        }

        // Two rows (only when custom is active): the gradient start and end stops.
        if (customActive) {
            cy = drawThemeStopRow(g, x, w, cy, mouseX, mouseY, 0, "Start", RiverRuntime.config.themeCustom)
            cy = drawThemeStopRow(g, x, w, cy, mouseX, mouseY, 1, "End", RiverRuntime.config.themeCustomB)
            // Live gradient preview bar across the full width.
            val barX = x + 12
            val barW = w - 24
            if (barW > 20) {
                ClientUi.fillRoundedGradient(g, barX, cy + 2, barW, 14, ClientUi.RADIUS_CARD, custom.accentA, custom.accentB)
                ClientUi.drawRoundedBorder(g, barX, cy + 2, barW, 14, ClientUi.RADIUS_CARD, ClientUi.alpha(ClientUi.BORDER, 0.6f))
            }
            cy += 22
        }

        // Frosted glass behind panels, the HUD and popups. Off for anyone who wants the
        // flat look back, or the last bit of GPU time on a weak machine.
        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "Glass effect", RiverRuntime.config.glassEffect, "glass"
        ) {
            RiverRuntime.config.glassEffect = !RiverRuntime.config.glassEffect
            saveNow()
        }
        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "Animations", RiverRuntime.config.uiAnimations, "animations"
        ) {
            RiverRuntime.config.uiAnimations = !RiverRuntime.config.uiAnimations
            saveNow()
        }
        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "River main menu", RiverRuntime.config.riverMainMenu, "main_menu"
        ) {
            RiverRuntime.config.riverMainMenu = !RiverRuntime.config.riverMainMenu
            saveNow()
        }
        if (RiverRuntime.config.riverMainMenu) {
            // Turning it on opens the folder, which is where the picture goes.
            cy = toggleRow(
                g, x, cy, w, mouseX, mouseY,
                "My menu picture", RiverRuntime.config.customMenuBackground, "menu_picture"
            ) {
                RiverRuntime.config.customMenuBackground = !RiverRuntime.config.customMenuBackground
                if (RiverRuntime.config.customMenuBackground) dev.wyz.clientcore.ui.menu.MenuBackground.openFolder()
                saveNow()
            }
        }
        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "River pause menu", RiverRuntime.config.riverPauseMenu, "pause_menu"
        ) {
            RiverRuntime.config.riverPauseMenu = !RiverRuntime.config.riverPauseMenu
            saveNow()
        }
        if (RiverRuntime.config.riverPauseMenu) {
            cy = toggleRow(
                g, x, cy, w, mouseX, mouseY,
                "Pause menu camera", RiverRuntime.config.pauseCamera, "pause_camera"
            ) {
                RiverRuntime.config.pauseCamera = !RiverRuntime.config.pauseCamera
                saveNow()
            }
        }
        cy = toggleRow(
            g, x, cy, w, mouseX, mouseY,
            "Exclusive full screen", RiverRuntime.config.trueFullscreen, "true_fullscreen"
        ) {
            RiverRuntime.config.trueFullscreen = !RiverRuntime.config.trueFullscreen
            saveNow()
        }

        return y + cardH
    }

    /** The four interface themes as small pictures of a menu, so each shows what it does. */
    private fun drawStyleCards(g: GuiGraphics, x: Int, y: Int, w: Int, cols: Int, mouseX: Int, mouseY: Int): Int {
        val gap = 6
        val cardW = (w - gap * (cols - 1)) / cols
        val active = RiverRuntime.config.interfaceStyle ?: "river-dark"
        STYLE_CARDS.forEachIndexed { index, card ->
            val cx = x + (index % cols) * (cardW + gap)
            val cy = y + (index / cols) * (STYLE_CARD_H + gap)
            val selected = active == card.key
            val hovered = mouseX in cx..(cx + cardW) && mouseY in cy..(cy + STYLE_CARD_H)
            g.fill(cx, cy, cx + cardW, cy + STYLE_CARD_H, if (selected) ClientUi.ACCENT_A else if (hovered) ClientUi.MUTED else ClientUi.BORDER)
            val px = cx + 2
            val py = cy + 2
            val pw = cardW - 4
            val ph = STYLE_CARD_H - 15
            g.fill(px, py, px + pw, py + ph, card.back)
            g.fill(px, py, px + pw / 4, py + ph, card.side)
            for (row in 0 until 3) g.fill(px + 3, py + 4 + row * 6, px + pw / 4 - 3, py + 7 + row * 6, card.line)
            for (row in 0 until 3) for (col in 0 until 2) {
                val tileW = (pw * 3 / 4 - 12) / 2
                val tx = px + pw / 4 + 4 + col * (tileW + 4)
                val ty = py + 4 + row * 8
                g.fill(tx, ty, tx + tileW, ty + 6, card.side)
                g.fill(tx + 2, ty + 2, tx + tileW / 2, ty + 4, if (row == 0) ClientUi.ACCENT_A else card.line)
            }
            g.fill(px, py + ph, px + pw, cy + STYLE_CARD_H - 2, ClientUi.PANEL_SOFT)
            val label = font.plainSubstrByWidth(card.label, pw - 4)
            g.drawString(font, label, px + (pw - font.width(label)) / 2, py + ph + 2, if (selected) ClientUi.TEXT else ClientUi.MUTED, false)
            contentHit(cx, cy, cardW, STYLE_CARD_H) {
                RiverRuntime.config.interfaceStyle = card.key
                saveNow()
            }
        }
        return y + (STYLE_CARDS.size / cols) * (STYLE_CARD_H + gap)
    }

    /**
     * One custom-gradient stop: label, hex box, Pick button and a solid swatch.
     * [target] is 0 for the start color, 1 for the end color.
     */
    private fun drawThemeStopRow(g: GuiGraphics, x: Int, w: Int, cy: Int, mouseX: Int, mouseY: Int, target: Int, label: String, colorValue: Int): Int {
        val focused = themeHexFocused && themeHexTarget == target
        g.drawString(font, label, x + 12, cy + 5, ClientUi.MUTED, false)
        val boxX = x + 12 + 34
        val boxW = 68
        val boxHovered = mouseX in boxX..(boxX + boxW) && mouseY in cy..(cy + 18)
        ClientUi.drawListRow(g, boxX, cy, boxW, 18, ClientUi.hover("themehex$target", boxHovered), focused)
        g.drawString(font, "#", boxX + 5, cy + 5, ClientUi.MUTED, true)
        val shown = if (focused) themeHexInput else "%06X".format(colorValue and 0xFFFFFF)
        val caret = if (focused && System.currentTimeMillis() / 500 % 2 == 0L) "_" else ""
        g.drawString(font, shown + caret, boxX + 12, cy + 5, ClientUi.TEXT, true)
        contentHit(boxX, cy, boxW, 18) {
            themeHexFocused = true
            themeHexTarget = target
            themeHexInput = "%06X".format(colorValue and 0xFFFFFF)
            searchFocused = false
            RiverRuntime.config.theme = RiverTheme.CUSTOM_KEY
        }
        // Pick button opens the visual colour wheel for this stop.
        val pickX = boxX + boxW + 8
        val pickW = 42
        val pickHovered = mouseX in pickX..(pickX + pickW) && mouseY in cy..(cy + 18)
        outlineButton(g, pickX, cy, pickW, 18, "Pick", pickHovered)
        contentHit(pickX, cy, pickW, 18) {
            val title = if (target == 0) "Gradient start" else "Gradient end"
            minecraft?.setScreen(RiverColorPickerScreen(this, title, colorValue and 0xFFFFFF,
                onPick = { rgb ->
                    if (target == 0) RiverRuntime.config.themeCustom = rgb and 0xFFFFFF
                    else RiverRuntime.config.themeCustomB = rgb and 0xFFFFFF
                    RiverRuntime.config.theme = RiverTheme.CUSTOM_KEY
                },
                onDone = { saveNow() }
            ))
        }
        // Solid swatch of this stop's current color.
        val swX = pickX + pickW + 8
        val swW = (x + w - 12) - swX
        if (swW > 12) {
            ClientUi.fillRounded(g, swX, cy + 2, swW, 14, ClientUi.RADIUS_CARD, (0xFF shl 24) or (colorValue and 0xFFFFFF))
            ClientUi.drawRoundedBorder(g, swX, cy + 2, swW, 14, ClientUi.RADIUS_CARD, ClientUi.alpha(ClientUi.BORDER, 0.6f))
        }
        return cy + 24
    }

    /** Writes a color to whichever gradient stop the hex box currently edits. */
    private fun setThemeStop(value: Int) {
        if (themeHexTarget == 0) RiverRuntime.config.themeCustom = value and 0xFFFFFF
        else RiverRuntime.config.themeCustomB = value and 0xFFFFFF
        RiverRuntime.config.theme = RiverTheme.CUSTOM_KEY
    }

    private fun applyThemeHex() {
        val cleaned = themeHexInput.trim().removePrefix("#").take(6)
        val value = cleaned.toIntOrNull(16)
        if (value != null && cleaned.length == 6) {
            setThemeStop(value)
            saveNow()
        }
        themeHexFocused = false
    }

    // ------------------------------------------------------------------ input

//? if >=1.21.9 {
    override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
        val mx = event.x()
        val my = event.y()
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubled)
//?} else {
/*    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val mx = mouseX
        val my = mouseY
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(mouseX, mouseY, button)
*///?}

        searchFocused = false
        // Any click commits the hex field; the box's own hit re-focuses it right after.
        if (themeHexFocused) applyThemeHex()

        if (insideEditor(mx, my) && (my in panelBodyTop.toDouble()..panelBodyBottom.toDouble() || settingsPanel.overChoice(mx, my))) {
            settingsPanel.mouseClicked(mx, my)
            return true
        }
        settingsPanel.resetTransientState()
        for (i in hits.indices.reversed()) {
            val h = hits[i]
            if (mx >= h.x1 && mx <= h.x2 && my >= h.y1 && my <= h.y2) {
                h.onClick()
                return true
            }
        }
//? if >=1.21.9 {
        return super.mouseClicked(event, doubled)
//?} else {
/*        return super.mouseClicked(mouseX, mouseY, button)
*///?}
    }

//? if >=1.21.9 {
    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
        if (settingsPanel.mouseDragged(event.x())) return true
        return super.mouseDragged(event, dragX, dragY)
//?} else {
/*    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        if (settingsPanel.mouseDragged(mouseX)) return true
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
*///?}
    }

//? if >=1.21.9 {
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
//?} else {
/*    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
*///?}
        if (settingsPanel.mouseReleased()) {
            saveNow()
            return true
        }
//? if >=1.21.9 {
        return super.mouseReleased(event)
//?} else {
/*        return super.mouseReleased(mouseX, mouseY, button)
*///?}
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, deltaX: Double, deltaY: Double): Boolean {
        if (insideEditor(mouseX, mouseY)) {
            settingsPanel.mouseScrolled(deltaY)
            return true
        }
        if (mouseX >= contentRect[0] && mouseX <= contentRect[2] && mouseY >= contentRect[1] && mouseY <= contentRect[3]) {
            val viewH = contentRect[3] - contentRect[1]
            val maxScroll = (contentHeight - viewH).coerceAtLeast(0)
            val current = scrollByPage.getOrDefault(page, 0)
            val step = if (scrollStep == 0) (deltaY * 20).roundToInt() else when {
                deltaY < 0 -> min(-1, deltaY.roundToInt()) * scrollStep
                deltaY > 0 -> max(1, deltaY.roundToInt()) * scrollStep
                else -> 0
            }
            scrollByPage[page] = (current - step).coerceIn(0, maxScroll)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY)
    }

//? if >=1.21.9 {
    override fun keyPressed(event: KeyEvent): Boolean {
        val key = event.key()
        val modifiers = event.modifiers()
//?} else {
/*    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val key = keyCode
*///?}

        swallowChar = false
        if (panelRect != null && (settingsPanel.isCapturingKey || key == GLFW.GLFW_KEY_ESCAPE)) {
            if (settingsPanel.keyPressed(key)) {
                swallowChar = key != GLFW.GLFW_KEY_ESCAPE
                return true
            }
        }

        capturingKeyId?.let { id ->
            (clientKeyRows() + moduleKeyRows).firstOrNull { it.id == id }?.set?.invoke(if (key == GLFW.GLFW_KEY_ESCAPE) -1 else key)
            capturingKeyId = null
            swallowChar = true
            saveNow()
            return true
        }

        if (capturingFriendsKey) {
            RiverRuntime.config.friendsKey = if (key == GLFW.GLFW_KEY_ESCAPE) -1 else key
            capturingFriendsKey = false
            swallowChar = true
            saveNow()
            return true
        }

        if (capturingCinematicKey) {
            RiverRuntime.config.cinematicKey = if (key == GLFW.GLFW_KEY_ESCAPE) -1 else key
            capturingCinematicKey = false
            swallowChar = true
            saveNow()
            return true
        }

        if (themeHexFocused) {
            when (key) {
                GLFW.GLFW_KEY_ESCAPE -> { themeHexFocused = false; return true }
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> { applyThemeHex(); return true }
                GLFW.GLFW_KEY_BACKSPACE -> {
                    themeHexInput = themeHexInput.dropLast(1)
                    liveApplyThemeHex()
                    return true
                }
            }
            return true
        }

        if (profileEdit != ProfileEdit.NONE) {
            when (key) {
                GLFW.GLFW_KEY_ESCAPE -> { profileEdit = ProfileEdit.NONE; return true }
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> { commitProfileEdit(); return true }
                GLFW.GLFW_KEY_BACKSPACE -> { profileInput = profileInput.dropLast(1); return true }
            }
            return true
        }

        if (key == GLFW.GLFW_KEY_F && (modifiers and GLFW.GLFW_MOD_CONTROL) != 0) {
            showDetail = false
            searchFocused = true
            revealResult = true
            return true
        }

        if (searchFocused && !(key == GLFW.GLFW_KEY_RIGHT_SHIFT && key == dev.wyz.clientcore.input.ClientKeybinds.menuKey())) {
            when (key) {
                GLFW.GLFW_KEY_ESCAPE -> { searchFocused = false; searchText = ""; return true }
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    if (page != Page.KEYS && searchText.isNotBlank()) visibleModules().getOrNull(resultIndex)?.takeUnless { it.comingSoon }?.let {
                        searchFocused = false
                        openPanelFor(it)
                    }
                    return true
                }
                GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                    if (page != Page.KEYS && searchText.isNotBlank()) {
                        val step = when (key) {
                            GLFW.GLFW_KEY_UP -> -browserColumns
                            GLFW.GLFW_KEY_DOWN -> browserColumns
                            GLFW.GLFW_KEY_LEFT -> -1
                            else -> 1
                        }
                        resultIndex = (resultIndex + step).coerceIn(0, max(0, visibleModules().lastIndex))
                        revealResult = true
                    }
                    return true
                }
                GLFW.GLFW_KEY_BACKSPACE -> { searchText = searchText.dropLast(1); return true }
            }
            return true
        }

        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> {
                if (singlePane && showDetail) { showDetail = false; return true }
                if (searchText.isNotEmpty()) { searchText = ""; return true }
                onClose()
                return true
            }
        }
        if (key == dev.wyz.clientcore.input.ClientKeybinds.menuKey()) {
            dev.wyz.clientcore.input.ClientKeybinds.swallowMenuKey()
            onClose()
            return true
        }
//? if >=1.21.9 {
        return super.keyPressed(event)
//?} else {
/*        return super.keyPressed(keyCode, scanCode, modifiers)
*///?}
    }

//? if >=1.21.9 {
    override fun charTyped(event: CharacterEvent): Boolean {
        val text = event.codepointAsString()
//?} else {
/*    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        val text = codePoint.toString()
*///?}
        if (swallowChar) {
            swallowChar = false
            return true
        }
        if (themeHexFocused) {
            // Only hex digits, max 6.
            val filtered = text.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
            if (filtered.isNotEmpty() && themeHexInput.length < 6) {
                themeHexInput += filtered.uppercase()
                liveApplyThemeHex()
            }
            return true
        }
        if (profileEdit != ProfileEdit.NONE) {
            if (profileInput.length < 24) profileInput += text
            return true
        }
        if (searchFocused) {
            if (searchText.length < 40) searchText += text
            return true
        }
        // Typing anywhere in the menu searches: no click on the box, no shortcut to learn.
        if (capturingKeyId == null && !capturingFriendsKey && !capturingCinematicKey && text.isNotBlank()) {
            searchFocused = true
            searchText += text
            return true
        }
//? if >=1.21.9 {
        return super.charTyped(event)
//?} else {
/*        return super.charTyped(codePoint, modifiers)
*///?}
    }

    /** Apply the hex as you type once it's a complete 6-digit color, for a live preview. */
    private fun liveApplyThemeHex() {
        val value = themeHexInput.toIntOrNull(16)
        if (value != null && themeHexInput.length == 6) {
            setThemeStop(value)
        }
    }

    /**
     * In a world: vanilla's blurred world (it already moves). Outside a world:
     * the rotating Minecraft panorama with a light veil, so the menu never sits
     * on a flat black screen. Called by renderWithTooltipAndSubtitles before
     * render(); never call it again inside render (one blur per frame).
     */
//? if >=26.1 {
/*    override fun extractBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
*///?} else {
    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
//?}
        // Over the menu this was opened from - the title screen, the pause menu - with a
        // veil, so the menu behind shows through the see-through panel without competing.
        parentShown = ClientUi.drawParentScreen(g, parent, width, height, partialTick)
        if (parentShown) {
            g.fill(0, 0, width, height, 0x8C05060C.toInt())
            return
        }
        // Outside a world: the main menu's slideshow, or vanilla's panorama if it cannot load.
        if (minecraft?.level == null && dev.wyz.clientcore.ui.menu.MenuSlides.draw(g, width, height)) {
            g.fillGradient(0, 0, width, height, 0x59060810, 0x8C05060C.toInt())
        } else if (minecraft?.level == null) {
//? if >=26.1 {
/*            extractPanorama(g, partialTick)
*///?} else {
            renderPanorama(g, partialTick)
//?}
            g.fillGradient(0, 0, width, height, 0x59060810, 0x8C05060C.toInt())
        } else {
//? if >=26.1 {
/*            super.extractBackground(g, mouseX, mouseY, partialTick)
*///?} else {
            super.renderBackground(g, mouseX, mouseY, partialTick)
//?}
        }
    }

//? if >=26.3 {
/*    override fun added() {
        super.added()
        // Typing anywhere in the menu can start a module search.
        minecraft.onTextInputFocusChange(this, true)
    }

*///?}
    override fun onClose() {
        saveNow()
        minecraft?.setScreen(parent)
    }

    override fun removed() {
        saveNow()
        super.removed()
    }

    override fun isPauseScreen(): Boolean = false

    private fun saveNow() = RiverRuntime.saveConfig()

    private fun trim(text: String, maxWidth: Int): String {
        if (font.width(text) <= maxWidth) return text
        var t = text
        while (t.isNotEmpty() && font.width("$t…") > maxWidth) t = t.dropLast(1)
        return "$t…"
    }

    /** The end of [text] that fits, so a long search shows what is being typed. */
    private fun tail(text: String, maxWidth: Int): String {
        if (maxWidth <= 0 || font.width(text) <= maxWidth) return text
        var t = text
        while (t.isNotEmpty() && font.width(t) > maxWidth) t = t.drop(1)
        return t
    }

    private companion object {
        // The menu opens where it was left: the same page, scrolled to the same place.
        var lastPage: Page? = null
        val scrollByPage = HashMap<Page, Int>()
    }
}

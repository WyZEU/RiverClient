package dev.wyz.clientcore.ui.screen

import dev.wyz.clientcore.RiverRuntime
import dev.wyz.clientcore.compat.McId
import dev.wyz.clientcore.cosmetic.CapeEntitlements
import dev.wyz.clientcore.cosmetic.PetCosmetics
import dev.wyz.clientcore.cosmetic.PetGuiRenderer
import dev.wyz.clientcore.cosmetic.PetMesh
import dev.wyz.clientcore.cosmetic.PetShow
import dev.wyz.clientcore.cosmetic.RiverCape
import dev.wyz.clientcore.cosmetic.RiverPlus
import dev.wyz.clientcore.cosmetic.WingCosmetics
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.CapeModule
import dev.wyz.clientcore.nametag.RiverBadgeState
import dev.wyz.clientcore.ui.ClientUi
import dev.wyz.clientcore.ui.RiverIcons
import dev.wyz.clientcore.ui.RiverText
import dev.wyz.clientcore.ui.RiverScreen
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import net.minecraft.client.gui.screens.Screen
//? if >=1.21.9 {
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.client.model.geom.ModelLayers
//? if >=26.2 {
/*import net.minecraft.client.model.Model
import net.minecraft.client.renderer.rendertype.RenderTypes
*///?} else {
//? if >=1.21.11 {
import net.minecraft.client.model.player.PlayerModel
//?} else {
/*import net.minecraft.client.model.PlayerModel
*///?}
//?}
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState
//?} else {
/*import net.minecraft.client.gui.screens.inventory.InventoryScreen
*///?}
//? if >=1.21.6 {
import net.minecraft.client.renderer.RenderPipelines
//?} else {
/*import net.minecraft.client.renderer.RenderType
*///?}
import net.minecraft.network.chat.Component
//? if >=1.21.9 {
import net.minecraft.world.entity.Pose
import net.minecraft.world.entity.player.PlayerModelType
import net.minecraft.world.phys.Vec3
//?} else {
/**///?}
import org.joml.Quaternionf
import org.joml.Vector3f
//? if >=26.3 {
/*import dev.wyz.clientcore.compat.GLFW
*///?} else {
import org.lwjgl.glfw.GLFW
//?}
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import dev.wyz.clientcore.compat.riverBlit

/**
 * The Cosmetics popup: your player and your pet at a river bank, wearing what you picked, next to
 * the three places something can be worn (cape, wings, pet) and the cards for the chosen one.
 * Opened from the River menu sidebar or the main menu. Everything here is purely visual.
 *
 * The preview reuses vanilla's skin-widget render path (submitSkinRenderState) with a
 * second submit for the cape model, so the player and cape share the same transform.
 * Drag the preview to rotate it, click the pet for its trick.
 */
class RiverCosmeticsScreen(private val parent: Screen?) : Screen(Component.literal("Cosmetics")), RiverScreen {

    private val mcClient = Minecraft.getInstance()
//? if >=1.21.9 {
//? if >=26.2 {
/*    private val wideModel = Model.Simple(mcClient.entityModels.bakeLayer(ModelLayers.PLAYER), RenderTypes::entityTranslucent)
*///?} else {
    private val wideModel = PlayerModel(mcClient.entityModels.bakeLayer(ModelLayers.PLAYER), false)
//?}
//? if >=26.2 {
/*    private val slimModel = Model.Simple(mcClient.entityModels.bakeLayer(ModelLayers.PLAYER_SLIM), RenderTypes::entityTranslucent)
*///?} else {
    private val slimModel = PlayerModel(mcClient.entityModels.bakeLayer(ModelLayers.PLAYER_SLIM), true)
//?}
//? if >=26.2 {
/*    private val capeModel = Model.Simple(mcClient.entityModels.bakeLayer(ModelLayers.PLAYER_CAPE), RenderTypes::entityTranslucent)
*///?} elif >=1.21.11 {
    private val capeModel = net.minecraft.client.model.player.PlayerCapeModel(mcClient.entityModels.bakeLayer(ModelLayers.PLAYER_CAPE))
//?} else {
/*    private val capeModel = net.minecraft.client.model.PlayerCapeModel(mcClient.entityModels.bakeLayer(ModelLayers.PLAYER_CAPE))
*///?}
    private val skinLookup = mcClient.skinManager.createLookup(mcClient.gameProfile, true)
//?} else {
/**///?}

    private var manualRotY = 0f
    private var rotX = -5f
    private var draggingPreview = false
    private var previewRect = intArrayOf(0, 0, 0, 0)

    // Code redemption for capes that are given out by a creator rather than shipped free.
    private var redeemInput = ""
    private var redeemFocused = false
    private var redeemMessage = ""
    private var redeemOk = false
    private var redeeming = false

    private class Hit(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val onClick: () -> Unit)

    private val hits = ArrayList<Hit>()

    private fun hit(x: Int, y: Int, w: Int, h: Int, onClick: () -> Unit) {
        hits.add(Hit(x, y, x + w, y + h, onClick))
    }

    private fun capeModule(): CapeModule? = ModuleRegistry.get("cape")

    /** The red X on the None card, loaded once. */
    private val redX by lazy { dev.wyz.clientcore.ui.menu.RiverMainMenu.loadTexture("/assets/clientcore/textures/red_x_icon.png", "river_red_x") }

//? if >=26.1 {
/*    override fun extractRenderState(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
*///?} else {
    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
//?}
        g.fill(0, 0, width, height, if (parentShown) 0x8C05060C.toInt() else 0x66040507)
        ClientUi.beginFrame()
        hits.clear()

        val cape = capeModule() ?: return
        // All of them once Plus is launched, so there is something to try on; before that only your own.
        val plusShown = RiverPlus.shown()
        val wings = if (plusShown) WingCosmetics.styles else WingCosmetics.owned()
        val pets = PetCosmetics.styles.filter { plusShown || PetCosmetics.owns(it) }
        val px = MARGIN
        val py = MARGIN
        val pw = width - MARGIN * 2
        val ph = height - MARGIN * 2
        ClientUi.drawPanel(g, px, py, pw, ph, seeThrough = parentShown)

        // Header: the title, River Plus, and close.
        RiverIcons.draw(g, "shirt", px + 12, py + 11, 12, ClientUi.ACCENT_B)
        ClientUi.drawGradientTitle(g, font, "Cosmetics", px + 30, py + 13)
        val closeX = px + pw - 28
        val closeHovered = mouseX in closeX..(closeX + 20) && mouseY in (py + 7)..(py + 27)
        val closeAnim = ClientUi.hover("cosmetics:close", closeHovered)
        if (closeAnim > 0.01f) g.fill(closeX, py + 7, closeX + 20, py + 27, ClientUi.alpha(ClientUi.PANEL_ALT, closeAnim))
        RiverIcons.draw(g, "x", closeX + 5, py + 12, 10, if (closeHovered) ClientUi.TEXT else ClientUi.MUTED)
        hit(closeX, py + 7, 20, 20) { onClose() }
        val plus = RiverPlus.active()
        if (plusShown) {
            val label = if (plus) "River Plus" else "Get River Plus"
            val bw = font.width(label) + 16
            if (plus) g.drawString(font, label, closeX - bw, py + 13, GOLD, false)
            else drawLinkButton(g, closeX - bw - 8, py + 8, bw, label, mouseX, mouseY, "https://riverclient.xyz/plus/?name=${mcClient.user.name}")
        }
        g.fill(px + 1, py + HEADER_H - 1, px + pw - 1, py + HEADER_H, ClientUi.BORDER)

        // Left: you and your pet at the river.
        val lx = px + 12
        val top = py + HEADER_H + 10
        val lw = (pw * 0.37f).toInt().coerceIn(140, 340)
        drawStage(g, lx, top, lw, py + ph - 12 - top, cape, mouseX, mouseY)

        // Right: what you wear in each place, and under it everything that fits the chosen one.
        val rx = lx + lw + 14
        val rw = px + pw - 12 - rx
        val slotH = if (ph < 260) SLOT_SMALL else SLOT_H
        drawSlots(g, rx, top, rw, slotH, mouseX, mouseY, cape)
        val filterY = top + slotH + 8
        drawFilters(g, rx, filterY, rw, mouseX, mouseY, cape, plus, plusShown)

        // A code cape nobody has redeemed is not listed at all: its name is the code, so even a
        // dimmed card would give it away. Plus capes do show, locked (once Plus is launched).
        val cards = when (tab) {
            Tab.CAPES -> RiverCape.STYLES.withIndex().filter { (_, s) -> RiverCape.available(s) && (if (s in RiverCape.PLUS) plusShown else !CapeEntitlements.locked(s)) }
                .sortedBy { (_, s) -> s == RiverCape.CUSTOM } // My Cape stays last; newer capes are appended after it
                .map { (i, style) -> capeCard(cape, i, style) }
            Tab.WINGS -> wings.map { wingCard(cape, it) }
            // A pet from the store is gold too, but it is not part of River Plus.
            Tab.PETS -> pets.filter { filter != Filter.PLUS || it.storePage == null }.map { petCard(cape, it) }
        }.filter { filter == Filter.ALL || (filter == Filter.PLUS) == it.gold }

        val cardW = if (tab == Tab.CAPES) 72 else 100
        val cardH = if (tab == Tab.CAPES) 108 else 98
        val gap = 8
        val slots = cards.size + 1
        val perRow = ((rw + gap) / (cardW + gap)).coerceAtLeast(1)
        val rows = (slots + perRow - 1) / perRow
        val areaTop = if (tab == Tab.WINGS) filterY else filterY + 24 // wings have nothing to filter or switch
        val areaBottom = py + ph - 12
        val cardsH = rows * cardH + (rows - 1) * gap
        val contentH = if (tab == Tab.CAPES) cardsH + 12 + REDEEM_BLOCK else cardsH
        cardsMaxScroll = (contentH - (areaBottom - areaTop)).coerceAtLeast(0)
        cardsScroll = cardsScroll.coerceIn(0, cardsMaxScroll)
        cardsRect = intArrayOf(rx, areaTop, rx + rw, areaBottom)
        // The cards take the whole width between them, so both edges line up with what is above.
        val wide = ((rw + gap) / perRow - gap).coerceAtMost(cardW + 26)

        g.enableScissor(rx, areaTop, rx + rw, areaBottom)
        val firstCardHit = hits.size
        for (k in 0 until slots) {
            val cx = rx + (k % perRow) * (wide + gap)
            val cy = areaTop - cardsScroll + (k / perRow) * (cardH + gap)
            if (cy + cardH < areaTop || cy > areaBottom) continue
            val hovered = mouseX in cx..(cx + wide) && mouseY in maxOf(cy, areaTop)..minOf(cy + cardH, areaBottom)
            drawCard(g, cx, cy, wide, cardH, if (k == 0) noneCard(cape) else cards[k - 1], hovered)
        }
        if (tab == Tab.CAPES) drawRedeemRow(g, rx, areaTop - cardsScroll + cardsH + 12, rw, mouseX, mouseY)
        g.disableScissor()
        // A card scrolled half out of view is only clickable on the half you can see.
        for (k in firstCardHit until hits.size) {
            val h = hits[k]
            hits[k] = Hit(h.x1, maxOf(h.y1, areaTop), h.x2, minOf(h.y2, areaBottom), h.onClick)
        }
        if (cardsMaxScroll > 0) {
            val trackH = areaBottom - areaTop
            val thumbH = (trackH * trackH / contentH.toFloat()).toInt().coerceAtLeast(16)
            val thumbY = areaTop + ((trackH - thumbH) * cardsScroll / cardsMaxScroll.toFloat()).toInt()
            g.fill(rx + rw + 3, thumbY, rx + rw + 5, thumbY + thumbH, ClientUi.alpha(ClientUi.MUTED, 0.6f))
        }
    }

    /** The three places something can be worn. (DevShot opens one by its name.) */
    private enum class Tab(val label: String, val none: String) { CAPES("Cape", "No cape"), WINGS("Wings", "No wings"), PETS("Pet", "No pet") }
    private enum class Filter(val label: String) { ALL("All"), FREE("Free"), PLUS("River Plus") }

    private var tab = Tab.CAPES
    private var filter = Filter.ALL

    /** One thing to wear. [gold] is what comes with River Plus or from the store, [locked] is what you do not have. */
    private class Card(
        val key: String, val label: String, val gold: Boolean, val locked: Boolean, val worn: Boolean, val trying: Boolean,
        val art: (GuiGraphics, Int, Int, Int, Int, Boolean) -> Unit, val onClick: () -> Unit
    )

    private fun noneCard(cape: CapeModule): Card {
        val worn = when (tab) {
            Tab.CAPES -> !cape.enabled && RiverCape.tryOn == null
            Tab.WINGS -> WingCosmetics.shownOnSelf() == null
            Tab.PETS -> PetCosmetics.shownOnSelf() == null
        }
        return Card("none", "None", gold = false, locked = false, worn = worn, trying = false, art = { g, x, y, w, h, _ ->
            val icon = redX
            if (icon != null) g.riverBlit(icon.first, x + (w - 18) / 2, y + (h - 18) / 2, 0f, 0f, 18, 18, icon.second, icon.third, icon.second, icon.third)
            else RiverIcons.draw(g, "x", x + (w - 14) / 2, y + (h - 14) / 2, 14, ClientUi.DIM)
        }) {
            when (tab) {
                Tab.CAPES -> { RiverCape.tryOn = null; cape.enabled = false }
                Tab.WINGS -> { WingCosmetics.tryOn = null; cape.setWingSlot(0) }
                Tab.PETS -> { PetCosmetics.tryOn = null; cape.setPetSlot(0) }
            }
            RiverRuntime.saveConfig()
        }
    }

    private fun capeCard(cape: CapeModule, index: Int, style: String): Card {
        // Only Plus capes can be locked here (code capes are not listed until redeemed).
        val locked = CapeEntitlements.locked(style)
        val trying = RiverCape.tryOn == style
        return Card("cape:$style", RiverCape.LABELS[index], style in RiverCape.PLUS, locked, cape.enabled && cape.styleIndex() == index, trying, { g, x, y, w, h, hovered ->
            // A hovered card plays the cape's animation; at rest every card shows a still, so the grid loads none.
            drawCapeArt(g, if (hovered) RiverCape.frame(style) else style, x, y, w, h)
        }) {
            manualRotY = 0f
            if (locked) RiverCape.tryOn = if (trying) null else style
            else {
                RiverCape.tryOn = null
                if (style == RiverCape.CUSTOM) RiverCape.openCustomCape()
                cape.setStyleIndex(index)
                cape.enabled = true
                RiverRuntime.saveConfig()
            }
        }
    }

    private fun wingCard(cape: CapeModule, wing: WingCosmetics.Style): Card {
        val owned = WingCosmetics.owns(wing)
        val trying = WingCosmetics.tryOn == wing
        // The slot above says these are wings, and the card is narrow.
        return Card("wing:${wing.slot}", wing.name.removeSuffix(" Wings"), true, !owned, owned && cape.wingSlot() == wing.slot, trying, { g, x, y, w, h, _ ->
            drawPicture(g, wing.preview, x, y, w, h)
        }) {
            manualRotY = 0f
            if (owned) { WingCosmetics.tryOn = null; cape.setWingSlot(wing.slot); RiverRuntime.saveConfig() }
            else WingCosmetics.tryOn = if (trying) null else wing
        }
    }

    private val shows = HashMap<Int, PetShow>()

    private fun petCard(cape: CapeModule, pet: PetCosmetics.Style): Card {
        val owned = PetCosmetics.owns(pet)
        val trying = PetCosmetics.tryOn == pet
        return Card("pet:${pet.slot}", pet.name, !pet.free, !owned, owned && cape.petSlot() == pet.slot, trying, { g, x, y, w, h, hovered ->
//? if >=1.21.10 {
            val show = shows.getOrPut(pet.slot) { PetShow(pet) }
            if (hovered) show.play(PetMesh.Move.HAPPY)
            val scale = min(h * 0.92f / show.high, w * 0.92f / show.wide)
            PetGuiRenderer.submit(g, pet.id, show.points(), scale, 32f, 10f, (h / scale - show.high) / 2f - show.low, x, y, x + w, y + h, clip(cardsRect))
//?} else {
/*            drawPicture(g, pet.preview, x, y, w, h)
*///?}
        }) {
            manualRotY = 0f
            if (owned) { PetCosmetics.tryOn = null; cape.setPetSlot(pet.slot); RiverRuntime.saveConfig() }
            else PetCosmetics.tryOn = if (trying) null else pet
        }
    }

//? if >=1.21.10 {
    private fun clip(rect: IntArray) = net.minecraft.client.gui.navigation.ScreenRectangle(rect[0], rect[1], rect[2] - rect[0], rect[3] - rect[1])
//?}

    /** A 4:3 picture as large as fits. */
    private fun drawPicture(g: GuiGraphics, picture: McId, x: Int, y: Int, w: Int, h: Int) {
        val ph = min(h, w * 3 / 4)
        val pw = ph * 4 / 3
        g.riverBlit(picture, x + (w - pw) / 2, y + (h - ph) / 2, 0f, 0f, pw, ph, 256, 192, 256, 192)
    }

    /** The back of a cape (u 1..11, v 1..17 of the 64x32 layout), as large as fits. */
    private fun drawCapeArt(g: GuiGraphics, style: String, x: Int, y: Int, w: Int, h: Int) {
        val tex = RiverCape.previewTexture(style)
        val size = RiverCape.textureSize(style)
        val ch = min(h, w * 8 / 5)
        val cw = ch * 5 / 8
        g.riverBlit(tex, x + (w - cw) / 2, y + (h - ch) / 2, size[0] / 64f, size[1] / 32f, cw, ch, size[0] * 10 / 64, size[1] / 2, size[0], size[1])
    }

    private fun drawCard(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, card: Card, hovered: Boolean) {
        ClientUi.drawSectionCard(g, x, y, w, h, ClientUi.hover("cosmetics:${card.key}", hovered), card.worn && !card.trying)
        card.art(g, x + 5, y + 6, w - 10, h - 26, hovered)
        val label = trim(card.label, w - 8)
        val colour = when {
            card.trying || card.worn -> ClientUi.TEXT
            card.gold -> if (hovered) GOLD else ClientUi.mix(GOLD, ClientUi.PANEL_ALT, 0.18f)
            else -> if (hovered) ClientUi.TEXT else ClientUi.MUTED
        }
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + h - 14, colour, false)
        if (card.trying) ClientUi.drawRoundedBorder(g, x, y, w, h, ClientUi.RADIUS_CARD, GOLD)
        else if (card.worn) {
            g.fill(x + w - 14, y + 4, x + w - 4, y + 14, ClientUi.ACCENT_A)
            RiverIcons.draw(g, "check", x + w - 13, y + 5, 8, 0xFFF3F4F6.toInt())
        }
        if (card.locked) drawLock(g, x + 6, y + 6)
        hit(x, y, w, h, card.onClick)
    }

    /** A little padlock for what you do not have yet. */
    private fun drawLock(g: GuiGraphics, x: Int, y: Int) {
        g.fill(x + 1, y, x + 6, y + 1, GOLD)
        g.fill(x + 1, y, x + 2, y + 4, GOLD)
        g.fill(x + 5, y, x + 6, y + 4, GOLD)
        g.fill(x, y + 3, x + 7, y + 8, GOLD)
        g.fill(x + 3, y + 5, x + 4, y + 7, 0xFF3A2C0C.toInt())
    }

    /** What you wear in each place. The chosen one is what the cards below are for. */
    private fun drawSlots(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, cape: CapeModule) {
        val gap = 8
        val sw = (w - gap * 2) / 3
        for ((i, t) in Tab.values().withIndex()) {
            val sx = x + i * (sw + gap)
            val hovered = mouseX in sx..(sx + sw) && mouseY in y..(y + h)
            ClientUi.drawSectionCard(g, sx, y, sw, h, ClientUi.hover("cosmetics:slot:$t", hovered), tab == t)
            val small = sw < 124
            if (!small) when (t) {
                Tab.CAPES -> capeOn(cape)?.let { drawCapeArt(g, it, sx + 5, y + 4, 34, h - 8) }
                Tab.WINGS -> WingCosmetics.shownOnSelf()?.let { drawPicture(g, it.preview, sx + 5, y + 4, 34, h - 8) }
                Tab.PETS -> PetCosmetics.shownOnSelf()?.let { drawPicture(g, it.preview, sx + 5, y + 4, 34, h - 8) }
            }
            val worn = nameOf(t, cape)
            val textX = sx + if (small || worn == null) 9 else 45
            val colour = if (tab == t || hovered) ClientUi.TEXT else ClientUi.MUTED
            if (h < SLOT_H) g.drawString(font, t.label, sx + (sw - font.width(t.label)) / 2, y + (h - 8) / 2, colour, false)
            else {
                g.drawString(font, t.label, textX, y + 8, ClientUi.DIM, false)
                g.drawString(font, trim(worn ?: "None", sx + sw - 6 - textX), textX, y + 20, colour, false)
            }
            hit(sx, y, sw, h) {
                if (tab != t) { tab = t; filter = Filter.ALL; cardsScroll = 0; manualRotY = 0f; redeemFocused = false }
            }
        }
    }

    private fun capeOn(cape: CapeModule): String? = RiverCape.tryOn ?: if (cape.enabled) cape.selectedStyle() else null

    private fun nameOf(tab: Tab, cape: CapeModule): String? = when (tab) {
        Tab.CAPES -> capeOn(cape)?.let { RiverCape.LABELS.getOrNull(RiverCape.STYLES.indexOf(it)) ?: "Cape" }
        Tab.WINGS -> WingCosmetics.shownOnSelf()?.name?.removeSuffix(" Wings")
        Tab.PETS -> PetCosmetics.shownOnSelf()?.name
    }

    /** All, Free or River Plus on the left, and the one setting that belongs to these cosmetics on the right. */
    private fun drawFilters(g: GuiGraphics, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int, cape: CapeModule, plus: Boolean, plusShown: Boolean) {
        var fx = x
        if (plusShown && tab != Tab.WINGS) for (f in Filter.values()) {
            val fw = font.width(f.label)
            val hovered = mouseX in (fx - 3)..(fx + fw + 3) && mouseY in y..(y + 16)
            g.drawString(font, f.label, fx, y + 4, if (filter == f) ClientUi.TEXT else if (hovered) ClientUi.MUTED else ClientUi.DIM, false)
            if (filter == f) g.fill(fx, y + 14, fx + fw, y + 16, ClientUi.ACCENT_A)
            hit(fx - 3, y, fw + 6, 18) { filter = f; cardsScroll = 0 }
            fx += fw + 14
        }
        val (label, on, set) = when {
            tab == Tab.CAPES && plus -> Triple("Cloth cape", cape.cloth(), cape::setCloth)
            tab == Tab.PETS -> Triple("Other players' pets", cape.othersPets(), cape::setOthersPets)
            else -> return
        }
        val toggleX = x + w - 34
        val text = trim(label, toggleX - 6 - fx)
        val textX = toggleX - 6 - font.width(text)
        val hovered = mouseX in textX..(x + w) && mouseY in y..(y + 16)
        g.drawString(font, text, textX, y + 4, if (hovered) ClientUi.TEXT else ClientUi.MUTED, false)
        ClientUi.drawMinimalToggle(g, toggleX, y + 1, on, hovered, "cosmetics:$label")
        hit(textX, y, x + w - textX, 16) { set(!on); RiverRuntime.saveConfig() }
    }

    private var cardsScroll = 0
    private var cardsMaxScroll = 0
    private var cardsRect = intArrayOf(0, 0, 0, 0)

    override fun mouseScrolled(mouseX: Double, mouseY: Double, deltaX: Double, deltaY: Double): Boolean {
        if (mouseX >= cardsRect[0] && mouseX <= cardsRect[2] && mouseY >= cardsRect[1] && mouseY <= cardsRect[3] && cardsMaxScroll > 0) {
            cardsScroll = (cardsScroll - (deltaY * 36).toInt()).coerceIn(0, cardsMaxScroll)
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY)
    }

    private companion object {
        /** The header row, the same height on every River screen. */
        const val HEADER_H = 34
        /** Space around the panel: it fills the rest of the screen. */
        const val MARGIN = 10
        /** The cape code row and the line under it for its message. */
        const val REDEEM_BLOCK = 40
        /** The three places something can be worn, above the cards. */
        const val SLOT_H = 38
        /** In a small window: just their names. */
        const val SLOT_SMALL = 22
        /** A square photo of a lake at sunset, and how far down it you stand: a little into the grass, which starts at 0.8. */
        val STAGE: McId = McId.fromNamespaceAndPath("clientcore", "textures/cosmetics/stage.png")
        const val STAGE_GROUND = 0.85f
        /** Gold for River Plus: the badge, the tag and the locked state. */
        val GOLD: Int = 0xFFE8B84A.toInt()
    }

    // ------------------------------------------------------------------ 3D preview

    /** The pet on the stage, made new when another one is chosen. */
    private var stagePet: PetShow? = null
    private var petRect = intArrayOf(0, 0, 0, 0)

    /** The photo, [side] by [side], cut to this box with round corners. Drawn in screen pixels, so the corners are smooth. */
    private fun drawPhoto(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, side: Int) {
        val s = mcClient.window.guiScale.toInt().coerceAtLeast(1)
        val left = x * s
        val top = y * s
        val pw = w * s
        val ph = h * s
        val full = side * s
        val u = (full - pw) / 2f
        val v = (full - ph).toFloat()
        val r = ClientUi.RADIUS_PANEL * s
        ClientUi.withTransform(g, 0f, 0f, 1f / s) {
            g.riverBlit(STAGE, left, top + r, u, v + r, pw, ph - r * 2, pw, ph - r * 2, full, full)
            for (row in 0 until r) {
                val up = r - row - 0.5f
                val inset = (r - sqrt(r * r - up * up)).roundToInt()
                val rw = pw - inset * 2
                g.riverBlit(STAGE, left + inset, top + row, u + inset, v + row, rw, 1, rw, 1, full, full)
                val below = ph - 1 - row
                g.riverBlit(STAGE, left + inset, top + below, u + inset, v + below, rw, 1, rw, 1, full, full)
            }
        }
    }

    private fun drawStage(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, cape: CapeModule, mouseX: Int, mouseY: Int) {
        previewRect = intArrayOf(x, y, x + w, y + h)
        // The picture covers the stage; what does not fit is cut off at the top and the sides.
        val side = max(w, h)
        drawPhoto(g, x, y, w, h, side)
        val ground = y + h - (side * (1f - STAGE_GROUND)).roundToInt()

        // One block is this many pixels. With a pet next to you, you move over a little.
        val block = min(h * 0.32f, w * 0.40f)
        val pet = PetCosmetics.shownOnSelf()
        val aside = ClientUi.animate("cosmetics:aside", if (pet != null) 1f else 0f, 8f)
        val cx = (x + w / 2 - aside * block * 0.38f).roundToInt()

        // Your back for a cape or wings, your face for a pet, swaying a little. Dragging turns it further.
        val best = if (tab == Tab.PETS) 18f else 152f
        val spin = ClientUi.animate("cosmetics:turn", best, 7f) + 20f * sin(System.currentTimeMillis() % 12000L / 12000f * 6.2832f) + manualRotY
        g.enableScissor(x, y, x + w, y + h)
        drawPlayer(g, x, y, w, h, cx, ground, block, spin)
        g.disableScissor()

        if (pet == null) { stagePet = null; petRect = intArrayOf(0, 0, 0, 0) }
        else {
            val show = stagePet?.takeIf { it.style == pet } ?: PetShow(pet).also { it.play(PetMesh.Move.HAPPY); stagePet = it }
            val size = block * 1.15f
            val petX = (cx + block * 1.02f).roundToInt()
            val lift = if (show.flies) 0.55f + 0.06f * sin(System.currentTimeMillis() % 3000L / 3000f * 6.2832f) else 0f
            val half = (size * 0.85f).roundToInt()
            petRect = intArrayOf(petX - half / 2 - 4, ground - ((lift + 0.75f) * size).roundToInt(), petX + half / 2 + 4, ground + 2)
//? if >=1.21.10 {
            PetGuiRenderer.submit(g, pet.id, show.points(lookYaw = 20f, lookPitch = 12f), size, -28f, 6f, lift + 0.35f,
                petX - half, ground - (size * 2.3f).toInt(), petX + half, ground + (size * 0.35f).roundToInt(), clip(previewRect))
//?} else {
/*            drawPicture(g, pet.preview, petX - half, ground - ((lift + 1f) * size).roundToInt(), half * 2, (size * 1.1f).roundToInt())
*///?}
        }

        // On the earth below: the name of what this is about, and where to get it if it is not yours.
        val trying = when (tab) {
            Tab.CAPES -> RiverCape.tryOn != null
            Tab.WINGS -> WingCosmetics.tryOn != null
            Tab.PETS -> PetCosmetics.tryOn != null
        }
        val name = trim(nameOf(tab, cape) ?: tab.none, w - 12)
        val roomy = y + h - ground >= 44
        val nameY = (ground + y + h) / 2 - (if (!trying) 4 else if (roomy) 12 else 20)
        if (roomy || !trying) g.drawString(font, name, x + (w - font.width(name)) / 2, nameY, 0xFFF3F4F6.toInt(), true)
        if (trying) {
            val store = when (tab) {
                Tab.CAPES -> null
                Tab.WINGS -> WingCosmetics.tryOn?.storePage
                Tab.PETS -> PetCosmetics.tryOn?.storePage
            }
            val label = if (store == null) "Get River Plus" else if (tab == Tab.PETS) "Get this pet" else "Get these wings"
            val bw = font.width(label) + 20
            drawLinkButton(g, x + (w - bw) / 2, nameY + 13, bw, label, mouseX, mouseY,
                if (store != null) "https://riverclient.xyz/store/$store/" else "https://riverclient.xyz/plus/?name=${mcClient.user.name}")
        }
    }

    /** Your player with everything on, its feet at [cx] and [ground], [block] pixels to a block. */
    private fun drawPlayer(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, cx: Int, ground: Int, block: Float, spin: Float) {
        // Where that is from the middle of the stage, in blocks: the game draws it from there.
        val fromMiddle = Vector3f((cx - (x + w / 2f)) / block, (ground - (y + h / 2f)) / block, 0f)
        val player = mcClient.player
        if (player != null) {
//? if >=1.21.9 {
            // Render the REAL player entity through the entity pipeline: correct depth
            // (cape sits behind the body), all render layers apply (River cape included),
            // and the display name carries the River badge from the mixin.
            val renderer = mcClient.entityRenderDispatcher.getRenderer(player)
            val state = renderer.createRenderState(player, 1f)
            if (state is LivingEntityRenderState) {
                state.bodyRot = 180f + spin
                // yRot/xRot are the head's rotation RELATIVE to the body here
                // (HumanoidModel does head.yRot = state.yRot directly), so zero
                // them to keep the head locked to the spinning body.
                state.yRot = 0f
                state.xRot = 0f
                state.pose = Pose.STANDING
                if (state is net.minecraft.client.renderer.entity.state.HumanoidRenderState) {
                    // Opened while gliding or swimming, it still stands.
                    state.isFallFlying = false
                    state.swimAmount = 0f
                    // An elytra covers the back, which is the part this screen is about.
                    if (state.chestEquipment.`is`(net.minecraft.world.item.Items.ELYTRA)) state.chestEquipment = net.minecraft.world.item.ItemStack.EMPTY
                }
//?} elif >=1.21.6 {
/*            // 1.21.6 through 1.21.8 have the same classic InventoryScreen helper as
            // 1.21.4, but it takes the destination rect (x1, y1, x2, y2) rather than an
            // anchor point, so the call is spelled out separately here.
            val tilt = Quaternionf().rotateX(Math.toRadians(rotX.toDouble()).toFloat())
            val pose = Quaternionf().rotateZ(Math.PI.toFloat())
                .mul(Quaternionf().rotateY(Math.toRadians(spin.toDouble()).toFloat()))
            InventoryScreen.renderEntityInInventory(g, x, y, x + w, y + h, block, fromMiddle, pose, tilt, player)

            // displayName already carries the badge from PlayerDisplayNameMixin, so it is
            // not added again here - doing both is what drew it twice. The bare block keeps
            // the brace after these version branches closing something on every version: on
            // 1.21.11 it closes the render-state check instead.
            val name: Component = player.displayName ?: Component.literal(player.name.string)
            run {
*///?} else {
/*            // 1.21.4 has no GuiGraphics.submitEntityRenderState (that deferred-submit path
            // came with a later render rewrite). InventoryScreen's classic helper draws the
            // real live entity through the normal entity render pipeline instead - same
            // effect: every render layer applies, River cape included via AvatarCapeMixin.
            // Spin is baked into the pose quaternion since there's no render-state field to
            // set it on directly here.
            val tilt = Quaternionf().rotateX(Math.toRadians(rotX.toDouble()).toFloat())
            val pose = Quaternionf().rotateZ(Math.PI.toFloat())
                .mul(Quaternionf().rotateY(Math.toRadians(spin.toDouble()).toFloat()))
            InventoryScreen.renderEntityInInventory(g, cx.toFloat(), ground.toFloat(), block, Vector3f(0f, 0f, 0f), pose, tilt, player)

            // displayName already carries the badge from PlayerDisplayNameMixin, so it is
            // not added again here - doing both is what drew it twice. The bare block keeps
            // the brace after these version branches closing something on every version: on
            // 1.21.11 it closes the render-state check instead.
            val name: Component = player.displayName ?: Component.literal(player.name.string)
            run {
*///?}
            }
//? if >=1.21.9 {
            state.lightCoords = 0xF000F0
            state.isDiscrete = false
            state.distanceToCameraSq = 0.0
            /*
              The name is drawn by hand below rather than hung off the entity.

              A floating nametag is scaled with the model it belongs to, and the model is
              scaled to fill the box. Unlocking a cape adds a row of cards, which makes
              the panel and the box taller, which made the name grow until it ran off the
              side. Drawn separately it is the same size whatever the box does.
            */
            state.nameTag = null

            // The name sits in the headroom at the top of the box, at a fixed size, with
            // the badge that the display name already carries.
            val label = player.displayName
            val labelWidth = font.width(label)
            g.drawString(
                font, label,
                x + ((w - labelWidth) / 2).coerceAtLeast(4),
                y + 8,
                -1, true
            )

            val tilt = Quaternionf().rotateX(Math.toRadians(-6.0).toFloat())
            val pose = Quaternionf().rotateZ(Math.PI.toFloat()).mul(tilt)
            g.submitEntityRenderState(state, block, fromMiddle, pose, tilt, x, y, x + w, y + h)
//?} else {
/*            g.drawString(font, name, x + (w - font.width(name)) / 2, y + 8, -1, true)
*///?}
        } else {
//? if >=1.21.9 {
            // No world (opened from the main menu) - flat skin-widget path, with the styled
            // name drawn as 2D text where the floating tag would be. The body and the cape are
            // separate pictures with no depth between them, so whichever is nearer goes last.
            val skin = skinLookup.get()
            if (skin != null) {
                val model = if (skin.model() == PlayerModelType.SLIM) slimModel else wideModel
                // A player in the world is drawn at 15/16 of the model's size. The picture's bottom
                // edge is a tenth of a block below the feet, and it reaches past the stage, which cuts it off.
                val scale = block * 0.9375f
                val half = maxOf(cx - x, x + w - cx)
                val x0 = cx - half; val x1 = cx + half; val y0 = y; val y1 = ground + (scale * 0.101f).roundToInt()
                val capeTexture = RiverCape.capeStyleFor(mcClient.user.profileId)?.let { RiverCape.previewTexture(it) }
                    ?: skin.cape()?.texturePath()
                val facingCamera = kotlin.math.cos(Math.toRadians(spin.toDouble())) > 0.0
                // Wings stick out furthest behind the back, so they are the farthest picture
                // when the front faces the camera and the nearest when the back does.
                val wing = WingCosmetics.shownOnSelf()?.id
                if (wing != null && facingCamera) {
                    dev.wyz.clientcore.cosmetic.WingGuiRenderer.submit(g, wing, scale, rotX, spin, -1.0625f, x0, y0, x1, y1, clip(previewRect))
                }
                if (capeTexture != null && facingCamera) {
                    g.submitSkinRenderState(capeModel, capeTexture, scale, rotX, spin, -1.0625f, x0, y0, x1, y1)
                }
                g.submitSkinRenderState(
                    model, skin.body().texturePath(),
                    scale, rotX, spin, -1.0625f,
                    x0, y0, x1, y1
                )
                if (capeTexture != null && !facingCamera) {
                    g.submitSkinRenderState(capeModel, capeTexture, scale, rotX, spin, -1.0625f, x0, y0, x1, y1)
                }
                if (wing != null && !facingCamera) {
                    dev.wyz.clientcore.cosmetic.WingGuiRenderer.submit(g, wing, scale, rotX, spin, -1.0625f, x0, y0, x1, y1, clip(previewRect))
                }
            }
//?} else {
/*            // No world (opened from the main menu) - no live entity to render through the
            // helper above, so just show the styled name where the 3D preview would be.
*///?}
            val name = Component.empty().append(RiverBadgeState.badgeComponent()).append(Component.literal(" ")).append(Component.literal(mcClient.user.name))
//? if >=1.21.9 {
            g.drawString(font, name, x + (w - font.width(name)) / 2, y + 8, -1, true)
//?} else {
/*            g.drawString(font, name, x + (w - font.width(name)) / 2, y + h / 2 - 4, -1, true)
*///?}
        }
    }

    // ------------------------------------------------------------------ cards + rows

    /**
     * Code box for capes a creator gives out. Always present rather than appearing only
     * when something is locked: somebody handed a code needs somewhere to put it, and
     * hunting for a field that only exists once you already know what it unlocks is worse
     * than one quiet row that is always in the same place.
     */
    private fun drawRedeemRow(g: GuiGraphics, x: Int, y: Int, w: Int, mouseX: Int, mouseY: Int) {
        val btnW = 62
        val hint = "Have a cape code?"
        // The box takes whatever the column has left, so it never runs past the panel.
        val boxW = (w - font.width(hint) - 8 - btnW - 6).coerceIn(60, 120)
        val boxH = 18

        g.drawString(font, hint, x, y + 5, ClientUi.DIM, false)
        val boxX = x + font.width(hint) + 8
        val boxHovered = mouseX in boxX..(boxX + boxW) && mouseY in y..(y + boxH)
        val boxAnim = ClientUi.hover("redeembox", boxHovered || redeemFocused)
        g.fill(boxX, y, boxX + boxW, y + boxH, wellBg())
        ClientUi.drawRoundedBorder(
            g, boxX, y, boxW, boxH, 0,
            if (redeemFocused) ClientUi.alpha(ClientUi.ACCENT_B, 0.85f)
            else ClientUi.mix(ClientUi.BORDER, ClientUi.over(ClientUi.alpha(0xFFFFFFFF.toInt(), 0.14f), ClientUi.BORDER), boxAnim)
        )
        val shownCode = trim(redeemInput, boxW - 12)
        if (redeemInput.isEmpty()) {
            g.drawString(font, "Cape code", boxX + 6, y + 5, if (redeemFocused) ClientUi.alpha(ClientUi.DIM, 0.6f) else ClientUi.DIM, false)
        } else {
            g.drawString(font, shownCode, boxX + 6, y + 5, ClientUi.TEXT, false)
        }
        if (redeemFocused && System.currentTimeMillis() / 530 % 2 == 0L) {
            val caretX = boxX + 6 + (if (redeemInput.isEmpty()) 0 else font.width(shownCode)) + 1
            g.fill(caretX, y + 4, caretX + 1, y + 14, ClientUi.TEXT)
        }
        hit(boxX, y, boxW, boxH) { redeemFocused = true }

        val btnX = boxX + boxW + 6
        val btnHovered = mouseX in btnX..(btnX + btnW) && mouseY in y..(y + boxH)
        val label = if (redeeming) "..." else "Redeem"
        val ready = redeemInput.isNotEmpty() && !redeeming
        val btnAnim = ClientUi.hover("redeembtn", btnHovered)
        if (ready) {
            g.fill(btnX, y, btnX + btnW, y + boxH, ClientUi.mix(ClientUi.ACCENT_A, ClientUi.over(ClientUi.alpha(0xFFFFFFFF.toInt(), 0.14f), ClientUi.ACCENT_A), btnAnim))
            g.fill(btnX, y, btnX + btnW, y + 1, ClientUi.alpha(0xFFFFFFFF.toInt(), 0.14f))
        } else {
            g.fill(btnX, y, btnX + btnW, y + boxH, ClientUi.alpha(0xFFFFFFFF.toInt(), 0.03f + 0.04f * btnAnim))
            ClientUi.drawRoundedBorder(g, btnX, y, btnW, boxH, 0, ClientUi.BORDER)
        }
        g.drawString(font, label, btnX + (btnW - font.width(label)) / 2, y + 5, if (ready) ClientUi.TEXT else ClientUi.DIM, false)
        hit(btnX, y, btnW, boxH) { submitRedeem() }

        if (redeemMessage.isNotEmpty()) {
            g.drawString(
                font, trim(redeemMessage, w), x, y + boxH + 5,
                if (redeemOk) ClientUi.POSITIVE else ClientUi.MUTED, false
            )
        }
    }

    private fun submitRedeem() {
        if (redeeming || redeemInput.isEmpty()) return
        redeeming = true
        redeemMessage = "Checking..."
        redeemOk = false
        CapeEntitlements.redeem(redeemInput) { ok, message ->
            // Called from the network thread, so the result is applied on the client thread.
            mcClient.execute {
                redeeming = false
                redeemOk = ok
                redeemMessage = message
                if (ok) {
                    redeemInput = ""
                    redeemFocused = false
                }
            }
        }
    }

    /** A gold button that opens the page where this can be had, after vanilla's link question. */
    private fun drawLinkButton(g: GuiGraphics, x: Int, y: Int, w: Int, label: String, mouseX: Int, mouseY: Int, link: String) {
        val hovered = mouseX in x..(x + w) && mouseY in y..(y + 18)
        val anim = ClientUi.hover("cosmetics:$label:$y", hovered)
        g.fill(x, y, x + w, y + 18, ClientUi.mix(GOLD, 0xFFFFD98A.toInt(), anim))
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 5, 0xFF241A05.toInt(), false)
        hit(x, y, w, 18) {
//? if >=26.3 {
/*            net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(link))
*///?} else {
            net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, link)
//?}
        }
    }

    /** A text field's well: darker than what it sits on, and see-through on glass. */
    private fun wellBg(): Int = if (ClientUi.glassFrame) ClientUi.alpha(0xFF000000.toInt(), 0.38f)
        else ClientUi.over(ClientUi.alpha(0xFF000000.toInt(), 0.32f), ClientUi.PANEL)

    // ------------------------------------------------------------------ input

//? if >=1.21.9 {
    override fun mouseClicked(event: MouseButtonEvent, doubled: Boolean): Boolean {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubled)
        val mx = event.x()
        val my = event.y()
        // Buttons first: one of them can be on the stage.
        hits.lastOrNull { mx >= it.x1 && mx <= it.x2 && my >= it.y1 && my <= it.y2 }?.let { it.onClick(); return true }
        if (mx >= previewRect[0] && mx <= previewRect[2] && my >= previewRect[1] && my <= previewRect[3]) {
            // Click the pet and it does its trick.
            if (mx >= petRect[0] && mx <= petRect[2] && my >= petRect[1] && my <= petRect[3]) stagePet?.play(PetMesh.Move.TRICK)
//?} else {
/*    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(mouseX, mouseY, button)
        hits.lastOrNull { mouseX >= it.x1 && mouseX <= it.x2 && mouseY >= it.y1 && mouseY <= it.y2 }?.let { it.onClick(); return true }
        if (mouseX >= previewRect[0] && mouseX <= previewRect[2] && mouseY >= previewRect[1] && mouseY <= previewRect[3]) {
*///?}
            draggingPreview = true
            return true
        }
//? if >=1.21.9 {
        return super.mouseClicked(event, doubled)
//?} else {
/*        return super.mouseClicked(mouseX, mouseY, button)
*///?}
    }

//? if >=1.21.9 {
    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
//?} else {
/*    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
*///?}
        if (draggingPreview) {
            manualRotY += dragX.toFloat() * 2.5f
            rotX = (rotX - dragY.toFloat() * 1.5f).coerceIn(-50f, 20f)
            return true
        }
//? if >=1.21.9 {
        return super.mouseDragged(event, dragX, dragY)
//?} else {
/*        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
*///?}
    }

//? if >=1.21.9 {
    override fun mouseReleased(event: MouseButtonEvent): Boolean {
//?} else {
/*    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
*///?}
        draggingPreview = false
//? if >=1.21.9 {
        return super.mouseReleased(event)
//?} else {
/*        return super.mouseReleased(mouseX, mouseY, button)
*///?}
    }

//? if >=1.21.9 {
    override fun charTyped(event: CharacterEvent): Boolean {
        val text = event.codepointAsString()
//?} else {
/*    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        val text = codePoint.toString()
*///?}
        if (redeemFocused) {
            // Codes are letters and digits, upper case, so a code copied in any casing works.
            val filtered = text.filter { it.isLetterOrDigit() }
            if (filtered.isNotEmpty() && redeemInput.length < 24) redeemInput += filtered.uppercase()
            return true
        }
//? if >=1.21.9 {
        return super.charTyped(event)
//?} else {
/*        return super.charTyped(codePoint, modifiers)
*///?}
    }

    override fun init() {
        super.init()
        // Refreshed when the wardrobe opens rather than on a timer: this is the only screen
        // that cares, and a cosmetic list does not need to be current to the second.
        CapeEntitlements.refresh()
    }

//? if >=1.21.9 {
    override fun keyPressed(event: KeyEvent): Boolean {
        val key = event.key()
//?} else {
/*    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val key = keyCode
*///?}
        /*
          The code box takes typing first, otherwise every letter of a code is read as a
          keybind and Escape closes the screen mid-entry rather than leaving the field.
        */
        if (redeemFocused) {
            when (key) {
                GLFW.GLFW_KEY_ESCAPE -> {
                    redeemFocused = false
                    return true
                }
                GLFW.GLFW_KEY_BACKSPACE -> {
                    redeemInput = redeemInput.dropLast(1)
                    return true
                }
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    submitRedeem()
                    return true
                }
            }
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose()
            return true
        }
//? if >=1.21.9 {
        return super.keyPressed(event)
//?} else {
/*        return super.keyPressed(keyCode, scanCode, modifiers)
*///?}
    }

    /** Whether the screen this was opened from was drawn behind it this frame. */
    private var parentShown = false

    /** The screen this was opened from - the River menu, the title screen - behind it. */
//? if >=26.1 {
/*    override fun extractBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
*///?} else {
    override fun renderBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
//?}
        parentShown = ClientUi.drawParentScreen(g, parent, width, height, partialTick)
        if (parentShown) return
//? if >=26.1 {
/*        super.extractBackground(g, mouseX, mouseY, partialTick)
*///?} else {
        super.renderBackground(g, mouseX, mouseY, partialTick)
//?}
    }

    override fun onClose() {
        RiverRuntime.saveConfig()
        minecraft?.setScreen(parent)
    }

    override fun removed() {
        super.removed()
        // Nothing tried on outlives the screen.
        RiverCape.tryOn = null
        WingCosmetics.tryOn = null
        PetCosmetics.tryOn = null
    }

    override fun isPauseScreen(): Boolean = false

    private fun trim(text: String, maxWidth: Int): String {
        if (font.width(text) <= maxWidth) return text
        var t = text
        while (t.isNotEmpty() && font.width("$t…") > maxWidth) t = t.dropLast(1)
        return "$t…"
    }
}

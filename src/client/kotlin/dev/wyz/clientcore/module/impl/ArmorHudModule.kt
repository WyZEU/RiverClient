package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.ui.RiverItems
import dev.wyz.clientcore.config.ArmorHudSettings
import dev.wyz.clientcore.module.HudStack
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import kotlin.math.sin

class ArmorHudModule : Module("armor_hud", "Armor HUD", "Armor, held items and durability", ModuleCategory.HUD, "item:minecraft:diamond_chestplate", 8, 140) {

    private companion object {
        // Classic worn-equipment gold - warm, on the ClientUi WARNING hue - with a red for critical pieces.
        const val GOLD = 0xFFFFD46B.toInt()
        const val CRITICAL = 0xFFFF6B6B.toInt()
    }

    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.ARMOR
    override val hudStack: HudStack = HudStack.TOP_RIGHT

    /** Head to feet, then what you are holding - the order the HUD draws in. */
    private fun slotOrder(): List<EquipmentSlot> {
        val armor = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)
        return if (effectiveArmorHud().showHeldItems) {
            armor + listOf(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND)
        } else {
            armor
        }
    }

    /** Width the durability text needs: "324" or, with the max shown, "324/324". */
    private fun numberWidth(font: Font): Int {
        val ah = effectiveArmorHud()
        if (!ah.showDurabilityNumbers) return 0
        return font.width(if (ah.showMaxDurability) "2031/2031" else "2031") + 8
    }

    private var warnSoundLastGameTime: Long = -1_000_000L
    private var wasArmorLow: Boolean = false

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Armor"))
        list.add(BoolSetting("Horizontal layout", { mutableStyle().layoutHorizontal }, { mutableStyle().layoutHorizontal = it }))
        list.add(IntSetting("Slot size", 14, 40, { mutableArmorHud().slotSize }, { mutableArmorHud().slotSize = it }))
        list.add(IntSetting("Slot spacing", 0, 12, { mutableArmorHud().slotSpacing }, { mutableArmorHud().slotSpacing = it }))
        list.add(IntSetting("Icon scale", 60, 130, { mutableArmorHud().itemIconScalePercent }, { mutableArmorHud().itemIconScalePercent = it }, "%"))
        list.add(BoolSetting("Held items", { mutableArmorHud().showHeldItems }, { mutableArmorHud().showHeldItems = it }))
        list.add(BoolSetting("Durability numbers", { mutableArmorHud().showDurabilityNumbers }, { mutableArmorHud().showDurabilityNumbers = it }))
        if (effectiveArmorHud().showDurabilityNumbers) {
            list.add(BoolSetting("Show max durability", { mutableArmorHud().showMaxDurability }, { mutableArmorHud().showMaxDurability = it }))
            list.add(ChoiceSetting(
                "Number style",
                listOf("Gold", "Durability", "Gradient"),
                { when (mutableArmorHud().numberStyle) { "gold" -> "Gold"; "gradient" -> "Gradient"; else -> "Durability" } },
                { mutableArmorHud().numberStyle = when (it) { "Gold" -> "gold"; "Gradient" -> "gradient"; else -> "durability" } }
            ))
            list.add(ChoiceSetting(
                "Number side",
                listOf("Left", "Right"),
                { if (mutableArmorHud().durabilityNumbersLeft) "Left" else "Right" },
                { mutableArmorHud().durabilityNumbersLeft = it == "Left" }
            ))
        }
        list.add(BoolSetting("Show empty slots", { mutableArmorHud().showEmptySlots }, { mutableArmorHud().showEmptySlots = it }))
        list.add(SectionSetting("Low durability warning"))
        list.add(BoolSetting("Visual warning", { mutableArmorHud().warnVisual }, { mutableArmorHud().warnVisual = it }))
        list.add(BoolSetting("Warning sound", { mutableArmorHud().warnSound }, { mutableArmorHud().warnSound = it }))
        val armor = effectiveArmorHud()
        if (armor.warnVisual || armor.warnSound || (armor.showDurabilityNumbers && armor.numberStyle != "gradient")) {
            list.add(IntSetting("Warn below", 5, 45, { mutableArmorHud().warnDurabilityPercent }, { mutableArmorHud().warnDurabilityPercent = it }, "%"))
        }
    }

    override fun resetModuleSettings() {
        super.resetModuleSettings()
        startingLook()
    }

    /** One tidy column with only what is worn. The shared default is a row, which runs across the crosshair. */
    override fun startingLook() {
        mutableStyle().layoutHorizontal = false
        mutableArmorHud().apply {
            showOuterBackground = false
            showDurability = false
            showDurabilityNumbers = true
            numberStyle = "gold"
            durabilityNumbersLeft = true
            showEmptySlots = false
            slotBackgroundOpacity = 0
            borderOpacity = 0
            borderThickness = 0
            outerBackgroundOpacity = 0
        }
    }

    override fun editorApproximateSize(client: Minecraft): Pair<Int, Int> {
        val ah = effectiveArmorHud()
        val horizontal = effectiveStyle().layoutHorizontal
        val gap = ah.slotSpacing
        val cell = ah.slotSize
        val textW = numberWidth(client.font)
        val rows = slotOrder().size
        val rowH = maxOf(cell, client.font.lineHeight)
        val rowW = cell + textW
        val w = if (horizontal) rowW * rows + gap * (rows - 1) else rowW
        val h = if (horizontal) rowH else rowH * rows + gap * (rows - 1)
        val s = scaleFactor()
        return Pair((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1))
    }

    override fun tick(client: Minecraft) {
        if (!active) return
        val player = client.player ?: return
        val level = player.level()
        val ah = effectiveArmorHud()
        if (!ah.warnSound) return

        val threshold = ah.warnDurabilityPercent / 100f
        val anyLow = slotOrder().any { slot ->
            val st = player.getItemBySlot(slot)
            durabilityRatio(st)?.let { it <= threshold } == true
        }

        val now = level.gameTime
        val interval = ah.warnSoundIntervalTicks.coerceAtLeast(15)
        if (anyLow) {
            val firstEdge = !wasArmorLow
            val dueRepeat = now - warnSoundLastGameTime >= interval
            if (firstEdge || dueRepeat) {
                client.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT, 1.2f))
                warnSoundLastGameTime = now
            }
        }
        wasArmorLow = anyLow
    }

    override fun render(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        val player = client.player ?: return
        renderSlots(client, graphics, slotOrder().map { player.getItemBySlot(it) }, tickDelta)
    }

    override fun renderEditorPreview(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        // Mixed set with one piece missing, closer to what a real inventory looks like.
        val sample = mutableListOf(
            RiverItems.stack(Items.NETHERITE_HELMET),
            RiverItems.stack(Items.DIAMOND_CHESTPLATE),
            ItemStack.EMPTY,
            RiverItems.stack(Items.IRON_BOOTS)
        )
        val remaining = mutableListOf<Int?>(92, 81, null, 38)
        if (effectiveArmorHud().showHeldItems) {
            sample.add(RiverItems.stack(Items.DIAMOND_SWORD))
            sample.add(RiverItems.stack(Items.SHIELD))
            remaining.add(1245)
            remaining.add(300)
        }
        renderSlots(client, graphics, sample, tickDelta, remaining)
    }

    private fun renderSlots(
        client: Minecraft,
        graphics: GuiGraphics,
        stacks: List<ItemStack>,
        tickDelta: Float,
        sampleDurability: List<Int?>? = null
    ) {
        val ah = effectiveArmorHud()
        val st = effectiveStyle()
        val horizontal = st.layoutHorizontal
        val gap = ah.slotSpacing
        val cell = ah.slotSize
        val font = client.font
        val rowH = maxOf(cell, font.lineHeight)
        val textW = numberWidth(font)
        val rowW = cell + textW
        // When numbers sit on the left, the icon column shifts right to make room.
        val iconOffset = if (ah.durabilityNumbersLeft) textW else 0

        var ox = x
        var oy = y
        val pulse = warnPulse(client, tickDelta)
        val threshold = ah.warnDurabilityPercent / 100f

        slotOrder().forEachIndexed { i, slot ->
            val sx = (if (horizontal) ox + i * (rowW + gap) else ox) + iconOffset
            val sy = if (horizontal) oy else oy + i * (rowH + gap)
            val stack = stacks.getOrNull(i) ?: ItemStack.EMPTY
            if (stack.isEmpty && sampleDurability == null && !ah.showEmptySlots) return@forEachIndexed
            val ratio = durabilityRatio(stack)
            val warn = ah.warnVisual && ratio != null && ratio <= threshold
            drawSlot(graphics, font, stack, slot, sx, sy, cell, ah, pulse, warn, sampleDurability?.getOrNull(i))
        }
    }

    private fun durabilityRatio(stack: ItemStack): Float? {
        if (!stack.isDamageableItem) return null
        val max = stack.maxDamage
        if (max <= 0) return null
        return (max - stack.damageValue).toFloat() / max.toFloat()
    }

    private fun warnPulse(client: Minecraft, tickDelta: Float): Float {
        val t = (client.level?.gameTime ?: 0L).toDouble() + tickDelta.toDouble()
        return ((sin(t * 0.15) * 0.5 + 0.5).toFloat()).coerceIn(0f, 1f)
    }

    private fun drawSlot(
        graphics: GuiGraphics,
        font: Font,
        stack: ItemStack,
        slot: EquipmentSlot,
        ax: Int,
        ay: Int,
        size: Int,
        ah: ArmorHudSettings,
        pulse: Float,
        warn: Boolean,
        sampleRemaining: Int? = null
    ) {
        val showItem = stack.isEmpty.not() || ah.showEmptySlots
        if (showItem) {
            val toRender = if (stack.isEmpty) ghostStack(slot) else stack
            val scale = ah.itemIconScalePercent.coerceIn(60, 130) / 100f
            val cx = ax + size / 2
            val cy = ay + size / 2
            renderItemCentered(graphics, toRender, cx, cy, scale)
            if (stack.isEmpty) {
                val ghostMask = (0x7A shl 24) or 0x00_00_00
                graphics.fill(ax, ay, ax + size, ay + size, ghostMask)
            }
        }

        val ratio = durabilityRatio(stack)
        val maxD = stack.maxDamage
        if (ah.showDurabilityNumbers && ((ratio != null && stack.isEmpty.not()) || sampleRemaining != null)) {
            val rem = sampleRemaining ?: (maxD - stack.damageValue)
            val shownRatio = sampleRemaining?.let { rem.toFloat() / maxD.coerceAtLeast(1).toFloat() } ?: ratio ?: 1f
            // "70/324" says how worn the piece is; "70" on its own does not.
            val remText = if (ah.showMaxDurability && maxD > 0) "$rem/$maxD" else rem.toString()
            val tx = if (ah.durabilityNumbersLeft) ax - 6 - font.width(remText) else ax + size + 6
            val ty = ay + (size - font.lineHeight) / 2
            val warnRatio = ah.warnDurabilityPercent / 100f
            val goldStyle = ah.numberStyle == "gold"
            val col = if (goldStyle) {
                // Fresh armor reads clean white; gold means it has taken wear, red is critical.
                when {
                    shownRatio >= 0.999f -> 0xFFFFFFFF.toInt()
                    shownRatio <= warnRatio -> CRITICAL
                    else -> GOLD
                }
            } else if (ah.numberStyle == "gradient") {
                gradientColor(shownRatio)
            } else {
                when {
                    shownRatio >= 0.999f -> 0xFFFFFFFF.toInt()
                    shownRatio > 0.6f -> 0xFFD1D5DB.toInt()
                    shownRatio > warnRatio -> 0xFFE6C229.toInt()
                    else -> CRITICAL
                }
            }
            // Gold reads best with a drop shadow (RuneScape-style); graded numbers stay flat.
            graphics.drawString(font, remText, tx, ty, col, goldStyle)
        }

        if (warn && stack.isEmpty.not()) {
            graphics.drawString(font, "!", ax + size - 2, ay + 1, 0xFFFFD166.toInt(), false)
        }
    }

    /** Green when full, through yellow and orange, to red when nearly broken. */
    private fun gradientColor(ratio: Float): Int {
        val stops = intArrayOf(0xFFFF5555.toInt(), 0xFFFF9F43.toInt(), 0xFFFFE066.toInt(), 0xFF7CE38B.toInt())
        val t = ratio.coerceIn(0f, 1f) * (stops.size - 1)
        val i = t.toInt().coerceAtMost(stops.size - 2)
        val f = t - i
        fun ch(shift: Int) = (((stops[i] shr shift) and 0xFF) * (1f - f) + ((stops[i + 1] shr shift) and 0xFF) * f).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun ghostStack(slot: EquipmentSlot): ItemStack = when (slot) {
        EquipmentSlot.HEAD -> RiverItems.stack(Items.IRON_HELMET)
        EquipmentSlot.CHEST -> RiverItems.stack(Items.IRON_CHESTPLATE)
        EquipmentSlot.LEGS -> RiverItems.stack(Items.IRON_LEGGINGS)
        EquipmentSlot.FEET -> RiverItems.stack(Items.IRON_BOOTS)
        EquipmentSlot.MAINHAND -> RiverItems.stack(Items.IRON_SWORD)
        EquipmentSlot.OFFHAND -> RiverItems.stack(Items.SHIELD)
        else -> ItemStack.EMPTY
    }

    private fun renderItemCentered(graphics: GuiGraphics, stack: ItemStack, cx: Int, cy: Int, scale: Float) {
        if (stack.isEmpty) return
        val pose = graphics.pose()
//? if >=1.21.6 {
        pose.pushMatrix()
        pose.translate(cx.toFloat(), cy.toFloat())
        pose.scale(scale, scale)
        pose.translate(-8f, -8f)
//?} else {
/*        pose.pushPose()
        pose.translate(cx.toFloat(), cy.toFloat(), 0f)
        pose.scale(scale, scale, 1f)
        pose.translate(-8f, -8f, 0f)
*///?}
        graphics.renderItem(stack, 0, 0)
//? if >=1.21.6 {
        pose.popMatrix()
//?} else {
/*        pose.popPose()
*///?}
    }
}

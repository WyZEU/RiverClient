package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.HudStack
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.ui.ClientUi
import net.minecraft.client.Minecraft
//? if >=26.2 {
/*import net.minecraft.client.gui.Hud
*///?} else {
import net.minecraft.client.gui.Gui
//?}
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?} else {
import net.minecraft.client.gui.GuiGraphics
//?}
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import dev.wyz.clientcore.compat.riverBlitSprite

class PotionHudModule : Module("potion_hud", "Potion HUD", "Active effects and timers", ModuleCategory.HUD, "item:minecraft:potion", 8, 198, false) {
    // Effect names and times keep their own good/bad colours.
    override val styleOpts = setOf(StyleOpt.PADDING, StyleOpt.BORDER, StyleOpt.SHADOW)
    override val multiLine: Boolean = true
    override val hudStack: HudStack = HudStack.TOP_RIGHT

    private companion object {
        const val ICON = 18
        const val ICON_GAP = 5
        const val MODE_ICONS = "icons"
        const val MODE_TEXT = "text"
    }

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Potion HUD"))
        // Shown as "Icons" / "Text"; saved as the lowercase mode the config has always used.
        list.add(ChoiceSetting("Style", listOf("Icons", "Text"),
            { if (mutablePotionHud().displayMode == MODE_TEXT) "Text" else "Icons" },
            { mutablePotionHud().displayMode = if (it == "Text") MODE_TEXT else MODE_ICONS }))
        list.add(BoolSetting("Show timer", { mutablePotionHud().showTimer }, { mutablePotionHud().showTimer = it }))
        list.add(BoolSetting("Show level", { mutablePotionHud().showAmplifier }, { mutablePotionHud().showAmplifier = it }))
        list.add(BoolSetting("Hide vanilla icons", { mutablePotionHud().hideVanilla }, { mutablePotionHud().hideVanilla = it }))
        list.add(BoolSetting("Blink when expiring", { mutablePotionHud().blinkExpiring }, { mutablePotionHud().blinkExpiring = it }))
        list.add(BoolSetting("Duration bar", { flag("bars", false) }, { setFlag("bars", it) }))
    }

    /** The longest each running effect has been seen at, so a bar knows what full is. */
    private val fullDurations = HashMap<Any, Int>()

    /** 0..1 of the effect left, or -1 when there is no bar to draw. */
    private fun left(effect: MobEffectInstance): Float {
        if (!flag("bars", false) || effect.isInfiniteDuration) return -1f
        val full = maxOf(fullDurations[effect.effect] ?: 0, effect.duration, 1)
        fullDurations[effect.effect] = full
        return effect.duration / full.toFloat()
    }

    private fun drawBar(graphics: GuiGraphics, bx: Int, by: Int, width: Int, left: Float, beneficial: Boolean) {
        if (left < 0f) return
        graphics.fill(bx, by, bx + width, by + 1, 0x50FFFFFF)
        val color = if (beneficial) 0xFFA5B4FC.toInt() else 0xFFFF8F8F.toInt()
        graphics.fill(bx, by, bx + (width * left).toInt().coerceAtLeast(1), by + 1, color)
    }

    /** Consulted by the Gui mixin to cancel vanilla's top-right effect icons. */
    fun hideVanillaEffects(): Boolean = active && effectivePotionHud().hideVanilla

    /**
     * Blink phase for an effect with [seconds] left: 255 = fully visible.
     * Starts pulsing under 10s and speeds up as it gets closer to running out.
     */
    private fun blinkAlpha(seconds: Int): Int {
        if (!effectivePotionHud().blinkExpiring || seconds < 0 || seconds > 10) return 255
        val period = when {
            seconds <= 2 -> 220L
            seconds <= 5 -> 420L
            else -> 800L
        }
        val on = (System.currentTimeMillis() / (period / 2)) % 2 == 0L
        return if (on) 255 else 70
    }

    override fun render(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        val player = client.player ?: return
        // Nothing to sort on the usual frame with no effects, so do not build the sorted copy.
        if (player.activeEffects.isEmpty()) {
            fullDurations.clear()
            return
        }
        fullDurations.keys.retainAll(player.activeEffects.map { it.effect }.toSet())
        val effects = player.activeEffects
            .sortedWith(
                compareBy<MobEffectInstance> { !it.effect.value().isBeneficial }
                    .thenByDescending { it.duration }
                    .thenBy { it.effect.value().displayName.string }
            )
        if (effects.isEmpty()) return

        if (effectivePotionHud().displayMode == MODE_TEXT) {
            drawPotionPanel(client, graphics, effects.map { effectEntry(it) })
        } else {
            drawIconRow(client, graphics, effects)
        }
    }

    override fun renderEditorPreview(client: Minecraft, graphics: GuiGraphics, tickDelta: Float) {
        if (effectivePotionHud().displayMode == MODE_TEXT) {
            drawPotionPanel(client, graphics, listOf(
                PotionEntry(effectName("Speed", "II"), "1:23", true),
                PotionEntry(effectName("Strength", "II"), "0:38", true),
                PotionEntry("Weakness", "0:21", false)
            ))
        } else {
            drawIconCells(client, graphics, listOf(
//? if >=1.21.6 {
//? if >=26.2 {
/*                IconCell(runCatching { Hud.getMobEffectSprite(MobEffects.STRENGTH) }.getOrNull(), "II", "1:04", true, name = "Strength"),
*///?} else {
                IconCell(runCatching { Gui.getMobEffectSprite(MobEffects.STRENGTH) }.getOrNull(), "II", "1:04", true, name = "Strength"),
//?}
//? if >=26.2 {
/*                IconCell(runCatching { Hud.getMobEffectSprite(MobEffects.SPEED) }.getOrNull(), "", "7:34", true, name = "Speed"),
*///?} else {
                IconCell(runCatching { Gui.getMobEffectSprite(MobEffects.SPEED) }.getOrNull(), "", "7:34", true, name = "Speed"),
//?}
//? if >=26.2 {
/*                IconCell(runCatching { Hud.getMobEffectSprite(MobEffects.FIRE_RESISTANCE) }.getOrNull(), "", "7:34", true, name = "Fire Resistance")
*///?} else {
                IconCell(runCatching { Gui.getMobEffectSprite(MobEffects.FIRE_RESISTANCE) }.getOrNull(), "", "7:34", true, name = "Fire Resistance")
//?}
//?} elif >=1.21.5 {
/*                // 1.21.5 renamed these two effects but does not yet have the sprite lookup
                // the branch above uses, so it takes the new names down the older path.
                IconCell(spriteFor(MobEffects.STRENGTH), "II", "1:04", true, name = "Strength"),
                IconCell(spriteFor(MobEffects.SPEED), "", "7:34", true, name = "Speed"),
                IconCell(spriteFor(MobEffects.FIRE_RESISTANCE), "", "7:34", true, name = "Fire Resistance")
*///?} else {
/*                IconCell(spriteFor(MobEffects.DAMAGE_BOOST), "II", "1:04", true, name = "Strength"),
                IconCell(spriteFor(MobEffects.MOVEMENT_SPEED), "", "7:34", true, name = "Speed"),
                IconCell(spriteFor(MobEffects.FIRE_RESISTANCE), "", "7:34", true, name = "Fire Resistance")
*///?}
            ))
        }
    }

    // ---------------------------------------------------------------- icons mode

//? if >=1.21.6 {
//?} else {
/*    // 1.21.4's mob-effect textures come as a baked atlas sprite, not a ResourceLocation.
    private fun spriteFor(effect: net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>) =
        runCatching { Minecraft.getInstance().mobEffectTextures.get(effect) }.getOrNull()

*///?}
    private data class IconCell(
//? if >=1.21.6 {
        val sprite: dev.wyz.clientcore.compat.McId?,
//?} else {
/*        val sprite: net.minecraft.client.renderer.texture.TextureAtlasSprite?,
*///?}
        val amplifier: String,
        val time: String,
        val beneficial: Boolean,
        /** Remaining seconds, or -1 for infinite/preview cells. */
        val seconds: Int = -1,
        /** Base name, without the optional level. */
        val name: String = "",
        val left: Float = -1f
    )

    private fun drawIconRow(client: Minecraft, graphics: GuiGraphics, effects: List<MobEffectInstance>) {
        val cells = effects.take(8).map { effect ->
            val seconds = effect.duration / 20
            val roman = romanAmplifier(effect.amplifier)
            val base = effect.effect.value().displayName.string
            IconCell(
//? if >=1.21.6 {
//? if >=26.2 {
/*                sprite = Hud.getMobEffectSprite(effect.effect),
*///?} else {
                sprite = Gui.getMobEffectSprite(effect.effect),
//?}
//?} else {
/*                sprite = spriteFor(effect.effect),
*///?}
                amplifier = roman,
                time = if (effect.isInfiniteDuration) "∞" else formatDuration(seconds),
                beneficial = effect.effect.value().isBeneficial,
                seconds = if (effect.isInfiniteDuration) -1 else seconds,
                name = base,
                left = left(effect)
            )
        }
        drawIconCells(client, graphics, cells)
    }

    private fun effectName(name: String, level: String): String =
        if (effectivePotionHud().showAmplifier && level.isNotEmpty()) "$name $level" else name

    /** Both layouts measure their actual contents and use the same style as other HUD panels. */
    private fun drawIconCells(client: Minecraft, graphics: GuiGraphics, cells: List<IconCell>) {
        if (cells.isEmpty()) return
        val timer = effectivePotionHud().showTimer
        val font = client.font
        val st = effectiveStyle()
        val pad = st.padding.coerceIn(2, 20)
        val textH = if (timer) font.lineHeight * 2 + 1 else font.lineHeight
        val rowH = maxOf(ICON, textH)
        val names = cells.map { effectName(it.name, it.amplifier) }
        val textW = maxOf(names.maxOf { font.width(it) }, if (timer) cells.maxOf { font.width(it.time) } else 0)
        val stride = rowH + st.spacing
        drawPillBackground(graphics, pad * 2 + ICON + ICON_GAP + textW, pad * 2 + cells.size * stride - st.spacing)
        val left = x + pad
        cells.forEachIndexed { i, cell ->
            val top = y + pad + i * stride
            val ry = top + (rowH - ICON) / 2
            val blink = blinkAlpha(cell.seconds)

            if (cell.sprite != null) {
                graphics.riverBlitSprite(cell.sprite, left, ry, ICON, ICON, (blink shl 24) or 0xFFFFFF)
            } else {
                RiverIconsPlaceholder.draw(graphics, left, ry)
            }

            drawBar(graphics, left, ry + ICON, ICON, cell.left, cell.beneficial)

            val tx = left + ICON + ICON_GAP
            val ty = top + (rowH - textH) / 2
            // Name on top; harmful effects tinted red so they read as a warning.
            val nameColor = if (cell.beneficial) 0xFFFFFFFF.toInt() else 0xFFFF8F8F.toInt()
            graphics.drawString(font, names[i], tx, ty, ClientUi.alpha(nameColor, (blink / 255f).coerceAtLeast(0.4f)), st.textShadow)

            if (timer) {
                val lowTime = cell.seconds in 0..15
                val base = if (lowTime) 0xFFFFC46B.toInt() else 0xFF97A0B5.toInt()
                val timeColor = ClientUi.alpha(base, (blink / 255f).coerceAtLeast(0.4f))
                graphics.drawString(font, cell.time, tx, ty + font.lineHeight + 1, timeColor, st.textShadow)
            }
        }
    }

    /** Neutral swirl stand-in for editor previews outside a world. */
    private object RiverIconsPlaceholder {
        fun draw(graphics: GuiGraphics, x: Int, y: Int) {
            ClientUi.fillRounded(graphics, x + 2, y + 2, 14, 14, 7, 0xFF3A4266.toInt())
            ClientUi.fillRounded(graphics, x + 6, y + 6, 6, 6, 3, 0xFF8B96D8.toInt())
        }
    }

    private fun effectEntry(effect: MobEffectInstance): PotionEntry {
        val seconds = if (effect.isInfiniteDuration) -1 else effect.duration / 20
        return PotionEntry(
            effectName(effect.effect.value().displayName.string, romanAmplifier(effect.amplifier)),
            if (seconds < 0) "\u221e" else formatDuration(seconds),
            effect.effect.value().isBeneficial, seconds, left(effect)
        )
    }

    private fun romanAmplifier(level: Int): String {
        return when (level + 1) {
            1 -> ""
            2 -> "II"
            3 -> "III"
            4 -> "IV"
            5 -> "V"
            6 -> "VI"
            7 -> "VII"
            8 -> "VIII"
            9 -> "IX"
            10 -> "X"
            else -> (level + 1).toString()
        }
    }

    private fun formatDuration(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val hours = clamped / 3600
        val minutes = (clamped / 60) % 60
        val seconds = (clamped % 60).toString().padStart(2, '0')
        return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
    }

    private fun drawPotionPanel(client: Minecraft, graphics: GuiGraphics, entries: List<PotionEntry>) {
        if (entries.isEmpty()) return
        val font = client.font
        val st = effectiveStyle()
        val pad = st.padding.coerceIn(2, 20)
        val lineH = font.lineHeight + 3 + st.spacing
        val timer = effectivePotionHud().showTimer
        val nameW = entries.maxOf { font.width(it.name) }
        val timeW = if (timer) 10 + entries.maxOf { font.width(it.time) } else 0
        drawPillBackground(graphics, pad * 2 + nameW + timeW, pad * 2 + (entries.size - 1) * lineH + font.lineHeight)
        entries.forEachIndexed { index, entry ->
            val ly = y + pad + index * lineH
            val lx = x + pad
            val alpha = (blinkAlpha(entry.seconds) / 255f).coerceAtLeast(0.4f)
            val nameColor = if (entry.beneficial) 0xFFEAEAEA.toInt() else 0xFFFFC7C7.toInt()
            graphics.drawString(font, entry.name, lx, ly, ClientUi.alpha(nameColor, alpha), st.textShadow)
            if (timer) {
                val timeColor = if (entry.beneficial) 0xFFA5B4FC.toInt() else 0xFFFCA5A5.toInt()
                graphics.drawString(font, entry.time, lx + nameW + 10, ly, ClientUi.alpha(timeColor, alpha), st.textShadow)
            }
            drawBar(graphics, lx, ly + font.lineHeight, nameW + timeW, entry.left, entry.beneficial)
        }
    }

    private data class PotionEntry(
        val name: String,
        val time: String,
        val beneficial: Boolean,
        val seconds: Int = -1,
        val left: Float = -1f
    )
}

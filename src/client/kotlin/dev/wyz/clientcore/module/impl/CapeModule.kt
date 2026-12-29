package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.cosmetic.RiverCape
import dev.wyz.clientcore.cosmetic.WingCosmetics
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.ChoiceSetting
import dev.wyz.clientcore.module.settings.Setting

/**
 * River cape cosmetic: toggle it on and pick a style (River, Sakura Valley, Moonrise).
 * Managed from the Wardrobe screen; other River users on the same server see your exact
 * style via the presence roster. Purely visual. See [dev.wyz.clientcore.cosmetic.RiverCape].
 */
class CapeModule : Module("cape", "River Cape", "Wear a River cape", ModuleCategory.COSMETICS, "item:minecraft:elytra", 0, 0, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override val showInMenu: Boolean = false // managed from the Wardrobe screen
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    fun styleIndex(): Int {
        shiftServerCapeSlots()
        val index = scalar("style", 0).coerceIn(0, RiverCape.STYLES.size - 1)
        // A retired cape keeps its number but reads as the River cape everywhere.
        return if (RiverCape.retired(RiverCape.STYLES[index])) 0 else index
    }

    /**
     * Server capes are numbered after the built-in ones, so adding a built-in cape moves them
     * all up. "builtins" is how many built-in capes there were when "style" was saved (19
     * before it was recorded); a saved server cape is moved up by the difference, once.
     */
    private fun shiftServerCapeSlots() {
        val now = RiverCape.BUILTIN_COUNT
        val saved = scalar("builtins", 19)
        if (saved == now) return
        val style = scalar("style", 0)
        if (style >= saved) setScalar("style", style + (now - saved))
        setScalar("builtins", now)
    }

    /** The selected style id (e.g. "river"). */
    fun selectedStyle(): String = RiverCape.STYLES[styleIndex()]

    fun setStyleIndex(index: Int) {
        setScalar("builtins", RiverCape.BUILTIN_COUNT)
        setScalar("style", index.coerceIn(0, RiverCape.STYLES.size - 1))
    }

    fun wingSlot(): Int = scalar("wingStyle", WingCosmetics.defaultSlot())

    fun setWingSlot(slot: Int) = setScalar("wingStyle", slot)

    fun petSlot(): Int = scalar("petStyle", 0)

    fun setPetSlot(slot: Int) = setScalar("petStyle", slot)

    /** Whether you see the pets of other River players. */
    fun othersPets(): Boolean = scalar("othersPets", 1) != 0

    fun setOthersPets(on: Boolean) = setScalar("othersPets", if (on) 1 else 0)

    /** Cloth physics on your cape (a River Plus perk). On unless you turn it off. */
    fun cloth(): Boolean = scalar("cloth", 1) != 0

    fun setCloth(on: Boolean) = setScalar("cloth", if (on) 1 else 0)

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(ChoiceSetting(
            "Cape",
            RiverCape.LABELS.filterIndexed { i, _ -> !RiverCape.retired(RiverCape.STYLES[i]) },
            { RiverCape.LABELS[styleIndex()] },
            { setStyleIndex(RiverCape.LABELS.indexOf(it).coerceAtLeast(0)) }
        ))
    }
}

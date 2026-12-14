package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting

/**
 * Shows what is inside a container without opening it.
 *
 * Vanilla lists the first few stacks as text, which is no help with the thing people
 * actually use shulkers for - finding the one with the blocks in it - so while this is on,
 * that list is replaced rather than added to.
 *
 * Nothing here happens with the module off. Every tooltip path asks this first, so
 * switching it off returns every tooltip to exactly what vanilla built.
 *
 * The drawing lives in ui/tooltip. This is the switch and its settings.
 */
class ContainerPreviewModule : Module(
    "container_preview", "Container Preview", "See inside shulkers without opening them",
    ModuleCategory.UTILITY, "item:minecraft:shulker_box", 8, 8, false
) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    /** The tooltip renderer and both settings panels read the active profile. */
    val previewsEnderChests: Boolean get() = flag("ender_chests", true)
    val needsShift: Boolean get() = flag("require_shift", true)
    val drawsCounts: Boolean get() = flag("counts", true)
    val drawsTint: Boolean get() = flag("dye_tint", true)
    val rowLimit: Int get() = scalar("rows", 3).coerceIn(1, 3)
    val spacing: Int get() = scalar("spacing", 0).coerceIn(0, 4)
    val mergesDuplicates: Boolean get() = flag("merge", true)
    val scale: Int get() = scalar("scale", 100).coerceIn(50, 100)

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Preview"))
        list.add(BoolSetting("Ender chests", { previewsEnderChests }, { setFlag("ender_chests", it) }))
        list.add(BoolSetting("Hold shift", { needsShift }, { setFlag("require_shift", it) }))

        list.add(SectionSetting("Grid"))
        /*
          On by default. A shulker of cobblestone is twenty-seven cells of the same
          texture, which says nothing the first cell did not; merged, the grid is as long
          as the number of different things in the box.
        */
        list.add(BoolSetting("Merge duplicates", { mergesDuplicates }, { setFlag("merge", it) }))
        list.add(BoolSetting("Item counts", { drawsCounts }, { setFlag("counts", it) }))
        list.add(BoolSetting("Dye tint", { drawsTint }, { setFlag("dye_tint", it) }))
        // A shulker is three rows, but two is enough to recognise one at a glance and
        // leaves more of the screen visible.
        list.add(IntSetting("Max rows", 1, 3, { rowLimit }, { setScalar("rows", it) }))
        /*
          Zero reads as a vanilla inventory, where the cells touch and the grid is one
          block. Spacing them makes each item easier to pick out on its own, at the cost
          of a wider tooltip.
        */
        list.add(IntSetting("Slot spacing", 0, 4, { spacing }, { setScalar("spacing", it) }, "px"))
        /*
          Shrinks the whole grid. A full shulker at 100% is three rows of nine, which is a
          lot to drop over the screen every time you check one; at 60% it is still readable
          and takes a third of the space.
        */
        list.add(IntSetting("Size", 50, 100, { scale }, { setScalar("scale", it) }, "%"))
    }
}

package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.RowsHudModule
import net.minecraft.client.Minecraft

/** How many more blocks you can build above your feet before the world's ceiling. */
class HeightLimitModule : RowsHudModule("height_limit", "Height Limit", "Blocks left to the build limit", "item:minecraft:scaffolding", 8, 534) {

    override fun rows(client: Minecraft): List<Pair<String, String>> {
        val level = client.level ?: return emptyList()
        val player = client.player ?: return emptyList()
//? if >=1.21.2 {
        val top = level.maxY
//?} else {
/*        val top = level.maxBuildHeight - 1
*///?}
        return listOf("To limit" to (top - player.blockY).coerceAtLeast(0).toString())
    }

    override fun previewRows() = listOf("To limit" to "255")
}

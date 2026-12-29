package dev.wyz.clientcore.resources

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PickWriterTest {
    private class Fake(vararg files: Pair<String, String>) : PackFiles {
        val files = files.toMap()
        override fun read(path: String) = files[path.removePrefix("minecraft:")]?.toByteArray()
        override fun list(dir: String) = files.keys.filter { it.startsWith("$dir/") }
    }

    private fun item(model: String) = """{"model":{"type":"minecraft:model","model":"$model"}}"""
    private fun flat(texture: String) = """{"parent":"item/generated","textures":{"layer0":"$texture"}}"""

    private val vanilla = Fake(
        "items/mace.json" to item("minecraft:item/mace"),
        "items/crossbow.json" to item("minecraft:item/crossbow"),
        "items/oak_planks.json" to item("minecraft:block/oak_planks"),
        "items/wheat.json" to item("minecraft:item/wheat"),
        "models/item/generated.json" to """{"parent":"builtin/generated"}""",
        "models/item/mace.json" to flat("minecraft:item/mace"),
        "models/item/crossbow.json" to flat("item/crossbow_standby"),
        "models/item/wheat.json" to flat("item/wheat"),
        "models/block/oak_planks.json" to """{"textures":{"all":"block/oak_planks"}}""",
        "models/block/wheat_stage0.json" to """{"textures":{"crop":"block/wheat_stage0"}}""",
        "blockstates/oak_planks.json" to """{"variants":{"":{"model":"minecraft:block/oak_planks"}}}""",
        "blockstates/wheat.json" to """{"variants":{"age=0":{"model":"minecraft:block/wheat_stage0"}}}""",
        "textures/item/mace.png" to "vanilla mace",
        "textures/item/crossbow_standby.png" to "vanilla crossbow",
        "textures/item/wheat.png" to "vanilla wheat",
        "textures/block/oak_planks.png" to "vanilla planks",
        "textures/block/wheat_stage0.png" to "vanilla crop"
    )

    @BeforeEach fun names() = TextureCategories.build(vanilla)

    private fun write(vararg picks: Pair<String, PackFiles>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        PickWriter(vanilla) { path, bytes -> out[path] = bytes.toString(Charsets.UTF_8) }.run(picks.map { (id, pack) ->
            val category = TextureCategories.byId(id)!!
            PickWriter.Pick(category, pack, TextureCategories.filesIn(pack.list("textures").toSet(), category))
        })
        return out
    }

    @Test fun `picking vanilla puts the vanilla model back over another pack's`() {
        val out = write("mace" to vanilla)
        assertEquals("vanilla mace", out["assets/minecraft/textures/item/mace.png"])
        assertEquals(item("river_picks:p0/minecraft/item/mace"), out["assets/minecraft/items/mace.json"])
        assertTrue("river_picks:p0/minecraft/item/generated" in out["assets/river_picks/models/p0/minecraft/item/mace.json"]!!)
        assertTrue("builtin/generated" in out["assets/river_picks/models/p0/minecraft/item/generated.json"]!!)
    }

    @Test fun `a model in the pack's own namespace comes along with its textures`() {
        val pack = Fake(
            "items/mace.json" to item("cool:item/big"),
            "cool:models/item/big.json" to """{"textures":{"0":"cool:item/big","1":"cool:odd/place","2":"#0"}}""",
            "cool:textures/item/big.png" to "big", "cool:textures/odd/place.png" to "odd"
        )
        val out = write("mace" to pack)
        assertEquals(item("river_picks:p0/cool/item/big"), out["assets/minecraft/items/mace.json"])
        assertEquals("""{"textures":{"0":"river_picks:item/p0/cool/item/big","1":"river_picks:item/p0/cool/odd/place","2":"#0"}}""", out["assets/river_picks/models/p0/cool/item/big.json"])
        assertEquals("odd", out["assets/river_picks/textures/item/p0/cool/odd/place.png"])
    }

    @Test fun `one texture wins over its group whatever the order`() {
        val a = Fake("textures/block/oak_planks.png" to "a")
        val b = Fake("textures/block/oak_planks.png" to "b")
        assertEquals("b", write("tex:block/oak_planks.png" to b, "wood" to a)["assets/minecraft/textures/block/oak_planks.png"])
    }

    @Test fun `a texture finds the item or block it belongs to`() {
        assertEquals("item/crossbow", TextureCategories.ownerOf("textures/item/crossbow_standby.png"))
        assertEquals("block/wheat", TextureCategories.ownerOf("block/wheat_stage0"))
        assertNull(TextureCategories.ownerOf("textures/entity/shield_base.png"))
        assertNull(TextureCategories.ownerOf("item/no_such_thing"))
    }

    @Test fun `a block brings its item only when the item is that block`() {
        val out = write("tex:block/oak_planks.png" to vanilla, "tex:block/wheat_stage0.png" to vanilla)
        assertTrue("assets/minecraft/items/oak_planks.json" in out)
        assertTrue("assets/minecraft/blockstates/wheat.json" in out)
        assertFalse("assets/minecraft/items/wheat.json" in out)
    }
}

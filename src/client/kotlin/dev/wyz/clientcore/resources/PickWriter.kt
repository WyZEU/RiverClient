package dev.wyz.clientcore.resources

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import dev.wyz.clientcore.resources.TextureCategories.Category

/** A pack's files. Paths are "namespace:path", or just "path" in Minecraft's own namespace. */
interface PackFiles {
    /** Null when the pack does not have the file, or the path is not a valid one. */
    fun read(path: String): ByteArray?

    /** Every file under [dir] in Minecraft's own namespace. */
    fun list(dir: String): List<String>
}

/**
 * Turns texture picks into the files of the River Picks pack.
 *
 * A texture alone is not enough. Another enabled pack can give the same item a 3D model, and
 * that model would go on showing instead of the pick. So every item and block a pick covers is
 * written out whole: its definition, its models and the textures they use, from the picked pack
 * first and from vanilla where that pack has none. That is also exactly what the picker's cards
 * are drawn from, so the game shows what the card showed.
 *
 * Models, and textures that were not picked themselves, go into a namespace of their own. Two
 * packs that both change "item/handheld" therefore never reach into each other's picks, or into
 * items that were not picked at all.
 *
 * Free of Minecraft classes so it can be tested against real packs.
 */
class PickWriter(private val vanilla: PackFiles, private val write: (path: String, bytes: ByteArray) -> Unit) {

    /** [textures] are the files of [category] that [pack] has. */
    class Pick(val category: Category, val pack: PackFiles, val textures: List<String>)

    private val textures = LinkedHashMap<String, PackFiles>()
    private val things = LinkedHashMap<String, PackFiles>()
    private val definitions = LinkedHashMap<String, PackFiles>()

    private val packs = ArrayList<PackFiles>()
    private val models = HashMap<String, String>()
    private val sprites = HashSet<String>()

    fun run(picks: List<Pick>) {
        // Whole groups first, so a pick for one texture wins over the group it is part of.
        picks.sortedBy { it.category.single }.forEach(::claim)

        textures.forEach { (path, pack) ->
            write("assets/minecraft/$path", pack.read(path) ?: return@forEach)
            pack.read("$path.mcmeta")?.let { write("assets/minecraft/$path.mcmeta", it) }
        }
        definitions.forEach { (path, pack) ->
            (pack.read(path) ?: vanilla.read(path))?.let { write("assets/minecraft/$path", it) }
        }
        things.forEach { (thing, pack) ->
            val name = thing.substringAfter('/')
            if (thing.startsWith("item/")) {
                writeItem(name, pack)
            } else {
                writeJson("blockstates/$name.json", pack, "block")
                // The block in the hand, unless it has a flat texture of its own (wheat, doors).
                if ("item/$name" !in things && usesPicked("items/$name.json", "models/item/$name.json")) writeItem(name, pack)
            }
        }
    }

    private fun claim(pick: Pick) {
        val images = pick.textures.filter { it.endsWith(".png") }
        images.forEach { textures[it] = pick.pack }
        pick.category.definitions.forEach { folder ->
            // JSON from vanilla only: its unicode font is far too big to copy for nothing.
            val files = vanilla.list(folder.dir).filter { it.endsWith(".json") } + pick.pack.list(folder.dir)
            files.filter { folder.accepts(it.substringAfterLast('/')) }.forEach { definitions[it] = pick.pack }
        }
        if (pick.category.single) {
            val path = images.firstOrNull() ?: pick.category.files.first()
            val owner = TextureCategories.ownerOf(path) ?: return
            // A side texture of a block keeps the shape that block already got.
            if (path == "textures/$owner.png") things[owner] = pick.pack else things.putIfAbsent(owner, pick.pack)
        } else {
            val owners = LinkedHashSet(pick.category.things)
            images.mapNotNullTo(owners) { TextureCategories.ownerOf(it) }
            TextureCategories.thingsIn(pick.category).filterTo(owners) { hasShape(pick.pack, it) }
            owners.forEach { things[it] = pick.pack }
        }
    }

    private fun hasShape(pack: PackFiles, thing: String): Boolean {
        val name = thing.substringAfter('/')
        return if (thing.startsWith("item/")) pack.read("items/$name.json") != null || pack.read("models/item/$name.json") != null
        else pack.read("blockstates/$name.json") != null || pack.read("models/block/$name.json") != null
    }

    /** From 1.21.4 an item has a definition that names its models. Before that the model is the item. */
    private fun writeItem(name: String, pack: PackFiles) {
        if (!writeJson("items/$name.json", pack, "item")) writeJson("models/item/$name.json", pack, "item")
    }

    private fun writeJson(path: String, pack: PackFiles, kind: String): Boolean {
        val json = parse(pack.read(path)) ?: parse(vanilla.read(path)) ?: return false
        write("assets/minecraft/$path", rewrite(json, pack, kind).toString().toByteArray())
        return true
    }

    /** A copy of [element] that points at this pack's own copies of the models and textures it names. */
    private fun rewrite(element: JsonElement, pack: PackFiles, kind: String, inTextures: Boolean = false): JsonElement = when {
        element.isJsonObject -> JsonObject().also { out ->
            element.asJsonObject.entrySet().forEach { (key, value) ->
                val text = value.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
                out.add(key, when {
                    text == null -> rewrite(value, pack, kind, inTextures || key == "textures")
                    inTextures -> JsonPrimitive(texture(text, pack, kind))
                    key == "parent" || key == "model" || key == "base" -> JsonPrimitive(model(text, pack, kind))
                    else -> value
                })
            }
        }
        element.isJsonArray -> JsonArray().also { out -> element.asJsonArray.forEach { out.add(rewrite(it, pack, kind, inTextures)) } }
        else -> element
    }

    /** Writes [pack]'s version of a model, or vanilla's, and returns the name of the copy. */
    private fun model(ref: String, pack: PackFiles, kind: String): String {
        val full = full(ref)
        val key = "${index(pack)}|$full"
        models[key]?.let { return it }
        val namespace = full.substringBefore(':')
        val path = full.substringAfter(':')
        val file = "$namespace:models/$path.json"
        // "builtin/generated" and the like are made by the game and have no file.
        val json = parse(pack.read(file)) ?: parse(vanilla.read(file)) ?: return ref
        val copy = "${index(pack)}/$namespace/$path"
        models[key] = "$NAMESPACE:$copy"
        write("assets/$NAMESPACE/models/$copy.json", rewrite(json, pack, kind).toString().toByteArray())
        return "$NAMESPACE:$copy"
    }

    /** Copies a texture a model uses when the picked pack has its own version of it, and returns its name. */
    private fun texture(ref: String, pack: PackFiles, kind: String): String {
        if (ref.startsWith("#")) return ref
        val full = full(ref)
        val namespace = full.substringBefore(':')
        val path = full.substringAfter(':')
        if (pack === vanilla || (namespace == "minecraft" && "textures/$path.png" in textures)) return full
        val file = "$namespace:textures/$path.png"
        // The game only loads model textures from these two folders, whatever the namespace.
        val folder = when {
            path.startsWith("block/") -> "block"
            path.startsWith("item/") -> "item"
            else -> kind
        }
        val copy = "$folder/${index(pack)}/$namespace/$path"
        if (copy !in sprites) {
            write("assets/$NAMESPACE/textures/$copy.png", pack.read(file) ?: return full)
            pack.read("$file.mcmeta")?.let { write("assets/$NAMESPACE/textures/$copy.png.mcmeta", it) }
            sprites += copy
        }
        return "$NAMESPACE:$copy"
    }

    /** Whether vanilla draws this from a texture that was picked, going through its models. */
    private fun usesPicked(vararg paths: String): Boolean {
        val queue = ArrayDeque(paths.toList())
        val seen = HashSet<String>()
        fun look(element: JsonElement, inTextures: Boolean): Boolean = when {
            element.isJsonObject -> element.asJsonObject.entrySet().any { (key, value) ->
                val text = value.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
                when {
                    text == null -> look(value, inTextures || key == "textures")
                    inTextures -> "textures/${full(text).substringAfter(':')}.png" in textures
                    key == "parent" || key == "model" -> { queue += "models/${full(text).substringAfter(':')}.json"; false }
                    else -> false
                }
            }
            element.isJsonArray -> element.asJsonArray.any { look(it, inTextures) }
            else -> false
        }
        while (queue.isNotEmpty()) {
            val path = queue.removeFirst()
            if (seen.add(path) && parse(vanilla.read(path))?.let { look(it, false) } == true) return true
        }
        return false
    }

    private fun index(pack: PackFiles): String {
        if (packs.none { it === pack }) packs += pack
        return "p${packs.indexOfFirst { it === pack }}"
    }

    private fun full(ref: String): String = if (':' in ref) ref else "minecraft:$ref"

    private fun parse(bytes: ByteArray?): JsonObject? =
        bytes?.let { runCatching { JsonParser.parseString(it.toString(Charsets.UTF_8).removePrefix("\uFEFF")).asJsonObject }.getOrNull() }

    companion object {
        const val NAMESPACE = "river_picks"
    }
}

package dev.wyz.clientcore.net

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Path
import java.util.Base64

/**
 * What [RiverE2E] needs around it, and the one place River's replies pass through so every
 * screen (friends, phone, notices) sees readable text and nothing is sent unsealed.
 */
internal object RiverSecurity {

    /** Shared with the launcher, so both read the same messages. */
    fun keyDir(): Path {
        System.getProperty("river.e2e.dir")?.let { return Path.of(it) }
        val os = System.getProperty("os.name").lowercase()
        val home = System.getProperty("user.home")
        val base = when {
            os.contains("win") -> System.getenv("APPDATA") ?: "$home/AppData/Roaming"
            os.contains("mac") -> "$home/Library/Application Support"
            else -> System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.config"
        }
        return Path.of(base, "River Client", "e2e")
    }

    /** Mojang's certificate keys, asked of Mojang directly; empty if they could not be had. */
    fun mojangKeys(): List<ByteArray> = runCatching {
        val connection = URI.create("https://api.minecraftservices.com/publickeys").toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 6000
        connection.readTimeout = 10000
        val text = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        JsonParser.parseString(text).asJsonObject.getAsJsonArray("playerCertificateKeys")
            .map { Base64.getDecoder().decode(it.asJsonObject.get("publicKey").asString) }
    }.getOrDefault(emptyList())

    // The server's word filter cannot read sealed messages, so it runs here too.
    private val PROFANITY = Regex(
        "\\b(?:fuck(?:ing|ed|er|s)?|shit(?:ty|ting|s)?|bitch(?:es)?|asshole(?:s)?|cunt(?:s)?|nigg(?:er|a)(?:s)?|faggot(?:s)?|retard(?:ed|s)?)\\b",
        RegexOption.IGNORE_CASE
    )
    private val HIDDEN = Regex("[\\u200b-\\u200d\\u2060\\ufeff]")

    fun exchange(e2e: RiverE2E?, route: String, body: JsonObject, post: (String, JsonObject) -> JsonObject?): JsonObject? {
        if (e2e == null) return post(route, body)
        return when (route) {
            "/dm/send" -> send(e2e, body, post)
            "/report" -> report(e2e, body, post)
            "/dm/history" -> {
                // Looked up first, so a plain message from someone with a key is marked.
                runCatching { e2e.keysFor(body.get("uuid").asString, false) }
                reveal(e2e, post(route, body))
            }
            "/phone/recent", "/presence" -> reveal(e2e, post(route, body))
            else -> post(route, body)
        }
    }

    private fun failure(message: String) = JsonObject().apply {
        addProperty("ok", false)
        addProperty("message", message)
    }

    private fun send(e2e: RiverE2E, body: JsonObject, post: (String, JsonObject) -> JsonObject?): JsonObject? {
        val text = body.get("text")?.asString.orEmpty().trim().take(512)
        if (PROFANITY.containsMatchIn(HIDDEN.replace(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC), ""))) {
            return failure("That message contains language River does not allow.")
        }
        val sealed = try {
            e2e.seal(body.get("uuid").asString, text)
        } catch (_: Exception) {
            return failure("Could not encrypt that message. Try again.")
        } ?: return post("/dm/send", body)
        val reply = post("/dm/send", body.deepCopy().apply {
            addProperty("text", "")
            addProperty("e2e", sealed)
        })
        reply?.getAsJsonObject("sent")?.let {
            it.remove("e2e")
            it.addProperty("text", text)
            it.addProperty("encrypted", true)
        }
        return reply
    }

    private fun report(e2e: RiverE2E, body: JsonObject, post: (String, JsonObject) -> JsonObject?): JsonObject? {
        val history = reveal(e2e, post("/dm/history", JsonObject().apply { add("uuid", body.get("uuid")) }))
        val copy = JsonArray()
        history?.getAsJsonArray("messages")?.toList()?.takeLast(20)?.forEach { element ->
            val message = element.asJsonObject
            copy.add(JsonObject().apply {
                add("from", message.get("from"))
                add("text", message.get("text"))
                add("at", message.get("at"))
            })
        }
        return post("/report", body.deepCopy().apply { add("messages", copy) })
    }

    /** Opens every message a reply carries. */
    fun reveal(e2e: RiverE2E, reply: JsonObject?): JsonObject? {
        if (reply == null) return null
        for (field in listOf("messages", "inbox")) {
            val list = reply.get(field)?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            for (index in 0 until list.size()) list.set(index, e2e.reveal(list[index].asJsonObject))
        }
        reply.get("conversations")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { element ->
            val entry = element.asJsonObject
            entry.getAsJsonObject("last")?.let { entry.add("last", e2e.reveal(it)) }
        }
        return reply
    }
}

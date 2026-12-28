package dev.wyz.clientcore.phone

//? if >=26.2 {
/*import dev.wyz.clientcore.compat.*
*///?}
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.globalphone.client.ui.PhoneScreen
import dev.globalphone.core.BackendClient
import dev.globalphone.core.Phone
import dev.globalphone.core.call.CallManager
import dev.wyz.clientcore.config.WaypointData
import dev.wyz.clientcore.net.RiverSocial
import dev.wyz.clientcore.ui.screen.FriendChatMedia
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Global Phone's "server" is River: contacts are River friends, texts are the friend DMs,
 * and calls are rung through River's social socket. Everything here runs on the client thread.
 */
class PhoneLink(private val phone: Phone) : BackendClient {
    private var status = BackendClient.Status.OFFLINE
    private var running = false
    private var loading = false
    private var nextTry = 0L
    private var ice = JsonArray()
    private var roster = emptyMap<String, Boolean>()
    private var call: Call? = null
    private var history = mutableListOf<JsonObject>()
    private val signals = ArrayDeque<Pair<JsonObject, CompletableFuture<JsonElement>>>()
    private var signalBusy = false
    private val incoming = ArrayDeque<JsonObject>()
    private var incomingBusy = false

    private class Call(var id: String, val peer: String, val outgoing: Boolean, val video: Boolean) {
        val createdAt = System.currentTimeMillis()
        var acceptedAt = 0L
        var lastPing = 0L
        // Signals handled so far; the server holds each one until "got" passes its number.
        val seen = HashSet<Long>()
        var got = 0L
    }

    override fun status(): BackendClient.Status = status

    override fun encrypted(uuid: String): Boolean = RiverSocial.encrypted(uuid)

    override fun start() {
        running = true
        RiverSocial.phoneListener = ::onSocket
        setStatus(BackendClient.Status.CONNECTING, null)
    }

    override fun stop() {
        if (call != null) finishCall("/phone/call/end", JsonObject())
        running = false
        RiverSocial.phoneListener = null
        setStatus(BackendClient.Status.STOPPED, null)
    }

    override fun reconnectNow() {
        nextTry = 0L
        if (running && status != BackendClient.Status.ONLINE) setStatus(BackendClient.Status.CONNECTING, null)
    }

    private fun setStatus(next: BackendClient.Status, detail: String?) {
        status = next
        phone.onStatus(next, detail)
    }

    fun tick() {
        if (!running) return
        val now = System.currentTimeMillis()
        if (!RiverSocial.signedIn) {
            if (status == BackendClient.Status.ONLINE) setStatus(BackendClient.Status.CONNECTING, null)
            if (now >= nextTry) {
                nextTry = now + 60_000
                RiverSocial.ensureSession { ok ->
                    if (ok) nextTry = 0L else if (running) setStatus(BackendClient.Status.AUTH_ERROR, RiverSocial.error.ifEmpty { "Could not sign in to River." })
                }
            }
            return
        }
        if (status == BackendClient.Status.REJECTED) return
        if (status != BackendClient.Status.ONLINE) {
            if (!loading && now >= nextTry) connect()
            return
        }
        // A new connection: a call may have been placed while there was none.
        if (RiverSocial.keepPhoneSocket() && call == null) findCall()
        // Who is online only comes with a refresh, which River otherwise does in a world.
        if (Minecraft.getInstance().screen is PhoneScreen) RiverSocial.refresh()
        watchFriends()
        watchCall(now)
    }

    private fun connect() {
        loading = true
        if (status != BackendClient.Status.CONNECTING) setStatus(BackendClient.Status.CONNECTING, null)
        fun failed(payload: JsonObject?) {
            loading = false
            nextTry = System.currentTimeMillis() + 30_000
            setStatus(BackendClient.Status.OFFLINE, payload?.string("message") ?: "River is unreachable.")
        }
        RiverSocial.request("/phone/access", JsonObject()) { access ->
            if (!access.ok()) return@request failed(access)
            ice = access!!.getAsJsonArray("ice") ?: JsonArray()
            RiverSocial.request("/friends", JsonObject()) friends@{ friends ->
                if (!friends.ok()) return@friends failed(friends)
                RiverSocial.request("/blocked", JsonObject()) blocked@{ blocked ->
                    if (!blocked.ok()) return@blocked failed(blocked)
                    RiverSocial.request("/phone/recent", JsonObject()) recent@{ recent ->
                        if (!recent.ok()) return@recent failed(recent)
                        RiverSocial.refresh(force = true)
                        ready(friends!!, blocked!!, recent!!)
                    }
                }
            }
        }
    }

    private fun ready(friends: JsonObject, blocked: JsonObject, recent: JsonObject) {
        loading = false
        if (!running) return
        history = loadHistory()
        val list = friends.objects("friends")
        roster = list.associate { it.string("uuid").orEmpty() to (it.get("online")?.asBoolean == true) }
        val byUuid = list.associateBy { it.string("uuid").orEmpty() }
        val me = profile(RiverSocial.selfUuid, RiverSocial.selfName, true, "").apply { add("settings", JsonObject()) }
        val ready = JsonObject().apply {
            add("me", me)
            add("ice", ice)
            add("contacts", array(list.map { profileOf(it) }))
            add("blocks", array(blocked.objects("blocked").map { profile(it.string("uuid").orEmpty(), it.string("name").orEmpty(), false, "") }))
            add("conversations", array(recent.objects("conversations").mapNotNull { entry ->
                val uuid = entry.string("uuid") ?: return@mapNotNull null
                val friend = byUuid[uuid] ?: return@mapNotNull null
                JsonObject().apply {
                    add("with", profileOf(friend))
                    addProperty("unread", RiverSocial.unread(uuid))
                    add("last", message(entry.getAsJsonObject("last")))
                }
            }))
            add("missedCalls", array(history.filter { it.string("status") == "missed" && it.get("seen")?.asBoolean != true }))
        }
        setStatus(BackendClient.Status.ONLINE, null)
        phone.onReady(ready)
    }

    private fun watchFriends() {
        val current = RiverSocial.friends
        // Empty until River's first refresh, which is not the same as having no friends.
        if (current.isEmpty()) return
        val next = current.associate { it.uuid to it.online }
        if (next == roster) return
        val changedList = next.keys != roster.keys
        for (friend in current) {
            if (roster[friend.uuid] == friend.online) continue
            event("presence", JsonObject().apply { add("user", profile(friend.uuid, friend.name, friend.online, friend.server)) })
        }
        roster = next
        if (changedList) event("contacts.changed", JsonObject())
    }

    // ------------------------------------------------------------------ requests

    override fun request(op: String, args: JsonObject?): CompletableFuture<JsonElement> {
        val out = CompletableFuture<JsonElement>()
        val body = args ?: JsonObject()
        // Saving a waypoint is done on this PC, connected or not.
        if (op == "waypoint.add") {
            if (saveWaypoint(body)) out.complete(JsonObject())
            else out.completeExceptionally(BackendClient.RequestException("waypoint", "Join a world or server first."))
            return out
        }
        if (status != BackendClient.Status.ONLINE && !(op == "call.end" || op == "call.decline")) {
            out.completeExceptionally(BackendClient.RequestException("offline", "Not connected."))
            return out
        }
        when (op) {
            "user.get" -> out.complete(friendProfile(body.string("uuid").orEmpty()))
            "presence.watch" -> out.complete(JsonArray())
            "presence.server", "typing", "msg.ack", "settings.set" -> out.complete(JsonObject().apply { add("settings", JsonObject()) })
            "contacts.list" -> out.complete(array(RiverSocial.friends.map { profile(it.uuid, it.name, it.online, it.server) }))
            "search" -> {
                val query = body.string("q").orEmpty()
                out.complete(array(RiverSocial.friends.filter { it.name.contains(query, ignoreCase = true) }
                    .map { profile(it.uuid, it.name, it.online, it.server) }))
            }
            // Friends are added in River's friends screen; a friend is already a contact.
            "contacts.add" -> out.complete(friendProfile(body.string("uuid").orEmpty()))
            "contacts.remove" -> social("/friends/remove", uuidBody(body), out) { JsonObject() }
            "block" -> social("/block", uuidBody(body), out) { JsonObject() }
            "unblock" -> social("/unblock", uuidBody(body), out) { JsonObject() }
            "blocks.list" -> social("/blocked", JsonObject(), out) { reply ->
                array(reply.objects("blocked").map { profile(it.string("uuid").orEmpty(), it.string("name").orEmpty(), false, "") })
            }
            "msg.read" -> {
                RiverSocial.markRead(body.string("with").orEmpty())
                out.complete(JsonObject())
            }
            "msg.history" -> {
                // River hands over the whole conversation at once, so there is never an older page.
                if (body.has("before")) out.complete(JsonArray())
                else social("/dm/history", JsonObject().apply { addProperty("uuid", body.string("with")); addProperty("limit", 200) }, out) { reply ->
                    array(reply.objects("messages").map { message(it) })
                }
            }
            "msg.send" -> {
                val request = JsonObject().apply {
                    addProperty("uuid", body.string("to"))
                    addProperty("text", body.string("body"))
                    body.string("replyTo")?.let { addProperty("replyTo", it) }
                    body.get("attach")?.takeIf { it.isJsonObject }?.let { add("attach", it) }
                    body.string("media")?.let { addProperty("media", it) }
                }
                social("/dm/send", request, out) { reply ->
                    message(reply.getAsJsonObject("sent")).apply { addProperty("clientId", body.string("clientId")) }
                }
            }
            "msg.edit", "msg.delete" -> {
                val request = JsonObject().apply {
                    addProperty("uuid", body.string("to"))
                    addProperty("id", body.string("id"))
                    body.string("body")?.let { addProperty("text", it) }
                }
                social(if (op == "msg.edit") "/dm/edit" else "/dm/delete", request, out) { message(it.getAsJsonObject("sent")) }
            }
            "media.put" -> social("/dm/media/put", JsonObject().apply {
                addProperty("uuid", body.string("to"))
                addProperty("data", body.string("data"))
            }, out) { it }
            "media.get" -> social("/dm/media/get", JsonObject().apply {
                addProperty("uuid", body.string("with"))
                addProperty("id", body.string("media"))
            }, out) { it }
            "feed.list", "feed.image", "feed.post", "feed.like", "feed.comments", "feed.comment", "feed.delete", "feed.report" ->
                social("/feed/" + op.removePrefix("feed."), body, out) { it }
            "report" -> social("/report", JsonObject().apply {
                addProperty("uuid", body.string("with"))
                addProperty("reason", body.string("reason"))
            }, out) { it }
            "phone.state" -> social("/phone/state", body, out) { it }
            "calls.history" -> out.complete(array(history))
            "calls.seen" -> {
                history.forEach { it.addProperty("seen", true) }
                saveHistory()
                out.complete(JsonObject())
            }
            "call.start" -> startCall(body, out)
            "call.accept" -> social("/phone/call/accept", callBody(body), out) { reply ->
                call?.let { it.acceptedAt = System.currentTimeMillis(); it.lastPing = it.acceptedAt }
                reply
            }
            "call.decline" -> { finishCall("/phone/call/decline", body); out.complete(JsonObject()) }
            "call.end" -> { finishCall("/phone/call/end", body); out.complete(JsonObject()) }
            "call.signal" -> {
                signals.addLast(callBody(body).apply { add("data", body.get("data")) } to out)
                pumpSignals()
            }
            "call.media" -> social("/phone/call/media", body.deepCopy(), out) { JsonObject() }
            else -> out.completeExceptionally(BackendClient.RequestException("unsupported", "Not available."))
        }
        return out
    }

    private fun social(route: String, body: JsonObject, out: CompletableFuture<JsonElement>, map: (JsonObject) -> JsonElement) {
        RiverSocial.request(route, body) { reply ->
            when {
                reply == null -> out.completeExceptionally(BackendClient.RequestException("offline", "River is unreachable."))
                !reply.ok() -> out.completeExceptionally(
                    BackendClient.RequestException(reply.string("code") ?: "error", reply.string("message") ?: "River refused that."))
                else -> runCatching { map(reply) }.onSuccess { out.complete(it) }.onFailure { out.completeExceptionally(it) }
            }
        }
    }

    /* One at a time, so the offer arrives before the addresses that belong to it. */
    private fun pumpSignals() {
        if (signalBusy) return
        val (body, out) = signals.removeFirstOrNull() ?: return
        signalBusy = true
        fun send(retries: Int = 3) {
            RiverSocial.request("/phone/call/signal", body) { reply ->
                // Still busy while it waits, so nothing overtakes it.
                if (reply == null && retries > 0 && call?.id == body.string("callId")) {
                    CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS, Minecraft.getInstance()).execute { send(retries - 1) }
                    return@request
                }
                signalBusy = false
                if (reply.ok()) out.complete(JsonObject())
                else out.completeExceptionally(BackendClient.RequestException("signal", "Call signal lost."))
                pumpSignals()
            }
        }
        // An offer or answer carries a proof only the two players can make; see RiverE2E.
        val data = body.getAsJsonObject("data")
        val sdp = data?.string("sdp")
        val current = call
        if (sdp == null || current == null) {
            send()
            return
        }
        RiverSocial.callProof(current.peer, current.id, data.string("type").orEmpty(), sdp) { proof ->
            if (proof != null && call === current) {
                data.add("auth", proof)
                send()
            } else {
                signalBusy = false
                out.completeExceptionally(BackendClient.RequestException("signal", "Call couldn't be verified."))
                if (call === current) unverified(current)
                pumpSignals()
            }
        }
    }

    /* Also one at a time: the addresses must not overtake the offer while it is checked. */
    private fun pumpIncoming() {
        if (incomingBusy) return
        val payload = incoming.removeFirstOrNull() ?: return
        val current = call
        val data = payload.getAsJsonObject("data")
        val sdp = data?.string("sdp")
        if (current == null || payload.string("callId") != current.id) return pumpIncoming()
        if (sdp == null) {
            event("call.signal", payload)
            return pumpIncoming()
        }
        incomingBusy = true
        RiverSocial.checkCall(current.peer, current.id, data.string("type").orEmpty(), sdp, data.getAsJsonObject("auth")) { ok ->
            incomingBusy = false
            if (call === current) {
                if (ok) event("call.signal", payload) else unverified(current)
            }
            pumpIncoming()
        }
    }

    private fun unverified(current: Call) {
        RiverSocial.request("/phone/call/end", callId(current.id)) {}
        ended(current, "unverified")
    }

    // ------------------------------------------------------------------ calls

    private fun startCall(body: JsonObject, out: CompletableFuture<JsonElement>) {
        val peer = body.string("to").orEmpty()
        val video = body.get("video")?.asBoolean == true
        val placing = Call("", peer, true, video)
        call = placing
        RiverSocial.request("/phone/call/start", JsonObject().apply { addProperty("uuid", peer); addProperty("video", video) }) { reply ->
            if (!reply.ok()) {
                if (call === placing) call = null
                out.completeExceptionally(BackendClient.RequestException(reply?.string("code") ?: "offline",
                    reply?.string("message") ?: "River is unreachable."))
                return@request
            }
            placing.id = reply!!.string("callId").orEmpty()
            out.complete(JsonObject().apply { addProperty("callId", placing.id); add("peer", friendProfile(peer)) })
        }
    }

    private fun finishCall(route: String, body: JsonObject) {
        val current = call
        val request = callBody(body)
        if (!request.has("callId") && current != null && current.id.isNotEmpty()) request.addProperty("callId", current.id)
        if (current != null) {
            record(current, if (route.endsWith("decline")) "declined" else "hangup")
            call = null
        }
        signals.clear()
        incoming.clear()
        RiverSocial.request(route, request) {}
    }

    private fun watchCall(now: Long) {
        val current = call ?: return
        if (current.id.isEmpty()) return
        val age = now - current.createdAt
        if (current.acceptedAt == 0L) {
            // Nobody else times a ring out, so each side gives up by itself.
            if (current.outgoing && age > 45_000) {
                RiverSocial.request("/phone/call/end", callId(current.id).apply { addProperty("reason", "no_answer") }) {}
                return ended(current, "no_answer")
            } else if (!current.outgoing && age > 50_000) return ended(current, "cancelled")
        }
        // Often while the call is being set up or is reconnecting, rarely once it is running.
        val settled = current.acceptedAt > 0L && phone.calls.phase() == CallManager.Phase.ACTIVE
        if (now - current.lastPing < if (settled) 20_000 else 3_000) return
        current.lastPing = now
        val body = callId(current.id).apply {
            addProperty("after", current.got)
            addProperty("waiting", current.outgoing && current.acceptedAt == 0L)
        }
        RiverSocial.request("/phone/call/ping", body) { reply ->
            if (call !== current) return@request
            if (reply?.string("code") == "gone") return@request ended(current, "gone")
            if (reply.ok()) caughtUp(current, reply!!)
        }
    }

    /** Whatever the socket did not deliver: the answer to our call, and the signals. */
    private fun caughtUp(current: Call, reply: JsonObject) {
        if (current.outgoing && current.acceptedAt == 0L && reply.get("accepted")?.asBoolean == true) {
            onSocket(JsonObject().apply {
                addProperty("type", "call.accepted")
                addProperty("callId", current.id)
                reply.get("ice")?.let { add("ice", it) }
            })
        }
        reply.objects("signals").forEach { signal ->
            onSocket(JsonObject().apply {
                addProperty("type", "call.signal")
                addProperty("callId", current.id)
                add("data", signal.get("data"))
                add("n", signal.get("n"))
            })
        }
    }

    private fun findCall() {
        RiverSocial.request("/phone/call/ping", JsonObject()) { reply ->
            if (!reply.ok() || call != null) return@request
            val incoming = reply!!.getAsJsonObject("incoming") ?: return@request
            onSocket(JsonObject().apply {
                addProperty("type", "call.incoming")
                addProperty("callId", reply.string("callId"))
                add("from", incoming.get("from"))
                add("video", incoming.get("video"))
            })
        }
    }

    /** The call is over without this player having hung up. */
    private fun ended(current: Call, reason: String) {
        if (call !== current) return
        val row = record(current, reason)
        call = null
        signals.clear()
        incoming.clear()
        event("call.ended", callId(current.id).apply { addProperty("reason", reason) })
        if (row.string("status") == "missed" && !current.outgoing) event("call.missed", JsonObject().apply { add("call", row) })
    }

    private fun record(current: Call, reason: String): JsonObject {
        val answered = current.acceptedAt > 0
        val row = JsonObject().apply {
            addProperty("id", current.id)
            addProperty("direction", if (current.outgoing) "outgoing" else "incoming")
            addProperty("peer", current.peer)
            add("peerProfile", friendProfile(current.peer))
            addProperty("video", current.video)
            addProperty("status", when {
                answered -> "ended"
                reason == "declined" -> "declined"
                else -> "missed"
            })
            addProperty("reason", reason)
            addProperty("createdAt", current.createdAt)
            addProperty("durationMs", if (answered) System.currentTimeMillis() - current.acceptedAt else 0L)
            addProperty("seen", answered || current.outgoing || reason == "declined")
        }
        history.add(0, row)
        while (history.size > 50) history.removeAt(history.lastIndex)
        saveHistory()
        return row
    }

    // ------------------------------------------------------------------ events

    private fun onSocket(payload: JsonObject) {
        if (!running || status != BackendClient.Status.ONLINE) return
        val id = payload.string("callId").orEmpty()
        when (val type = payload.string("type")) {
            "dm" -> {
                val raw = payload.getAsJsonObject("message") ?: return
                val from = raw.string("from") ?: return
                event("msg.new", JsonObject().apply { add("from", friendProfile(from, raw.string("fromName"))); add("message", message(raw)) })
            }
            "dm.missed" -> catchUp(payload.string("from") ?: return)
            "dm-edit" -> event("msg.update", JsonObject().apply { add("message", message(payload.getAsJsonObject("message") ?: return)) })
            "phone.state" -> event(type, payload)
            "call.incoming" -> {
                if (call?.id == id) return
                val from = payload.getAsJsonObject("from") ?: return
                val peer = from.string("uuid") ?: return
                if (call != null) {
                    RiverSocial.request("/phone/call/decline", callId(id)) {}
                    return
                }
                call = Call(id, peer, false, payload.get("video")?.asBoolean == true)
                event(type, JsonObject().apply {
                    addProperty("callId", id)
                    add("from", friendProfile(peer, from.string("name")))
                    addProperty("video", payload.get("video")?.asBoolean == true)
                })
            }
            "call.accepted" -> {
                val current = call ?: return
                if (current.id.isEmpty()) current.id = id
                if (current.id != id) return
                current.acceptedAt = System.currentTimeMillis()
                current.lastPing = current.acceptedAt
                event(type, payload)
            }
            "call.ended" -> call?.takeIf { it.id == id }?.let { ended(it, payload.string("reason") ?: "hangup") }
            "call.signal" -> call?.takeIf { it.id == id }?.let { current ->
                // The same signal can come down the socket and again with a ping.
                val n = payload.get("n")?.asLong ?: 0L
                if (n > 0 && !current.seen.add(n)) return
                while (current.got + 1 in current.seen) current.got++
                incoming.addLast(payload)
                pumpIncoming()
            }
            "call.media" -> if (call?.id == id) event(type, payload)
        }
    }

    /** A message that only turned up with the friends heartbeat, because the socket was down. */
    private fun catchUp(from: String) {
        RiverSocial.request("/dm/history", JsonObject().apply { addProperty("uuid", from); addProperty("limit", 20) }) { reply ->
            if (!reply.ok() || !running) return@request
            // Anything already shown is recognised by its id and ignored.
            reply!!.objects("messages").filter { it.string("from") == from && System.currentTimeMillis() - (it.get("at")?.asLong ?: 0L) < 120_000 }
                .forEach { raw -> event("msg.new", JsonObject().apply { add("from", friendProfile(from, raw.string("fromName"))); add("message", message(raw)) }) }
        }
    }

    private fun event(type: String, payload: JsonObject) = phone.onEvent(type, payload)

    // ------------------------------------------------------------------ shapes

    private fun message(raw: JsonObject): JsonObject {
        val at = raw.get("at")?.asLong ?: System.currentTimeMillis()
        return JsonObject().apply {
            // The phone orders by a number: the time, with a little of River's own id so two never collide.
            addProperty("id", (at * 1000 + Math.floorMod(raw.string("id").orEmpty().hashCode(), 1000)).toString())
            addProperty("from", raw.string("from"))
            addProperty("to", raw.string("to"))
            addProperty("body", raw.string("text").orEmpty())
            addProperty("createdAt", at)
            addProperty("rid", raw.string("id"))
            raw.string("replyTo")?.let { addProperty("replyTo", it) }
            raw.get("editedAt")?.let { add("editedAt", it) }
            raw.get("deleted")?.let { add("deleted", it) }
            raw.get("attach")?.takeIf { it.isJsonObject }?.let { add("attach", it) }
        }
    }

    /** A location a friend sent, kept in River's own waypoints for this world or server. */
    private fun saveWaypoint(body: JsonObject): Boolean = FriendChatMedia.saveWaypoint(
        body.string("name").orEmpty(), body.get("x").asInt, body.get("y").asInt, body.get("z").asInt,
        body.string("dim") ?: "minecraft:overworld"
    )

    private fun profile(uuid: String, name: String, online: Boolean, server: String) = JsonObject().apply {
        addProperty("uuid", uuid)
        addProperty("username", name)
        addProperty("phoneId", "")
        addProperty("online", online)
        addProperty("busy", false)
        if (server.isEmpty()) add("server", JsonNull.INSTANCE) else addProperty("server", server)
    }

    private fun profileOf(friend: JsonObject) = profile(friend.string("uuid").orEmpty(), friend.string("name").orEmpty(),
        friend.get("online")?.asBoolean == true, friend.string("server").orEmpty())

    private fun friendProfile(uuid: String, name: String? = null): JsonObject {
        val friend = RiverSocial.friends.firstOrNull { it.uuid == uuid }
        val known = friend?.name ?: name ?: phone.profiles[uuid]?.username ?: "Player"
        return profile(uuid, known, friend?.online ?: true, friend?.server.orEmpty())
    }

    private fun uuidBody(body: JsonObject) = JsonObject().apply { addProperty("uuid", body.string("uuid")) }
    private fun callId(id: String) = JsonObject().apply { addProperty("callId", id) }
    private fun callBody(body: JsonObject) = JsonObject().apply { body.string("callId")?.let { addProperty("callId", it) } }
    private fun array(items: List<JsonElement>) = JsonArray().apply { items.forEach(::add) }
    private fun JsonObject?.ok() = this?.get("ok")?.asBoolean == true
    private fun JsonObject.string(key: String): String? = get(key)?.takeIf { it.isJsonPrimitive }?.asString
    private fun JsonObject.objects(key: String): List<JsonObject> =
        getAsJsonArray(key)?.mapNotNull { it as? JsonObject }.orEmpty()

    // ------------------------------------------------------------------ call history

    private fun historyFile(): Path = FabricLoader.getInstance().configDir.resolve("river-client")
        .resolve("phone-calls-${Minecraft.getInstance().user.profileId}.json")

    private fun loadHistory(): MutableList<JsonObject> = runCatching {
        JsonParser.parseString(Files.readString(historyFile())).asJsonArray.map { it.asJsonObject }.toMutableList()
    }.getOrDefault(mutableListOf())

    private fun saveHistory() {
        runCatching {
            val file = historyFile()
            Files.createDirectories(file.parent)
            Files.writeString(file, array(history).toString())
        }
    }
}

package dev.wyz.clientcore.net

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.wyz.clientcore.RiverRuntime
import net.minecraft.client.Minecraft
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.time.Duration
import java.util.concurrent.CompletionStage
import java.util.concurrent.atomic.AtomicInteger
import java.nio.charset.StandardCharsets
import java.security.Signature
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * River friends, direct messages and moderation, client side.
 *
 * Identity is proven with Mojang's own session handshake rather than asserted, because the
 * backend refuses to take a client's word for who it is: River hands out a one-time
 * serverId, this calls [com.mojang.authlib.minecraft.MinecraftSessionService.joinServer]
 * with it, and the backend then asks Mojang hasJoined to confirm. Only Mojang's answer is
 * believed, so a message can never be forged as another player.
 *
 * Every network call runs on a small daemon pool and results are handed back on the client
 * main thread, so nothing here touches the render or tick loop.
 */
object RiverSocial {

    private const val BASE = "https://updates.riverclient.xyz/social"
    private const val CONNECT_TIMEOUT = 6000
    private const val READ_TIMEOUT = 10000
    /** How often the friends list refreshes while a social screen is open. */
    const val REFRESH_INTERVAL_MS = 30_000L

    private const val SOCKET_URL = "wss://updates.riverclient.xyz/social/ws"
    private const val SOCKET_PROTOCOL = "river.social.v1"
    /** Long enough to stay out of the way, short enough to beat an idle proxy timeout. */
    private const val SOCKET_PING_MS = 4L * 60L * 1000L
    private const val SOCKET_MAX_BACKOFF_MS = 2L * 60L * 1000L

    /**
     * [status] is what the friend chose to show: online, idle or dnd while they are online,
     * offline otherwise. The backend already sends it; the launcher showed it, the game did not.
     */
    data class Friend(
        val uuid: String,
        val name: String,
        val online: Boolean,
        val server: String,
        val status: String = if (online) "online" else "offline"
    )
    data class Request(val from: String, val name: String)
    data class Message(
        val id: String, val from: String, val fromName: String, val text: String, val at: Long,
        val edited: Boolean = false, val deleted: Boolean = false,
        /** What a photo, voice message or location is; null for plain text. */
        val attach: JsonObject? = null, val replyTo: String = ""
    )

    @Volatile var token: String = ""
        private set
    @Volatile var selfUuid: String = ""
        private set
    /** The signed-in player's name, for drawing their own face next to their messages. */
    @Volatile var selfName: String = ""
        private set
    @Volatile var signingIn: Boolean = false
        private set
    @Volatile var error: String = ""
        private set
    /** River refused this account outright (it is on the blocklist), so trying again is pointless. */
    @Volatile var accountBlocked: Boolean = false
        private set

    @Volatile var friends: List<Friend> = emptyList()
        private set
    @Volatile var requests: List<Request> = emptyList()
        private set

    val signedIn: Boolean get() = token.isNotEmpty()

    @Volatile private var e2e: RiverE2E? = null

    /** Whether messages and calls with this friend are end-to-end encrypted. */
    fun encrypted(uuid: String): Boolean = e2e?.sealsTo(uuid) == true

    /** Fetches a friend's key ahead of drawing their conversation. */
    fun lookUpKey(uuid: String) { e2e?.let { crypto -> pool.submit { runCatching { crypto.keysFor(uuid, false) } } } }

    /** A proof to send with a call's offer or answer; null if it could not be made. Off-thread work. */
    fun callProof(peer: String, callId: String, type: String, sdp: String, onDone: (JsonObject?) -> Unit) {
        val client = Minecraft.getInstance()
        val crypto = e2e
        pool.submit {
            val proof = runCatching { crypto?.callProof(peer, callId, type, sdp) }.getOrNull()
            client.execute { onDone(proof) }
        }
    }

    /** Whether an offer or answer really came from [peer], unchanged by anything in between. */
    fun checkCall(peer: String, callId: String, type: String, sdp: String, proof: JsonObject?, onDone: (Boolean) -> Unit) {
        val client = Minecraft.getInstance()
        val crypto = e2e
        pool.submit {
            val ok = proof != null && crypto?.checkCall(peer, callId, type, sdp, proof) == true
            client.execute { onDone(ok) }
        }
    }

    /** Makes this PC's key and gives River its signed public half. */
    private fun startEncryption(uuid: String, certificate: Certificate, bearer: String) {
        runCatching {
            val crypto = RiverE2E(RiverSecurity.keyDir(), uuid, { route, body -> post(route, body, bearer) }, RiverSecurity::mojangKeys)
            crypto.publish(certificate.publicKeyBase64, certificate.privateKey, certificate.signature, certificate.expiresAt)
            e2e = crypto
        }.onFailure { org.slf4j.LoggerFactory.getLogger("River").warn("River could not set up message encryption", it) }
    }

    private fun secured(route: String, body: JsonObject, bearer: String): JsonObject? =
        RiverSecurity.exchange(e2e, route, body) { to, data -> post(to, data, bearer) }

    private val pool = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "River-Social").apply { isDaemon = true }
    }

    private var lastRefresh = 0L
    private var autoSignInTried = false

    private class Certificate(
        val publicKeyBase64: String,
        val privateKey: java.security.PrivateKey,
        val signature: String,
        val expiresAt: String
    )

    /**
     * The player's Mojang-signed chat certificate, the one the game already holds to sign
     * chat. River asks the game for it instead of fetching it itself, so River never reads
     * or sends the player's login token anywhere: only the game talks to Mojang with it.
     */
    private fun gameCertificate(client: Minecraft): Certificate? = runCatching {
        val pair = (client as dev.wyz.clientcore.mixin.MinecraftKeyAccessor).`clientcore$profileKeyPairManager`().prepareKeyPair().get(20, java.util.concurrent.TimeUnit.SECONDS).orElse(null)
            ?: return null
        val data = pair.publicKey().data()
        Certificate(
            publicKeyBase64 = Base64.getEncoder().encodeToString(data.key().encoded),
            privateKey = pair.privateKey(),
            signature = Base64.getEncoder().encodeToString(data.keySignature()),
            // Whole milliseconds: Mojang signed the expiry as epoch millis.
            expiresAt = java.time.Instant.ofEpochMilli(data.expiresAt().toEpochMilli()).toString()
        )
    }.getOrNull()

    /** Signs River's one-time challenge, proving we hold the certificate's private key. */
    private fun sign(nonce: String, key: java.security.PrivateKey): String {
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(key)
        signer.update(nonce.toByteArray(StandardCharsets.UTF_8))
        return Base64.getEncoder().encodeToString(signer.sign())
    }

    // ------------------------------------------------------------------ session

    /**
     * Signs in if needed. Safe to call repeatedly - it no-ops while a sign-in is already
     * running or once a session exists.
     *
     * Uses the Mojang-signed player certificate rather than a joinServer handshake: River's
     * backend runs on Cloudflare, and Mojang answers every Cloudflare request with 403, so
     * the backend cannot call hasJoined. It can verify the certificate's signature offline,
     * and this proves possession by signing a one-time nonce with the certificate's key.
     */
    fun ensureSession(onDone: (Boolean) -> Unit = {}) {
        if (signedIn) { onDone(true); return }
        if (signingIn || previewSignedOut) return
        signingIn = true
        error = ""
        accountBlocked = false

        val client = Minecraft.getInstance()
        pool.submit {
            var refusedAsBlocked = false
            val result = runCatching {
                val begin = post("/auth/begin", JsonObject()) ?: error("River is unreachable.")
                val nonce = begin.get("nonce")?.asString ?: error("River did not start a sign-in.")

                val certificate = gameCertificate(client)
                    ?: error("Could not get your Minecraft certificate from Mojang.")

                val body = JsonObject().apply {
                    addProperty("name", client.user.name)
                    addProperty("uuid", client.user.profileId.toString())
                    addProperty("nonce", nonce)
                    addProperty("publicKey", certificate.publicKeyBase64)
                    addProperty("publicKeySignature", certificate.signature)
                    addProperty("expiresAt", certificate.expiresAt)
                    addProperty("nonceSignature", sign(nonce, certificate.privateKey))
                }
                val complete = post("/auth/complete", body) ?: error("River is unreachable.")
                if (complete.get("ok")?.asBoolean != true) {
                    refusedAsBlocked = complete.get("blocked")?.asBoolean == true
                    error(complete.get("message")?.asString ?: "River could not verify your account.")
                }
                startEncryption(complete.get("uuid").asString, certificate, complete.get("token").asString)
                complete
            }

            client.execute {
                signingIn = false
                result.onSuccess { payload ->
                    token = payload.get("token")?.asString ?: ""
                    selfUuid = payload.get("uuid")?.asString ?: ""
                    selfName = client.user.name
                    onDone(signedIn)
                    if (signedIn) {
                        socketClosed = false
                        openSocket()
                        refresh(force = true)
                    }
                }.onFailure {
                    accountBlocked = refusedAsBlocked
                    error = it.message ?: "Could not sign in to River social."
                    onDone(false)
                }
            }
        }
    }

    fun signOut() {
        dev.wyz.clientcore.media.MusicJam.resetAccount()
        closeSocket()
        token = ""
        selfUuid = ""
        e2e = null
        friends = emptyList()
        requests = emptyList()
        error = ""
    }

    // ------------------------------------------------------------------ live socket

    /*
      Friend requests and direct messages arrive as they are sent rather than being found
      by the next poll.

      The refresh below runs every ten seconds while you are in a world, whether or not
      anything has happened, and a message could sit unseen for that long. This costs one
      connection and says nothing until there is something to say.

      Unlike the launcher sockets, this one is authenticated: Java can set headers on a
      handshake, so the same bearer token every other call uses travels with it and the
      server knows whose socket this is without anything being put in the URL.
    */
    @Volatile private var socket: WebSocket? = null
    @Volatile private var socketClosed = false
    private val socketAttempts = AtomicInteger(0)
    private val socketText = StringBuilder()
    @Volatile private var lastPing = 0L

    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build()
    }

    /*
      tick() asks for a socket twenty times a second whenever there is none, and there is none
      until a handshake finishes. Without these three gates a slow connection started a new
      socket every tick and left the old ones open, one player reaching over a request a second.
    */
    private val socketConnecting = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var nextSocketAt = 0L
    @Volatile private var socketOpenedAt = 0L

    fun openSocket() {
        if (!signedIn || preview || socket != null || socketClosed) return
        if (System.currentTimeMillis() < nextSocketAt) return
        if (!socketConnecting.compareAndSet(false, true)) return
        try {
            httpClient.newWebSocketBuilder()
                .header("Authorization", "Bearer " + token)
                .subprotocols(SOCKET_PROTOCOL)
                .connectTimeout(Duration.ofSeconds(8))
                .buildAsync(URI.create(SOCKET_URL), SocketListener())
                .whenComplete { ws, error ->
                    socketConnecting.set(false)
                    if (error != null || ws == null) {
                        scheduleReconnect()
                    } else {
                        socket = ws
                        socketOpenedAt = System.currentTimeMillis()
                        lastPing = socketOpenedAt
                        Minecraft.getInstance().execute { dev.wyz.clientcore.media.MusicJam.refresh() }
                    }
                }
        } catch (_: Throwable) {
            socketConnecting.set(false)
            scheduleReconnect()
        }
    }

    // ------------------------------------------------------------------ phone

    /** Set by Global Phone (beta builds): it shares this sign-in and this socket. */
    @Volatile var phoneListener: ((JsonObject) -> Unit)? = null
    @Volatile private var phoneSocket: WebSocket? = null

    /** One signed-in request; the reply, or null if River was unreachable, on the client thread. */
    fun request(route: String, body: JsonObject, onDone: (JsonObject?) -> Unit) {
        val bearer = token
        if (bearer.isEmpty()) return onDone(null)
        pool.submit {
            val payload = runCatching { secured(route, body, bearer) }.getOrNull()
            Minecraft.getInstance().execute { onDone(payload) }
        }
    }

    /** Keeps the socket up outside a world too, and tells River once per connection that this game can ring. */
    fun keepPhoneSocket(): Boolean {
        openSocket()
        pingSocket()
        val current = socket ?: return false
        if (current === phoneSocket) return false
        phoneSocket = current
        runCatching { current.sendText("phone", true).whenComplete { _, error -> if (error != null) phoneSocket = null } }
            .onFailure { phoneSocket = null }
        return true
    }

    fun closeSocket() {
        socketClosed = true
        val current = socket
        socket = null
        try { current?.sendClose(WebSocket.NORMAL_CLOSURE, "bye") } catch (_: Throwable) {}
    }

    /*
      Backs off so a server that is down is not hammered, and jitters so every client does
      not come back in the same second when it returns.
    */
    private fun scheduleReconnect() {
        if (socketClosed || !signedIn) return
        // Only a socket that stayed up counts as working; one the server drops at once keeps backing off.
        if (socketOpenedAt != 0L && System.currentTimeMillis() - socketOpenedAt > 60_000L) socketAttempts.set(0)
        socketOpenedAt = 0L
        val attempt = socketAttempts.incrementAndGet()
        val base = minOf(5000L * (1L shl minOf(attempt - 1, 5)), SOCKET_MAX_BACKOFF_MS)
        val wait = base / 2 + (Math.random() * (base / 2)).toLong()
        nextSocketAt = System.currentTimeMillis() + wait
        pool.execute {
            try { Thread.sleep(wait) } catch (_: InterruptedException) { return@execute }
            openSocket()
        }
    }

    private class SocketListener : WebSocket.Listener {
        override fun onOpen(webSocket: WebSocket) {
            webSocket.request(1)
        }

        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            /*
              A frame can arrive in pieces, so it is only parsed once the runtime says
              this is the last part of it.
            */
            socketText.append(data)
            if (socketText.length > 128_000) {
                socketText.setLength(0)
                if (socket === webSocket) { socket = null; scheduleReconnect() }
                webSocket.abort()
                return null
            }
            if (last) {
                val whole = socketText.toString()
                socketText.setLength(0)
                handleSocketText(whole)
            }
            webSocket.request(1)
            return null
        }

        override fun onError(webSocket: WebSocket, error: Throwable) {
            if (socket === webSocket) {
                socket = null
                scheduleReconnect()
            }
        }

        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
            if (socket === webSocket) {
                socket = null
                scheduleReconnect()
            }
            return null
        }
    }

    private fun handleSocketText(raw: String) {
        if (raw == "pong") return
        val payload = try {
            JsonParser.parseString(raw).asJsonObject
        } catch (_: Throwable) {
            return
        }
        val type = payload.get("type")?.asString.orEmpty()
        val crypto = e2e
        if ((type == "dm" || type == "dm-edit") && crypto != null && !payload.has("opened")) {
            // Opening it may need the sender's key from River, so not on the socket's thread.
            pool.submit {
                runCatching { payload.getAsJsonObject("message")?.let { payload.add("message", crypto.reveal(it)) } }
                payload.addProperty("opened", true)
                handleSocketText(payload.toString())
            }
            return
        }
        val phone = phoneListener
        if (phone != null && (type.startsWith("dm") || type.startsWith("call.") || type == "phone.state")) {
            Minecraft.getInstance().execute {
                // The phone shows the message itself, so River only counts it.
                if (type == "dm") payload.getAsJsonObject("message")?.get("from")?.asString?.let { unreadCounts.merge(it, 1, Int::plus); messageSignal++ }
                if (type == "dm-edit") noteChanged(payload)
                phone(payload)
            }
            return
        }
        when (type) {
            "jam", "jam-invite", "jam-ended" -> Minecraft.getInstance().execute {
                dev.wyz.clientcore.media.MusicJam.receive(payload)
            }
            "dm" -> {
                val message = payload.getAsJsonObject("message") ?: return
                val notice = Message(
                    id = message.get("id")?.asString.orEmpty(),
                    from = message.get("from")?.asString ?: return,
                    fromName = message.get("fromName")?.asString.orEmpty(),
                    text = message.get("text")?.asString.orEmpty(),
                    at = message.get("at")?.asLong ?: System.currentTimeMillis()
                )
                pendingNotices = listOf(notice) + pendingNotices
                noteIncoming(listOf(notice))
            }
            "dm-edit" -> Minecraft.getInstance().execute { noteChanged(payload) }
            // The roster is the source of truth for who your friends are, so rather than
            // patching it from the push, ask for it again now there is a reason to.
            "friend-added" -> refresh(force = true)
        }
    }

    /** Keeps the connection from being dropped by an idle proxy. Driven from the tick. */
    private fun pingSocket() {
        val current = socket ?: return
        val now = System.currentTimeMillis()
        if (now - lastPing < SOCKET_PING_MS) return
        lastPing = now
        try { current.sendText("ping", true) } catch (_: Throwable) {}
    }

    // ------------------------------------------------------------------ friends

    /** Heartbeat + friends refresh. Rate-limited unless [force]. */
    fun refresh(force: Boolean = false, shareServer: Boolean = false) {
        if (!signedIn || preview) return
        val now = System.currentTimeMillis()
        if (!force && now - lastRefresh < REFRESH_INTERVAL_MS) return
        lastRefresh = now

        val client = Minecraft.getInstance()
        val server = if (shareServer) client.currentServer?.ip.orEmpty() else ""
        val body = JsonObject().apply {
            addProperty("shareServer", shareServer)
            addProperty("server", server)
            // Counts towards the Halloween event (SeasonEvent): time in a world, not in menus.
            addProperty("playing", client.level != null)
        }
        call("/presence", body) { payload ->
            if (payload != null) {
                applyRoster(payload)
                dev.wyz.clientcore.ui.SeasonEvent.apply(payload.getAsJsonObject("event"))
            }
        }
    }

    /** Newest first: unseen DMs handed over by the last heartbeat. */
    @Volatile var pendingNotices: List<Message> = emptyList()
        private set

    fun clearNotices() { pendingNotices = emptyList() }

    /*
      Unread messages per friend, so the friends screen can say who wrote while you were
      away. Counted as the notices arrive (socket or heartbeat inbox) and cleared when that
      conversation is opened. Kept for this session only: the backend has no read state.
    */
    private val unreadCounts = ConcurrentHashMap<String, Int>()

    fun unread(uuid: String): Int = unreadCounts[uuid] ?: 0

    val unreadTotal: Int get() = unreadCounts.values.sum()

    fun markRead(uuid: String) { unreadCounts.remove(uuid) }

    /** Bumped whenever a direct message arrives, so an open conversation can reload at once. */
    @Volatile var messageSignal = 0
        private set

    /** A message was edited or deleted: reload the open chat, and drop a notice for a deleted one. */
    private fun noteChanged(payload: JsonObject) {
        val message = payload.get("message")?.takeIf { it.isJsonObject }?.asJsonObject ?: return
        if (message.get("deleted")?.asBoolean == true) {
            val id = message.get("id")?.asString
            pendingNotices = pendingNotices.filter { it.id != id }
        }
        messageSignal++
    }

    private fun noteIncoming(notices: List<Message>) {
        for (notice in notices) unreadCounts.merge(notice.from, 1, Int::plus)
        if (notices.isNotEmpty()) messageSignal++
    }

    /**
     * Driven from the client tick so presence keeps ticking while you actually play.
     *
     * Previously the heartbeat only ran while the friends screen was open, which meant a
     * friend deep in a server - the exact case you want to see - showed as offline to
     * everyone. Also signs in once per session so presence works without opening the menu.
     */
    fun tick(client: Minecraft) {
        if (preview || client.level == null) return
        if (!signedIn) {
            if (!autoSignInTried && !signingIn) {
                autoSignInTried = true
                ensureSession()
            }
            return
        }
        /*
          The refresh still runs. The socket delivers messages and friend requests, but
          who is online is not pushed, and this is also the heartbeat that keeps you in
          the presence roster while you play - so it stays, and the socket saves the
          waiting rather than the request.
        */
        if (socket == null) openSocket()
        pingSocket()
        // refresh() rate-limits itself to REFRESH_INTERVAL_MS.
        refresh(shareServer = RiverRuntime.config.friendsShareServer)
    }

    private fun applyRoster(payload: JsonObject) {
        friends = payload.getAsJsonArray("friends")?.mapNotNull { element ->
            val obj = element.asJsonObject
            Friend(
                uuid = obj.get("uuid")?.asString ?: return@mapNotNull null,
                name = obj.get("name")?.asString ?: return@mapNotNull null,
                online = obj.get("online")?.asBoolean == true,
                server = obj.get("server")?.asString.orEmpty(),
                status = obj.get("status")?.asString
                    ?: if (obj.get("online")?.asBoolean == true) "online" else "offline"
            )
        } ?: emptyList()

        requests = payload.getAsJsonArray("requests")?.mapNotNull { element ->
            val obj = element.asJsonObject
            Request(
                from = obj.get("from")?.asString ?: return@mapNotNull null,
                name = obj.get("name")?.asString ?: return@mapNotNull null
            )
        } ?: emptyList()

        // Drained server-side, so anything here has never been shown before.
        val notices = payload.getAsJsonArray("inbox")?.mapNotNull { element ->
            val obj = element.asJsonObject
            Message(
                id = "",
                from = obj.get("from")?.asString ?: return@mapNotNull null,
                fromName = obj.get("fromName")?.asString.orEmpty(),
                text = obj.get("text")?.asString.orEmpty(),
                at = obj.get("at")?.asLong ?: 0L
            )
        } ?: emptyList()
        if (notices.isNotEmpty()) {
            val phone = phoneListener
            // With the phone on, one the socket already delivered is not announced twice.
            if (phone == null) {
                pendingNotices = notices + pendingNotices
                noteIncoming(notices)
            } else notices.map { it.from }.distinct().forEach { from ->
                phone(JsonObject().apply { addProperty("type", "dm.missed"); addProperty("from", from) })
            }
        }
    }

    /**
     * Resolves the name to a UUID against Mojang here, on the player's own machine, then
     * sends the request by UUID.
     *
     * Two reasons it works this way: the backend runs on Cloudflare and Mojang refuses
     * those requests, and filing by UUID means you can add someone who has never opened
     * River - the request simply waits until the first time they sign in.
     */
    fun addFriend(name: String, onDone: (Boolean, String) -> Unit) {
        if (!signedIn) { onDone(false, "Not signed in yet."); return }
        if (preview) { onDone(true, "Friend request sent to $name."); return }
        val client = Minecraft.getInstance()
        pool.submit {
            val uuid = resolveMojangUuid(name)
            if (uuid == null) {
                client.execute { onDone(false, "No Minecraft account called \"$name\".") }
                return@submit
            }
            val body = JsonObject().apply {
                addProperty("name", name)
                addProperty("uuid", uuid)
            }
            val payload = runCatching { post("/friends/request", body, token) }.getOrNull()
            client.execute { finish(payload, onDone) }
        }
    }

    /** Mojang's public name lookup. Reachable from a player's machine; blocked for Cloudflare. */
    private fun resolveMojangUuid(name: String): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val connection = (URL("https://api.mojang.com/users/profiles/minecraft/$clean")
            .openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT
            readTimeout = READ_TIMEOUT
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "riverclient.xyz/river-client")
        }
        return try {
            // 204/404 means Mojang has no such account.
            if (connection.responseCode !in 200..299) return null
            val text = connection.inputStream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
            JsonParser.parseString(text).asJsonObject.get("id")?.asString
        } catch (_: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }

    fun acceptRequest(uuid: String, onDone: (Boolean, String) -> Unit) =
        uuidAction("/friends/accept", uuid, onDone)

    fun declineRequest(uuid: String, onDone: (Boolean, String) -> Unit) =
        uuidAction("/friends/decline", uuid, onDone)

    fun removeFriend(uuid: String, onDone: (Boolean, String) -> Unit) =
        uuidAction("/friends/remove", uuid, onDone)

    fun block(uuid: String, onDone: (Boolean, String) -> Unit) = uuidAction("/block", uuid, onDone)

    fun unblock(uuid: String, onDone: (Boolean, String) -> Unit) = uuidAction("/unblock", uuid, onDone)

    /** Who you have blocked, so the friends screen can offer to undo it. */
    fun blockedList(onDone: (List<Friend>) -> Unit) {
        if (preview) { onDone(previewBlocked); return }
        call("/blocked", JsonObject()) { payload ->
            onDone(payload?.getAsJsonArray("blocked")?.mapNotNull { element ->
                val obj = element.asJsonObject
                Friend(
                    uuid = obj.get("uuid")?.asString ?: return@mapNotNull null,
                    name = obj.get("name")?.asString ?: return@mapNotNull null,
                    online = false,
                    server = ""
                )
            } ?: emptyList())
        }
    }

    fun report(uuid: String, reason: String, onDone: (Boolean, String) -> Unit) {
        if (preview) { onDone(true, "Report sent. Thank you."); return }
        val body = JsonObject().apply {
            addProperty("uuid", uuid)
            addProperty("reason", reason)
        }
        call("/report", body) { payload -> finish(payload, onDone) }
    }

    private fun uuidAction(route: String, uuid: String, onDone: (Boolean, String) -> Unit) {
        if (preview) { onDone(true, "Done."); return }
        val body = JsonObject().apply { addProperty("uuid", uuid) }
        call(route, body) { payload ->
            finish(payload, onDone)
            // The list always changes shape after one of these, so pull it fresh.
            if (payload?.get("ok")?.asBoolean == true) refresh(force = true)
        }
    }

    // ------------------------------------------------------------------ messages

    fun history(uuid: String, onDone: (List<Message>) -> Unit) {
        if (preview) { onDone(previewThreads[uuid]?.toList() ?: emptyList()); return }
        val body = JsonObject().apply { addProperty("uuid", uuid) }
        call("/dm/history", body) { payload ->
            onDone(payload?.getAsJsonArray("messages")?.mapNotNull(::parseMessage) ?: emptyList())
        }
    }

    fun send(uuid: String, text: String, replyTo: String = "", attach: JsonObject? = null, onDone: (Boolean, String) -> Unit) {
        if (preview) {
            previewThreads.getOrPut(uuid) { mutableListOf() }.add(
                Message("p" + System.nanoTime(), selfUuid, "You", text, System.currentTimeMillis(), attach = attach, replyTo = replyTo)
            )
            onDone(true, "Sent.")
            return
        }
        val body = JsonObject().apply {
            addProperty("uuid", uuid)
            addProperty("text", text)
            if (replyTo.isNotEmpty()) addProperty("replyTo", replyTo)
            if (attach != null) {
                add("attach", attach)
                attach.get("media")?.let { add("media", it) }
            }
        }
        call("/dm/send", body) { payload -> finish(payload, onDone) }
    }

    /** Encrypts and uploads a photo or recording, then sends the message that describes it. */
    fun sendMedia(uuid: String, text: String, attach: JsonObject, bytes: ByteArray, replyTo: String, onDone: (Boolean, String) -> Unit) {
        if (preview) { onDone(false, "Not in preview."); return }
        val sealed = dev.globalphone.core.MediaCrypto.seal(bytes)
        val body = JsonObject().apply {
            addProperty("uuid", uuid)
            addProperty("data", sealed.data())
        }
        call("/dm/media/put", body) { payload ->
            val id = payload?.get("media")?.asString
            if (id == null) {
                finish(payload, onDone)
                return@call
            }
            attach.addProperty("media", id)
            attach.addProperty("key", sealed.key())
            attach.addProperty("iv", sealed.iv())
            send(uuid, text, replyTo, attach, onDone)
        }
    }

    /** Downloads and opens the photo or recording [attach] describes. */
    fun media(uuid: String, attach: JsonObject, onDone: (ByteArray?) -> Unit) {
        if (preview) { onDone(previewMedia[attach.get("media")?.asString]); return }
        val body = JsonObject().apply {
            addProperty("uuid", uuid)
            add("id", attach.get("media"))
        }
        call("/dm/media/get", body) { payload ->
            onDone(runCatching {
                dev.globalphone.core.MediaCrypto.open(payload!!.get("data").asString, attach.get("key").asString, attach.get("iv").asString)
            }.getOrNull())
        }
    }

    fun edit(uuid: String, id: String, text: String, onDone: (Boolean, String) -> Unit) {
        if (preview) {
            changePreview(uuid, id) { it.copy(text = text, edited = true) }
            onDone(true, "Saved.")
            return
        }
        val body = JsonObject().apply {
            addProperty("uuid", uuid)
            addProperty("id", id)
            addProperty("text", text)
        }
        call("/dm/edit", body) { payload -> finish(payload, onDone) }
    }

    fun delete(uuid: String, id: String, onDone: (Boolean, String) -> Unit) {
        if (preview) {
            changePreview(uuid, id) { it.copy(deleted = true, edited = false, attach = null) }
            onDone(true, "Deleted.")
            return
        }
        val body = JsonObject().apply {
            addProperty("uuid", uuid)
            addProperty("id", id)
        }
        call("/dm/delete", body) { payload -> finish(payload, onDone) }
    }

    private fun changePreview(uuid: String, id: String, change: (Message) -> Message) {
        previewThreads[uuid]?.replaceAll { if (it.id == id) change(it) else it }
    }

    /** Dev only: the bytes behind the preview's sample photo and recording. */
    val previewMedia = HashMap<String?, ByteArray>()

    private fun parseMessage(element: com.google.gson.JsonElement): Message? {
        val obj = element.asJsonObject
        return Message(
            id = obj.get("id")?.asString ?: return null,
            from = obj.get("from")?.asString ?: return null,
            fromName = obj.get("fromName")?.asString.orEmpty(),
            text = obj.get("text")?.asString ?: return null,
            at = obj.get("at")?.asLong ?: 0L,
            edited = obj.has("editedAt"),
            deleted = obj.get("deleted")?.asBoolean == true,
            attach = obj.get("attach")?.takeIf { it.isJsonObject }?.asJsonObject,
            replyTo = obj.get("replyTo")?.asString.orEmpty()
        )
    }

    private fun finish(payload: JsonObject?, onDone: (Boolean, String) -> Unit) {
        val ok = payload?.get("ok")?.asBoolean == true
        onDone(ok, payload?.get("message")?.asString ?: "River is unreachable.")
    }

    // ------------------------------------------------------------------ preview (dev only)

    /*
      Sample data for looking at the social screens without an account or the network,
      used by the dev screenshot run (see dev.DevShot). Nothing in a normal game turns this
      on: every network path above checks it and stays local while it is set.
    */
    @Volatile var preview = false
        private set
    /** Dev only: hold the signed-out screen still instead of signing in. */
    @Volatile var previewSignedOut = false
    private val previewThreads = HashMap<String, MutableList<Message>>()
    private var previewBlocked: List<Friend> = emptyList()

    fun startPreview(
        self: String,
        friends: List<Friend>,
        requests: List<Request>,
        threads: Map<String, List<Message>>,
        blocked: List<Friend>,
        unread: Map<String, Int>
    ) {
        closeSocket()
        preview = true
        token = "preview"
        selfUuid = self
        selfName = "WyZ_EU"
        this.friends = friends
        this.requests = requests
        previewThreads.clear()
        threads.forEach { (uuid, list) -> previewThreads[uuid] = list.toMutableList() }
        previewBlocked = blocked
        unreadCounts.clear()
        unreadCounts.putAll(unread)
        error = ""
    }

    /** Back to signed out, optionally showing [failure] as the sign-in error. */
    fun stopPreview(failure: String = "", blocked: Boolean = false) {
        preview = false
        accountBlocked = blocked
        token = ""
        selfUuid = ""
        selfName = ""
        friends = emptyList()
        requests = emptyList()
        previewThreads.clear()
        unreadCounts.clear()
        error = failure
        autoSignInTried = true
    }

    // ------------------------------------------------------------------ transport

    fun jamRequest(route: String, body: JsonObject, onDone: (JsonObject?) -> Unit) {
        require(route.startsWith("/jam/"))
        call(route, body, onDone)
    }

    /** Runs [route] off-thread and delivers the response on the client main thread. */
    private fun call(route: String, body: JsonObject, onDone: (JsonObject?) -> Unit) {
        if (!signedIn || preview) { onDone(null); return }
        val client = Minecraft.getInstance()
        pool.submit {
            val payload = runCatching { secured(route, body, token) }.getOrNull()
            client.execute { onDone(payload) }
        }
    }

    private fun post(route: String, body: JsonObject, bearer: String = ""): JsonObject? {
        val connection = (URL("$BASE$route").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT
            readTimeout = READ_TIMEOUT
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "riverclient.xyz/river-client")
            if (bearer.isNotEmpty()) setRequestProperty("Authorization", "Bearer $bearer")
        }
        return try {
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            // Errors carry a JSON body too, so read whichever stream is present.
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readBytes().toString(StandardCharsets.UTF_8) } ?: return null
            JsonParser.parseString(text).asJsonObject
        } catch (e: Throwable) {
            // The player only sees "River is unreachable.", so the log has to say why.
            org.slf4j.LoggerFactory.getLogger("River").warn("{} did not answer: {}", route, e.toString())
            null
        } finally {
            connection.disconnect()
        }
    }
}

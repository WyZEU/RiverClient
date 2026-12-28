package dev.globalphone.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.globalphone.core.audio.Sounds;
import dev.globalphone.core.call.CallManager;
import dev.globalphone.core.rtc.MediaEngine;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

public final class Phone implements BackendClient.Handler {
   public final PhoneConfig config;
   public final BackendClient backend;
   public final CallManager calls;
   public final Notifier notifier;
   public final Sounds sounds;
   public final Executor clientThread;
   public Model.Profile me;
   public JsonObject privacy = new JsonObject();
   public final Map<String, Model.Profile> profiles = new HashMap<>();
   public final Set<String> contacts = new LinkedHashSet<>();
   public final Set<String> blocks = new LinkedHashSet<>();
   public final Map<String, Model.Conversation> conversations = new HashMap<>();
   private final Map<String, Model.ChatMessage> byId = new HashMap<>();
   public final List<Model.CallRecord> callHistory = new ArrayList<>();
   public boolean callHistoryLoaded;
   public int missedCalls;
   public JsonArray iceServers = new JsonArray();
   public BackendClient.Status status = BackendClient.Status.OFFLINE;
   public String statusDetail;
   public boolean everReady;
   public String viewingConversation;
   private final Set<String> fetching = new HashSet<>();
   /** Photos and voice messages already asked for, by media id. */
   private final Map<String, CompletableFuture<byte[]>> media = new HashMap<>();
   /** Friends who are holding their phone or being rung, for drawing it in their hand. */
   private final Map<String, Held> friendPhones = new HashMap<>();
   private final List<String> ackQueue = new ArrayList<>();
   private final Map<String, Long> typingSent = new HashMap<>();
   private long nextClientId = System.nanoTime();

   public Phone(PhoneConfig config, java.util.function.Function<Phone, BackendClient> link, Executor clientThread, Notifier notifier, Sounds sounds, MediaEngine media) {
      this.config = config;
      this.notifier = notifier;
      this.sounds = sounds;
      this.clientThread = clientThread;
      this.calls = new CallManager(this, media);
      this.backend = link.apply(this);
   }

   public void start() {
      this.backend.start();
   }

   public void stop() {
      this.calls.shutdown();
      this.backend.stop();
   }

   public boolean online() {
      return this.status == BackendClient.Status.ONLINE;
   }

   @Override
   public void onStatus(BackendClient.Status s, String detail) {
      boolean wasOnline = this.status == BackendClient.Status.ONLINE;
      this.status = s;
      this.statusDetail = detail;
      if (wasOnline && s != BackendClient.Status.ONLINE) {
         this.calls.onBackendLost();
      }
   }

   @Override
   public void onReady(JsonObject ready) {
      this.everReady = true;
      this.fetching.clear();
      // Whatever could not be loaded is worth another try.
      this.media.values().removeIf(CompletableFuture::isCompletedExceptionally);
      JsonObject m = Json.child(ready, "me");
      this.me = this.profileFrom(m);
      this.privacy = Json.child(m, "settings") != null ? Json.child(m, "settings") : new JsonObject();
      this.iceServers = Json.arr(ready, "ice");
      this.contacts.clear();

      for (JsonElement e : Json.arr(ready, "contacts")) {
         this.contacts.add(this.profileFrom(e.getAsJsonObject()).uuid);
      }

      this.blocks.clear();

      for (JsonElement e : Json.arr(ready, "blocks")) {
         this.blocks.add(this.profileFrom(e.getAsJsonObject()).uuid);
      }

      for (JsonElement e : Json.arr(ready, "conversations")) {
         JsonObject c = e.getAsJsonObject();
         Model.Profile p = this.profileFrom(Json.child(c, "with"));
         Model.Conversation conv = this.conversation(p.uuid);
         conv.unread = (int)Json.num(c, "unread", 0L);
         Model.ChatMessage last = Model.ChatMessage.from(Json.child(c, "last"));
         if (conv.messages.isEmpty()) {
            conv.last = last;
         } else {
            this.mergeMessage(conv, last);
         }
      }

      JsonArray missed = Json.arr(ready, "missedCalls");
      this.missedCalls = missed.size();
      if (this.missedCalls > 0) {
         Model.CallRecord latest = this.callRecord(missed.get(0).getAsJsonObject());
         String who = this.profile(latest.peer).username;
         this.notifier
            .post(
               Notifier.Kind.MISSED_CALL,
               this.missedCalls == 1 ? "Missed call" : this.missedCalls + " missed calls",
               this.missedCalls == 1 ? who : "Latest from " + who,
               latest.peer
            );
      }

      this.callHistoryLoaded = false;

      for (Model.Conversation c : this.conversations.values()) {
         // Also the chat on screen, which may have been opened while offline.
         if (c.historyLoaded || c.partner.equals(this.viewingConversation)) {
            c.historyLoaded = false;
            this.loadHistory(c.partner);
         }

         for (Model.ChatMessage msg : new ArrayList<>(c.messages)) {
            if (msg.failed && !msg.rejected || msg.pending) {
               this.resend(msg);
            }
         }
      }

      this.refreshWatches();
      this.calls.onBackendReady();
   }

   @Override
   public void onEvent(String type, JsonObject msg) {
      switch (type) {
         case "msg.new":
            if (Json.child(msg, "from") != null) {
               this.profileFrom(Json.child(msg, "from"));
            }

            this.onNewMessage(Model.ChatMessage.from(Json.child(msg, "message")), Json.bool(msg, "offline", false));
            break;
         case "msg.update":
            this.onUpdatedMessage(Model.ChatMessage.from(Json.child(msg, "message")));
            break;
         case "phone.state":
            this.friendPhones.put(Json.str(msg, "uuid"), new Held(Json.str(msg, "state", ""), Json.str(msg, "hand", ""), System.currentTimeMillis()));
            break;
         case "msg.status":
            String st = Json.str(msg, "status");
            long at = Json.num(msg, "at", System.currentTimeMillis());

            for (JsonElement e : Json.arr(msg, "ids")) {
               Model.ChatMessage m = this.byId.get(e.getAsString());
               if (m != null) {
                  if (m.deliveredAt == 0L) {
                     m.deliveredAt = at;
                  }

                  if ("read".equals(st)) {
                     m.readAt = at;
                  }
               }
            }
            break;
         case "typing":
            Model.Conversation cx = this.conversation(Json.str(msg, "from"));
            cx.typingUntil = Json.bool(msg, "on", false) ? System.currentTimeMillis() + 6000L : 0L;
            break;
         case "presence":
            this.onPresence(Json.child(msg, "user"));
            break;
         case "contacts.changed":
            this.refreshContacts();
            break;
         case "settings.changed":
            this.privacy = Json.child(msg, "settings");
            break;
         case "conv.read":
            Model.Conversation c = this.conversations.get(Json.str(msg, "with"));
            if (c != null) {
               c.unread = 0;
            }
            break;
         case "call.missed":
            Model.CallRecord r = this.callRecord(Json.child(msg, "call"));
            this.addCallRecord(r);
            this.missedCalls++;
            this.notifier.post(Notifier.Kind.MISSED_CALL, "Missed " + (r.video ? "Video" : "call"), this.profile(r.peer).username, r.peer);
            break;
         default:
            if (type.startsWith("call.")) {
               this.calls.onEvent(type, msg);
            }
      }
   }

   public Model.Profile profileFrom(JsonObject o) {
      String uuid = Json.str(o, "uuid");
      Model.Profile p = this.profiles.get(uuid);
      if (p == null) {
         p = Model.Profile.from(o);
         this.profiles.put(uuid, p);
      } else {
         p.update(o);
      }

      return p;
   }

   public Model.Profile profile(String uuid) {
      Model.Profile p = this.profiles.get(uuid);
      if (p == null) {
         p = new Model.Profile();
         p.uuid = uuid;
         p.username = "…";
         this.profiles.put(uuid, p);
      }

      // Still unnamed, for example first asked for while offline. A failed lookup stays in
      // "fetching" until the next sign-in, so the screens that call this every frame don't repeat it.
      if ("…".equals(p.username) && this.online() && this.fetching.add(uuid)) {
         this.backend.request("user.get", "uuid", uuid).whenComplete((v, e) -> {
            if (e == null && v != null && v.isJsonObject()) {
               this.profileFrom(v.getAsJsonObject());
               this.fetching.remove(uuid);
            }
         });
      }

      return p;
   }

   /** A call record from the server, remembering who the other player is. */
   private Model.CallRecord callRecord(JsonObject o) {
      if (Json.child(o, "peerProfile") != null) {
         this.profileFrom(Json.child(o, "peerProfile"));
      }

      return Model.CallRecord.from(o);
   }

   public String statusTitle() {
      return switch (this.status) {
         case ONLINE -> "Online";
         case CONNECTING -> "Connecting…";
         case AUTH_ERROR -> "Sign-in failed";
         case REJECTED -> "Closed beta";
         case STOPPED -> "Stopped";
         default -> "Offline";
      };
   }

   /** Why the phone is not connected, in words for the player. Null while it is. */
   public String statusMessage() {
      if (this.online()) {
         return null;
      } else if (this.statusDetail != null) {
         return this.statusDetail;
      } else {
         return this.status == BackendClient.Status.CONNECTING ? "Signing in to River…" : "Not connected.";
      }
   }

   private void onPresence(JsonObject o) {
      if (o != null) {
         String uuid = Json.str(o, "uuid");
         Model.Profile before = this.profiles.get(uuid);
         boolean wasOnline = before != null && before.online;
         Model.Profile p = this.profileFrom(o);
         if (this.contacts.contains(uuid) && this.config.contactOnlineAlerts && wasOnline != p.online && before != null) {
            this.notifier
               .post(p.online ? Notifier.Kind.CONTACT_ONLINE : Notifier.Kind.CONTACT_OFFLINE, p.username, p.online ? "is now online" : "went offline", uuid);
         }
      }
   }

   public void refreshWatches() {
      if (this.online()) {
         JsonArray list = new JsonArray();

         for (String partner : this.conversations.keySet()) {
            if (!this.contacts.contains(partner)) {
               list.add(partner);
            }
         }

         this.backend.request("presence.watch", Json.obj("uuids", list)).thenAccept(v -> {
            for (JsonElement e : Json.arr(v)) {
               this.profileFrom(e.getAsJsonObject());
            }
         });
      }
   }

   public void setCurrentServer(String server) {
      if (this.online()) {
         this.backend.request("presence.server", "server", server);
      }
   }

   public List<Model.Profile> contactList() {
      List<Model.Profile> list = new ArrayList<>();

      for (String c : this.contacts) {
         list.add(this.profile(c));
      }

      list.sort(Comparator.<Model.Profile, Boolean>comparing(p -> !p.online).thenComparing(p -> p.username.toLowerCase()));
      return list;
   }

   public void refreshContacts() {
      this.backend.request("contacts.list").thenAccept(v -> {
         this.contacts.clear();

         for (JsonElement e : Json.arr(v)) {
            this.contacts.add(this.profileFrom(e.getAsJsonObject()).uuid);
         }
      });
      this.backend.request("blocks.list").thenAccept(v -> {
         this.blocks.clear();

         for (JsonElement e : Json.arr(v)) {
            this.blocks.add(this.profileFrom(e.getAsJsonObject()).uuid);
         }
      });
   }

   public CompletableFuture<List<Model.Profile>> search(String q) {
      return this.backend.request("search", "q", q).thenApply(v -> {
         List<Model.Profile> out = new ArrayList<>();

         for (JsonElement e : Json.arr(v)) {
            out.add(this.profileFrom(e.getAsJsonObject()));
         }

         return out;
      });
   }

   public CompletableFuture<?> addContact(String uuid) {
      this.contacts.add(uuid);
      return this.backend.request("contacts.add", "uuid", uuid).thenAccept(v -> this.profileFrom(v.getAsJsonObject())).exceptionally(e -> {
         this.contacts.remove(uuid);
         return null;
      });
   }

   public CompletableFuture<?> removeContact(String uuid) {
      this.contacts.remove(uuid);
      return this.backend.request("contacts.remove", "uuid", uuid);
   }

   public CompletableFuture<?> block(String uuid) {
      this.blocks.add(uuid);
      if (uuid.equals(this.calls.peerUuid())) {
         this.calls.hangup();
      }

      return this.backend.request("block", "uuid", uuid);
   }

   public CompletableFuture<?> unblock(String uuid) {
      this.blocks.remove(uuid);
      return this.backend.request("unblock", "uuid", uuid);
   }

   public String privacy(String key, String def) {
      return Json.str(this.privacy, key, def);
   }

   public boolean privacyBool(String key, boolean def) {
      return Json.bool(this.privacy, key, def);
   }

   public void setPrivacy(String key, Object value) {
      Json.put(this.privacy, key, value);
      this.backend.request("settings.set", Json.obj("settings", Json.obj(key, value))).thenAccept(v -> {
         if (v != null && v.isJsonObject()) {
            this.privacy = v.getAsJsonObject();
         }
      });
   }

   public Model.Conversation conversation(String partner) {
      return this.conversations.computeIfAbsent(partner, Model.Conversation::new);
   }

   public List<Model.Conversation> conversationList() {
      List<Model.Conversation> list = new ArrayList<>();

      for (Model.Conversation c : this.conversations.values()) {
         if (c.lastMessage() != null && !this.blocks.contains(c.partner)) {
            list.add(c);
         }
      }

      list.sort(Comparator.comparingLong(Model.Conversation::lastActivity).reversed());
      return list;
   }

   public int totalUnread() {
      int n = 0;

      for (Model.Conversation c : this.conversations.values()) {
         if (!this.blocks.contains(c.partner)) {
            n += c.unread;
         }
      }

      return n;
   }

   private void onNewMessage(Model.ChatMessage m, boolean offline) {
      boolean incoming = this.me != null && m.to.equals(this.me.uuid);
      String partner = incoming ? m.from : m.to;
      Model.Conversation c = this.conversation(partner);
      boolean isNew = this.mergeMessage(c, m);
      if (incoming) {
         this.ackQueue.add(m.id);
         if (this.ackQueue.size() == 1) {
            this.flushAcksSoon();
         }

         if (isNew) {
            c.typingUntil = 0L;
            if (partner.equals(this.viewingConversation)) {
               this.markRead(partner);
            } else {
               c.unread++;
               if (!offline || c.unread <= 3) {
                  String preview = this.config.notificationPreviews ? m.body.replace('\n', ' ') : "New message";
                  this.notifier.post(Notifier.Kind.MESSAGE, this.profile(partner).username, preview, partner);
               }
            }
         }
      }
   }

   /** A message was edited or deleted. */
   private void onUpdatedMessage(Model.ChatMessage m) {
      Model.ChatMessage known = this.byId.get(m.id);
      if (known != null) {
         known.apply(toJson(m));
      }

      Model.Conversation c = this.conversations.get(this.me != null && m.to.equals(this.me.uuid) ? m.from : m.to);
      if (c != null && c.last != null && c.last != known && m.id.equals(c.last.id)) {
         c.last.apply(toJson(m));
      }
   }

   public CompletableFuture<?> editMessage(Model.ChatMessage m, String body) {
      return this.backend.request("msg.edit", "to", m.to, "id", m.rid, "body", body)
         .thenAccept(v -> this.onUpdatedMessage(Model.ChatMessage.from(v.getAsJsonObject())));
   }

   public CompletableFuture<?> deleteMessage(Model.ChatMessage m) {
      return this.backend.request("msg.delete", "to", m.to, "id", m.rid)
         .thenAccept(v -> this.onUpdatedMessage(Model.ChatMessage.from(v.getAsJsonObject())));
   }

   /** The bytes of a photo or voice message in the chat with {@code partner}. */
   public CompletableFuture<byte[]> media(String partner, JsonObject attach) {
      return this.media.computeIfAbsent(Json.str(attach, "media", ""), id -> this.backend.request("media.get", "with", partner, "media", id)
         .thenApply(v -> {
            try {
               return MediaCrypto.open(Json.str(v.getAsJsonObject(), "data"), Json.str(attach, "key"), Json.str(attach, "iv"));
            } catch (Exception error) {
               throw new BackendClient.RequestException("media", "This could not be opened.");
            }
         }));
   }

   public CompletableFuture<?> report(String partner, String reason) {
      return this.backend.request("report", "with", partner, "reason", reason);
   }

   /** Tells friends this player has their phone out ("hold"), is being rung ("ring") or neither. */
   public void sendPhoneState(String state, String hand) {
      if (this.online()) {
         this.backend.request("phone.state", "state", state, "hand", hand);
      }
   }

   /** "left", "right" or "" (their main hand) for another player's phone. */
   public String friendHand(String uuid) {
      Held held = this.friendPhones.get(uuid);
      return held == null ? "" : held.hand();
   }

   /** "hold", "ring" or "" for another player. */
   public String friendPhone(String uuid) {
      Held held = this.friendPhones.get(uuid);
      // Their game says so again every half minute; silence means it has gone.
      return held == null || System.currentTimeMillis() - held.at() > 75_000L ? "" : held.state();
   }

   private void flushAcksSoon() {
      this.later(80L, () -> {
         if (!this.ackQueue.isEmpty()) {
            JsonArray ids = new JsonArray();

            for (String id : this.ackQueue) {
               ids.add(id);
            }

            this.ackQueue.clear();
            this.backend.request("msg.ack", Json.obj("ids", ids));
         }
      });
   }

   public void later(long ms, Runnable r) {
      CompletableFuture.delayedExecutor(ms, TimeUnit.MILLISECONDS, this.clientThread).execute(r);
   }

   private boolean mergeMessage(Model.Conversation c, Model.ChatMessage m) {
      Model.ChatMessage existing = m.id != null ? this.byId.get(m.id) : null;
      if (existing == null && m.clientId != null) {
         for (Model.ChatMessage x : c.messages) {
            if (m.clientId.equals(x.clientId)) {
               existing = x;
            }
         }
      }

      if (existing != null) {
         long d = existing.deliveredAt;
         long r = existing.readAt;
         existing.apply(toJson(m));
         existing.deliveredAt = Math.max(existing.deliveredAt, d);
         existing.readAt = Math.max(existing.readAt, r);
         if (existing.id != null) {
            this.byId.put(existing.id, existing);
         }

         return false;
      } else {
         if (m.id != null) {
            this.byId.put(m.id, m);
         }

         if (!c.historyLoaded) {
            if (c.last == null || m.idNum() >= c.last.idNum()) {
               c.last = m;
            }

            return true;
         } else {
            int i = c.messages.size();

            while (i > 0 && c.messages.get(i - 1).idNum() > m.idNum()) {
               i--;
            }

            c.messages.add(i, m);
            c.last = c.messages.get(c.messages.size() - 1);
            return true;
         }
      }
   }

   private static JsonObject toJson(Model.ChatMessage m) {
      return Json.obj(
         "id",
         m.id,
         "clientId",
         m.clientId,
         "from",
         m.from,
         "to",
         m.to,
         "body",
         m.body,
         "rid",
         m.rid,
         "replyTo",
         m.replyTo,
         "editedAt",
         m.editedAt == 0L ? null : m.editedAt,
         "deleted",
         m.deleted,
         "attach",
         m.attach,
         "createdAt",
         m.createdAt,
         "deliveredAt",
         m.deliveredAt == 0L ? null : m.deliveredAt,
         "readAt",
         m.readAt == 0L ? null : m.readAt
      );
   }

   public void loadHistory(String partner) {
      Model.Conversation c = this.conversation(partner);
      if (!c.historyLoaded && this.online()) {
         this.backend.request("msg.history", "with", partner, "limit", 60).thenAccept(v -> {
            List<Model.ChatMessage> local = new ArrayList<>();

            for (Model.ChatMessage m : c.messages) {
               if (m.id == null) {
                  local.add(m);
               }
            }

            c.messages.clear();
            JsonArray arr = Json.arr(v);

            for (JsonElement e : arr) {
               Model.ChatMessage mx = Model.ChatMessage.from(e.getAsJsonObject());
               Model.ChatMessage known = this.byId.get(mx.id);
               if (known != null) {
                  known.apply(e.getAsJsonObject());
                  mx = known;
               }

               this.byId.put(mx.id, mx);
               c.messages.add(mx);
            }

            c.messages.addAll(local);
            c.reachedStart = arr.size() < 60;
            c.historyLoaded = true;
            if (partner.equals(this.viewingConversation)) {
               this.markRead(partner);
            }
         });
      }
   }

   public void loadOlder(String partner) {
      Model.Conversation c = this.conversation(partner);
      if (c.historyLoaded && !c.reachedStart && !c.loadingOlder && !c.messages.isEmpty() && this.online()) {
         String oldest = c.messages.get(0).id;
         if (oldest != null) {
            c.loadingOlder = true;
            this.backend.request("msg.history", "with", partner, "before", oldest, "limit", 60).whenComplete((v, e) -> {
               c.loadingOlder = false;
               if (e == null) {
                  JsonArray arr = Json.arr(v);
                  List<Model.ChatMessage> older = new ArrayList<>();

                  for (JsonElement el : arr) {
                     Model.ChatMessage m = Model.ChatMessage.from(el.getAsJsonObject());
                     if (!this.byId.containsKey(m.id)) {
                        this.byId.put(m.id, m);
                        older.add(m);
                     }
                  }

                  c.messages.addAll(0, older);
                  c.reachedStart = arr.size() < 60;
               }
            });
         }
      }
   }

   public void markRead(String partner) {
      Model.Conversation c = this.conversation(partner);
      String upTo = null;

      for (Model.ChatMessage m : c.messages) {
         if (m.id != null && m.from.equals(partner) && m.readAt == 0L) {
            upTo = m.id;
         }
      }

      if (upTo != null || c.unread != 0) {
         if (upTo == null && c.last != null && c.last.from.equals(partner)) {
            upTo = c.last.id;
         }

         c.unread = 0;
         if (upTo != null && this.online()) {
            for (Model.ChatMessage mx : c.messages) {
               if (mx.from.equals(partner) && mx.readAt == 0L) {
                  mx.readAt = System.currentTimeMillis();
               }
            }

            this.backend.request("msg.read", "with", partner, "upTo", upTo);
         }
      }
   }

   public Model.ChatMessage sendMessage(String partner, String body, String replyTo) {
      return this.send(partner, body, replyTo, null, null);
   }

   /** A photo or voice message ({@code upload} holds its bytes), or a location (no bytes). */
   public Model.ChatMessage sendAttachment(String partner, String body, JsonObject attach, byte[] upload) {
      return this.send(partner, body, null, attach, upload);
   }

   private Model.ChatMessage send(String partner, String body, String replyTo, JsonObject attach, byte[] upload) {
      Model.ChatMessage m = new Model.ChatMessage();
      m.clientId = Long.toHexString(this.nextClientId++) + "-" + UUID.randomUUID().toString().substring(0, 8);
      m.from = this.me != null ? this.me.uuid : "";
      m.to = partner;
      m.body = body;
      m.replyTo = replyTo;
      m.attach = attach;
      m.upload = upload;
      m.createdAt = System.currentTimeMillis();
      m.pending = true;
      Model.Conversation c = this.conversation(partner);
      c.messages.add(m);
      c.last = m;
      this.resend(m);
      return m;
   }

   private void resend(Model.ChatMessage m) {
      if (!this.online()) {
         m.pending = false;
         m.failed = true;
         m.error = "Waiting for connection…";
      } else {
         m.pending = true;
         m.failed = false;
         m.rejected = false;
         this.uploaded(m).thenCompose(done -> this.backend.request("msg.send", "to", m.to, "body", m.body, "clientId", m.clientId,
            "replyTo", m.replyTo, "attach", m.attach, "media", m.attach == null ? null : Json.str(m.attach, "media"))).whenComplete((v, thrown) -> {
            Throwable e = thrown instanceof java.util.concurrent.CompletionException && thrown.getCause() != null ? thrown.getCause() : thrown;
            if (e == null) {
               long d = m.deliveredAt;
               long r = m.readAt;
               m.apply(v.getAsJsonObject());
               m.deliveredAt = Math.max(m.deliveredAt, d);
               m.readAt = Math.max(m.readAt, r);
               this.byId.put(m.id, m);
            } else {
               m.pending = false;
               m.failed = true;
               m.error = e.getMessage();
               if (e instanceof BackendClient.RequestException re && !re.code.equals("offline") && !re.code.equals("timeout")) {
                  m.clientId = m.clientId + "x";
                  // The server said no: only the player's own retry sends it again.
                  m.rejected = true;
               }
            }
         });
      }
   }

   /** Encrypts and uploads the message's photo or recording first, if it still has one to send. */
   private CompletableFuture<?> uploaded(Model.ChatMessage m) {
      byte[] bytes = m.upload;
      if (bytes == null) {
         return CompletableFuture.completedFuture(null);
      }

      MediaCrypto.Sealed sealed = MediaCrypto.seal(bytes);
      return this.backend.request("media.put", "to", m.to, "data", sealed.data()).thenAccept(v -> {
         String id = Json.str(v.getAsJsonObject(), "media");
         m.attach.addProperty("media", id);
         m.attach.addProperty("key", sealed.key());
         m.attach.addProperty("iv", sealed.iv());
         m.upload = null;
         this.media.put(id, CompletableFuture.completedFuture(bytes));
      });
   }

   public void retry(Model.ChatMessage m) {
      this.resend(m);
   }

   public void deleteFailed(String partner, Model.ChatMessage m) {
      if (m.id == null) {
         this.conversation(partner).messages.remove(m);
      }
   }

   public void setTyping(String partner, boolean on) {
      if (this.online()) {
         long now = System.currentTimeMillis();
         Long last = this.typingSent.get(partner);
         if ((!on || last == null || last <= 0L || now - last >= 3000L) && (on || last != null && last != 0L)) {
            this.typingSent.put(partner, on ? now : 0L);
            this.backend.request("typing", "to", partner, "on", on);
         }
      }
   }

   public void loadCallHistory() {
      if (this.online()) {
         this.backend.request("calls.history").thenAccept(v -> {
            this.callHistory.clear();

            for (JsonElement e : Json.arr(v)) {
               this.callHistory.add(this.callRecord(e.getAsJsonObject()));
            }

            for (Model.CallRecord r : this.callHistory) {
               this.profile(r.peer);
            }

            this.callHistoryLoaded = true;
         });
      }
   }

   public void markCallsSeen() {
      if (this.missedCalls != 0) {
         this.missedCalls = 0;
         if (this.online()) {
            this.backend.request("calls.seen");
         }
      }
   }

   public void addCallRecord(Model.CallRecord r) {
      this.callHistory.removeIf(x -> x.id.equals(r.id));
      this.callHistory.add(0, r);
   }

   private record Held(String state, String hand, long at) {
   }
}

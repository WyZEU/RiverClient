package dev.globalphone.core;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class Model {
   private Model() {
   }

   public static final class CallRecord {
      public String id;
      public boolean outgoing;
      public String peer;
      public boolean video;
      public String status;
      public String reason;
      public long createdAt;
      public long durationMs;

      public static Model.CallRecord from(JsonObject o) {
         Model.CallRecord c = new Model.CallRecord();
         c.id = Json.str(o, "id");
         c.outgoing = "outgoing".equals(Json.str(o, "direction"));
         c.peer = Json.str(o, "peer");
         c.video = Json.bool(o, "video", false);
         c.status = Json.str(o, "status", "ended");
         c.reason = Json.str(o, "reason");
         c.createdAt = Json.num(o, "createdAt", 0L);
         c.durationMs = Json.num(o, "durationMs", 0L);
         return c;
      }

      public boolean missed() {
         return !this.outgoing && "missed".equals(this.status);
      }

      public String label() {
         if (this.missed()) {
            return "Missed";
         } else if ("declined".equals(this.status)) {
            return this.outgoing ? "Declined" : "Declined by you";
         } else if ("missed".equals(this.status)) {
            String var1 = this.reason == null ? "" : this.reason;

            return switch (var1) {
               case "busy" -> "Busy";
               case "offline" -> "Unavailable";
               case "cancelled" -> "Cancelled";
               default -> "No answer";
            };
         } else if (this.durationMs > 0L) {
            return (this.outgoing ? "Outgoing · " : "Incoming · ") + TimeFmt.duration(this.durationMs);
         } else {
            return this.outgoing ? "Outgoing" : "Incoming";
         }
      }
   }

   public static final class ChatMessage {
      public String id;
      public String clientId;
      public String from;
      public String to;
      public String body;
      /** River's own id, which is what editing, deleting and replying name a message by. */
      public String rid;
      /** The {@link #rid} of the message this one answers. */
      public String replyTo;
      public long editedAt;
      public boolean deleted;
      /** A photo, voice message or location; null for plain text. */
      public JsonObject attach;
      /** A photo or voice message still to be uploaded. */
      public byte[] upload;
      public long createdAt;
      public long deliveredAt;
      public long readAt;
      public boolean pending;
      public boolean failed;
      public boolean rejected;
      public String error;

      public static Model.ChatMessage from(JsonObject o) {
         Model.ChatMessage m = new Model.ChatMessage();
         m.apply(o);
         return m;
      }

      public void apply(JsonObject o) {
         this.id = Json.str(o, "id");
         this.clientId = Json.str(o, "clientId", this.clientId);
         this.from = Json.str(o, "from");
         this.to = Json.str(o, "to");
         this.body = Json.str(o, "body", "");
         this.rid = Json.str(o, "rid", this.rid);
         this.replyTo = Json.str(o, "replyTo");
         this.editedAt = Json.num(o, "editedAt", 0L);
         this.deleted = Json.bool(o, "deleted", false);
         this.attach = Json.child(o, "attach");
         this.createdAt = Json.num(o, "createdAt", System.currentTimeMillis());
         this.deliveredAt = Math.max(this.deliveredAt, Json.num(o, "deliveredAt", 0L));
         this.readAt = Math.max(this.readAt, Json.num(o, "readAt", 0L));
         this.pending = false;
         this.failed = false;
         this.error = null;
      }

      public long idNum() {
         try {
            return this.id == null ? Long.MAX_VALUE : Long.parseLong(this.id);
         } catch (NumberFormatException var2) {
            return Long.MAX_VALUE;
         }
      }

      public String status() {
         if (this.failed) {
            return "Not delivered";
         } else if (this.pending) {
            return "Sending…";
         } else if (this.readAt > 0L) {
            return "Read " + TimeFmt.clock(this.readAt);
         } else {
            return this.deliveredAt > 0L ? "Delivered" : "Sent";
         }
      }
   }

   public static final class Conversation {
      public final String partner;
      public final List<Model.ChatMessage> messages = new ArrayList<>();
      public int unread;
      public boolean historyLoaded;
      public boolean reachedStart;
      public boolean loadingOlder;
      public long typingUntil;
      public Model.ChatMessage last;

      public Conversation(String partner) {
         this.partner = partner;
      }

      public Model.ChatMessage lastMessage() {
         Model.ChatMessage tail = this.messages.isEmpty() ? null : this.messages.get(this.messages.size() - 1);
         if (tail == null) {
            return this.last;
         } else if (this.last == null) {
            return tail;
         } else {
            return this.last.createdAt > tail.createdAt ? this.last : tail;
         }
      }

      public long lastActivity() {
         Model.ChatMessage m = this.lastMessage();
         return m == null ? 0L : m.createdAt;
      }

      public Model.ChatMessage findRid(String rid) {
         if (rid != null) {
            for (Model.ChatMessage m : this.messages) {
               if (rid.equals(m.rid)) {
                  return m;
               }
            }
         }

         return null;
      }

      public Model.ChatMessage find(String id) {
         if (id == null) {
            return null;
         } else {
            for (Model.ChatMessage m : this.messages) {
               if (id.equals(m.id)) {
                  return m;
               }
            }

            return null;
         }
      }
   }

   public static final class Profile {
      public String uuid;
      public String username;
      public String phoneId;
      public boolean online;
      public boolean busy;
      public String server;
      public long lastSeen;

      public static Model.Profile from(JsonObject o) {
         Model.Profile p = new Model.Profile();
         p.update(o);
         return p;
      }

      public void update(JsonObject o) {
         this.uuid = Json.str(o, "uuid", this.uuid);
         this.username = Json.str(o, "username", this.username);
         this.phoneId = Json.str(o, "phoneId", this.phoneId);
         this.online = Json.bool(o, "online", false);
         this.busy = Json.bool(o, "busy", false);
         this.server = Json.str(o, "server");
         this.lastSeen = Json.num(o, "lastSeen", 0L);
      }

      public UUID javaUuid() {
         return UUID.fromString(this.uuid);
      }

      public String statusLine() {
         if (this.busy) {
            return "On a call";
         } else if (this.online) {
            return this.server != null ? "Online · " + this.server : "Online";
         } else {
            return this.lastSeen > 0L ? "Last seen " + TimeFmt.relative(this.lastSeen) : "Offline";
         }
      }
   }
}

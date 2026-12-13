package dev.globalphone.client.ui;

import com.google.gson.JsonObject;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Photos;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Json;
import dev.globalphone.core.Model;
import dev.globalphone.core.TimeFmt;
import dev.globalphone.core.audio.VoiceNote;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.util.FormattedCharSequence;

@Environment(EnvType.CLIENT)
final class ConversationView extends View {
   private static final float TEXT = 0.8F;
   private static final float LH = 8.700001F;
   private static final float MAX_BUBBLE = 0.72F;
   private static final String[] EMOJI = new String[]{
      "\ud83d\ude00",
      "\ud83d\ude02",
      "\ud83d\ude0a",
      "\ud83d\ude0d",
      "\ud83d\ude0e",
      "\ud83d\ude22",
      "\ud83d\ude21",
      "\ud83d\ude2e",
      "\ud83d\udc4d",
      "\ud83d\udc4e",
      "\ud83d\udc4b",
      "\ud83d\ude4f",
      "\ud83d\udc4f",
      "\ud83d\udcaa",
      "\ud83c\udf89",
      "\ud83d\udd25",
      "❤",
      "\ud83d\udc94",
      "⭐",
      "✨",
      "✔",
      "❌",
      "❓",
      "\ud83d\udca1",
      "⚔",
      "\ud83d\udee1",
      "\ud83c\udff9",
      "⛏",
      "\ud83d\udc8e",
      "\ud83e\uddf1",
      "\ud83c\udf32",
      "\ud83c\udfe0",
      "☀",
      "☁",
      "☂",
      "❄",
      "⚡",
      "\ud83c\udf19",
      "\ud83d\udc37",
      "\ud83d\udc14",
      "\ud83d\udc2e",
      "\ud83d\udc11",
      "\ud83d\udc3a",
      "\ud83d\udc1f",
      "\ud83c\udf4e",
      "\ud83c\udf5e",
      "\ud83c\udf82",
      "☕"
   };
   private List<ConversationView.Item> laid;
   private long laidSum;
   private final String partner;
   private final TextInput input = new TextInput("iMessage");
   private Model.ChatMessage replyTo;
   private boolean emojiOpen;
   private boolean stickBottom = true;
   private long typingSentAt;
   private int lastCount = -1;
   /** The message being rewritten in the composer. */
   private Model.ChatMessage editing;
   /* The menu a right-click or the plus button opens. */
   private List<Choice> menu;
   private float menuX;
   private float menuY;
   private VoiceNote.Recorder recorder;
   private VoiceNote.Player player;
   private Model.ChatMessage playing;
   private String notice = "";
   private long noticeUntil;

   ConversationView(PhoneOS os, String partner) {
      super(os);
      this.partner = partner;
      this.input.multiline = true;
      // River keeps this much of a message.
      this.input.maxLength = 512;
      this.input.focused = true;
      this.input.onSubmit = this::send;
      this.input.onChange = this::typed;
   }

   @Override
   public void onShow() {
      this.phone.viewingConversation = this.partner;
      this.phone.loadHistory(this.partner);
      this.phone.markRead(this.partner);
      this.phone.refreshWatches();
   }

   @Override
   public void onHide() {
      if (this.partner.equals(this.phone.viewingConversation)) {
         this.phone.viewingConversation = null;
      }

      if (this.typingSentAt > 0L) {
         this.phone.setTyping(this.partner, false);
      }

      this.typingSentAt = 0L;
      this.menu = null;
      if (this.recorder != null) {
         this.recorder.cancel();
         this.recorder = null;
      }

      this.stopPlaying();
   }

   @Override
   public void tick() {
      if (this.player != null && this.player.done()) {
         this.stopPlaying();
      }

      if (this.typingSentAt > 0L && System.currentTimeMillis() - this.typingSentAt > 4000L) {
         this.phone.setTyping(this.partner, false);
         this.typingSentAt = 0L;
      }
   }

   private void typed() {
      if (this.input.isEmpty()) {
         if (this.typingSentAt > 0L) {
            this.phone.setTyping(this.partner, false);
         }

         this.typingSentAt = 0L;
      } else {
         long now = System.currentTimeMillis();
         if (now - this.typingSentAt > 3000L) {
            this.phone.setTyping(this.partner, true);
            this.typingSentAt = now;
         }
      }
   }

   private void send() {
      String body = this.input.get().strip();
      if (this.editing != null) {
         this.saveEdit(body);
      } else if (!body.isEmpty() && !this.blocked()) {
         this.phone.sendMessage(this.partner, body, this.replyTo != null ? this.replyTo.rid : null);
         this.input.set("");
         this.replyTo = null;
         this.emojiOpen = false;
         this.stickBottom = true;
         if (this.typingSentAt > 0L) {
            this.phone.setTyping(this.partner, false);
         }

         this.typingSentAt = 0L;
      }
   }

   private void saveEdit(String body) {
      if (body.isEmpty()) {
         return;
      }

      Model.ChatMessage m = this.editing;
      this.stopEditing();
      if (!body.equals(m.body)) {
         this.whenFailed(this.phone.editMessage(m, body));
      }
   }

   private void stopEditing() {
      this.editing = null;
      this.input.set("");
   }

   private void askDelete(Model.ChatMessage m) {
      this.os.showSheet(new PhoneOS.Sheet(
         Textures.Glyph.CLOSE,
         "Delete this message?",
         "It disappears for both of you. If this chat is reported, River's team can still see it.",
         "Delete",
         "Cancel",
         () -> {
            if (this.editing == m) {
               this.stopEditing();
            }

            this.whenFailed(this.phone.deleteMessage(m));
         },
         null
      ));
   }

   private void whenFailed(java.util.concurrent.CompletableFuture<?> request) {
      request.whenComplete((v, e) -> {
         if (e != null) {
            Throwable cause = e instanceof java.util.concurrent.CompletionException && e.getCause() != null ? e.getCause() : e;
            this.say(cause.getMessage());
         }
      });
   }

   private void say(String what) {
      this.notice = what;
      this.noticeUntil = System.currentTimeMillis() + 4000L;
   }

   // ------------------------------------------------------------------ attachments

   private void record() {
      if (this.phone.calls.inCall()) {
         this.say("Not while you are on a call");
      } else {
         this.os.withMicrophone(() -> {
            this.stopPlaying();
            this.recorder = new VoiceNote.Recorder(this.phone.config.microphone);
         });
      }
   }

   private void sendRecording() {
      byte[] note = this.recorder.finish();
      this.recorder = null;
      if (note.length == 0) {
         this.say("Could not use the microphone");
         return;
      }

      long ms = VoiceNote.millis(note);
      if (ms < 500L) {
         this.say("Too short");
         return;
      }

      JsonObject attach = new JsonObject();
      attach.addProperty("kind", "voice");
      attach.addProperty("ms", ms);
      this.phone.sendAttachment(this.partner, "Voice message " + TimeFmt.duration(ms), attach, note);
      this.stickBottom = true;
   }

   private void askLocation() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.level == null) {
         this.say("Join a world or server first");
         return;
      }

      int x = mc.player.getBlockX();
      int y = mc.player.getBlockY();
      int z = mc.player.getBlockZ();
      String dim = mc.level.dimension().identifier().toString();
      String server = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "";
      this.os.showSheet(new PhoneOS.Sheet(
         Textures.Glyph.PIN,
         "Send your location?",
         this.phone.profile(this.partner).username + " will see " + x + " " + y + " " + z + " in " + dimensionName(dim)
            + (server.isEmpty() ? "." : " on " + server + "."),
         "Send",
         "Cancel",
         () -> {
            JsonObject attach = new JsonObject();
            attach.addProperty("kind", "loc");
            attach.addProperty("x", x);
            attach.addProperty("y", y);
            attach.addProperty("z", z);
            attach.addProperty("dim", dim);
            attach.addProperty("server", server);
            this.phone.sendAttachment(this.partner, "Location: " + x + " " + y + " " + z + " (" + dimensionName(dim) + ")", attach, null);
            this.stickBottom = true;
         },
         null
      ));
   }

   private static String dimensionName(String dim) {
      return switch (dim) {
         case "minecraft:overworld" -> "Overworld";
         case "minecraft:the_nether" -> "Nether";
         case "minecraft:the_end" -> "The End";
         default -> dim.substring(dim.indexOf(':') + 1);
      };
   }

   private void saveWaypoint(JsonObject at, boolean mine) {
      JsonObject spot = at.deepCopy();
      spot.addProperty("name", mine ? "My spot" : this.phone.profile(this.partner).username);
      this.phone.backend.request("waypoint.add", spot).whenComplete((v, e) -> this.say(e == null ? "Waypoint saved" : "Join a world or server first"));
   }

   private void play(Model.ChatMessage m) {
      boolean same = this.playing == m;
      this.stopPlaying();
      if (same) {
         return;
      }

      this.playing = m;
      (m.upload != null ? java.util.concurrent.CompletableFuture.completedFuture(m.upload) : this.phone.media(this.partner, m.attach))
         .whenComplete((note, e) -> {
            // Something else may have been picked while this one was downloading.
            if (this.playing != m || this.player != null) {
               return;
            }

            try {
               if (e != null) {
                  throw new IllegalStateException("not available");
               }

               this.player = new VoiceNote.Player(note, this.phone.config.speaker, this.phone.config.callVolume);
            } catch (Exception error) {
               this.playing = null;
               this.say("Could not play that");
            }
         });
   }

   private void stopPlaying() {
      if (this.player != null) {
         this.player.close();
      }

      this.player = null;
      this.playing = null;
   }

   private boolean blocked() {
      return this.phone.blocks.contains(this.partner);
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      Model.Profile p = this.phone.profile(this.partner);
      Model.Conversation c = this.phone.conversation(this.partner);
      g.rect(0.0F, 0.0F, w, h, t.bg);
      float inW = w - 58.0F;
      int lines = this.input.lineCount(g, inW - 14.0F, 0.8F, 5);
      float composerH = Math.max(24.0F, lines * 9.200001F + 12.0F);
      float emojiH = this.emojiOpen ? 86.0F : 0.0F;
      float replyH = this.replyTo != null || this.editing != null ? 24.0F : 0.0F;
      float bottom = h - 12.0F - emojiH;
      float composerY = bottom - composerH - 6.0F;
      float listBottom = composerY - 4.0F - replyH;
      float top = 70.0F;
      List<ConversationView.Item> items = this.laidOut(g, c, w);
      float total = 8.0F;

      for (ConversationView.Item it : items) {
         total += it.h;
      }

      if (c.loadingOlder || !c.reachedStart && c.historyLoaded) {
         total += 16.0F;
      }

      boolean typing = System.currentTimeMillis() < c.typingUntil;
      if (typing) {
         total += 24.0F;
      }

      this.viewportHeight = listBottom - top;
      float oldMax = Math.max(0.0F, this.contentHeight - this.viewportHeight);
      boolean wasBottom = this.scrollY >= oldMax - 2.0F;
      float prevContent = this.contentHeight;
      this.contentHeight = total;
      float max = Math.max(0.0F, this.contentHeight - this.viewportHeight);
      if (this.lastCount >= 0 && !this.stickBottom && (!wasBottom || items.size() == this.lastCount)) {
         if (items.size() != this.lastCount && prevContent > 0.0F && this.scrollY < 40.0F) {
            this.scrollY = this.scrollY + (this.contentHeight - prevContent);
         }
      } else {
         this.scrollY = max;
         this.stickBottom = false;
      }

      this.lastCount = items.size();
      this.clampScroll();
      if (this.scrollY < 30.0F && c.historyLoaded && !c.reachedStart) {
         this.phone.loadOlder(this.partner);
      }

      g.pushClip(0.0F, top, w, this.viewportHeight);
      float y = top + 8.0F - this.scrollY + (this.contentHeight < this.viewportHeight ? this.viewportHeight - this.contentHeight : 0.0F);
      if (c.loadingOlder || !c.reachedStart && c.historyLoaded) {
         W.spinner(g, w / 2.0F, y + 6.0F, 4.0F, t.text2);
         y += 16.0F;
      }

      if (!c.historyLoaded && this.phone.online()) {
         W.spinner(g, w / 2.0F, top + 40.0F, 6.0F, t.text2);
      }

      for (ConversationView.Item it : items) {
         if (y + it.h > top - 20.0F && y < listBottom + 20.0F) {
            this.drawItem(g, it, y, w, p);
         }

         y += it.h;
      }

      if (typing) {
         this.drawTyping(g, 12.0F, y + 4.0F);
      }

      g.popClip();
      if (items.isEmpty() && c.historyLoaded) {
         g.avatar(this.partner, w / 2.0F - 22.0F, top + 30.0F, 44.0F, t.bg);
         g.boldCentered(p.username, w / 2.0F, top + 80.0F, t.text, 0.9F);
         g.textCentered(p.statusLine(), w / 2.0F, top + 93.0F, t.text2, 0.7F);
         g.textCentered("Say hi! Messages reach " + p.username, w / 2.0F, top + 112.0F, t.text2, 0.7F);
         g.textCentered("on any server, even when offline.", w / 2.0F, top + 122.0F, t.text2, 0.7F);
      }

      if (replyH > 0.0F) {
         float ry = composerY - replyH - 2.0F;
         g.rect(0.0F, ry, w, replyH + 2.0F, t.bg);
         g.rect(12.0F, ry + 4.0F, 2.0F, replyH - 6.0F, -16087809);
         Model.ChatMessage about = this.editing != null ? this.editing : this.replyTo;
         String title = this.editing != null ? "Editing message" : "Replying to " + (this.mine(about) ? "You" : p.username);
         g.bold(title, 18.0F, ry + 4.0F, -16087809, 0.65F);
         g.text(g.ellipsize(oneLine(about.body), w - 24.0F - 30.0F, 0.7F), 18.0F, ry + 13.0F, t.text2, 0.7F);
         W.iconButton(g, Textures.Glyph.CLOSE, w - 12.0F - 10.0F, ry + 7.0F, 9.0F, t.text2, () -> {
            if (this.editing != null) {
               this.stopEditing();
            } else {
               this.replyTo = null;
            }
         });
      }

      g.rect(0.0F, composerY - 4.0F, w, h - composerY + 4.0F, t.bg);
      if (this.blocked()) {
         g.textCentered("You blocked this person.", w / 2.0F, composerY + 2.0F, t.text2, 0.75F);
         W.pill(g, "Unblock", w / 2.0F - 34.0F, composerY + 13.0F, 68.0F, 18.0F, t.card, -16087809, () -> this.phone.unblock(this.partner));
      } else if (this.recorder != null) {
         this.drawRecording(g, w, composerY, composerH);
      } else {
         float by = composerY + composerH - 19.0F;
         W.iconButton(g, Textures.Glyph.PLUS, 10.0F, by, 14.0F, t.text2, () -> this.openMenu(10.0F, composerY - 4.0F, List.of(
            new Choice("Photo", () -> this.os.push(new CameraView(this.os, this.partner))),
            new Choice("Voice message", this::record),
            new Choice("Location", this::askLocation)
         )));
         W.iconButton(g, Textures.Glyph.SMILE, 28.0F, by, 14.0F, this.emojiOpen ? -16087809 : t.text2, () -> this.emojiOpen = !this.emojiOpen);
         float fx = 46.0F;
         float fw = w - fx - 12.0F;
         g.round(fx, composerY, fw, composerH, Math.min(12.0F, composerH / 2.0F), t.dark ? -14935010 : -1);
         this.input.render(g, fx + 8.0F, composerY + 7.0F, fw - 30.0F, 0.8F, t.text, t.text3, 5);
         g.hit(fx, composerY, fw, composerH, () -> this.input.focused = true);
         boolean canSend = !this.input.get().isBlank();
         float sx = fx + fw - 21.0F;
         float sy = composerY + composerH - 21.0F;
         g.circle(sx + 9.0F, sy + 9.0F, 9.0F, canSend ? -16087809 : Theme.alpha(t.text3, 0.5F));
         g.glyph(this.editing != null ? Textures.Glyph.CHECK : Textures.Glyph.SEND, sx + 3.5F, sy + 3.5F, 11.0F, -1);
         if (canSend) {
            g.hit(sx, sy, 18.0F, 18.0F, this::send);
         }

         if (this.input.get().length() > 450) {
            g.textRight(this.input.get().length() + "/512", w - 12.0F, composerY - 10.0F, -24822, 0.6F);
         }
      }

      if (this.emojiOpen) {
         this.drawEmoji(g, w, h - 10.0F - emojiH, emojiH);
      }

      this.drawHeader(g, w, p);
      if (System.currentTimeMillis() < this.noticeUntil && this.notice != null) {
         String text = g.ellipsize(this.notice, w - 30.0F, 0.65F);
         float tw = g.width(text, 0.65F) + 14.0F;
         g.round((w - tw) / 2.0F, top + 4.0F, tw, 15.0F, 7.5F, -870769624);
         g.textCentered(text, w / 2.0F, top + 8.5F, -1, 0.65F);
      }

      if (this.menu != null) {
         this.drawMenu(g, w);
      }
   }

   private void drawRecording(Gfx g, float w, float y, float h) {
      Theme t = g.t;
      float cy = y + h / 2.0F;
      if (this.recorder.failed()) {
         this.recorder = null;
         this.say("Could not use the microphone");
         return;
      }

      W.pill(g, "Cancel", 8.0F, cy - 10.0F, 44.0F, 20.0F, t.card, t.text, () -> {
         this.recorder.cancel();
         this.recorder = null;
      });
      boolean full = this.recorder.millis() >= VoiceNote.MAX_MS;
      g.circle(64.0F, cy, 3.5F, full || System.currentTimeMillis() / 500L % 2L == 0L ? -47814 : Theme.alpha(-47814, 0.3F));
      g.text(TimeFmt.duration(this.recorder.millis()), 72.0F, cy - 3.0F, t.text, 0.75F);
      float bar = (w - 56.0F - 98.0F) * Math.min(1.0F, this.recorder.level() * 2.0F);
      g.round(96.0F, cy - 2.0F, w - 56.0F - 98.0F, 4.0F, 2.0F, Theme.alpha(t.text3, 0.3F));
      g.round(96.0F, cy - 2.0F, Math.max(4.0F, bar), 4.0F, 2.0F, -16087809);
      W.pill(g, "Send", w - 50.0F, cy - 10.0F, 42.0F, 20.0F, -16087809, -1, this::sendRecording);
   }

   private void openMenu(float x, float bottom, List<Choice> choices) {
      this.menuX = x;
      this.menuY = bottom;
      this.menu = choices;
      this.emojiOpen = false;
   }

   private void drawMenu(Gfx g, float w) {
      Theme t = g.t;
      float mw = 92.0F;
      float mh = this.menu.size() * 19.0F;
      float x = Math.max(6.0F, Math.min(w - mw - 6.0F, this.menuX));
      float y = Math.max(72.0F, this.menuY - mh);
      // A click anywhere else puts it away.
      g.hit(0.0F, 0.0F, w, 410.0F, () -> this.menu = null, () -> this.menu = null);
      g.shadow(x, y, mw, mh, 7.0F, 1610612736);
      g.round(x, y, mw, mh, 8.0F, t.dark ? -13882322 : -1);

      for (int i = 0; i < this.menu.size(); i++) {
         Choice choice = this.menu.get(i);
         float ry = y + i * 19.0F;
         if (g.hover(x, ry, mw, 19.0F)) {
            g.rect(x, ry, mw, 19.0F, Theme.alpha(t.text, 0.08F));
         }

         if (i > 0) {
            g.rect(x + 8.0F, ry, mw - 8.0F, 0.5F, t.separator);
         }

         g.text(choice.label(), x + 9.0F, ry + 6.0F, choice.label().equals("Delete") ? -47814 : t.text, 0.75F);
         g.hit(x, ry, mw, 19.0F, () -> {
            this.menu = null;
            choice.run().run();
         });
      }
   }

   private void drawHeader(Gfx g, float w, Model.Profile p) {
      Theme t = g.t;
      float y = 24.0F;
      float hh = 46.0F;
      g.rect(0.0F, 0.0F, w, y + hh, t.dark ? -183430893 : -134744070);
      g.rect(0.0F, y + hh - 0.5F, w, 0.5F, t.separator);
      boolean hb = g.hover(0.0F, y, 36.0F, hh);
      int tot = this.phone.totalUnread() - this.phone.conversation(this.partner).unread;
      g.glyph(Textures.Glyph.BACK, 5.0F, y + 13.0F, 14.0F, hb ? Theme.alpha(-16087809, 0.6F) : -16087809);
      if (tot > 0) {
         W.badge(g, 24.0F, y + 20.0F, tot);
      }

      g.hit(0.0F, y, 36.0F, hh, this.os::back);
      g.avatar(this.partner, w / 2.0F - 13.0F, y + 2.0F, 26.0F, t.dark ? -15658733 : -526342);
      W.presenceDot(g, p, w / 2.0F + 10.0F, y + 24.0F, t.dark ? -15658733 : -526342);
      g.boldCentered(g.ellipsize(p.username, w - 110.0F, 0.72F), w / 2.0F, y + 30.0F, t.text, 0.72F);
      String status = System.currentTimeMillis() < this.phone.conversation(this.partner).typingUntil ? "typing…"
         : p.statusLine() + (this.phone.backend.encrypted(this.partner) ? " · Encrypted" : "");
      g.textCentered(g.ellipsize(status, w - 100.0F, 0.55F), w / 2.0F, y + 38.5F, t.text2, 0.55F);
      g.hit(w / 2.0F - 50.0F, y, 100.0F, hh, () -> this.os.push(new ContactView(this.os, this.partner)));
      if (!this.blocked()) {
         W.iconButton(g, Textures.Glyph.VIDEO, w - 24.0F, y + 15.0F, 14.0F, -16087809, () -> this.os.call(this.partner, true));
         W.iconButton(g, Textures.Glyph.PHONE, w - 46.0F, y + 15.0F, 13.0F, -16087809, () -> this.os.call(this.partner, false));
      }
   }

   /** The layout from last frame, unless something in the chat has changed since. */
   private List<ConversationView.Item> laidOut(Gfx g, Model.Conversation c, float w) {
      long sum = Float.floatToIntBits(w);
      for (Model.ChatMessage m : c.messages) {
         sum = sum * 31 + System.identityHashCode(m);
         sum = sum * 31 + System.identityHashCode(m.body) + 7L * System.identityHashCode(m.replyTo) + 13L * System.identityHashCode(m.attach);
         sum = sum * 31 + m.createdAt + 17L * m.editedAt + (m.deleted ? 1 : 0) + (m.failed ? 2 : 0) + (this.mine(m) ? 4 : 0);
      }

      if (this.laid == null || sum != this.laidSum || this.laid.size() != c.messages.size()) {
         this.laid = this.layout(g, c, w);
         this.laidSum = sum;
      }

      return this.laid;
   }

   private List<ConversationView.Item> layout(Gfx g, Model.Conversation c, float w) {
      List<ConversationView.Item> out = new ArrayList<>();
      float maxW = w * 0.72F;
      String prevDay = null;
      List<Model.ChatMessage> msgs = c.messages;
      Model.ChatMessage lastMine = null;

      for (Model.ChatMessage m : msgs) {
         if (this.mine(m)) {
            lastMine = m;
         }
      }

      for (int i = 0; i < msgs.size(); i++) {
         Model.ChatMessage mx = msgs.get(i);
         String day = TimeFmt.longDate(mx.createdAt);
         String dayLabel = day.equals(prevDay) ? null : day;
         prevDay = day;
         String kind = mx.deleted || mx.attach == null ? "" : Json.str(mx.attach, "kind", "");
         List<FormattedCharSequence> lines = kind.isEmpty() ? g.wrap(mx.deleted ? "Message deleted" : mx.body, maxW - 16.0F, 0.8F) : List.of();
         float bw = 24.0F;
         float bh = lines.size() * 8.700001F + 10.0F;

         for (FormattedCharSequence l : lines) {
            bw = Math.max(bw, g.width(l, 0.8F) + 16.0F);
         }

         switch (kind) {
            case "photo" -> {
               float pw = Math.max(1L, Json.num(mx.attach, "w", 16L));
               float ph = Math.max(1L, Json.num(mx.attach, "h", 9L));
               bw = maxW;
               bh = Math.max(50.0F, Math.min(maxW, maxW * ph / pw));
            }
            case "voice" -> {
               bw = 120.0F;
               bh = 24.0F;
            }
            case "loc" -> {
               bw = maxW;
               bh = 52.0F;
            }
            case "" -> {
            }
            default -> {
               // Something a newer version sends: the text says what it is.
               kind = "";
               lines = g.wrap(mx.body, maxW - 16.0F, 0.8F);
               bw = maxW;
               bh = lines.size() * 8.700001F + 10.0F;
            }
         }

         Model.ChatMessage next = i + 1 < msgs.size() ? msgs.get(i + 1) : null;
         boolean tail = next == null || this.mine(next) != this.mine(mx) || next.createdAt - mx.createdAt > 120000L;
         boolean status = mx == lastMine || mx.failed;
         float h = bh + (tail ? 6 : 2);
         if (dayLabel != null) {
            h += 20.0F;
         }

         if (mx.replyTo != null && !mx.deleted) {
            h += 22.0F;
         }

         if (mx.editedAt > 0L) {
            h += 8.0F;
         }

         if (status) {
            h += 11.0F;
         }

         out.add(new ConversationView.Item(mx, kind, lines, bw, bh, h, dayLabel, tail, status));
      }

      return out;
   }

   private void drawItem(Gfx g, ConversationView.Item it, float y, float w, Model.Profile p) {
      Theme t = g.t;
      Model.ChatMessage m = it.m;
      boolean me = this.mine(m);
      if (it.day != null) {
         g.textCentered(it.day + "  " + TimeFmt.clock(m.createdAt), w / 2.0F, y + 5.0F, t.text2, 0.6F);
         y += 20.0F;
      }

      float bx = me ? w - 10.0F - it.bw : 10.0F;
      if (m.replyTo != null && !m.deleted) {
         Model.ChatMessage orig = this.phone.conversation(this.partner).findRid(m.replyTo);
         String who = orig == null ? "" : (this.mine(orig) ? "You" : p.username) + ": ";
         String text = orig == null ? "Original message" : oneLine(orig.deleted ? "Message deleted" : orig.body);
         float qw = Math.min(w * 0.7F, g.width(who + text, 0.62F) + 14.0F);
         float qx = me ? w - 12.0F - qw : 12.0F;
         g.round(qx, y, qw, 18.0F, 9.0F, Theme.alpha(t.bubbleThem, 0.55F));
         g.text(g.ellipsize(who + text, qw - 12.0F, 0.62F), qx + 6.0F, y + 5.5F, t.text2, 0.62F);
         g.rect(me ? w - 16.0F : 16.0F, y + 18.0F, 1.0F, 4.0F, Theme.alpha(t.text3, 0.6F));
         y += 22.0F;
      }

      float bh = it.bh;
      int bg = me ? (m.failed ? Theme.alpha(-16087809, 0.5F) : (m.pending ? Theme.mix(-16087809, t.bg, 0.25F) : -16087809)) : t.bubbleThem;
      int fg = me ? -1 : t.bubbleThemText;
      if (m.deleted) {
         bg = Theme.alpha(t.bubbleThem, 0.5F);
         fg = t.text2;
      }

      boolean hov = g.hover(bx, y, it.bw, bh);
      if (hov) {
         bg = Theme.mix(bg, t.dark ? -1 : -16777216, 0.08F);
      }

      g.round(bx, y, it.bw, bh, Math.min(11.0F, bh / 2.0F), bg);
      if (it.tail && !m.deleted && !it.kind.equals("photo")) {
         float tx = me ? bx + it.bw - 5.0F : bx - 1.0F;
         g.round(tx, y + bh - 8.0F, 6.0F, 8.0F, 3.0F, bg);
      }

      float ly = y + 5.5F;

      for (FormattedCharSequence l : it.lines) {
         g.text(l, bx + 8.0F, ly, fg, 0.8F);
         ly += 8.700001F;
      }

      // The list of choices is only made when it is asked for.
      Runnable menuHere = m.rid == null || m.deleted ? null : () -> this.openMenu(g.lmx(), g.lmy(), this.choices(m, me));
      Runnable primary = m.failed ? () -> this.phone.retry(m) : null;
      Runnable secondary = m.failed ? () -> this.phone.deleteFailed(this.partner, m) : menuHere;
      g.hit(bx, y, it.bw, bh, primary == null ? () -> {} : primary, secondary);
      switch (it.kind) {
         case "photo" -> this.drawPhoto(g, m, bx, y, it.bw, bh, primary, secondary);
         case "voice" -> this.drawVoice(g, m, bx, y, it.bw, fg, primary, secondary);
         case "loc" -> this.drawLocation(g, m, me, bx, y, it.bw, fg, secondary);
         default -> {
         }
      }

      if (hov && menuHere != null && !m.failed) {
         String hint = TimeFmt.clock(m.createdAt);
         float hx = me ? bx - 4.0F - g.width(hint, 0.55F) : bx + it.bw + 4.0F;
         if (hx > 2.0F && hx + g.width(hint, 0.55F) < w - 2.0F) {
            g.text(hint, hx, y + bh / 2.0F - 2.5F, t.text3, 0.55F);
         }
      }

      y += bh;
      if (m.editedAt > 0L) {
         if (me) {
            g.textRight("Edited", w - 12.0F, y + 2.0F, t.text2, 0.55F);
         } else {
            g.text("Edited", 12.0F, y + 2.0F, t.text2, 0.55F);
         }

         y += 8.0F;
      }

      y += it.tail ? 6 : 2;
      if (it.showStatus) {
         if (m.failed) {
            String s = "Not delivered" + (m.error != null ? " (" + m.error + ")" : "") + " · tap to retry, right-click to remove";
            g.textRight(g.ellipsize(s, w - 20.0F, 0.58F), w - 10.0F, y - 3.0F, -47814, 0.58F);
         } else if (me) {
            String s = m.status();
            if (m.readAt > 0L && !this.phone.privacyBool("readReceipts", true)) {
               s = "Delivered";
            }

            g.textRight(s, w - 12.0F, y - 3.0F, t.text2, 0.58F);
         }
      }
   }

   /** What a right-click on a message offers. */
   private List<Choice> choices(Model.ChatMessage m, boolean me) {
      List<Choice> out = new ArrayList<>();
      if (m.rid == null || m.deleted) {
         return out;
      }

      out.add(new Choice("Reply", () -> {
         if (this.editing != null) {
            this.stopEditing();
         }

         this.replyTo = m;
         this.input.focused = true;
      }));
      if (me) {
         if (m.attach == null) {
            out.add(new Choice("Edit", () -> {
               this.replyTo = null;
               this.editing = m;
               this.input.set(m.body);
               this.input.focused = true;
            }));
         }

         out.add(new Choice("Delete", () -> this.askDelete(m)));
      }

      return out;
   }

   private void drawPhoto(Gfx g, Model.ChatMessage m, float x, float y, float w, float h, Runnable primary, Runnable secondary) {
      Photos.Photo photo = null;
      String problem = null;
      if (m.upload != null) {
         photo = Photos.of("upload:" + m.clientId, m.upload);
      } else {
         java.util.concurrent.CompletableFuture<byte[]> bytes = this.phone.media(this.partner, m.attach);
         if (bytes.isCompletedExceptionally()) {
            problem = "Photo not available";
         } else if (bytes.isDone()) {
            photo = Photos.of(Json.str(m.attach, "media", ""), bytes.join());
         }
      }

      if (photo != null && photo.id() != null) {
         photo.draw(g, x + 2.0F, y + 2.0F, w - 4.0F, h - 4.0F);
         Photos.Photo shown = photo;
         g.hit(x, y, w, h, primary != null ? primary : () -> this.os.push(new PhotoView(this.os, shown)), secondary);
      } else if (problem != null || photo != null) {
         g.textCentered(problem != null ? problem : "Photo not available", x + w / 2.0F, y + h / 2.0F - 3.0F, -1, 0.65F);
      } else {
         W.spinner(g, x + w / 2.0F, y + h / 2.0F, 6.0F, -1);
      }
   }

   private void drawVoice(Gfx g, Model.ChatMessage m, float x, float y, float w, int fg, Runnable primary, Runnable secondary) {
      boolean on = this.playing == m;
      g.glyph(on ? Textures.Glyph.STOP : Textures.Glyph.PLAY, x + 9.0F, y + 7.0F, 10.0F, fg);
      float bar = w - 56.0F;
      float done = on && this.player != null ? this.player.progress() : 0.0F;
      g.round(x + 25.0F, y + 11.0F, bar, 2.0F, 1.0F, Theme.alpha(fg, 0.35F));
      g.round(x + 25.0F, y + 11.0F, Math.max(2.0F, bar * done), 2.0F, 1.0F, fg);
      g.textRight(TimeFmt.duration(Json.num(m.attach, "ms", 0L)), x + w - 8.0F, y + 9.0F, fg, 0.65F);
      g.hit(x, y, w, 24.0F, primary != null ? primary : () -> this.play(m), secondary);
   }

   private void drawLocation(Gfx g, Model.ChatMessage m, boolean me, float x, float y, float w, int fg, Runnable secondary) {
      JsonObject at = m.attach;
      g.glyph(Textures.Glyph.PIN, x + 8.0F, y + 7.0F, 11.0F, fg);
      String coords = Json.num(at, "x", 0L) + " " + Json.num(at, "y", 0L) + " " + Json.num(at, "z", 0L);
      g.bold(g.ellipsize(coords, w - 30.0F, 0.75F), x + 22.0F, y + 7.0F, fg, 0.75F);
      String server = Json.str(at, "server", "");
      String where = dimensionName(Json.str(at, "dim", "minecraft:overworld")) + (server.isEmpty() ? "" : " · " + server);
      g.text(g.ellipsize(where, w - 30.0F, 0.6F), x + 22.0F, y + 17.0F, Theme.alpha(fg, 0.75F), 0.6F);
      float by = y + 30.0F;
      boolean over = g.hover(x + 8.0F, by, w - 16.0F, 16.0F);
      g.round(x + 8.0F, by, w - 16.0F, 16.0F, 8.0F, Theme.alpha(fg, over ? 0.3F : 0.18F));
      g.textCentered("Save waypoint", x + w / 2.0F, by + 5.0F, fg, 0.65F);
      g.hit(x + 8.0F, by, w - 16.0F, 16.0F, () -> this.saveWaypoint(at, me), secondary);
   }

   private void drawTyping(Gfx g, float x, float y) {
      Theme t = g.t;
      g.round(x, y, 34.0F, 16.0F, 8.0F, t.bubbleThem);
      long ms = System.currentTimeMillis();

      for (int i = 0; i < 3; i++) {
         float phase = (float)Math.sin(ms / 160.0 - i * 0.9);
         int c = Theme.alpha(t.bubbleThemText, 0.35F + 0.4F * Math.max(0.0F, phase));
         g.circle(x + 10.0F + i * 7, y + 8.0F - Math.max(0.0F, phase) * 1.5F, 2.0F, c);
      }
   }

   private void drawEmoji(Gfx g, float w, float y, float h) {
      Theme t = g.t;
      g.round(6.0F, y, w - 12.0F, h, 10.0F, t.dark ? -14935010 : -1447442);
      int cols = 8;
      float cell = (w - 20.0F) / cols;

      for (int i = 0; i < EMOJI.length; i++) {
         float cx = 10.0F + i % cols * cell;
         float cy = y + 4.0F + i / cols * 13.5F;
         boolean hov = g.hover(cx, cy, cell, 13.0F);
         if (hov) {
            g.round(cx, cy, cell, 13.0F, 3.0F, Theme.alpha(t.text, 0.1F));
         }

         String e = EMOJI[i];
         g.textCentered(e, cx + cell / 2.0F, cy + 2.5F, t.text, 1.0F);
         g.hit(cx, cy, cell, 13.0F, () -> {
            this.input.insert(e);
            this.input.focused = true;
         });
      }
   }

   private boolean mine(Model.ChatMessage m) {
      return this.phone.me != null ? m.from.equals(this.phone.me.uuid) : !m.from.equals(this.partner);
   }

   private static String oneLine(String s) {
      return s.replace('\n', ' ');
   }

   @Override
   public boolean key(int key, int sc, int mods) {
      return this.input.key(key, mods);
   }

   @Override
   public boolean chr(char c, int mods) {
      return this.input.chr(c, mods);
   }

   @Environment(EnvType.CLIENT)
   private record Item(
      Model.ChatMessage m, String kind, List<FormattedCharSequence> lines, float bw, float bh, float h, String day, boolean tail, boolean showStatus
   ) {
   }

   @Environment(EnvType.CLIENT)
   private record Choice(String label, Runnable run) {
   }
}

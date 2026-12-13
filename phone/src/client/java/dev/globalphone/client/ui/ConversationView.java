package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import dev.globalphone.core.TimeFmt;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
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
   private final String partner;
   private final TextInput input = new TextInput("iMessage");
   private Model.ChatMessage replyTo;
   private boolean emojiOpen;
   private boolean stickBottom = true;
   private long typingSentAt;
   private int lastCount = -1;

   ConversationView(PhoneOS os, String partner) {
      super(os);
      this.partner = partner;
      this.input.multiline = true;
      this.input.maxLength = 2000;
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
   }

   @Override
   public void tick() {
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
      if (!body.isEmpty() && !this.blocked()) {
         this.phone.sendMessage(this.partner, body, this.replyTo != null ? this.replyTo.id : null);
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

   private boolean blocked() {
      return this.phone.blocks.contains(this.partner);
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      Model.Profile p = this.phone.profile(this.partner);
      Model.Conversation c = this.phone.conversation(this.partner);
      g.rect(0.0F, 0.0F, w, h, t.bg);
      float inW = w - 24.0F - 22.0F;
      int lines = this.input.lineCount(g, inW - 14.0F, 0.8F, 5);
      float composerH = Math.max(24.0F, lines * 9.200001F + 12.0F);
      float emojiH = this.emojiOpen ? 86.0F : 0.0F;
      float replyH = this.replyTo != null ? 24.0F : 0.0F;
      float bottom = h - 12.0F - emojiH;
      float composerY = bottom - composerH - 6.0F;
      float listBottom = composerY - 4.0F - replyH;
      float top = 70.0F;
      List<ConversationView.Item> items = this.layout(g, c, w);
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

      if (this.replyTo != null) {
         float ry = composerY - replyH - 2.0F;
         g.rect(0.0F, ry, w, replyH + 2.0F, t.bg);
         g.rect(12.0F, ry + 4.0F, 2.0F, replyH - 6.0F, -16087809);
         String who = this.mine(this.replyTo) ? "You" : p.username;
         g.bold("Replying to " + who, 18.0F, ry + 4.0F, -16087809, 0.65F);
         g.text(g.ellipsize(oneLine(this.replyTo.body), w - 24.0F - 30.0F, 0.7F), 18.0F, ry + 13.0F, t.text2, 0.7F);
         W.iconButton(g, Textures.Glyph.CLOSE, w - 12.0F - 10.0F, ry + 7.0F, 9.0F, t.text2, () -> this.replyTo = null);
      }

      g.rect(0.0F, composerY - 4.0F, w, h - composerY + 4.0F, t.bg);
      if (this.blocked()) {
         g.textCentered("You blocked this person.", w / 2.0F, composerY + 2.0F, t.text2, 0.75F);
         W.pill(g, "Unblock", w / 2.0F - 34.0F, composerY + 13.0F, 68.0F, 18.0F, t.card, -16087809, () -> this.phone.unblock(this.partner));
      } else {
         W.iconButton(
            g, Textures.Glyph.SMILE, 12.0F, composerY + composerH - 19.0F, 14.0F, this.emojiOpen ? -16087809 : t.text2, () -> this.emojiOpen = !this.emojiOpen
         );
         float fx = 34.0F;
         g.round(fx, composerY, inW, composerH, Math.min(12.0F, composerH / 2.0F), t.dark ? -14935010 : -1);
         this.input.render(g, fx + 8.0F, composerY + 7.0F, inW - 30.0F, 0.8F, t.text, t.text3, 5);
         g.hit(fx, composerY, inW, composerH, () -> this.input.focused = true);
         boolean canSend = !this.input.get().isBlank();
         float sx = fx + inW - 21.0F;
         float sy = composerY + composerH - 21.0F;
         g.circle(sx + 9.0F, sy + 9.0F, 9.0F, canSend ? -16087809 : Theme.alpha(t.text3, 0.5F));
         g.glyph(Textures.Glyph.SEND, sx + 3.5F, sy + 3.5F, 11.0F, -1);
         if (canSend) {
            g.hit(sx, sy, 18.0F, 18.0F, this::send);
         }

         if (this.input.get().length() > 1800) {
            g.textRight(this.input.get().length() + "/2000", w - 12.0F, composerY - 10.0F, -24822, 0.6F);
         }
      }

      if (this.emojiOpen) {
         this.drawEmoji(g, w, h - 10.0F - emojiH, emojiH);
      }

      this.drawHeader(g, w, p);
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
         List<FormattedCharSequence> lines = g.wrap(mx.body, maxW - 16.0F, 0.8F);
         float tw = 0.0F;

         for (FormattedCharSequence l : lines) {
            tw = Math.max(tw, g.width(l, 0.8F));
         }

         Model.ChatMessage next = i + 1 < msgs.size() ? msgs.get(i + 1) : null;
         boolean tail = next == null || this.mine(next) != this.mine(mx) || next.createdAt - mx.createdAt > 120000L;
         boolean status = mx == lastMine || mx.failed;
         float bh = lines.size() * 8.700001F + 10.0F;
         float h = bh + (tail ? 6 : 2);
         if (dayLabel != null) {
            h += 20.0F;
         }

         if (mx.replyTo != null) {
            h += 22.0F;
         }

         if (status) {
            h += 11.0F;
         }

         out.add(new ConversationView.Item(mx, lines, Math.max(tw + 16.0F, 24.0F), h, dayLabel, tail, status));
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
      if (m.replyTo != null) {
         Model.ChatMessage orig = this.phone.conversation(this.partner).find(m.replyTo);
         String who = orig == null ? "" : (this.mine(orig) ? "You" : p.username) + ": ";
         String text = orig == null ? "Original message" : oneLine(orig.body);
         float qw = Math.min(w * 0.7F, g.width(who + text, 0.62F) + 14.0F);
         float qx = me ? w - 12.0F - qw : 12.0F;
         g.round(qx, y, qw, 18.0F, 9.0F, Theme.alpha(t.bubbleThem, 0.55F));
         g.text(g.ellipsize(who + text, qw - 12.0F, 0.62F), qx + 6.0F, y + 5.5F, t.text2, 0.62F);
         g.rect(me ? w - 16.0F : 16.0F, y + 18.0F, 1.0F, 4.0F, Theme.alpha(t.text3, 0.6F));
         y += 22.0F;
      }

      float bh = it.lines.size() * 8.700001F + 10.0F;
      int bg = me ? (m.failed ? Theme.alpha(-16087809, 0.5F) : (m.pending ? Theme.mix(-16087809, t.bg, 0.25F) : -16087809)) : t.bubbleThem;
      int fg = me ? -1 : t.bubbleThemText;
      boolean hov = g.hover(bx, y, it.bw, bh);
      if (hov) {
         bg = Theme.mix(bg, t.dark ? -1 : -16777216, 0.08F);
      }

      g.round(bx, y, it.bw, bh, Math.min(11.0F, bh / 2.0F), bg);
      if (it.tail) {
         float tx = me ? bx + it.bw - 5.0F : bx - 1.0F;
         g.round(tx, y + bh - 8.0F, 6.0F, 8.0F, 3.0F, bg);
      }

      float ly = y + 5.5F;

      for (FormattedCharSequence l : it.lines) {
         g.text(l, bx + 8.0F, ly, fg, 0.8F);
         ly += 8.700001F;
      }

      Runnable primary = m.failed ? () -> this.phone.retry(m) : null;
      Runnable secondary = m.failed ? () -> this.phone.deleteFailed(this.partner, m) : (m.id != null ? () -> {
         this.replyTo = m;
         this.input.focused = true;
      } : null);
      g.hit(bx, y, it.bw, bh, primary == null ? () -> {} : primary, secondary);
      if (hov && !m.failed && m.id != null) {
         String hint = TimeFmt.clock(m.createdAt) + " · right-click to reply";
         float hx = me ? bx - 4.0F - g.width(hint, 0.55F) : bx + it.bw + 4.0F;
         if (hx > 2.0F && hx + g.width(hint, 0.55F) < w - 2.0F) {
            g.text(hint, hx, y + bh / 2.0F - 2.5F, t.text3, 0.55F);
         } else {
            g.glyph(Textures.Glyph.REPLY, me ? bx - 12.0F : bx + it.bw + 3.0F, y + bh / 2.0F - 4.0F, 8.0F, t.text3);
         }
      }

      y += bh + (it.tail ? 6 : 2);
      if (it.showStatus) {
         if (m.failed) {
            String s = "Not delivered" + (m.error != null ? " (" + m.error + ")" : "") + " · tap to retry, right-click to delete";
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
   private record Item(Model.ChatMessage m, List<FormattedCharSequence> lines, float bw, float h, String day, boolean tail, boolean showStatus) {
   }
}

package dev.globalphone.client;

import dev.globalphone.client.ui.PhoneScreen;
import dev.globalphone.core.Model;
import dev.globalphone.core.Notifier;
import dev.globalphone.core.Phone;
import dev.globalphone.core.TimeFmt;
import dev.globalphone.core.audio.Sounds;
import dev.globalphone.core.call.CallManager;
import dev.globalphone.core.rtc.RtcSession;
import java.util.ArrayDeque;
import java.util.Deque;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

@Environment(EnvType.CLIENT)
public final class HudOverlay implements Notifier {
   private static final float W = 168.0F;
   private static final long SHOW_MS = 4500L;
   private static final long ANIM_MS = 220L;
   private final Phone phone;
   private final Deque<HudOverlay.Note> queue = new ArrayDeque<>();
   private HudOverlay.Note current;
   private long shownAt;
   private final Gfx g = new Gfx();
   private String lastError;
   private final VideoTexture pip = new VideoTexture("pip");

   public HudOverlay(Phone phone) {
      this.phone = phone;
   }

   @Override
   public void post(Notifier.Kind kind, String title, String body, String subject) {
      Minecraft.getInstance()
         .execute(
            () -> {
               boolean dnd = this.phone.config.doNotDisturb;
               if (kind != Notifier.Kind.INCOMING_CALL
                  && this.phone.config.notifications
                  && !dnd
                  && (kind != Notifier.Kind.MESSAGE || !PhoneScreen.isOpen() || subject == null || !subject.equals(this.phone.viewingConversation))) {
                  if (kind == Notifier.Kind.MESSAGE || kind == Notifier.Kind.MISSED_CALL) {
                     this.phone.sounds.play(kind == Notifier.Kind.MESSAGE ? Sounds.Sound.MESSAGE : Sounds.Sound.NOTIFY);
                  }

                  if (this.current != null
                     && kind == Notifier.Kind.MESSAGE
                     && this.current.kind == Notifier.Kind.MESSAGE
                     && subject != null
                     && subject.equals(this.current.subject)) {
                     this.current = new HudOverlay.Note(kind, title, body, subject, this.current.count + 1);
                     this.shownAt = Math.min(System.currentTimeMillis() - 220L, System.currentTimeMillis());
                  } else {
                     this.queue.removeIf(n -> n.kind == kind && n.subject != null && n.subject.equals(subject));
                     this.queue.add(new HudOverlay.Note(kind, title, body, subject, 1));
                     if (this.queue.size() > 6) {
                        this.queue.removeFirst();
                     }
                  }
               }
            }
         );
   }

   public void render(GuiGraphics ctx) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.options.hideGui) {
         Theme t = this.phone.config.darkMode ? Theme.DARK : Theme.LIGHT;
         this.g.begin(ctx, 0.0F, 0.0F, 1.0F, -1.0, -1.0, t);

         try {
            float sw = ctx.guiWidth();
            float y = 6.0F;
            CallManager calls = this.phone.calls;
            boolean phoneOpen = PhoneScreen.isOpen();
            if (calls.phase() == CallManager.Phase.INCOMING && !phoneOpen) {
               y = this.incomingBanner(sw, y) + 6.0F;
            } else if (calls.inCall() && !phoneOpen) {
               y = this.callPill(sw, y) + 6.0F;
            }

            if (!phoneOpen || calls.phase() != CallManager.Phase.INCOMING) {
               y = this.notification(sw, y);
            }
         } catch (RuntimeException var11) {
            if (!String.valueOf(var11).equals(this.lastError)) {
               this.lastError = String.valueOf(var11);
               System.err.println("[GlobalPhone] HUD render error: " + var11);
               var11.printStackTrace();
            }

            this.current = null;
         } finally {
            this.g.end();
         }
      }
   }

   private float notification(float sw, float y) {
      long now = System.currentTimeMillis();
      if (this.current == null || now - this.shownAt > 4720L) {
         this.current = this.queue.pollFirst();
         this.shownAt = now;
         if (this.current == null) {
            return y;
         }
      }

      long age = now - this.shownAt;
      float slide = age < 220L ? ease((float)age / 220.0F) : (age > 4500L ? 1.0F - ease((float)(age - 4500L) / 220.0F) : 1.0F);
      float h = 38.0F;
      float x = (sw - 168.0F) / 2.0F;
      y -= (1.0F - slide) * (h + 12.0F);
      Theme t = this.g.t;
      this.g.shadow(x, y, 168.0F, h, 6.0F, Theme.alpha(-16777216, 0.25F * slide));
      this.g.round(x, y, 168.0F, h, 10.0F, Theme.alpha(t.dark ? -14803423 : -526343, 0.94F));

      Textures.AppIcon icon = switch (this.current.kind) {
         case MESSAGE -> Textures.AppIcon.MESSAGES;
         case MISSED_CALL -> Textures.AppIcon.PHONE;
         case CONTACT_ONLINE, CONTACT_OFFLINE -> Textures.AppIcon.CONTACTS;
         default -> Textures.AppIcon.SETTINGS;
      };
      if (this.current.subject != null && this.current.kind != Notifier.Kind.SYSTEM) {
         this.g.avatar(this.current.subject, x + 7.0F, y + 7.0F, 24.0F, t.dark ? -14803423 : -526343);
         this.g.tex(Textures.app(icon), x + 22.0F, y + 21.0F, 11.0F, 11.0F, 128, 128, -1);
      } else {
         this.g.tex(Textures.app(icon), x + 7.0F, y + 7.0F, 24.0F, 24.0F, 128, 128, -1);
      }

      String title = this.current.title + (this.current.count > 1 ? "  (" + this.current.count + ")" : "");
      this.g.bold(this.g.ellipsize(title, 98.0F, 0.85F), x + 38.0F, y + 8.0F, t.text, 0.85F);
      this.g.textRight("now", x + 168.0F - 8.0F, y + 8.0F, t.text2, 0.7F);
      this.g.text(this.g.ellipsize(this.current.body, 122.0F, 0.8F), x + 38.0F, y + 21.0F, t.dark ? -3092267 : -12961220, 0.8F);
      return y + h + 6.0F;
   }

   private float incomingBanner(float sw, float y) {
      Model.Profile p = this.phone.calls.peerProfile();
      if (p == null) {
         return y;
      } else {
         float h = 44.0F;
         float x = (sw - 168.0F) / 2.0F;
         Theme t = this.g.t;
         float pulse = (float)(0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 180.0));
         this.g.shadow(x, y, 168.0F, h, 6.0F, Theme.alpha(-16777216, 0.3F));
         this.g.round(x, y, 168.0F, h, 12.0F, -267251180);
         this.g.circle(x + 21.0F, y + 22.0F, 13.0F + pulse * 2.0F, Theme.alpha(-13577896, 0.35F));
         this.g.avatar(p.uuid, x + 9.0F, y + 10.0F, 24.0F, 0);
         this.g.roundMask(x + 9.0F, y + 10.0F, 24.0F, 24.0F, 12.0F, -267251180);
         this.g.bold(this.g.ellipsize(p.username, 116.0F, 0.85F), x + 40.0F, y + 8.0F, -1, 0.85F);
         this.g.text(this.phone.calls.video() ? "Video Call" : "Phone call", x + 40.0F, y + 19.0F, -6645088, 0.72F);
         // The answer key, if one is set, answers at once; otherwise the phone key opens the call.
         String key = (GlobalPhoneClient.answerKey.isUnbound() ? GlobalPhoneClient.openKey : GlobalPhoneClient.answerKey).getTranslatedKeyMessage().getString();
         this.g.text("Press " + key + " to answer", x + 40.0F, y + 30.0F, -13577896, 0.72F);
         return y + h;
      }
   }

   private float callPill(float sw, float y) {
      CallManager c = this.phone.calls;
      Model.Profile p = c.peerProfile();
      if (p == null) {
         return y;
      } else {
         String status = switch (c.phase()) {
            case DIALING -> "Calling…";
            case CONNECTING -> "Connecting…";
            case RECONNECTING -> "Reconnecting…";
            case ENDED -> "Call ended";
            default -> TimeFmt.duration(c.durationMs());
         };
         float h = 18.0F;
         String label = this.g.ellipsize(p.username, 70.0F, 0.75F);
         float w = 16.0F + this.g.width(label, 0.75F) + 8.0F + this.g.width(status, 0.75F) + (c.micOn() ? 8 : 20);
         float x = (sw - w) / 2.0F;
         int bg = -435023340;
         this.g.round(x, y, w, h, 9.0F, bg);
         int dot = c.phase() == CallManager.Phase.ACTIVE ? -13577896 : -24822;
         this.g.circle(x + 9.0F, y + 9.0F, 3.0F, dot);
         float tx = x + 16.0F;
         tx += this.g.text(label, tx, y + 5.5F, -1, 0.75F) + 6.0F;
         this.g.text(status, tx, y + 5.5F, -6645088, 0.75F);
         if (!c.micOn()) {
            this.g.glyph(Textures.Glyph.MIC_OFF, x + w - 16.0F, y + 4.0F, 10.0F, -47814);
         }

         float bottom = y + h;
         if (c.video() && this.phone.config.showCallPip && c.live()) {
            RtcSession s = c.session();
            float pw = 112.0F;
            float ph = 63.0F;
            float px = sw - pw - 6.0F;
            float py = bottom + 4.0F;
            this.g.round(px - 1.5F, py - 1.5F, pw + 3.0F, ph + 3.0F, 4.0F, -435023340);
            this.g.rect(px, py, pw, ph, -16119284);
            boolean has = s != null && c.remoteCamOn() && this.pip.update(s.remoteFrames) && s.remoteFrames.live(2500L);
            if (has) {
               this.pip.drawCover(this.g, px, py, pw, ph, false);
            } else {
               this.g.avatar(p.uuid, px + pw / 2.0F - 14.0F, py + 10.0F, 28.0F, 0);
               this.g.textCentered("Camera off", px + pw / 2.0F, py + 44.0F, -6645088, 0.65F);
            }

            bottom = py + ph;
         }

         return bottom;
      }
   }

   private static float ease(float x) {
      x = Math.max(0.0F, Math.min(1.0F, x));
      return 1.0F - (1.0F - x) * (1.0F - x) * (1.0F - x);
   }

   @Environment(EnvType.CLIENT)
   private record Note(Notifier.Kind kind, String title, String body, String subject, int count) {
   }
}

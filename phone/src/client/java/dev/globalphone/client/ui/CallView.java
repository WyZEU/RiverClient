package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.GlobalPhoneClient;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.client.VideoTexture;
import dev.globalphone.core.Model;
import dev.globalphone.core.PhoneConfig;
import dev.globalphone.core.TimeFmt;
import dev.globalphone.core.call.CallManager;
import dev.globalphone.core.rtc.RtcSession;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.FormattedCharSequence;

@Environment(EnvType.CLIENT)
final class CallView extends View {
   private final VideoTexture remote = new VideoTexture("call_remote");
   private final VideoTexture local = new VideoTexture("call_local");
   boolean docked;

   CallView(PhoneOS os) {
      super(os);
   }

   @Override
   public boolean darkStatusBar() {
      return true;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      CallManager c = this.phone.calls;
      CallManager.Phase phase = c.phase();
      Model.Profile p = c.peerProfile();
      RtcSession s = c.session();
      Theme t = g.t;
      boolean hasRemote = c.video() && s != null && c.remoteCamOn() && this.remote.update(s.remoteFrames);
      boolean hasLocal = c.video() && s != null && c.videoMode() != RtcSession.VideoMode.OFF && this.local.update(s.localFrames);
      if (!hasRemote || phase != CallManager.Phase.ACTIVE && phase != CallManager.Phase.RECONNECTING) {
         if (hasLocal && phase != CallManager.Phase.ENDED) {
            g.rect(0.0F, 0.0F, w, h, -16777216);
            this.local.drawCover(g, 0.0F, 0.0F, w, h, c.videoMode() == RtcSession.VideoMode.WEBCAM);
            g.rect(0.0F, 0.0F, w, h, 1493172224);
         } else {
            g.tex(Textures.wallpaper(this.phone.config.wallpaper, true), 0.0F, 0.0F, w, h, 270, 540, -1);
            g.rect(0.0F, 0.0F, w, h, -1946157056);
         }
      } else {
         g.rect(0.0F, 0.0F, w, h, -16777216);
         // Only a camera shows a face; a shared game view can be captured like any other.
         if (!"minecraft".equals(c.remoteSource()) && !"selfie".equals(c.remoteSource())) {
            dev.globalphone.client.CaptureShield.faceShown();
         }

         this.remote.drawCover(g, 0.0F, 0.0F, w, h, false);
         g.gradient(0.0F, 0.0F, w, 90.0F, -1728053248, 0);
         g.gradient(0.0F, h - 140.0F, w, 140.0F, 0, -1291845632);
      }

      boolean videoUp = hasRemote && (phase == CallManager.Phase.ACTIVE || phase == CallManager.Phase.RECONNECTING);
      float ny = videoUp ? 30.0F : 70.0F;
      if (!videoUp) {
         g.avatar(p.uuid, w / 2.0F - 36.0F, ny, 72.0F, 0);
         ny += 82.0F;
         g.boldCentered(g.ellipsize(p.username, w - 20.0F, 1.4F), w / 2.0F, ny, -1, 1.4F);
         ny += 18.0F;
         g.textCentered(this.statusText(c, p), w / 2.0F, ny, -637534209, 0.8F);
         ny += 14.0F;
         if (phase == CallManager.Phase.ACTIVE || phase == CallManager.Phase.RECONNECTING) {
            W.quality(g, w / 2.0F - 5.0F, ny, c.quality(), -1);
            ny += 14.0F;
         }

         if (phase == CallManager.Phase.ACTIVE && !c.remoteMicOn()) {
            g.textCentered(p.username + " is muted", w / 2.0F, ny, -1275068417, 0.7F);
         }
      } else {
         g.bold(g.ellipsize(p.username, w - 70.0F, 0.95F), 12.0F, ny, -1, 0.95F);
         g.text(this.statusText(c, p), 12.0F, ny + 13.0F, -637534209, 0.7F);
         W.quality(g, w - 22.0F, ny + 2.0F, c.quality(), -1);
         if (!c.remoteMicOn()) {
            g.glyph(Textures.Glyph.MIC_OFF, w - 38.0F, ny + 1.0F, 10.0F, -1);
         }

         if (c.remoteSource() != null && !c.remoteSource().isEmpty()) {
            String src = switch (c.remoteSource()) {
               case "minecraft" -> "Minecraft view";
               case "selfie" -> "Selfie";
               default -> "Camera";
            };
            g.text(src, 12.0F, ny + 23.0F, -1711276033, 0.6F);
         }
      }

      if (hasLocal && videoUp) {
         float pw = 52.0F;
         float ph = Math.max(52.0F, pw * this.local.height() / Math.max(1, this.local.width()));
         ph = Math.min(ph, 92.0F);
         if (this.local.width() > this.local.height()) {
            ph = pw * 1.33F;
         }

         float px = w - pw - 10.0F;
         float py = 64.0F;
         g.shadow(px, py, pw, ph, 5.0F, 1711276032);
         g.rect(px, py, pw, ph, -16777216);
         this.local.drawCover(g, px, py, pw, ph, c.videoMode() == RtcSession.VideoMode.WEBCAM);
         g.rect(px, py, pw, 0.6F, 1728053247);
         g.rect(px, py + ph - 0.6F, pw, 0.6F, 1728053247);
         g.rect(px, py, 0.6F, ph, 1728053247);
         g.rect(px + pw - 0.6F, py, 0.6F, ph, 1728053247);
         g.text(c.videoMode() == RtcSession.VideoMode.WEBCAM || c.selfie() ? "You" : "Your view", px + 4.0F, py + ph - 9.0F, -855638017, 0.55F);
      } else if (c.video() && c.live() && c.videoMode() == RtcSession.VideoMode.OFF && videoUp) {
         float px = w - 62.0F;
         float py = 64.0F;
         g.round(px, py, 52.0F, 30.0F, 8.0F, -1728053248);
         g.glyph(Textures.Glyph.VIDEO_OFF, px + 19.0F, py + 6.0F, 14.0F, -1);
      }

      if (c.video() && c.live() && !c.remoteCamOn() && phase == CallManager.Phase.ACTIVE && !videoUp) {
         g.textCentered("Camera off", w / 2.0F, 210.0F, -1711276033, 0.65F);
      }

      if (phase == CallManager.Phase.RECONNECTING || c.peerAway() && phase == CallManager.Phase.ACTIVE) {
         float by = h / 2.0F - 16.0F;
         g.round(24.0F, by, w - 48.0F, 32.0F, 10.0F, -1291845632);
         W.spinner(g, 40.0F, by + 16.0F, 5.0F, -1);
         g.text(c.peerAway() ? "Waiting for " + g.ellipsize(p.username, 60.0F, 0.7F) + "…" : "Reconnecting…", 52.0F, by + 8.0F, -1, 0.7F);
         g.text("The call resumes automatically", 52.0F, by + 18.0F, -1275068417, 0.55F);
      }

      if (c.error() != null && phase != CallManager.Phase.IDLE) {
         List<FormattedCharSequence> lines = g.wrap(c.error(), w - 40.0F, 0.62F);
         float ey = h - 150.0F - lines.size() * 8;
         g.round(14.0F, ey - 4.0F, w - 28.0F, lines.size() * 8 + 8, 6.0F, Theme.alpha(-47814, 0.85F));

         for (FormattedCharSequence l : lines) {
            g.text(l, 20.0F, ey, -1, 0.62F);
            ey += 8.0F;
         }
      }

      switch (phase) {
         case INCOMING:
            this.incomingControls(g, c, w, h);
            break;
         case DIALING:
         case CONNECTING:
         case ACTIVE:
         case RECONNECTING:
            if (this.docked) {
               this.dockedHint(g, c, w, h);
            } else {
               this.activeControls(g, c, w, h);
            }
            break;
         case ENDED:
            if (!this.docked) {
               this.endedCard(g, c, p, w, h);
            }
      }

      if (!this.docked && phase != CallManager.Phase.INCOMING && phase != CallManager.Phase.ENDED) {
         W.iconButton(g, Textures.Glyph.DOWN, 10.0F, 24.0F + (videoUp ? 34 : 6), 12.0F, -1, this.os::home);
      }
   }

   private void dockedHint(Gfx g, CallManager c, float w, float h) {
      float py = h - 50.0F;
      g.round(16.0F, py, w - 32.0F, 26.0F, 13.0F, 1713512994);
      String key = GlobalPhoneClient.openKey.getTranslatedKeyMessage().getString();
      g.textCentered("Press " + key + " for buttons", w / 2.0F, py + 9.0F, -1, 0.95F);
      if (!c.micOn()) {
         g.textCentered("Muted", w / 2.0F, py - 14.0F, -47814, 0.95F);
      }
   }

   private String statusText(CallManager c, Model.Profile p) {
      return switch (c.phase()) {
         case INCOMING -> c.video() ? "Video Call…" : "Global Phone Audio…";
         case DIALING -> p.online ? "Ringing…" : "Calling…";
         case CONNECTING -> "Connecting…";
         case ACTIVE -> TimeFmt.duration(c.durationMs());
         case RECONNECTING -> "Reconnecting…";
         case ENDED -> endText(c.endReason(), c);
         default -> "";
      };
   }

   private static String endText(String reason, CallManager c) {
      if ("unverified".equals(reason)) {
         return "Call couldn't be verified";
      } else if (reason == null) {
         return "Call Ended";
      } else {
         return switch (reason) {
            case "declined" -> c.isCaller() ? "Declined" : "Call Ended";
            case "busy" -> "Busy";
            case "offline", "unavailable" -> "Unavailable";
            case "no_answer", "timeout", "missed" -> "No Answer";
            case "blocked", "not_allowed", "privacy" -> "Unavailable";
            case "failed", "error" -> "Call Failed";
            case "cancelled" -> "Cancelled";
            case "connection_lost" -> "Connection Lost";
            default -> "Call Ended";
         };
      }
   }

   private void incomingControls(Gfx g, CallManager c, float w, float h) {
      float cy = h - 70.0F;
      W.roundButton(g, Textures.Glyph.CLOSE, w / 4.0F, cy, 22.0F, -50384, -1, "Decline", c::decline);
      W.roundButton(g, c.video() ? Textures.Glyph.VIDEO : Textures.Glyph.PHONE, w * 3.0F / 4.0F, cy, 22.0F, -13577896, -1, "Accept", this.os::acceptCall);
      if (this.phone.config.doNotDisturb) {
         g.textCentered("Do Not Disturb is on", w / 2.0F, cy - 50.0F, -1711276033, 0.6F);
      }

      if (GlobalPhoneClient.answerKey != null && !GlobalPhoneClient.answerKey.isUnbound()) {
         g.textCentered("Answer key: " + GlobalPhoneClient.answerKey.getTranslatedKeyMessage().getString(), w / 2.0F, h - 22.0F, -2130706433, 0.55F);
      }
   }

   private void activeControls(Gfx g, CallManager c, float w, float h) {
      float panelH = 78.0F;
      float py = h - panelH - 14.0F;
      g.round(10.0F, py, w - 20.0F, panelH, 22.0F, 1713512994);
      float r = 15.0F;
      float cy = py + 26.0F;
      boolean live = c.live();
      int n = c.video() ? 5 : 3;
      float gap = (w - 20.0F) / n;
      int i = 0;
      float x = 10.0F + gap * (i++ + 0.5F);
      W.roundButton(
         g,
         c.micOn() ? Textures.Glyph.MIC : Textures.Glyph.MIC_OFF,
         x,
         cy,
         r,
         c.micOn() ? 1509949439 : -1,
         c.micOn() ? -1 : -14935010,
         "mute",
         !live && c.phase() != CallManager.Phase.DIALING ? null : c::toggleMic
      );
      if (c.video()) {
         x = 10.0F + gap * (i++ + 0.5F);
         boolean camOn = c.videoMode() != RtcSession.VideoMode.OFF;
         W.roundButton(
            g,
            camOn ? Textures.Glyph.VIDEO : Textures.Glyph.VIDEO_OFF,
            x,
            cy,
            r,
            camOn ? 1509949439 : -1,
            camOn ? -1 : -14935010,
            "camera",
            () -> this.toggleCamera(c)
         );
         x = 10.0F + gap * (i++ + 0.5F);
         boolean mc = c.videoMode() == RtcSession.VideoMode.MINECRAFT;
         W.roundButton(
            g,
            mc ? Textures.Glyph.CUBE : Textures.Glyph.CAMERA,
            x,
            cy,
            r,
            1509949439,
            -1,
            mc ? "game view" : (c.videoMode() == RtcSession.VideoMode.WEBCAM ? "webcam" : "source"),
            camOn ? () -> this.switchSource(c) : null
         );
         x = 10.0F + gap * (i++ + 0.5F);
         W.roundButton(g, Textures.Glyph.FLIP, x, cy, r, c.selfie() && mc ? -1 : 1509949439, c.selfie() && mc ? -14935010 : -1, "flip",
            camOn ? c::flip : null);
      } else {
         x = 10.0F + gap * (i++ + 0.5F);
         int vol = Math.round(this.phone.config.callVolume * 100.0F);
         W.roundButton(g, Textures.Glyph.SPEAKER, x, cy, r, 1509949439, -1, vol + "%", () -> {
            this.phone.config.callVolume = this.phone.config.callVolume >= 1.99F ? 0.5F : Math.min(2.0F, this.phone.config.callVolume + 0.5F);
            this.phone.config.save();
            c.applyCallVolume();
         });
      }

      x = 10.0F + gap * (i + 0.5F);
      W.roundButton(g, Textures.Glyph.PHONE, x, cy, r, -50384, -1, "end", c::hangup);
      RtcSession s = c.session();
      if (s != null && s.videoError() != null && c.video()) {
         g.textCentered(g.ellipsize(s.videoError(), w - 30.0F, 0.55F), w / 2.0F, py - 10.0F, -10742, 0.55F);
      }
   }

   private void toggleCamera(CallManager c) {
      if (c.videoMode() != RtcSession.VideoMode.OFF) {
         c.setVideoMode(RtcSession.VideoMode.OFF);
      } else {
         this.setSource(c, "webcam".equals(this.phone.config.videoSource) ? RtcSession.VideoMode.WEBCAM : RtcSession.VideoMode.MINECRAFT);
      }
   }

   private void switchSource(CallManager c) {
      this.setSource(c, c.videoMode() == RtcSession.VideoMode.MINECRAFT ? RtcSession.VideoMode.WEBCAM : RtcSession.VideoMode.MINECRAFT);
   }

   private void setSource(CallManager c, RtcSession.VideoMode m) {
      PhoneConfig cfg = this.phone.config;
      if (m == RtcSession.VideoMode.WEBCAM && !cfg.cameraPermission) {
         this.os
            .showSheet(
               new PhoneOS.Sheet(
                  Textures.Glyph.CAMERA,
                  "“Global Phone” Would Like to Access the Camera",
                  "Your webcam is shown only to the player you are calling, only during the call.",
                  "Allow",
                  "Don't Allow",
                  () -> {
                     cfg.cameraPermission = true;
                     cfg.save();
                     c.setVideoMode(m);
                  },
                  null
               )
            );
      } else if (m == RtcSession.VideoMode.MINECRAFT && !cfg.gameCapturePermission) {
         this.os
            .showSheet(
               new PhoneOS.Sheet(
                  Textures.Glyph.CUBE,
                  "Share Your Minecraft View?",
                  "The other player sees what you see in game (without your HUD or chat).",
                  "Share View",
                  "Not Now",
                  () -> {
                     cfg.gameCapturePermission = true;
                     cfg.save();
                     c.setVideoMode(m);
                  },
                  null
               )
            );
      } else {
         c.setVideoMode(m);
      }
   }

   private void endedCard(Gfx g, CallManager c, Model.Profile p, float w, float h) {
      float cy = h - 70.0F;
      if (c.isCaller() && c.endReason() != null && !"hangup".equals(c.endReason()) && !"hangup_by_me".equals(c.endReason())
         && !"cancelled".equals(c.endReason())) {
         String uuid = p.uuid;
         boolean video = c.video();
         W.roundButton(
            g, video ? Textures.Glyph.VIDEO : Textures.Glyph.PHONE, w / 3.0F, cy, 20.0F, -13577896, -1, "Call Again", () -> this.os.call(uuid, video)
         );
         W.roundButton(g, Textures.Glyph.BUBBLE, w * 2.0F / 3.0F, cy, 20.0F, 1509949439, -1, "Message", () -> {
            this.os.home();
            this.os.push(new ConversationView(this.os, uuid));
         });
      }
   }
}

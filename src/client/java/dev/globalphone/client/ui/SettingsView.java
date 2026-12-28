package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.BackendClient;
import dev.globalphone.core.BugReport;
import dev.globalphone.core.Model;
import dev.globalphone.core.Notifier;
import dev.globalphone.core.PhoneConfig;
import dev.globalphone.core.audio.Sounds;
import dev.globalphone.core.audio.ToneSynth;
import dev.globalphone.core.rtc.MediaEngine;
import dev.globalphone.core.rtc.RtcSession;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
final class SettingsView extends Form {
   SettingsView(PhoneOS os) {
      super(os);
   }

   @Override
   String title() {
      return "Settings";
   }

   @Override
   String backLabel() {
      return "Home";
   }

   private void reportBug() {
      this.os.showSheet(new PhoneOS.Sheet(
         Textures.Glyph.BUBBLE,
         "Copy Bug Report?",
         "It has the mod and game versions and the last lines of your game log, without chat. "
            + "Read it through before you send it.",
         "Copy",
         "Cancel",
         () -> {
            Minecraft mc = Minecraft.getInstance();
            MediaEngine media = this.phone.calls.media;
            String status = this.phone.online() ? "Connected" : this.phone.statusTitle() + ": " + this.phone.statusMessage();
            List<String> facts = List.of(
               "River " + version("clientcore") + " · Minecraft " + version("minecraft"),
               "Fabric Loader " + version("fabricloader") + " · Fabric API " + version("fabric-api"),
               "Java " + System.getProperty("java.version") + " · " + System.getProperty("os.name") + " " + System.getProperty("os.arch"),
               "Status " + status,
               "Voice and video " + (media.error() == null ? "ready" : media.error()),
               "Video " + this.phone.config.videoHeight + "p " + this.phone.config.videoFps + " fps"
            );
            Path log = FabricLoader.getInstance().getGameDir().resolve("logs").resolve("latest.log");
            mc.keyboardHandler.setClipboard(BugReport.build(facts, log, System.getProperty("user.home")));
            this.phone.notifier.post(Notifier.Kind.SYSTEM, "Bug report copied", "Paste it in your message.", null);
         },
         null
      ));
   }

   private static String version(String mod) {
      return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
   }

   @Override
   void rows() {
      Gfx g = this.g();
      Model.Profile me = this.phone.me;
      this.custom(
         52.0F,
         y -> {
            float w = this.width();
            if (me != null) {
               g.avatar(me.uuid, 22.0F, y + 8.0F, 36.0F, g.t.card);
               g.bold(me.username, 66.0F, y + 13.0F, g.t.text, 0.95F);
               g.text("Signed in with River", 66.0F, y + 27.0F, g.t.text2, 0.7F);
            } else {
               g.text(this.phone.statusTitle(), 22.0F, y + 21.0F, g.t.text2, 0.75F);
            }

            g.round(w - 48.0F, y + 6.0F, 28.0F, 11.0F, 5.5F, -24822);
            g.boldCentered("BETA", w - 34.0F, y + 8.5F, -1, 0.6F);

            g.hit(12.0F, y, w - 24.0F, 52.0F, () -> this.os.push(new SettingsView.GeneralPage(this.os)));
         }
      );
      if (!this.phone.online()) {
         this.footer(this.phone.statusMessage());
      }

      this.header(null);
      this.toggle("Do Not Disturb", this.phone.config.doNotDisturb, v -> this.set(c -> c.doNotDisturb = v));
      this.header(null);
      this.link(
         Textures.Glyph.SMILE,
         Theme.ACCENT,
         "Appearance",
         this.phone.config.darkMode ? "Dark" : "Light",
         () -> this.os.push(new SettingsView.AppearancePage(this.os))
      );
      this.link(Textures.Glyph.BUBBLE, -50384, "Notifications", null, () -> this.os.push(new SettingsView.NotificationsPage(this.os)));
      this.link(Textures.Glyph.SPEAKER, -53931, "Sounds & Audio", null, () -> this.os.push(new SettingsView.AudioPage(this.os)));
      this.link(Textures.Glyph.VIDEO, -13577896, "Video", null, () -> this.os.push(new SettingsView.FaceTimePage(this.os)));
      this.link(Textures.Glyph.BLOCK, -10593050, "Privacy & Security", null, () -> this.os.push(new SettingsView.PrivacyPage(this.os)));
      this.link(Textures.Glyph.GEAR, -7434605, "General", null, () -> this.os.push(new SettingsView.GeneralPage(this.os)));
      this.header(null);
      this.link(Textures.Glyph.BUBBLE, -13577896, "Report a Bug", null, this::reportBug);
      this.footer("Copies the version and the last lines of your game log, to paste in the River Discord.");
   }

   void set(SettingsView.Edit e) {
      e.apply(this.phone.config);
      this.phone.config.clamp();
      this.phone.config.save();
      PhoneOS.applyLook(this.phone.config);
   }

   static int indexOf(String[] arr, String v) {
      for (int i = 0; i < arr.length; i++) {
         if (arr[i].equals(v)) {
            return i;
         }
      }

      return 0;
   }

   @Environment(EnvType.CLIENT)
   static final class AppearancePage extends SettingsView.Page {
      AppearancePage(PhoneOS os) {
         super(os);
      }

      @Override
      String title() {
         return "Appearance";
      }

      @Override
      void rows() {
         PhoneConfig c = this.phone.config;
         this.lookRows();
         this.link(Textures.Glyph.CAMERA, Theme.ACCENT, "My Pictures", c.ownWallpaper ? "On" : null,
            () -> this.os.push(new PickView(this.os, "My Pictures", "Or drag a picture onto the game window", path -> {
               dev.globalphone.client.Wallpapers.set(this.phone, path);
               this.os.back();
            }, false)));
         if (c.ownWallpaper) {
            this.slider("Dim", c.wallpaperDim / 0.7F, v -> this.set(cc -> cc.wallpaperDim = (float)(v * 0.7)),
               Math.round(c.wallpaperDim * 100.0F) + "%");
            this.slider("Position", c.wallpaperShift, v -> this.set(cc -> cc.wallpaperShift = (float)v),
               c.wallpaperShift < 0.35F ? "Left" : (c.wallpaperShift > 0.65F ? "Right" : "Middle"));
         }

         this.header("Case");
         this.swatches(PhoneScreen.CASES, PhoneScreen.CASE_NAMES, c.caseColor, i -> this.set(cc -> cc.caseColor = i));
         this.header("Color");
         this.swatches(Theme.ACCENTS, Theme.ACCENT_NAMES, c.accent, i -> this.set(cc -> cc.accent = i));
         this.header("Home Screen");
         this.choice("Widget", new String[]{"Music", "World", "Off"}, c.homeWidget, i -> this.set(cc -> cc.homeWidget = i));
         this.choice("Clock", new String[]{"Large", "Small", "Off"}, c.clockStyle, i -> this.set(cc -> cc.clockStyle = i));
         this.choice("Icons", new String[]{"Rounded", "Circle", "Square"}, c.iconShape, i -> this.set(cc -> cc.iconShape = i));
         this.toggle("App Names", c.appNames, v -> this.set(cc -> cc.appNames = v));
         this.toggle("12-Hour Clock", c.clock12, v -> this.set(cc -> cc.clock12 = v));
         this.header("Display");
         this.slider("Phone Size", (c.uiScale - 0.7F) / 0.6F, v -> this.set(cc -> cc.uiScale = (float)(0.7 + v * 0.6)), Math.round(c.uiScale * 100.0F) + "%");
         this.toggle("Animations", c.animations, v -> this.set(cc -> cc.animations = v));
         this.toggle("Phone During Calls", c.showCallPip, v -> this.set(cc -> cc.showCallPip = v));
         this.toggle("Hold It In Your Hand", c.phoneInHand, v -> this.set(cc -> cc.phoneInHand = v));
         this.choice("Hand", new String[]{"Right", "Left"}, dev.globalphone.client.PhoneHand.shownHand(), i -> this.set(cc -> cc.phoneHand = i + 1));
         this.toggle("Show Friends My Phone", c.showFriends, v -> this.set(cc -> cc.showFriends = v));
         this.footer("During a call your phone stays out while you move. Off, or in third person, it sits on the right of the screen.");
      }

      private void swatches(int[] colors, String[] names, int index, java.util.function.IntConsumer pick) {
         this.custom(44.0F, y -> {
            Gfx g = this.g();
            float cell = (this.width() - 32.0F) / colors.length;
            for (int i = 0; i < colors.length; i++) {
               float cx = 16.0F + cell * i + cell / 2.0F;
               int chosen = i;
               if (i == index) {
                  g.circle(cx, y + 17.0F, 10.0F, g.t.text);
                  g.circle(cx, y + 17.0F, 9.0F, g.t.card);
               }

               g.circle(cx, y + 17.0F, 7.5F, colors[i]);
               g.textCentered(g.ellipsize(names[i], cell, 0.48F), cx, y + 32.0F, g.t.text2, 0.48F);
               g.hit(cx - cell / 2.0F, y, cell, 44.0F, () -> pick.accept(chosen));
            }
         });
      }
   }

   @Environment(EnvType.CLIENT)
   static final class AudioPage extends SettingsView.Page {
      private List<String> mics = List.of();
      private List<String> speakers = List.of();
      private boolean loaded;

      AudioPage(PhoneOS os) {
         super(os);
      }

      @Override
      public void onShow() {
         MediaEngine media = this.phone.calls.media;
         CompletableFuture.runAsync(() -> {
            List<String> m = media.microphones();
            List<String> s = media.speakers();
            this.phone.clientThread.execute(() -> {
               this.mics = m;
               this.speakers = s;
               this.loaded = true;
            });
         });
      }

      @Override
      String title() {
         return "Sounds & Audio";
      }

      @Override
      void rows() {
         PhoneConfig c = this.phone.config;
         this.header("Ringtone");
         this.choice("Ringtone", ToneSynth.RINGTONES, c.ringtone, i -> {
            this.set(cc -> cc.ringtone = i);
            this.phone.sounds.preview(Sounds.Sound.RINGTONE, i);
         });
         this.slider("Ringtone Volume", c.ringtoneVolume, v -> this.set(cc -> cc.ringtoneVolume = (float)v), Math.round(c.ringtoneVolume * 100.0F) + "%");
         this.button("Preview Ringtone", Theme.ACCENT, () -> this.phone.sounds.preview(Sounds.Sound.RINGTONE, c.ringtone));
         this.header("Calls");
         this.slider("Call Volume", c.callVolume / 2.0F, v -> {
            this.set(cc -> cc.callVolume = (float)(v * 2.0));
            this.phone.calls.applyCallVolume();
         }, Math.round(c.callVolume * 100.0F) + "%");
         this.device("Microphone", this.mics, c.microphone, v -> this.set(cc -> cc.microphone = v));
         this.device("Speaker", this.speakers, c.speaker, v -> this.set(cc -> cc.speaker = v));
         this.toggle("Noise Suppression", c.noiseSuppression, v -> this.set(cc -> cc.noiseSuppression = v));
         this.toggle("Echo Cancellation", c.echoCancellation, v -> this.set(cc -> cc.echoCancellation = v));
         String err = this.phone.calls.media.error();
         this.footer(
            err != null
               ? "Voice is unavailable: " + err
               : (
                  !this.loaded
                     ? "Looking for audio devices…"
                     : "Device and processing changes apply from the next call. Voice audio is sent directly to the other player, encrypted (DTLS-SRTP), and is never recorded."
               )
         );
      }
   }

   @Environment(EnvType.CLIENT)
   interface Edit {
      void apply(PhoneConfig var1);
   }

   @Environment(EnvType.CLIENT)
   static final class FaceTimePage extends SettingsView.Page {
      private static final String[] QUALITY = new String[]{"240p", "360p", "480p", "720p"};
      private static final int[] HEIGHTS = new int[]{240, 360, 480, 720};
      private static final String[] FPS = new String[]{"10 fps", "15 fps", "20 fps", "30 fps"};
      private static final int[] FPS_V = new int[]{10, 15, 20, 30};
      FaceTimePage(PhoneOS os) {
         super(os);
      }

      @Override
      String title() {
         return "Video";
      }

      @Override
      void rows() {
         PhoneConfig c = this.phone.config;
         this.header("Video");
         this.toggle("Video On When Calls Start", c.cameraOnForCalls, v -> this.set(cc -> cc.cameraOnForCalls = v));
         this.footer("Your friend sees what you see in game, without your HUD, chat or this phone. Flip shows your character instead.");
         this.header("Quality");
         int qi = 1;

         for (int i = 0; i < HEIGHTS.length; i++) {
            if (HEIGHTS[i] == c.videoHeight) {
               qi = i;
            }
         }

         this.choice("Resolution", QUALITY, qi, ix -> this.set(cc -> cc.videoHeight = HEIGHTS[ix]));
         int fi = 2;

         for (int ix = 0; ix < FPS_V.length; ix++) {
            if (FPS_V[ix] == c.videoFps) {
               fi = ix;
            }
         }

         this.choice("Frame Rate", FPS, fi, ix -> this.set(cc -> cc.videoFps = FPS_V[ix]));
         this.footer("Higher settings look sharper but use more bandwidth and CPU. WebRTC lowers quality automatically on slow connections.");
         this.header("Permissions");
         this.button(
            c.microphonePermission ? "Revoke Microphone Access" : "Microphone: Not Allowed Yet",
            -47814,
            c.microphonePermission ? () -> this.set(cc -> cc.microphonePermission = false) : null
         );
         this.button(
            c.gameCapturePermission ? "Revoke Minecraft View Sharing" : "Minecraft View: Not Allowed Yet",
            -47814,
            c.gameCapturePermission ? () -> this.set(cc -> cc.gameCapturePermission = false) : null
         );
         this.footer("You're asked again before the next call that needs a revoked permission.");
      }
   }

   @Environment(EnvType.CLIENT)
   static final class GeneralPage extends SettingsView.Page {
      GeneralPage(PhoneOS os) {
         super(os);
      }

      @Override
      String title() {
         return "General";
      }

      @Override
      void rows() {
         Model.Profile me = this.phone.me;
         this.header("About");
         this.info("Name", me != null ? me.username : "—");
         this.info("River Version", version("clientcore"));
         this.info("Status", this.phone.online() ? "Connected" : this.phone.statusTitle());
         if (!this.phone.online()) {
            this.footer(this.phone.statusMessage());
         }

         this.header("Diagnostics");
         MediaEngine media = this.phone.calls.media;
         this.info("Voice & Video Engine", media.error() == null ? "WebRTC ready" : "Unavailable");
         if (media.error() != null) {
            this.footer(media.error());
         }

         this.info("Contacts / Blocked", this.phone.contacts.size() + " / " + this.phone.blocks.size());
         if (this.phone.calls.inCall()) {
            RtcSession s = this.phone.calls.session();
            this.info("Call", this.phone.calls.phase().name().toLowerCase() + (s != null && s.rttMs() >= 0L ? " · " + s.rttMs() + " ms" : ""));
         }

         this.header(null);
         this.button("Reconnect Now", Theme.ACCENT, () -> this.phone.backend.reconnectNow());
      }
   }

   @Environment(EnvType.CLIENT)
   static final class NotificationsPage extends SettingsView.Page {
      NotificationsPage(PhoneOS os) {
         super(os);
      }

      @Override
      String title() {
         return "Notifications";
      }

      @Override
      void rows() {
         PhoneConfig c = this.phone.config;
         this.header(null);
         this.toggle("Allow Notifications", c.notifications, v -> this.set(cc -> cc.notifications = v));
         this.toggle("Do Not Disturb", c.doNotDisturb, v -> this.set(cc -> cc.doNotDisturb = v));
         this.footer("Do Not Disturb silences banners, message sounds and the ringtone. Calls still show on the phone and in the call banner, silently.");
         this.header("Banners");
         this.toggle("Show Previews", c.notificationPreviews, v -> this.set(cc -> cc.notificationPreviews = v));
         this.toggle("Contact Online Alerts", c.contactOnlineAlerts, v -> this.set(cc -> cc.contactOnlineAlerts = v));
         this.header("Sound");
         this.choice("Message Sound", ToneSynth.NOTIFICATION_SOUNDS, c.notificationSound, i -> {
            this.set(cc -> cc.notificationSound = i);
            this.phone.sounds.preview(Sounds.Sound.MESSAGE, i);
         });
         this.slider("Volume", c.notificationVolume, v -> this.set(cc -> cc.notificationVolume = (float)v), Math.round(c.notificationVolume * 100.0F) + "%");
         this.button("Play Test Sound", Theme.ACCENT, () -> this.phone.sounds.preview(Sounds.Sound.MESSAGE, c.notificationSound));
      }
   }

   @Environment(EnvType.CLIENT)
   abstract static class Page extends Form {
      Page(PhoneOS os) {
         super(os);
      }

      void lookRows() {
         PhoneConfig c = this.phone.config;
         Gfx g = this.g();
         this.header("Theme");
         this.custom(78.0F, y -> {
            float w = this.width();
            float half = (w - 24.0F) / 2.0F;

            for (int i = 0; i < 2; i++) {
               boolean dark = i == 1;
               float cx = 12.0F + half * i + half / 2.0F;
               g.tex(Textures.wallpaper(c.wallpaper, dark), cx - 15.0F, y + 8.0F, 30.0F, 46.0F, 270, 540, -1);
               g.round(cx - 11.0F, y + 30.0F, 22.0F, 4.0F, 2.0F, dark ? -13882322 : -1);
               g.round(cx - 11.0F, y + 37.0F, 16.0F, 4.0F, 2.0F, dark ? -13882322 : -1);
               g.textCentered(dark ? "Dark" : "Light", cx, y + 58.0F, g.t.text, 0.7F);
               boolean sel = c.darkMode == dark;
               g.circle(cx, y + 70.0F, 4.5F, sel ? Theme.ACCENT : g.t.text3);
               if (sel) {
                  g.glyph(Textures.Glyph.CHECK, cx - 3.0F, y + 67.0F, 6.0F, -1);
               } else {
                  g.circle(cx, y + 70.0F, 3.5F, g.t.card);
               }

               g.hit(cx - half / 2.0F, y, half, 78.0F, () -> this.set(cc -> cc.darkMode = dark));
            }
         });
         this.header("Wallpaper");
         this.custom(64.0F, y -> {
            float w = this.width();
            int n = 6;
            float cw = (w - 24.0F - 16.0F) / n;

            for (int i = 0; i < n; i++) {
               float x = 20.0F + i * cw;
               int idx = i;
               g.tex(Textures.wallpaper(i, c.darkMode), x + 2.0F, y + 6.0F, cw - 4.0F, 40.0F, 270, 540, -1);
               if (i == c.wallpaper && !c.ownWallpaper) {
                  g.rect(x + 1.0F, y + 5.0F, cw - 2.0F, 1.0F, Theme.ACCENT);
                  g.rect(x + 1.0F, y + 46.0F, cw - 2.0F, 1.0F, Theme.ACCENT);
                  g.rect(x + 1.0F, y + 5.0F, 1.0F, 42.0F, Theme.ACCENT);
                  g.rect(x + cw - 2.0F, y + 5.0F, 1.0F, 42.0F, Theme.ACCENT);
               }

               g.textCentered(g.ellipsize(Textures.WALLPAPER_NAMES[i], cw, 0.5F), x + cw / 2.0F, y + 51.0F, g.t.text2, 0.5F);
               g.hit(x, y, cw, 64.0F, () -> this.set(cc -> {
                  cc.wallpaper = idx;
                  cc.ownWallpaper = false;
               }));
            }
         });
      }

      void device(String label, List<String> list, String current, Consumer<String> set) {
         List<String> opts = new ArrayList<>();
         opts.add("System Default");
         opts.addAll(list);
         String[] arr = opts.toArray(new String[0]);
         int idx = current != null && !current.isEmpty() ? Math.max(0, opts.indexOf(current)) : 0;
         if (idx == 0 && current != null && !current.isEmpty()) {
            opts.add(current + " (missing)");
            arr = opts.toArray(new String[0]);
            idx = arr.length - 1;
         }

         String[] fa = arr;
         this.choice(label, arr, idx, i -> set.accept(i != 0 && !fa[i].endsWith(" (missing)") ? fa[i] : (i == 0 ? "" : current)));
      }

      void set(SettingsView.Edit e) {
         e.apply(this.phone.config);
         this.phone.config.clamp();
         this.phone.config.save();
         PhoneOS.applyLook(this.phone.config);
      }
   }

   @Environment(EnvType.CLIENT)
   static final class PrivacyPage extends SettingsView.Page {
      PrivacyPage(PhoneOS os) {
         super(os);
      }

      @Override
      String title() {
         return "Privacy & Security";
      }

      @Override
      void rows() {
         this.header("Blocked (" + this.phone.blocks.size() + ")");
         if (this.phone.blocks.isEmpty()) {
            this.info("No one", "");
         }

         for (String uuid : new ArrayList<>(this.phone.blocks)) {
            Model.Profile p = this.phone.profile(uuid);
            this.link(Textures.Glyph.PERSON, -7434605, p.username, "Unblock", () -> this.phone.unblock(uuid));
         }

         this.footer("Blocking here is the same as blocking in River's friends screen.");
         this.header("Messages");
         this.info("Encryption", "End-to-end");
         this.footer("For messages, photos and voice messages with friends on River 0.3.5.1 or newer. If one of you reports the chat, River's team can read all of it, including edited and deleted messages.");
         this.header("Calls");
         this.info("Who Can Call", "Friends");
         this.info("Encryption", "DTLS-SRTP");
         this.footer("Calls connect your game straight to your friend's, so they can see your IP address. They are never recorded or stored.");
      }
   }
}

package dev.globalphone.client.ui;

import dev.globalphone.client.Theme;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.core.PhoneConfig;
import dev.globalphone.core.audio.DeviceTest;
import dev.globalphone.core.rtc.MediaEngine;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** The first time the phone is opened: a welcome, then its look, microphone, speaker and video. */
@Environment(EnvType.CLIENT)
final class SetupView extends SettingsView.Page {
   private static final String[] TITLES = new String[]{"Welcome", "Choose a Look", "Microphone", "Speaker", "Video"};
   private static final String[] ABOUT = new String[]{
      "",
      "Light or dark, and your wallpaper.",
      "Pick your mic and check it hears you.",
      "Pick where you hear your friends.",
      "What your friend sees in a video call."
   };
   private static final int STEPS = TITLES.length - 1;
   /** 0 is the welcome page; the steps count from 1. */
   private final int step;
   private List<String> mics = List.of();
   private List<String> speakers = List.of();
   private DeviceTest.Meter meter;
   private boolean shown;

   SetupView(PhoneOS os, int step) {
      super(os);
      this.step = step;
   }

   @Override
   public void onShow() {
      this.shown = true;
      MediaEngine media = this.phone.calls.media;
      CompletableFuture.runAsync(() -> {
         List<String> m = media.microphones();
         List<String> s = media.speakers();
         this.phone.clientThread.execute(() -> {
            this.mics = m;
            this.speakers = s;
         });
      });
   }

   @Override
   public void onHide() {
      this.shown = false;
      this.stopMeter();
   }

   private void stopMeter() {
      if (this.meter != null) {
         this.meter.close();
         this.meter = null;
      }
   }

   @Override
   String title() {
      return TITLES[this.step];
   }

   private void finish() {
      this.set(c -> c.setupDone = true);
      this.os.home();
   }

   @Override
   float topSpace() {
      return this.step == 0 ? 30.0F : 100.0F;
   }

   @Override
   float bottomSpace() {
      return this.step == 0 ? 82.0F : 66.0F;
   }

   @Override
   void chrome(Gfx g, float w, float h) {
      if (this.step == 0) {
         this.bigButton(g, w, h - 80.0F, "Get Started", () -> this.os.push(new SetupView(this.os, 1)));
         g.textCentered("Skip for now", w / 2.0F, h - 34.0F, g.t.text2, 0.75F);
         g.hit(w / 2.0F - 40.0F, h - 40.0F, 80.0F, 18.0F, this::finish);
         return;
      }

      g.glyph(Textures.Glyph.BACK, 12.0F, 28.0F, 9.0F, Theme.ACCENT);
      g.text("Back", 22.0F, 29.0F, Theme.ACCENT, 0.8F);
      g.hit(8.0F, 24.0F, 44.0F, 18.0F, this.os::back);
      g.textRight("Step " + this.step + " of " + STEPS, w - 14.0F, 29.0F, g.t.text2, 0.75F);
      g.boldCentered(TITLES[this.step], w / 2.0F, 48.0F, g.t.text, 1.35F);
      // One bar for each step, filled up to this one.
      float gap = 4.0F;
      float bar = (w - 32.0F - gap * (STEPS - 1)) / STEPS;

      for (int i = 0; i < STEPS; i++) {
         g.round(16.0F + i * (bar + gap), 68.0F, bar, 4.0F, 2.0F, i < this.step ? Theme.ACCENT : (g.t.dark ? -13027011 : -2894893));
      }

      g.textCentered(g.ellipsize(ABOUT[this.step], w - 20.0F, 0.68F), w / 2.0F, 82.0F, g.t.text2, 0.68F);
      boolean last = this.step == STEPS;
      this.bigButton(g, w, h - 58.0F, last ? "Finish Setup" : "Continue", () -> {
         if (last) {
            this.finish();
         } else {
            this.os.push(new SetupView(this.os, this.step + 1));
         }
      });
   }

   private void bigButton(Gfx g, float w, float y, String label, Runnable action) {
      float x = 16.0F;
      float width = w - 32.0F;
      g.round(x, y, width, 34.0F, 11.0F, g.hover(x, y, width, 34.0F) ? Theme.mix(Theme.ACCENT, -16777216, 0.2F) : Theme.ACCENT);
      g.boldCentered(label, w / 2.0F, y + 13.0F, -1, 0.95F);
      g.hit(x, y, width, 34.0F, action);
   }

   @Override
   void rows() {
      switch (this.step) {
         case 0 -> this.welcome();
         case 1 -> this.lookRows();
         case 2 -> this.microphone();
         case 3 -> this.speaker();
         default -> this.video();
      }
   }

   private void welcome() {
      this.plain(260.0F, y -> {
         Gfx g = this.g();
         float middle = this.width() / 2.0F;
         g.circle(middle, y + 46.0F, 30.0F, Theme.ACCENT);
         g.glyph(Textures.Glyph.PHONE, middle - 15.0F, y + 31.0F, 30.0F, -1);
         g.boldCentered("Set up your phone", middle, y + 92.0F, g.t.text, 1.35F);
         g.textCentered(STEPS + " quick steps", middle, y + 114.0F, g.t.text2, 0.75F);

         for (int i = 1; i <= STEPS; i++) {
            float row = y + 128.0F + (i - 1) * 26.0F;
            g.round(28.0F, row, this.width() - 56.0F, 22.0F, 7.0F, g.t.card);
            g.circle(42.0F, row + 11.0F, 7.0F, Theme.ACCENT);
            g.boldCentered(String.valueOf(i), 42.0F, row + 8.0F, -1, 0.7F);
            g.text(TITLES[i], 56.0F, row + 7.5F, g.t.text, 0.78F);
         }
      });
   }

   private void microphone() {
      PhoneConfig c = this.phone.config;
      this.header("Microphone");
      this.toggle("Allow Microphone", c.microphonePermission, v -> this.set(cc -> cc.microphonePermission = v));
      this.device("Microphone", this.mics, c.microphone, v -> this.set(cc -> cc.microphone = v));
      if (!c.microphonePermission) {
         this.stopMeter();
         this.footer("The microphone is only used during calls you start or answer.");
         return;
      }

      String chosen = c.microphone == null ? "" : c.microphone;
      if (this.shown && (this.meter == null || !this.meter.device.equals(chosen) || this.meter.closed() && !this.meter.failed())) {
         this.stopMeter();
         this.meter = new DeviceTest.Meter(chosen);
      }

      float level = this.meter == null ? 0.0F : this.meter.level();
      this.custom(24.0F, y -> {
         Gfx g = this.g();
         float w = this.width() - 44.0F;
         g.round(22.0F, y + 9.0F, w, 6.0F, 3.0F, g.t.dark ? -13027011 : -1842200);
         g.round(22.0F, y + 9.0F, Math.max(6.0F, w * level), 6.0F, 3.0F, -13577896);
      });
      this.footer(this.meter != null && this.meter.failed() ? "This microphone could not be opened. Pick another one." : "Say something. The bar should move.");
   }

   private void speaker() {
      PhoneConfig c = this.phone.config;
      this.header("Speaker");
      this.device("Speaker", this.speakers, c.speaker, v -> this.set(cc -> cc.speaker = v));
      this.button("Play a Test Sound", Theme.ACCENT, () -> DeviceTest.chime(c.speaker, c.callVolume));
      this.footer("If you do not hear it, pick another speaker.");
   }

   private void video() {
      PhoneConfig c = this.phone.config;
      this.header("Video Calls");
      this.toggle("Allow Sharing Your View", c.gameCapturePermission, v -> this.set(cc -> cc.gameCapturePermission = v));
      this.footer("Your friend sees your game, without your HUD, chat or phone. Flip shows your character instead.");
   }
}

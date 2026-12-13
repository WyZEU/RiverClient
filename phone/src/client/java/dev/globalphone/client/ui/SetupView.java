package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.VideoTexture;
import dev.globalphone.core.PhoneConfig;
import dev.globalphone.core.audio.DeviceTest;
import dev.globalphone.core.rtc.CameraPreview;
import dev.globalphone.core.rtc.MediaEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** The first time the phone is opened: its look, then the microphone, speaker and camera. */
@Environment(EnvType.CLIENT)
final class SetupView extends SettingsView.Page {
   private static final String[] TITLES = new String[]{"Look", "Microphone", "Speaker", "Camera"};
   private static final String[] SOURCES = new String[]{"What You See", "Webcam"};
   private final int step;
   private final VideoTexture picture = new VideoTexture("setup_camera");
   private List<String> mics = List.of();
   private List<String> speakers = List.of();
   private List<String> cameras = List.of();
   private DeviceTest.Meter meter;
   private CameraPreview preview;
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
         List<String> c = media.cameras();
         this.phone.clientThread.execute(() -> {
            this.mics = m;
            this.speakers = s;
            this.cameras = c;
         });
      });
   }

   @Override
   public void onHide() {
      this.shown = false;
      this.stopMeter();
      this.stopPreview();
   }

   private void stopMeter() {
      if (this.meter != null) {
         this.meter.close();
         this.meter = null;
      }
   }

   private void stopPreview() {
      if (this.preview != null) {
         this.preview.close();
         this.preview = null;
      }
   }

   @Override
   String title() {
      return TITLES[this.step];
   }

   @Override
   String backLabel() {
      return this.step == 0 ? "Home" : "Back";
   }

   private void finish() {
      this.set(c -> c.setupDone = true);
      this.os.home();
   }

   @Override
   void rows() {
      this.footer("Set up your phone. Step " + (this.step + 1) + " of " + TITLES.length + ". You can change all of this later in Settings.");
      switch (this.step) {
         case 0 -> this.lookRows();
         case 1 -> this.microphone();
         case 2 -> this.speaker();
         default -> this.camera();
      }

      this.header(null);
      boolean last = this.step == TITLES.length - 1;
      this.button(last ? "Done" : "Next", -16087809, () -> {
         if (last) {
            this.finish();
         } else {
            this.os.push(new SetupView(this.os, this.step + 1));
         }
      });
      if (this.step == 0) {
         this.button("Skip Setup", this.g().t.text2, this::finish);
      }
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
      this.button("Play a Test Sound", -16087809, () -> DeviceTest.chime(c.speaker, c.callVolume));
      this.footer("If you do not hear it, pick another speaker.");
   }

   private void camera() {
      PhoneConfig c = this.phone.config;
      boolean webcam = "webcam".equals(c.videoSource);
      this.header("Video Calls");
      this.choice("Your Friend Sees", SOURCES, webcam ? 1 : 0, i -> this.set(cc -> cc.videoSource = i == 1 ? "webcam" : "minecraft"));
      if (!webcam) {
         this.stopPreview();
         this.toggle("Allow Sharing Your View", c.gameCapturePermission, v -> this.set(cc -> cc.gameCapturePermission = v));
         this.footer("Your friend sees your game, without your HUD, chat or phone. Flip shows your character instead.");
         return;
      }

      this.toggle("Allow Camera", c.cameraPermission, v -> this.set(cc -> cc.cameraPermission = v));
      List<String> names = new ArrayList<>(this.cameras);
      this.device("Camera", names, c.camera, v -> this.set(cc -> cc.camera = v));
      if (!c.cameraPermission) {
         this.stopPreview();
         this.footer("Allow the camera to see the picture here.");
         return;
      }

      String chosen = c.camera == null ? "" : c.camera;
      if (this.shown && (this.preview == null || !this.preview.device.equals(chosen))) {
         this.stopPreview();
         this.preview = new CameraPreview(this.phone.calls.media, c);
      }

      boolean live = this.preview != null && this.picture.update(this.preview.frames);
      this.custom(110.0F, y -> {
         Gfx g = this.g();
         float w = this.width() - 44.0F;
         g.round(22.0F, y + 6.0F, w, 98.0F, 8.0F, -16777216);
         if (live) {
            this.picture.drawCover(g, 22.0F, y + 6.0F, w, 98.0F, true);
         }
      });
      this.footer(this.preview != null && this.preview.error() != null ? this.preview.error() : "Only you see this.");
   }
}

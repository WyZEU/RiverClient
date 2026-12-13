package dev.globalphone.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class PhoneConfig {
   /** The beta server. Put your domain here before building a release. */
   public static final String DEFAULT_BACKEND_URL = "https://phone.example.com";
   private static final String OLD_DEFAULT_URL = "http://localhost:8080";
   public String backendUrl = DEFAULT_BACKEND_URL;
   public int configVersion = 0;
   public boolean betaNoticeShown = false;
   public boolean betaNoticeAccepted = false;
   public boolean setupDone = false;
   public boolean darkMode = true;
   public int wallpaper = 0;
   public float uiScale = 1.0F;
   public boolean animations = true;
   public boolean showCallPip = true;
   public boolean phoneInHand = true;
   public boolean notifications = true;
   public boolean doNotDisturb = false;
   public boolean notificationPreviews = true;
   public boolean contactOnlineAlerts = true;
   public int notificationSound = 0;
   public float notificationVolume = 0.7F;
   public int ringtone = 0;
   public float ringtoneVolume = 0.8F;
   public float callVolume = 1.0F;
   public String microphone = "";
   public String speaker = "";
   public boolean noiseSuppression = true;
   public boolean echoCancellation = true;
   public String videoSource = "minecraft";
   public String camera = "";
   public int videoHeight = 360;
   public int videoFps = 20;
   public boolean cameraOnForCalls = true;
   public boolean microphonePermission = false;
   public boolean cameraPermission = false;
   public boolean gameCapturePermission = false;
   private transient Path path;

   public static PhoneConfig load(Path path) {
      PhoneConfig cfg = null;

      try {
         if (Files.exists(path)) {
            cfg = Json.GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), PhoneConfig.class);
         }
      } catch (Exception var3) {
         System.err.println("[GlobalPhone] Could not read " + path + ", using defaults: " + var3);
      }

      if (cfg == null) {
         cfg = new PhoneConfig();
      }

      cfg.path = path;
      cfg.clamp();
      cfg.save();
      return cfg;
   }

   public void clamp() {
      this.uiScale = Math.max(0.7F, Math.min(1.3F, this.uiScale));
      this.notificationVolume = Math.max(0.0F, Math.min(1.0F, this.notificationVolume));
      this.ringtoneVolume = Math.max(0.0F, Math.min(1.0F, this.ringtoneVolume));
      this.callVolume = Math.max(0.0F, Math.min(2.0F, this.callVolume));
      if (this.videoHeight != 240 && this.videoHeight != 360 && this.videoHeight != 480 && this.videoHeight != 720) {
         this.videoHeight = 360;
      }

      if (this.videoFps < 5 || this.videoFps > 30) {
         this.videoFps = 20;
      }

      if (!"minecraft".equals(this.videoSource) && !"webcam".equals(this.videoSource)) {
         this.videoSource = "minecraft";
      }

      if (this.backendUrl == null || this.backendUrl.isBlank()) {
         this.backendUrl = DEFAULT_BACKEND_URL;
      }

      this.backendUrl = this.backendUrl.trim().replaceAll("/+$", "");

      // 1.0.0 saved its own default into the config; that is not a choice to keep.
      if (this.configVersion < 1) {
         if (OLD_DEFAULT_URL.equals(this.backendUrl)) {
            this.backendUrl = DEFAULT_BACKEND_URL;
         }

         this.configVersion = 1;
      }
   }

   public synchronized void save() {
      if (this.path != null) {
         try {
            Files.createDirectories(this.path.getParent());
            Path tmp = this.path.resolveSibling(this.path.getFileName() + ".tmp");
            Files.writeString(tmp, Json.GSON.toJson(this), StandardCharsets.UTF_8);
            Files.move(tmp, this.path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (IOException var2) {
            System.err.println("[GlobalPhone] Could not save config: " + var2);
         }
      }
   }

   public int videoWidth() {
      return Math.round(this.videoHeight * 16.0F / 9.0F) & -2;
   }
}

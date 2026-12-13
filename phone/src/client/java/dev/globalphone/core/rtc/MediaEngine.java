package dev.globalphone.core.rtc;

import dev.globalphone.core.PhoneConfig;
import dev.onvoid.webrtc.PeerConnectionFactory;
import dev.onvoid.webrtc.media.MediaDevices;
import dev.onvoid.webrtc.media.audio.AudioDevice;
import dev.onvoid.webrtc.media.audio.AudioDeviceModule;
import dev.onvoid.webrtc.media.audio.AudioDeviceModuleBase;
import dev.onvoid.webrtc.media.audio.HeadlessAudioDeviceModule;
import dev.onvoid.webrtc.media.video.VideoDevice;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class MediaEngine {
   private final MediaEngine.AudioMode audioMode;
   final ExecutorService rtc = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "GlobalPhone-RTC");
      t.setDaemon(true);
      return t;
   });
   // Device queries never run on the caller's thread. On Windows, Minecraft's render thread is a
   // COM single-threaded apartment, where WebRTC fails with "Invalid COM thread model change".
   private final ExecutorService devices = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "GlobalPhone-Devices");
      t.setDaemon(true);
      return t;
   });
   private PeerConnectionFactory factory;
   private AudioDeviceModuleBase adm;
   private String admKey;
   private String error;
   private boolean nativeChecked;

   public MediaEngine(MediaEngine.AudioMode audioMode) {
      this.audioMode = audioMode;
   }

   public MediaEngine.AudioMode audioMode() {
      return this.audioMode;
   }

   public synchronized boolean available() {
      if (!this.nativeChecked) {
         this.nativeChecked = true;

         try {
            this.query(MediaDevices::getAudioCaptureDevices);
         } catch (Throwable var2) {
            this.error = "WebRTC native library failed to load on " + System.getProperty("os.name") + "/" + System.getProperty("os.arch") + ": " + var2;
         }
      }

      return this.error == null;
   }

   private <T> T query(Callable<T> what) throws Throwable {
      try {
         return this.devices.submit(what).get(10L, TimeUnit.SECONDS);
      } catch (ExecutionException e) {
         throw e.getCause();
      }
   }

   public synchronized String error() {
      return this.error;
   }

   synchronized PeerConnectionFactory factory(PhoneConfig cfg) {
      if (!this.available()) {
         throw new IllegalStateException(this.error);
      } else {
         String key = this.audioMode + "|" + cfg.microphone + "|" + cfg.speaker;
         if (this.factory != null && key.equals(this.admKey)) {
            return this.factory;
         } else {
            this.disposeFactory();
            if (this.audioMode == MediaEngine.AudioMode.HEADLESS) {
               this.adm = new HeadlessAudioDeviceModule();
            } else {
               AudioDeviceModule real = new AudioDeviceModule();
               AudioDevice mic = find(real.getRecordingDevices(), cfg.microphone);
               AudioDevice spk = find(real.getPlayoutDevices(), cfg.speaker);
               if (mic != null) {
                  real.setRecordingDevice(mic);
               }

               if (spk != null) {
                  real.setPlayoutDevice(spk);
               }

               this.adm = real;
            }

            this.factory = new PeerConnectionFactory(this.adm);
            this.admKey = key;
            return this.factory;
         }
      }
   }

   private static AudioDevice find(List<AudioDevice> list, String name) {
      if (name != null && !name.isEmpty()) {
         for (AudioDevice d : list) {
            if (name.equals(d.getName())) {
               return d;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private void disposeFactory() {
      if (this.factory != null) {
         try {
            this.factory.dispose();
         } catch (Throwable var3) {
         }
      }

      if (this.adm != null) {
         try {
            this.adm.dispose();
         } catch (Throwable var2) {
         }
      }

      this.factory = null;
      this.adm = null;
   }

   public synchronized void shutdown() {
      this.rtc.execute(this::disposeFactory);
      this.rtc.shutdown();
      this.devices.shutdown();
   }

   public List<String> microphones() {
      List<String> out = new ArrayList<>();
      if (!this.available()) {
         return out;
      } else {
         try {
            for (AudioDevice d : this.query(MediaDevices::getAudioCaptureDevices)) {
               out.add(d.getName());
            }
         } catch (Throwable var4) {
         }

         return out;
      }
   }

   public List<String> speakers() {
      List<String> out = new ArrayList<>();
      if (!this.available()) {
         return out;
      } else {
         try {
            for (AudioDevice d : this.query(MediaDevices::getAudioRenderDevices)) {
               out.add(d.getName());
            }
         } catch (Throwable var4) {
         }

         return out;
      }
   }

   public List<String> cameras() {
      List<String> out = new ArrayList<>();
      if (!this.available()) {
         return out;
      } else {
         try {
            for (VideoDevice d : this.query(MediaDevices::getVideoCaptureDevices)) {
               out.add(d.getName());
            }
         } catch (Throwable var4) {
         }

         return out;
      }
   }

   static VideoDevice camera(String name) {
      List<VideoDevice> list = MediaDevices.getVideoCaptureDevices();
      if (list.isEmpty()) {
         return null;
      } else {
         if (name != null && !name.isEmpty()) {
            for (VideoDevice d : list) {
               if (name.equals(d.getName())) {
                  return d;
               }
            }
         }

         return list.get(0);
      }
   }

   public static enum AudioMode {
      DEVICES,
      HEADLESS;
   }
}

package dev.globalphone.core.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

/** The microphone level and speaker sound the first-time setup tries the chosen devices with. */
public final class DeviceTest {
   private static final AudioFormat FORMAT = new AudioFormat(44100.0F, 16, 1, true, false);

   private DeviceTest() {
   }

   /** Java's name for a device the call engine lists; null for the system default. */
   private static Mixer.Info find(String device, Class<?> lines) {
      if (device == null || device.isEmpty()) {
         return null;
      }

      for (Mixer.Info info : AudioSystem.getMixerInfo()) {
         // Windows cuts Java's names short, so either may be the start of the other.
         if ((device.startsWith(info.getName()) || info.getName().startsWith(device))
            && AudioSystem.getMixer(info).isLineSupported(new Line.Info(lines))) {
            return info;
         }
      }

      return null;
   }

   /** A short two-note chime on the chosen speaker. */
   public static void chime(String speaker, float volume) {
      Thread thread = new Thread(() -> {
         try {
            int samples = 26460;
            byte[] pcm = new byte[samples * 2];
            for (int i = 0; i < samples; i++) {
               double hz = i < samples / 2 ? 660.0 : 880.0;
               double fade = Math.min(1.0, Math.min(i % (samples / 2), samples / 2 - i % (samples / 2)) / 600.0);
               int value = (int)(Math.sin(i * 2.0 * Math.PI * hz / 44100.0) * fade * 9000.0 * Math.max(0.0F, Math.min(1.0F, volume)));
               pcm[2 * i] = (byte)value;
               pcm[2 * i + 1] = (byte)(value >> 8);
            }

            Mixer.Info mixer = find(speaker, Clip.class);
            Clip clip = mixer == null ? AudioSystem.getClip() : AudioSystem.getClip(mixer);
            clip.addLineListener(event -> {
               if (event.getType() == LineEvent.Type.STOP) {
                  clip.close();
               }
            });
            clip.open(FORMAT, pcm, 0, pcm.length);
            clip.start();
         } catch (LinkageError | Exception error) {
            System.err.println("[GlobalPhone] speaker test failed: " + error);
         }
      }, "globalphone-chime");
      thread.setDaemon(true);
      thread.start();
   }

   /** Listens to one microphone for as long as its level is being looked at. */
   public static final class Meter implements AutoCloseable {
      public final String device;
      private volatile boolean closed;
      private volatile boolean failed;
      private volatile float level;
      private volatile long readAt = System.currentTimeMillis();

      public Meter(String device) {
         this.device = device;
         Thread thread = new Thread(this::listen, "globalphone-mic-test");
         thread.setDaemon(true);
         thread.start();
      }

      /** 0 to 1. */
      public float level() {
         this.readAt = System.currentTimeMillis();
         return this.level;
      }

      public boolean failed() {
         return this.failed;
      }

      public boolean closed() {
         return this.closed;
      }

      private void listen() {
         try {
            Mixer.Info mixer = find(this.device, TargetDataLine.class);
            TargetDataLine line = mixer == null
               ? (TargetDataLine)AudioSystem.getLine(new DataLine.Info(TargetDataLine.class, FORMAT))
               : AudioSystem.getTargetDataLine(FORMAT, mixer);
            try {
               line.open(FORMAT, 8820);
               line.start();
               byte[] data = new byte[2048];
               // Nothing keeps listening once the screen stops being drawn.
               while (!this.closed && System.currentTimeMillis() - this.readAt < 1500L) {
                  int read = line.read(data, 0, data.length);
                  double sum = 0.0;
                  for (int i = 0; i + 1 < read; i += 2) {
                     int s = (short)(data[i] & 255 | data[i + 1] << 8);
                     sum += (double)s * s;
                  }

                  float now = (float)Math.min(1.0, Math.sqrt(sum / Math.max(1, read / 2)) / 32768.0 * 5.0);
                  this.level = Math.max(now, this.level * 0.85F);
               }
            } finally {
               line.close();
            }
         } catch (LinkageError | Exception error) {
            this.failed = true;
            System.err.println("[GlobalPhone] microphone test failed: " + error);
         } finally {
            this.closed = true;
         }
      }

      @Override
      public void close() {
         this.closed = true;
      }
   }
}

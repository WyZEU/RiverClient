package dev.globalphone.core.audio;

import java.io.ByteArrayOutputStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;

/**
 * Voice messages: 16 kHz mono, stored as IMA ADPCM (about 8 KB a second). The file is the
 * number of samples in four bytes, then two samples a byte.
 */
public final class VoiceNote {
   public static final int RATE = 16000;
   public static final long MAX_MS = 60_000L;
   private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);
   private static final int[] INDEX = {-1, -1, -1, -1, 2, 4, 6, 8};
   private static final int[] STEP = {
      7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118, 130, 143, 157,
      173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707,
      1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635,
      13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
   };

   private VoiceNote() {
   }

   public static long millis(byte[] note) {
      return samples(note) * 1000L / RATE;
   }

   private static int samples(byte[] note) {
      if (note.length < 4) {
         return 0;
      }

      int n = note[0] & 255 | (note[1] & 255) << 8 | (note[2] & 255) << 16 | (note[3] & 255) << 24;
      return Math.max(0, Math.min(n, (note.length - 4) * 2));
   }

   static byte[] encode(byte[] pcm) {
      int count = pcm.length / 2;
      byte[] out = new byte[4 + (count + 1) / 2];
      out[0] = (byte)count;
      out[1] = (byte)(count >> 8);
      out[2] = (byte)(count >> 16);
      out[3] = (byte)(count >> 24);
      int[] state = new int[2];

      for (int i = 0; i < count; i++) {
         int sample = (short)(pcm[2 * i] & 255 | pcm[2 * i + 1] << 8);
         int step = STEP[state[1]];
         int diff = sample - state[0];
         int code = 0;
         if (diff < 0) {
            code = 8;
            diff = -diff;
         }

         code |= Math.min(7, diff * 4 / step);
         advance(state, code);
         out[4 + i / 2] |= (byte)(i % 2 == 0 ? code : code << 4);
      }

      return out;
   }

   static byte[] decode(byte[] note) {
      int count = samples(note);
      byte[] pcm = new byte[count * 2];
      int[] state = new int[2];

      for (int i = 0; i < count; i++) {
         advance(state, note[4 + i / 2] >> (i % 2 == 0 ? 0 : 4) & 15);
         pcm[2 * i] = (byte)state[0];
         pcm[2 * i + 1] = (byte)(state[0] >> 8);
      }

      return pcm;
   }

   /** One code, applied the same way when writing and when reading. */
   private static void advance(int[] state, int code) {
      int step = STEP[state[1]];
      int change = step >> 3;
      if ((code & 4) != 0) {
         change += step;
      }

      if ((code & 2) != 0) {
         change += step >> 1;
      }

      if ((code & 1) != 0) {
         change += step >> 2;
      }

      state[0] = Math.max(-32768, Math.min(32767, state[0] + ((code & 8) != 0 ? -change : change)));
      state[1] = Math.max(0, Math.min(STEP.length - 1, state[1] + INDEX[code & 7]));
   }

   /** Records from the chosen microphone until it is stopped or a minute is up. */
   public static final class Recorder {
      private final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
      private final Thread thread;
      private volatile boolean stopped;
      private volatile boolean failed;
      private volatile float level;
      private volatile int bytes;

      public Recorder(String microphone) {
         this.thread = new Thread(() -> this.record(microphone), "globalphone-voice");
         this.thread.setDaemon(true);
         this.thread.start();
      }

      public long millis() {
         return this.bytes / 2 * 1000L / RATE;
      }

      public float level() {
         return this.level;
      }

      public boolean failed() {
         return this.failed;
      }

      private void record(String microphone) {
         try {
            Mixer.Info mixer = DeviceTest.find(microphone, TargetDataLine.class);
            TargetDataLine line = mixer == null
               ? (TargetDataLine)AudioSystem.getLine(new DataLine.Info(TargetDataLine.class, FORMAT))
               : AudioSystem.getTargetDataLine(FORMAT, mixer);
            try {
               line.open(FORMAT, 6400);
               line.start();
               byte[] data = new byte[1600];

               while (!this.stopped && this.millis() < MAX_MS) {
                  int read = line.read(data, 0, data.length);
                  this.pcm.write(data, 0, read);
                  this.bytes = this.pcm.size();
                  int peak = 0;

                  for (int i = 0; i + 1 < read; i += 2) {
                     peak = Math.max(peak, Math.abs((short)(data[i] & 255 | data[i + 1] << 8)));
                  }

                  this.level = peak / 32768.0F;
               }
            } finally {
               line.close();
            }
         } catch (LinkageError | Exception error) {
            this.failed = true;
            System.err.println("[GlobalPhone] Could not record: " + error);
         }
      }

      /** Stops and returns the message; empty if nothing was heard. */
      public byte[] finish() {
         this.cancel();

         try {
            this.thread.join(1000L);
         } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
         }

         return this.failed || this.thread.isAlive() ? new byte[0] : encode(this.pcm.toByteArray());
      }

      public void cancel() {
         this.stopped = true;
      }
   }

   /** One message playing on the chosen speaker. */
   public static final class Player implements AutoCloseable {
      private final Clip clip;

      public Player(byte[] note, String speaker, float volume) throws Exception {
         byte[] pcm = decode(note);
         Mixer.Info mixer = DeviceTest.find(speaker, Clip.class);
         this.clip = mixer == null ? AudioSystem.getClip() : AudioSystem.getClip(mixer);
         this.clip.open(FORMAT, pcm, 0, pcm.length);
         if (this.clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl gain = (FloatControl)this.clip.getControl(FloatControl.Type.MASTER_GAIN);
            float db = (float)(20.0 * Math.log10(Math.max(0.01F, volume)));
            gain.setValue(Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
         }

         this.clip.start();
      }

      public float progress() {
         return Math.min(1.0F, (float)this.clip.getFramePosition() / Math.max(1, this.clip.getFrameLength()));
      }

      public boolean done() {
         return !this.clip.isOpen() || this.clip.getFramePosition() >= this.clip.getFrameLength();
      }

      @Override
      public void close() {
         this.clip.close();
      }
   }
}

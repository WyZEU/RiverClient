package dev.globalphone.core.audio;

import dev.globalphone.core.PhoneConfig;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent.Type;

public final class ToneSynth implements Sounds {
   public static final String[] RINGTONES = new String[]{"Classic", "Marimba", "Chimes"};
   public static final String[] NOTIFICATION_SOUNDS = new String[]{"Tri-tone", "Pop", "Glass"};
   private static final float RATE = 44100.0F;
   private static final AudioFormat FORMAT = new AudioFormat(44100.0F, 16, 1, true, false);
   private final PhoneConfig cfg;
   private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "GlobalPhone-Audio");
      t.setDaemon(true);
      return t;
   });
   private Clip loopClip;
   private Sounds.Sound looping;
   private volatile boolean broken;

   public ToneSynth(PhoneConfig cfg) {
      this.cfg = cfg;
   }

   @Override
   public void play(Sounds.Sound s) {
      this.preview(s, s == Sounds.Sound.RINGTONE ? this.cfg.ringtone : this.cfg.notificationSound);
   }

   @Override
   public void preview(Sounds.Sound s, int variant) {
      this.exec.execute(() -> {
         if (s == Sounds.Sound.RINGTONE) {
            this.stopLoopNow();
            this.start(this.render(s, variant), false);
         } else {
            this.start(this.render(s, variant), false);
         }
      });
   }

   @Override
   public void loop(Sounds.Sound s) {
      this.exec.execute(() -> {
         if (this.looping != s || this.loopClip == null || !this.loopClip.isActive()) {
            this.stopLoopNow();
            int variant = s == Sounds.Sound.RINGTONE ? this.cfg.ringtone : 0;
            this.loopClip = this.start(this.render(s, variant), true);
            this.looping = s;
         }
      });
   }

   @Override
   public void stopLoop() {
      this.exec.execute(this::stopLoopNow);
   }

   private void stopLoopNow() {
      if (this.loopClip != null) {
         this.loopClip.stop();
         this.loopClip.close();
      }

      this.loopClip = null;
      this.looping = null;
   }

   private Clip start(short[] pcm, boolean loop) {
      if (!this.broken && pcm.length != 0) {
         try {
            byte[] bytes = new byte[pcm.length * 2];

            for (int i = 0; i < pcm.length; i++) {
               bytes[2 * i] = (byte)pcm[i];
               bytes[2 * i + 1] = (byte)(pcm[i] >> 8);
            }

            Clip clip = AudioSystem.getClip();
            clip.open(FORMAT, bytes, 0, bytes.length);
            if (loop) {
               clip.loop(-1);
            } else {
               clip.addLineListener(ev -> {
                  if (ev.getType() == Type.STOP) {
                     clip.close();
                  }
               });
               clip.start();
            }

            return clip;
         } catch (LinkageError | Exception var5) {
            this.broken = true;
            System.err.println("[GlobalPhone] sound output unavailable: " + var5);
            return null;
         }
      } else {
         return null;
      }
   }

   private short[] render(Sounds.Sound s, int variant) {
      boolean ring = s == Sounds.Sound.RINGTONE || s == Sounds.Sound.DIALING;
      float vol = s == Sounds.Sound.RINGTONE
         ? this.cfg.ringtoneVolume
         : (s != Sounds.Sound.MESSAGE && s != Sounds.Sound.NOTIFY ? 0.6F : this.cfg.notificationVolume);
      ToneSynth.Buf b = new ToneSynth.Buf();
      switch (s) {
         case RINGTONE:
            switch (Math.floorMod(variant, RINGTONES.length)) {
               case 1:
                  double[] notes = new double[]{659.3, 784.0, 987.8, 784.0, 659.3, 784.0, 987.8, 1318.5};

                  for (double n : notes) {
                     b.pluck(n, 0.16, 0.9);
                  }

                  b.silence(1.2);
                  return b.toPcm(vol * (ring ? 0.85F : 1.0F));
               case 2:
                  double[] notes2 = new double[]{1046.5, 880.0, 698.5, 880.0};

                  for (double n : notes2) {
                     b.bell(n, 0.45);
                  }

                  b.silence(1.0);
                  return b.toPcm(vol * (ring ? 0.85F : 1.0F));
               default:
                  for (int i = 0; i < 2; i++) {
                     for (int k = 0; k < 10; k++) {
                        b.dual(k % 2 == 0 ? 1209.0 : 1336.0, 697.0, 0.045);
                        b.silence(0.005);
                     }

                     b.silence(0.2);
                  }

                  b.silence(1.6);
                  return b.toPcm(vol * (ring ? 0.85F : 1.0F));
            }
         case DIALING:
            b.dual(440.0, 480.0, 1.6);
            b.silence(3.0);
            break;
         case CONNECTED:
            b.pluck(880.0, 0.09, 0.7);
            b.pluck(1318.5, 0.18, 0.7);
            break;
         case ENDED:
            b.pluck(988.0, 0.12, 0.6);
            b.pluck(784.0, 0.12, 0.6);
            b.pluck(587.0, 0.22, 0.6);
            break;
         case BUSY:
            for (int i = 0; i < 4; i++) {
               b.dual(480.0, 620.0, 0.35);
               b.silence(0.35);
            }
            break;
         case DECLINED:
            for (int i = 0; i < 3; i++) {
               b.dual(480.0, 620.0, 0.2);
               b.silence(0.15);
            }
            break;
         case MESSAGE:
         case NOTIFY:
            switch (Math.floorMod(variant, NOTIFICATION_SOUNDS.length)) {
               case 1:
                  b.pluck(1567.98, 0.12, 0.8);
                  break;
               case 2:
                  b.bell(2093.0, 0.35);
                  break;
               default:
                  b.pluck(1174.7, 0.11, 0.6);
                  b.pluck(1568.0, 0.11, 0.6);
                  b.pluck(2349.3, 0.2, 0.6);
            }
      }

      return b.toPcm(vol * (ring ? 0.85F : 1.0F));
   }

   private static final class Buf {
      float[] data = new float[44100];
      int len;

      void ensure(int n) {
         if (this.len + n > this.data.length) {
            this.data = Arrays.copyOf(this.data, Math.max(this.data.length * 2, this.len + n));
         }
      }

      void silence(double sec) {
         int n = (int)(sec * 44100.0);
         this.ensure(n);
         this.len += n;
      }

      void dual(double f1, double f2, double sec) {
         int n = (int)(sec * 44100.0);
         this.ensure(n);
         int fade = 352;

         for (int i = 0; i < n; i++) {
            double t = i / 44100.0F;
            double env = Math.min(1.0, (double)Math.min(i, n - i) / fade);
            this.data[this.len + i] = this.data[this.len + i] + (float)(0.32 * env * (Math.sin((Math.PI * 2) * f1 * t) + Math.sin((Math.PI * 2) * f2 * t)));
         }

         this.len += n;
      }

      void pluck(double f, double sec, double amp) {
         int n = (int)(sec * 44100.0);
         int tail = 11025;
         this.ensure(n + tail);

         for (int i = 0; i < n + tail; i++) {
            double t = i / 44100.0F;
            double env = Math.exp(-t * 18.0) * Math.min(1.0, i / 132.3);
            double v = Math.sin((Math.PI * 2) * f * t) + 0.3 * Math.sin((Math.PI * 4) * f * t) * Math.exp(-t * 30.0);
            this.data[this.len + i] = this.data[this.len + i] + (float)(amp * 0.55 * env * v);
         }

         this.len += n;
      }

      void bell(double f, double sec) {
         int n = (int)(sec * 44100.0);
         int tail = 26460;
         this.ensure(n + tail);

         for (int i = 0; i < n + tail; i++) {
            double t = i / 44100.0F;
            double env = Math.exp(-t * 5.0) * Math.min(1.0, i / 88.2);
            double v = Math.sin((Math.PI * 2) * f * t)
               + 0.4 * Math.sin((Math.PI * 2) * f * 2.76 * t) * Math.exp(-t * 9.0)
               + 0.2 * Math.sin((Math.PI * 2) * f * 5.4 * t) * Math.exp(-t * 14.0);
            this.data[this.len + i] = this.data[this.len + i] + (float)(0.35 * env * v);
         }

         this.len += n;
      }

      short[] toPcm(float volume) {
         int total = Math.min(this.data.length, this.len + 26460);
         short[] out = new short[total];

         for (int i = 0; i < total; i++) {
            float v = Math.max(-1.0F, Math.min(1.0F, this.data[i] * volume));
            out[i] = (short)(v * 32000.0F);
         }

         return out;
      }
   }
}

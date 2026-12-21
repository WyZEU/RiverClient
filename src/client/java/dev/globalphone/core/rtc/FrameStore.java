package dev.globalphone.core.rtc;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

public final class FrameStore {
   private int[] pixels = new int[0];
   private int width;
   private int height;
   private long seq;
   private volatile long lastFrameAt;

   public synchronized void putRgba(byte[] rgba, int w, int h) {
      this.ensure(w, h);
      ByteBuffer.wrap(rgba, 0, w * h * 4).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(this.pixels, 0, w * h);
      this.publish();
   }

   public synchronized void putRgba(ByteBuffer rgba, int w, int h) {
      this.ensure(w, h);
      IntBuffer ib = rgba.duplicate().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
      ib.get(this.pixels, 0, w * h);
      this.publish();
   }

   private void ensure(int w, int h) {
      if (this.pixels.length < w * h) {
         this.pixels = new int[w * h];
      }

      this.width = w;
      this.height = h;
   }

   private void publish() {
      this.seq++;
      this.lastFrameAt = System.currentTimeMillis();
   }

   public synchronized long readIfNewer(long seenSeq, FrameStore.Sink sink) {
      if (this.seq != seenSeq && this.width > 0) {
         sink.accept(this.pixels, this.width, this.height);
      }

      return this.seq;
   }

   public boolean live(long ms) {
      return System.currentTimeMillis() - this.lastFrameAt < ms;
   }

   public synchronized void clear() {
      this.width = this.height = 0;
      this.lastFrameAt = 0L;
      this.seq++;
   }

   public synchronized int width() {
      return this.width;
   }

   public synchronized int height() {
      return this.height;
   }

   public interface Sink {
      void accept(int[] var1, int var2, int var3);
   }
}

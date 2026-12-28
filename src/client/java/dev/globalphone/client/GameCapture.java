package dev.globalphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.FilterMode;
import dev.globalphone.core.Phone;
import dev.globalphone.core.rtc.RtcSession;
import java.nio.ByteBuffer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public final class GameCapture {
   private final Phone phone;
   private final FrameGrab grab = new FrameGrab("globalphone video");
   private long lastCapture;

   public GameCapture(Phone phone) {
      this.phone = phone;
   }

   /** The size video is sent at, as {width, height}; null while there is nothing to capture. */
   static int[] size(Phone phone) {
      RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
      if (main.width <= 0 || main.height <= 0) {
         return null;
      }

      int wanted = phone.calls.peerFullScreen() ? Math.max(720, phone.config.videoHeight) : phone.config.videoHeight;
      int h = Math.min(wanted, main.height) & -2;
      int w = Math.min(1280, Math.round((float)h * main.width / main.height)) & -2;
      return w < 16 || h < 16 ? null : new int[]{w, h};
   }

   public void onWorldRendered() {
      Camera.onWorldRendered(this.phone);
      RtcSession s = this.phone.calls.session();
      if (s == null || s.closed()) {
         this.release();
         return;
      }

      if (!s.video || s.videoMode() != RtcSession.VideoMode.MINECRAFT || this.grab.pending()) {
         return;
      }

      long now = System.nanoTime();
      if (now - this.lastCapture < 1000000000L / Math.max(5, this.phone.config.videoFps)) {
         return;
      }

      int[] size = size(this.phone);
      if (size == null) {
         return;
      }

      this.lastCapture = now;
      this.grab.grab(Minecraft.getInstance().getMainRenderTarget().getColorTextureView(), size[0], size[1], FilterMode.LINEAR,
         frame -> this.send(frame, size[0], size[1], s));
   }

   private void send(ByteBuffer frame, int w, int h, RtcSession s) {
      if (s.closed()) {
         return;
      }

      if (this.phone.calls.selfie()) {
         Selfie.over(frame, w, h);
      }

      s.pushGameFrame(frame, w, h);
   }

   public void release() {
      this.grab.close();
   }
}

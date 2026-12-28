package dev.globalphone.client;

//? if >=1.21.6 {
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
//? if >=26.2 {
/*import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import java.util.Optional;
*///?} else {
import com.mojang.blaze3d.textures.TextureFormat;
//?}
import java.nio.ByteBuffer;
import java.util.OptionalInt;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.RenderPipelines;
import org.lwjgl.system.MemoryUtil;

/**
 * A picture read back at video size. The graphics card does the shrinking, so only the small
 * result crosses to the processor instead of the whole screen.
 */
@Environment(EnvType.CLIENT)
final class FrameGrab {
   private final String name;
   private GpuTexture texture;
   private GpuTextureView view;
   private GpuBuffer buffer;
   private ByteBuffer out;
   private int w;
   private int h;
   private boolean pending;

   FrameGrab(String name) {
      this.name = name;
   }

   boolean pending() {
      return this.pending;
   }

   /** {@code done} gets RGBA rows, top row first; the buffer is reused for the next picture. */
   void grab(GpuTextureView source, int width, int height, FilterMode filter, Consumer<ByteBuffer> done) {
      this.ensure(width, height);
      CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

//? if >=26.4 {
/*      try (RenderPass pass = encoder.createRenderPass(() -> this.name,
            net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY, this.view)) {
         RenderSystem.bindDefaultUniforms(pass);
         pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.TRACY_BLIT, pass.activeSubpass()));
         pass.setUniform("InSampler", source, RenderSystem.getSamplerCache().getClampToEdge(filter));
         pass.draw(3, 1, 0, 0);
      }
*///?} else {
//? if >=26.2 {
/*      try (RenderPass pass = encoder.createRenderPass(() -> this.name, this.view, Optional.empty())) {
*///?} else {
      try (RenderPass pass = encoder.createRenderPass(() -> this.name, this.view, OptionalInt.empty())) {
//?}
//? if >=26.3 {
/*         pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.TRACY_BLIT));
*///?} else {
         pass.setPipeline(RenderPipelines.TRACY_BLIT);
//?}
//? if >=26.3 {
/*         pass.setUniform("InSampler", source, RenderSystem.getSamplerCache().getClampToEdge(filter));
*///?} elif >=1.21.11 {
         pass.bindTexture("InSampler", source, RenderSystem.getSamplerCache().getClampToEdge(filter));
//?} else {
/*         source.texture().setTextureFilter(filter, false);
         pass.bindSampler("InSampler", source);
*///?}
//? if >=26.2 {
/*         pass.draw(3, 1, 0, 0);
*///?} else {
         pass.draw(0, 3);
//?}
      }

//?}

      this.pending = true;
//? if >=26.4 {
/*      RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(this.texture, this.buffer, 0L, 0);
      RenderSystem.queueFencedTask(() -> {
*///?} elif >=1.21.11 {
      RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(this.texture, this.buffer, 0L, () -> {
//?} else {
/*      RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(this.texture, this.buffer, 0, () -> {
*///?}
         this.pending = false;
         if (this.buffer == null || this.w != width || this.h != height) {
            return;
         }

//? if >=26.2 {
/*         try (GpuBufferSlice.MappedView data = this.buffer.map(true, false)) {
*///?} else {
         try (GpuBuffer.MappedView data = RenderSystem.getDevice().createCommandEncoder().mapBuffer(this.buffer, true, false)) {
//?}
            long from = MemoryUtil.memAddress(data.data());
            long to = MemoryUtil.memAddress(this.out);
            long row = width * 4L;

            for (int y = 0; y < height; y++) {
               MemoryUtil.memCopy(from + (height - 1 - y) * row, to + y * row, row);
            }
         }

         done.accept(this.out);
//? if >=26.4 {
/*      });
*///?} else {
      }, 0);
//?}
   }

   private void ensure(int width, int height) {
      if (this.buffer != null && width == this.w && height == this.h) {
         return;
      }

      this.close();
      this.w = width;
      this.h = height;
      this.texture = RenderSystem.getDevice().createTexture(this.name,
//? if >=26.2 {
/*         GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_RENDER_ATTACHMENT, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
*///?} else {
         GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.RGBA8, width, height, 1, 1);
//?}
      this.view = RenderSystem.getDevice().createTextureView(this.texture);
      this.buffer = RenderSystem.getDevice().createBuffer(() -> this.name,
//? if >=1.21.11 {
         GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, width * height * 4L);
//?} else {
/*         GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, width * height * 4);
*///?}
      this.out = MemoryUtil.memAlloc(width * height * 4);
   }

   void close() {
      if (this.buffer != null) {
         this.view.close();
         this.texture.close();
         this.buffer.close();
         MemoryUtil.memFree(this.out);
         this.buffer = null;
         this.view = null;
         this.texture = null;
         this.out = null;
         this.w = this.h = 0;
         this.pending = false;
      }
   }
}
//?} else {
/*import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.ByteBuffer;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Screenshot;
import org.lwjgl.system.MemoryUtil;

// Before 1.21.6 the picture is read back whole and shrunk here.
@Environment(EnvType.CLIENT)
final class FrameGrab {
   private ByteBuffer out;
   private int w;
   private int h;
   private boolean pending;

   FrameGrab(String name) {
   }

   boolean pending() {
      return this.pending;
   }

   // `done` gets RGBA rows, top row first; the buffer is reused for the next picture.
   void grab(RenderTarget source, int width, int height, Consumer<ByteBuffer> done) {
      if (this.out == null || width != this.w || height != this.h) {
         this.close();
         this.w = width;
         this.h = height;
         this.out = MemoryUtil.memAlloc(width * height * 4);
      }

      this.pending = true;
//? if >=1.21.5 {
      Screenshot.takeScreenshot(source, image -> this.shrink(image, width, height, done));
//?} else {
/^      this.shrink(Screenshot.takeScreenshot(source), width, height, done);
^///?}
   }

   private void shrink(NativeImage image, int width, int height, Consumer<ByteBuffer> done) {
      try (image) {
         this.pending = false;
         if (this.out == null || this.w != width || this.h != height) {
            return;
         }

         for (int y = 0; y < height; y++) {
            int fromY = y * image.getHeight() / height;
            for (int x = 0; x < width; x++) {
               int fromX = x * image.getWidth() / width;
//? if >=1.21.2 {
               int argb = image.getPixel(fromX, fromY);
               // The bytes must read R, G, B, A, and an int is written lowest byte first.
               int abgr = argb & 0xFF00FF00 | argb >> 16 & 0xFF | (argb & 0xFF) << 16;
               this.out.putInt((y * width + x) * 4, abgr);
//?} else {
/^               int abgr = image.getPixelRGBA(fromX, fromY);
               this.out.putInt((y * width + x) * 4, abgr);
^///?}
            }
         }

         done.accept(this.out);
      }
   }

   void close() {
      if (this.out != null) {
         MemoryUtil.memFree(this.out);
         this.out = null;
         this.w = this.h = 0;
         this.pending = false;
      }
   }
}
*///?}

package dev.globalphone.core.rtc;

import dev.globalphone.core.PhoneConfig;
import dev.onvoid.webrtc.media.FourCC;
import dev.onvoid.webrtc.media.video.VideoBufferConverter;
import dev.onvoid.webrtc.media.video.VideoDevice;
import dev.onvoid.webrtc.media.video.VideoDeviceSource;
import dev.onvoid.webrtc.media.video.VideoFrame;
import dev.onvoid.webrtc.media.video.VideoTrack;
import dev.onvoid.webrtc.media.video.VideoTrackSink;

/** The chosen webcam, shown to its owner during setup. Nothing is sent anywhere. */
public final class CameraPreview implements AutoCloseable {
   public final FrameStore frames = new FrameStore();
   public final String device;
   private final MediaEngine engine;
   private final VideoTrackSink sink = this::onFrame;
   private VideoDeviceSource source;
   private VideoTrack track;
   private byte[] buffer = new byte[0];
   private volatile String error;
   private volatile boolean closed;

   public CameraPreview(MediaEngine engine, PhoneConfig cfg) {
      this.engine = engine;
      this.device = cfg.camera == null ? "" : cfg.camera;
      engine.rtc.execute(() -> {
         try {
            if (this.closed) {
               return;
            }

            VideoDevice found = MediaEngine.camera(this.device);
            if (found == null) {
               this.error = "No webcam found.";
               return;
            }

            this.source = new VideoDeviceSource();
            this.source.setVideoCaptureDevice(found);
            this.source.start();
            this.track = engine.factory(cfg).createVideoTrack("preview", this.source);
            this.track.addSink(this.sink);
         } catch (Throwable problem) {
            this.error = "Camera unavailable.";
            System.err.println("[GlobalPhone] camera preview failed: " + problem);
         }
      });
   }

   public String error() {
      return this.error;
   }

   private void onFrame(VideoFrame frame) {
      try {
         int w = frame.buffer.getWidth();
         int h = frame.buffer.getHeight();
         if (this.buffer.length != w * h * 4) {
            this.buffer = new byte[w * h * 4];
         }

         VideoBufferConverter.convertFromI420(frame.buffer, this.buffer, FourCC.ABGR);
         this.frames.putRgba(this.buffer, w, h);
      } catch (Throwable ignored) {
      }
   }

   @Override
   public void close() {
      this.closed = true;
      this.engine.rtc.execute(() -> {
         try {
            if (this.track != null) {
               this.track.removeSink(this.sink);
               this.track.dispose();
               this.track = null;
            }

            if (this.source != null) {
               this.source.stop();
               this.source.dispose();
               this.source = null;
            }
         } catch (Throwable ignored) {
         }
      });
   }
}

package dev.globalphone.core.rtc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.globalphone.core.Json;
import dev.globalphone.core.PhoneConfig;
import dev.onvoid.webrtc.CreateSessionDescriptionObserver;
import dev.onvoid.webrtc.PeerConnectionFactory;
import dev.onvoid.webrtc.PeerConnectionObserver;
import dev.onvoid.webrtc.RTCAnswerOptions;
import dev.onvoid.webrtc.RTCConfiguration;
import dev.onvoid.webrtc.RTCIceCandidate;
import dev.onvoid.webrtc.RTCIceServer;
import dev.onvoid.webrtc.RTCOfferOptions;
import dev.onvoid.webrtc.RTCPeerConnection;
import dev.onvoid.webrtc.RTCPeerConnectionState;
import dev.onvoid.webrtc.RTCRtpSender;
import dev.onvoid.webrtc.RTCRtpTransceiver;
import dev.onvoid.webrtc.RTCSdpType;
import dev.onvoid.webrtc.RTCSessionDescription;
import dev.onvoid.webrtc.RTCStats;
import dev.onvoid.webrtc.RTCStatsType;
import dev.onvoid.webrtc.SetSessionDescriptionObserver;
import dev.onvoid.webrtc.media.FourCC;
import dev.onvoid.webrtc.media.MediaDevices;
import dev.onvoid.webrtc.media.MediaStreamTrack;
import dev.onvoid.webrtc.media.audio.AudioOptions;
import dev.onvoid.webrtc.media.audio.AudioTrack;
import dev.onvoid.webrtc.media.audio.AudioTrackSink;
import dev.onvoid.webrtc.media.audio.AudioTrackSource;
import dev.onvoid.webrtc.media.audio.CustomAudioSource;
import dev.onvoid.webrtc.media.video.CustomVideoSource;
import dev.onvoid.webrtc.media.video.NativeI420Buffer;
import dev.onvoid.webrtc.media.video.VideoBufferConverter;
import dev.onvoid.webrtc.media.video.VideoCaptureCapability;
import dev.onvoid.webrtc.media.video.VideoDevice;
import dev.onvoid.webrtc.media.video.VideoDeviceSource;
import dev.onvoid.webrtc.media.video.VideoFrame;
import dev.onvoid.webrtc.media.video.VideoTrack;
import dev.onvoid.webrtc.media.video.VideoTrackSink;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

public final class RtcSession implements PeerConnectionObserver {
   private final MediaEngine engine;
   private final ExecutorService rtc;
   private final PhoneConfig cfg;
   private final RtcSession.Listener listener;
   public final boolean video;
   public final FrameStore remoteFrames = new FrameStore();
   public final FrameStore localFrames = new FrameStore();
   private PeerConnectionFactory factory;
   private RTCPeerConnection pc;
   private AudioTrackSource micSource;
   private CustomAudioSource pushedAudio;
   private AudioTrack micTrack;
   private CustomVideoSource gameSource;
   private VideoTrack gameTrack;
   private VideoDeviceSource camSource;
   private VideoTrack camTrack;
   private RTCRtpSender videoSender;
   private AudioTrack remoteAudio;
   private VideoTrack remoteVideo;
   private final List<RTCIceCandidate> pendingIce = new ArrayList<>();
   private boolean haveRemoteDescription;
   private volatile boolean closed;
   private volatile RtcSession.VideoMode mode = RtcSession.VideoMode.OFF;
   private volatile boolean micEnabled = true;
   private volatile double remoteVolume = 1.0;
   private volatile RTCPeerConnectionState state = RTCPeerConnectionState.NEW;
   private volatile int quality;
   private volatile long rttMs = -1L;
   private volatile double remoteLevel;
   private volatile String videoError;
   private final AtomicBoolean frameBusy = new AtomicBoolean();
   private ByteBuffer frameBuf;
   private int frameW;
   private int frameH;
   private byte[] remoteBuf = new byte[0];
   private long lastAudioStats;
   private long lastPacketsLost;
   private long lastPacketsReceived;
   private final VideoTrackSink remoteSink = this::onRemoteFrame;
   private final VideoTrackSink camPreviewSink = this::onCamFrame;
   private final AudioTrackSink remoteMeter = (data, bits, rate, channels, frames) -> {
      if (bits == 16 && frames != 0) {
         double sum = 0.0;
         int n = frames * channels;

         for (int i = 0; i + 1 < data.length && i / 2 < n; i += 2) {
            int s = (short)(data[i] & 255 | data[i + 1] << 8);
            sum += (double)s * s;
         }

         double rms = Math.sqrt(sum / Math.max(1, n)) / 32768.0;
         this.remoteLevel = this.remoteLevel * 0.7 + Math.min(1.0, rms * 4.0) * 0.3;
      }
   };
   private byte[] camBuf = new byte[0];

   public RtcSession(MediaEngine engine, PhoneConfig cfg, JsonArray iceServers, boolean video, RtcSession.Listener listener) {
      this.engine = engine;
      this.rtc = engine.rtc;
      this.cfg = cfg;
      this.video = video;
      this.listener = listener;
      this.rtc.execute(() -> {
         try {
            this.init(iceServers);
         } catch (Throwable var4) {
            listener.error("Could not start call media: " + var4.getMessage());
         }
      });
   }

   private void init(JsonArray iceServers) {
      this.factory = this.engine.factory(this.cfg);
      RTCConfiguration rc = new RTCConfiguration();

      for (JsonElement e : iceServers) {
         JsonObject o = e.getAsJsonObject();
         RTCIceServer s = new RTCIceServer();
         JsonElement urls = o.get("urls");
         if (urls != null && urls.isJsonArray()) {
            for (JsonElement u : urls.getAsJsonArray()) {
               s.urls.add(u.getAsString());
            }
         } else if (urls != null) {
            s.urls.add(urls.getAsString());
         }

         s.username = Json.str(o, "username");
         s.password = Json.str(o, "credential");
         rc.iceServers.add(s);
      }

      this.pc = this.factory.createPeerConnection(rc, this);
      if (this.engine.audioMode() == MediaEngine.AudioMode.HEADLESS) {
         this.pushedAudio = new CustomAudioSource();
         this.micTrack = this.factory.createAudioTrack("mic", this.pushedAudio);
      } else {
         AudioOptions ao = new AudioOptions();
         ao.echoCancellation = this.cfg.echoCancellation;
         ao.noiseSuppression = this.cfg.noiseSuppression;
         ao.autoGainControl = true;
         ao.highpassFilter = true;
         this.micSource = this.factory.createAudioSource(ao);
         this.micTrack = this.factory.createAudioTrack("mic", this.micSource);
      }

      this.micTrack.setEnabled(this.micEnabled);
      this.pc.addTrack(this.micTrack, List.of("globalphone"));
      if (this.video) {
         this.gameSource = new CustomVideoSource();
         this.gameTrack = this.factory.createVideoTrack("game", this.gameSource);
         this.gameTrack.setEnabled(false);
         this.videoSender = this.pc.addTrack(this.gameTrack, List.of("globalphone"));
         this.applyVideoMode(this.mode);
      }
   }

   public void createOffer(boolean iceRestart) {
      this.rtc.execute(() -> {
         if (!this.closed && this.pc != null) {
            RTCOfferOptions o = new RTCOfferOptions();
            o.iceRestart = iceRestart;
            this.pc.createOffer(o, new CreateSessionDescriptionObserver() {
               @Override
               public void onSuccess(RTCSessionDescription desc) {
                  RtcSession.this.rtc.execute(() -> RtcSession.this.setLocal(desc));
               }

               @Override
               public void onFailure(String error) {
                  RtcSession.this.listener.error("createOffer: " + error);
               }
            });
         }
      });
   }

   private void setLocal(RTCSessionDescription desc) {
      if (!this.closed) {
         this.pc.setLocalDescription(desc, new SetSessionDescriptionObserver() {
            @Override
            public void onSuccess() {
               RtcSession.this.listener.signal(Json.obj("type", desc.sdpType == RTCSdpType.OFFER ? "offer" : "answer", "sdp", desc.sdp));
            }

            @Override
            public void onFailure(String error) {
               RtcSession.this.listener.error("setLocalDescription: " + error);
            }
         });
      }
   }

   public void onSignal(JsonObject data) {
      this.rtc.execute(() -> {
         if (!this.closed && this.pc != null) {
            String sdp = Json.str(data, "sdp");
            if (sdp != null) {
               final boolean offer = "offer".equals(Json.str(data, "type"));
               RTCSessionDescription desc = new RTCSessionDescription(offer ? RTCSdpType.OFFER : RTCSdpType.ANSWER, sdp);
               this.pc.setRemoteDescription(desc, new SetSessionDescriptionObserver() {
                  @Override
                  public void onSuccess() {
                     RtcSession.this.rtc.execute(() -> {
                        RtcSession.this.haveRemoteDescription = true;

                        for (RTCIceCandidate c : RtcSession.this.pendingIce) {
                           RtcSession.this.pc.addIceCandidate(c);
                        }

                        RtcSession.this.pendingIce.clear();
                        if (offer) {
                           RtcSession.this.answer();
                        }
                     });
                  }

                  @Override
                  public void onFailure(String error) {
                     RtcSession.this.listener.error("setRemoteDescription: " + error);
                  }
               });
            } else {
               String cand = Json.str(data, "candidate");
               if (cand != null) {
                  RTCIceCandidate c = new RTCIceCandidate(Json.str(data, "sdpMid"), (int)Json.num(data, "sdpMLineIndex", 0L), cand);
                  if (this.haveRemoteDescription) {
                     this.pc.addIceCandidate(c);
                  } else {
                     this.pendingIce.add(c);
                  }
               }
            }
         }
      });
   }

   private void answer() {
      this.pc.createAnswer(new RTCAnswerOptions(), new CreateSessionDescriptionObserver() {
         @Override
         public void onSuccess(RTCSessionDescription desc) {
            RtcSession.this.rtc.execute(() -> RtcSession.this.setLocal(desc));
         }

         @Override
         public void onFailure(String error) {
            RtcSession.this.listener.error("createAnswer: " + error);
         }
      });
   }

   @Override
   public void onIceCandidate(RTCIceCandidate c) {
      if (!this.closed) {
         this.listener.signal(Json.obj("candidate", c.sdp, "sdpMid", c.sdpMid, "sdpMLineIndex", c.sdpMLineIndex));
      }
   }

   @Override
   public void onConnectionChange(RTCPeerConnectionState s) {
      this.state = s;
      if (!this.closed) {
         this.listener.connectionState(s);
      }
   }

   @Override
   public void onTrack(RTCRtpTransceiver transceiver) {
      this.rtc.execute(() -> {
         if (!this.closed) {
            MediaStreamTrack track = transceiver.getReceiver().getTrack();
            if (track instanceof VideoTrack vt && vt != this.remoteVideo) {
               this.remoteVideo = vt;
               vt.addSink(this.remoteSink);
            } else if (track instanceof AudioTrack at && at != this.remoteAudio) {
               this.remoteAudio = at;
               at.setVolume(Math.max(0.0, Math.min(10.0, this.remoteVolume)));
               at.addSink(this.remoteMeter);
            }
         }
      });
   }

   public void setMicEnabled(boolean on) {
      this.micEnabled = on;
      this.rtc.execute(() -> {
         if (this.micTrack != null && !this.closed) {
            this.micTrack.setEnabled(on);
         }
      });
   }

   public boolean micEnabled() {
      return this.micEnabled;
   }

   public void setRemoteVolume(double v) {
      this.remoteVolume = v;
      this.rtc.execute(() -> {
         if (this.remoteAudio != null && !this.closed) {
            this.remoteAudio.setVolume(Math.max(0.0, Math.min(10.0, v)));
         }
      });
   }

   public RtcSession.VideoMode videoMode() {
      return this.mode;
   }

   public String videoError() {
      return this.videoError;
   }

   public void setVideoMode(RtcSession.VideoMode m) {
      this.mode = m;
      this.rtc.execute(() -> {
         if (!this.closed && this.pc != null && this.video) {
            this.applyVideoMode(m);
         }
      });
   }

   /** Opens the camera again, after another one was chosen. */
   public void restartCamera() {
      this.rtc.execute(() -> {
         if (!this.closed && this.pc != null && this.video && this.mode == RtcSession.VideoMode.WEBCAM) {
            this.stopCamera();
            this.applyVideoMode(RtcSession.VideoMode.WEBCAM);
         }
      });
   }

   private void applyVideoMode(RtcSession.VideoMode m) {
      this.videoError = null;
      if (m == RtcSession.VideoMode.WEBCAM) {
         try {
            this.startCamera();
            this.videoSender.replaceTrack(this.camTrack);
            this.camTrack.setEnabled(true);
            this.gameTrack.setEnabled(false);
         } catch (Throwable var3) {
            this.videoError = "Camera unavailable: " + var3.getMessage();
            this.stopCamera();
            this.mode = RtcSession.VideoMode.OFF;
            m = RtcSession.VideoMode.OFF;
         }
      }

      if (m == RtcSession.VideoMode.MINECRAFT) {
         this.stopCamera();
         this.videoSender.replaceTrack(this.gameTrack);
         this.gameTrack.setEnabled(true);
      }

      if (m == RtcSession.VideoMode.OFF) {
         this.stopCamera();
         this.videoSender.replaceTrack(this.gameTrack);
         this.gameTrack.setEnabled(false);
         this.localFrames.clear();
      }
   }

   private void startCamera() {
      if (this.camTrack == null) {
         VideoDevice dev = MediaEngine.camera(this.cfg.camera);
         if (dev == null) {
            throw new IllegalStateException("no camera found");
         }

         this.camSource = new VideoDeviceSource();
         this.camSource.setVideoCaptureDevice(dev);
         VideoCaptureCapability best = null;

         for (VideoCaptureCapability c : MediaDevices.getVideoCaptureCapabilities(dev)) {
            if (best == null || this.score(c) < this.score(best)) {
               best = c;
            }
         }

         if (best != null) {
            this.camSource.setVideoCaptureCapability(best);
         }

         this.camSource.start();
         this.camTrack = this.factory.createVideoTrack("camera", this.camSource);
         this.camTrack.addSink(this.camPreviewSink);
      }
   }

   private int score(VideoCaptureCapability c) {
      return Math.abs(c.height - this.cfg.videoHeight) * 4 + Math.abs(c.frameRate - this.cfg.videoFps) * 10;
   }

   private void stopCamera() {
      if (this.camTrack != null) {
         try {
            this.camTrack.removeSink(this.camPreviewSink);
            this.camTrack.dispose();
         } catch (Throwable var3) {
         }

         this.camTrack = null;
      }

      if (this.camSource != null) {
         try {
            this.camSource.stop();
            this.camSource.dispose();
         } catch (Throwable var2) {
         }

         this.camSource = null;
      }
   }

   public void pushGameFrame(ByteBuffer rgba, int w, int h) {
      if (!this.closed && this.mode == RtcSession.VideoMode.MINECRAFT && this.video && this.frameBusy.compareAndSet(false, true)) {
         int bytes = w * h * 4;
         if (this.frameBuf == null || this.frameBuf.capacity() < bytes) {
            this.frameBuf = ByteBuffer.allocateDirect(bytes);
         }

         this.frameBuf.clear();
         ByteBuffer src = rgba.duplicate();
         src.limit(src.position() + bytes);
         this.frameBuf.put(src).flip();
         this.frameW = w;
         this.frameH = h;
         this.rtc.execute(() -> {
            try {
               if (this.closed || this.gameSource == null) {
                  return;
               }

               NativeI420Buffer i420 = NativeI420Buffer.allocate(this.frameW, this.frameH);
               VideoBufferConverter.convertToI420(this.frameBuf, i420, FourCC.ABGR);
               VideoFrame f = new VideoFrame(i420, System.nanoTime());
               this.gameSource.pushFrame(f);
               f.release();
               this.localFrames.putRgba(this.frameBuf, this.frameW, this.frameH);
            } catch (Throwable var6) {
               this.videoError = "Encoding failed: " + var6.getMessage();
               return;
            } finally {
               this.frameBusy.set(false);
            }
         });
      }
   }

   public void pushAudio(byte[] pcm10ms, int sampleRate) {
      this.rtc.execute(() -> {
         if (!this.closed && this.pushedAudio != null) {
            this.pushedAudio.pushAudio(pcm10ms, 16, sampleRate, 1, sampleRate / 100);
         }
      });
   }

   private void onRemoteFrame(VideoFrame frame) {
      try {
         int w = frame.buffer.getWidth();
         int h = frame.buffer.getHeight();
         if (this.remoteBuf.length != w * h * 4) {
            this.remoteBuf = new byte[w * h * 4];
         }

         VideoBufferConverter.convertFromI420(frame.buffer, this.remoteBuf, FourCC.ABGR);
         this.remoteFrames.putRgba(this.remoteBuf, w, h);
      } catch (Throwable var4) {
      }
   }

   private void onCamFrame(VideoFrame frame) {
      try {
         int w = frame.buffer.getWidth();
         int h = frame.buffer.getHeight();
         if (this.camBuf.length != w * h * 4) {
            this.camBuf = new byte[w * h * 4];
         }

         VideoBufferConverter.convertFromI420(frame.buffer, this.camBuf, FourCC.ABGR);
         this.localFrames.putRgba(this.camBuf, w, h);
      } catch (Throwable var4) {
      }
   }

   public RTCPeerConnectionState state() {
      return this.state;
   }

   public int quality() {
      return this.quality;
   }

   public long rttMs() {
      return this.rttMs;
   }

   public double remoteLevel() {
      return this.remoteLevel;
   }

   public void updateStats() {
      this.rtc
         .execute(
            () -> {
               if (!this.closed && this.pc != null) {
                  this.pc
                     .getStats(
                        report -> {
                           long rtt = -1L;
                           long lost = 0L;
                           long received = 0L;

                           for (RTCStats s : report.getStats().values()) {
                              Map<String, Object> a = s.getAttributes();
                              if (s.getType() == RTCStatsType.CANDIDATE_PAIR
                                 && "succeeded".equals(String.valueOf(a.get("state")))
                                 && Boolean.TRUE.equals(a.get("nominated"))
                                 && a.get("currentRoundTripTime") instanceof Number n) {
                                 rtt = Math.round(n.doubleValue() * 1000.0);
                              }

                              if (s.getType() == RTCStatsType.INBOUND_RTP) {
                                 if (a.get("packetsLost") instanceof Number n) {
                                    lost += n.longValue();
                                 }

                                 if (a.get("packetsReceived") instanceof Number n) {
                                    received += n.longValue();
                                 }
                              }
                           }

                           long dl = lost - this.lastPacketsLost;
                           long dr = received - this.lastPacketsReceived;
                           this.lastPacketsLost = lost;
                           this.lastPacketsReceived = received;
                           double loss = dl + dr > 0L ? (double)dl / (dl + dr) : 0.0;
                           this.rttMs = rtt;
                           if (this.state != RTCPeerConnectionState.CONNECTED) {
                              this.quality = this.state == RTCPeerConnectionState.CONNECTING ? 0 : 1;
                           } else if (rtt >= 0L && rtt < 180L && loss < 0.02) {
                              this.quality = 3;
                           } else if (rtt < 400L && loss < 0.08) {
                              this.quality = 2;
                           } else {
                              this.quality = 1;
                           }

                           this.lastAudioStats = System.currentTimeMillis();
                        }
                     );
               }
            }
         );
   }

   public void close() {
      if (!this.closed) {
         this.closed = true;
         this.rtc.execute(() -> {
            try {
               if (this.remoteVideo != null) {
                  this.remoteVideo.removeSink(this.remoteSink);
               }

               if (this.remoteAudio != null) {
                  this.remoteAudio.removeSink(this.remoteMeter);
               }
            } catch (Throwable var9) {
            }

            this.stopCamera();

            try {
               if (this.pc != null) {
                  this.pc.close();
               }
            } catch (Throwable var8) {
            }

            for (Object o : new Object[]{this.micTrack, this.gameTrack}) {
               try {
                  if (o instanceof MediaStreamTrack t) {
                     t.dispose();
                  }
               } catch (Throwable var7) {
               }
            }

            try {
               if (this.gameSource != null) {
                  this.gameSource.dispose();
               }

               if (this.micSource != null) {
                  this.micSource.dispose();
               }

               if (this.pushedAudio != null) {
                  this.pushedAudio.dispose();
               }
            } catch (Throwable var6) {
            }

            this.pc = null;
            this.remoteFrames.clear();
            this.localFrames.clear();
         });
      }
   }

   public boolean closed() {
      return this.closed;
   }

   public interface Listener {
      void signal(JsonObject var1);

      void connectionState(RTCPeerConnectionState var1);

      void error(String var1);
   }

   public static enum VideoMode {
      MINECRAFT,
      WEBCAM,
      OFF;
   }
}

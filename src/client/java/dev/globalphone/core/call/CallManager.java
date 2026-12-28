package dev.globalphone.core.call;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.globalphone.core.BackendClient;
import dev.globalphone.core.Json;
import dev.globalphone.core.Model;
import dev.globalphone.core.Notifier;
import dev.globalphone.core.Phone;
import dev.globalphone.core.audio.Sounds;
import dev.globalphone.core.rtc.MediaEngine;
import dev.globalphone.core.rtc.RtcSession;
import dev.onvoid.webrtc.RTCPeerConnectionState;

public final class CallManager {
   private final Phone phone;
   public final MediaEngine media;
   private CallManager.Phase phase = CallManager.Phase.IDLE;
   private String callId;
   private String peer;
   private boolean video;
   private boolean caller;
   private long phaseAt;
   private long connectedAt;
   private boolean everConnected;
   private String endReason;
   private RtcSession session;
   private boolean micOn = true;
   private RtcSession.VideoMode videoMode = RtcSession.VideoMode.OFF;
   private boolean selfie;
   private boolean remoteMic = true;
   private boolean remoteCam = true;
   private String remoteSource = "";
   private boolean peerFull;
   private boolean watchingFull;
   private boolean peerAway;
   private boolean backendAway;
   private String error;
   private long lastStats;
   private long iceRestartAt;
   private int dialAttempt;
   private boolean videoChosen;
   private long offerAt;
   /* Signals that arrived before the media session was ready for them. */
   private final java.util.List<JsonObject> early = new java.util.ArrayList<>();

   public CallManager(Phone phone, MediaEngine media) {
      this.phone = phone;
      this.media = media;
   }

   public CallManager.Phase phase() {
      return this.phase;
   }

   public String callId() {
      return this.callId;
   }

   public boolean video() {
      return this.video;
   }

   public boolean isCaller() {
      return this.caller;
   }

   public boolean micOn() {
      return this.micOn;
   }

   public RtcSession.VideoMode videoMode() {
      return this.videoMode;
   }

   public boolean remoteMicOn() {
      return this.remoteMic;
   }

   public boolean remoteCamOn() {
      return this.remoteCam;
   }

   public String remoteSource() {
      return this.remoteSource;
   }

   public boolean peerAway() {
      return this.peerAway;
   }

   public String error() {
      return this.error;
   }

   public String endReason() {
      return this.endReason;
   }

   public RtcSession session() {
      return this.session;
   }

   public String peerUuid() {
      return this.phase == CallManager.Phase.IDLE ? null : this.peer;
   }

   public Model.Profile peerProfile() {
      return this.peer == null ? null : this.phone.profile(this.peer);
   }

   public boolean inCall() {
      return this.phase == CallManager.Phase.DIALING
         || this.phase == CallManager.Phase.INCOMING
         || this.phase == CallManager.Phase.CONNECTING
         || this.phase == CallManager.Phase.ACTIVE
         || this.phase == CallManager.Phase.RECONNECTING;
   }

   public boolean live() {
      return this.phase == CallManager.Phase.CONNECTING || this.phase == CallManager.Phase.ACTIVE || this.phase == CallManager.Phase.RECONNECTING;
   }

   public long durationMs() {
      return this.everConnected ? System.currentTimeMillis() - this.connectedAt : 0L;
   }

   public long phaseAgeMs() {
      return System.currentTimeMillis() - this.phaseAt;
   }

   public int quality() {
      if (this.phase != CallManager.Phase.RECONNECTING && !this.peerAway) {
         return this.session == null ? 0 : this.session.quality();
      } else {
         return 1;
      }
   }

   public void startCall(String peerUuid, boolean withVideo) {
      if (!this.inCall()) {
         this.error = null;
         if (!this.media.available()) {
            this.fail("Calls are unavailable: " + this.media.error());
         } else if (!this.phone.online()) {
            this.fail(this.phone.statusMessage());
         } else {
            this.reset(peerUuid, withVideo, true);
            this.setPhase(CallManager.Phase.DIALING);
            this.phone.sounds.loop(Sounds.Sound.DIALING);
            int attempt = ++this.dialAttempt;
            this.phone.backend.request("call.start", "to", peerUuid, "video", withVideo).whenComplete((v, e) -> {
               if (this.phase == CallManager.Phase.DIALING && attempt == this.dialAttempt) {
                  if (e != null) {
                     String code = e instanceof BackendClient.RequestException re ? re.code : "error";
                     this.phone.sounds.stopLoop();
                     if ("busy".equals(code)) {
                        this.phone.sounds.play(Sounds.Sound.BUSY);
                        this.end("busy", false);
                     } else {
                        this.phone.sounds.play(Sounds.Sound.DECLINED);
                        this.error = e.getMessage();
                        this.end("unavailable", false);
                     }
                  } else {
                     JsonObject r = v.getAsJsonObject();
                     this.callId = Json.str(r, "callId");
                     if (Json.child(r, "peer") != null) {
                        this.phone.profileFrom(Json.child(r, "peer"));
                     }
                  }
               } else if (e == null) {
                  this.phone.backend.request("call.end", "callId", Json.str(v.getAsJsonObject(), "callId"));
               }
            });
         }
      }
   }

   public void accept() {
      if (this.phase == CallManager.Phase.INCOMING) {
         if (!this.media.available()) {
            this.fail("Calls are unavailable: " + this.media.error());
            this.decline();
         } else {
            this.phone.sounds.stopLoop();
            String id = this.callId;
            this.setPhase(CallManager.Phase.CONNECTING);
            this.phone.backend.request("call.accept", "callId", id).whenComplete((v, e) -> {
               // Hanging up while the answer is on its way must not start the microphone or camera.
               if (id.equals(this.callId) && this.phase == CallManager.Phase.CONNECTING) {
                  if (e != null) {
                     this.error = e.getMessage();
                     this.end("failed", true);
                  } else {
                     JsonArray ice = Json.arr(v.getAsJsonObject(), "ice");
                     this.openSession(ice.isEmpty() ? this.phone.iceServers : ice);
                  }
               }
            });
         }
      }
   }

   public void decline() {
      if (this.phase == CallManager.Phase.INCOMING) {
         this.phone.backend.request("call.decline", "callId", this.callId);
         this.end("declined_by_me", false);
      }
   }

   public void hangup() {
      if (this.inCall()) {
         if (this.callId != null) {
            this.phone.backend.request("call.end", "callId", this.callId);
         } else if (this.phase == CallManager.Phase.DIALING) {
            // Hung up before the server answered: "call.end" without an id ends the call we are placing.
            this.phone.backend.request("call.end");
         }

         this.end("hangup_by_me", true);
      }
   }

   public void toggleMic() {
      this.micOn = !this.micOn;
      if (this.session != null) {
         this.session.setMicEnabled(this.micOn);
      }

      this.sendMediaState();
   }

   public void setVideoMode(RtcSession.VideoMode m) {
      if (this.video) {
         this.videoChosen = true;
         this.videoMode = m;
         if (this.session != null) {
            this.session.setVideoMode(m);
         }

         this.sendMediaState();
      }
   }

   /** Whether the game view is flipped to show your own character. */
   public boolean selfie() {
      return this.selfie;
   }

   /** Turns the view round: your own character, or what you see. */
   public void flip() {
      if (this.video && this.videoMode != RtcSession.VideoMode.OFF) {
         this.selfie = !this.selfie;
         this.sendMediaState();
      }
   }

   /** Says whether you are watching them on your whole window, so they can send a sharper picture. */
   public void setFullScreen(boolean full) {
      if (full != this.watchingFull) {
         this.watchingFull = full;
         this.sendView();
      }
   }

   public boolean peerFullScreen() {
      return this.peerFull;
   }

   private void sendView() {
      if (this.callId != null && this.live()) {
         this.phone.backend.request("call.signal", "callId", this.callId, "data", Json.obj("view", this.watchingFull ? "full" : "small"));
      }
   }

   public void applyCallVolume() {
      if (this.session != null) {
         this.session.setRemoteVolume(this.phone.config.callVolume);
      }
   }

   public JsonObject helloExtras() {
      String id = this.callId;
      CallManager.Phase p = this.phase;
      return id != null && (p == CallManager.Phase.CONNECTING || p == CallManager.Phase.ACTIVE || p == CallManager.Phase.RECONNECTING)
         ? Json.obj("activeCall", Json.obj("callId", id))
         : new JsonObject();
   }

   public void onEvent(String type, JsonObject msg) {
      String id = Json.str(msg, "callId");
      switch (type) {
         case "call.incoming":
            Model.Profile from = this.phone.profileFrom(Json.child(msg, "from"));
            if (this.inCall()) {
               return;
            }

            if (this.phone.blocks.contains(from.uuid)) {
               return;
            }

            this.reset(from.uuid, Json.bool(msg, "video", false), false);
            this.callId = id;
            this.setPhase(CallManager.Phase.INCOMING);
            if (!this.phone.config.doNotDisturb) {
               this.phone.sounds.loop(Sounds.Sound.RINGTONE);
            }

            this.phone.notifier.post(Notifier.Kind.INCOMING_CALL, from.username, this.video ? "Incoming video call…" : "Incoming call…", from.uuid);
            break;
         case "call.accepted":
            if (!this.caller || this.phase != CallManager.Phase.DIALING || this.callId != null && !this.callId.equals(id)) {
               return;
            }

            this.callId = id;
            this.phone.sounds.stopLoop();
            this.setPhase(CallManager.Phase.CONNECTING);
            JsonArray fresh = Json.arr(msg, "ice");
            this.openSession(fresh.isEmpty() ? this.phone.iceServers : fresh);
            this.session.createOffer(false);
            this.offerAt = System.currentTimeMillis();
            break;
         case "call.ended":
            if (id == null || !id.equals(this.callId)) {
               return;
            }

            String reason = Json.str(msg, "reason", "hangup");
            this.phone.sounds.stopLoop();
            switch (reason) {
               case "declined":
                  this.phone.sounds.play(Sounds.Sound.DECLINED);
               case "answered_elsewhere":
               case "gone":
                  break;
               default:
                  this.phone.sounds.play(Sounds.Sound.ENDED);
            }

            this.end(reason, false);
            break;
         case "call.signal":
            if (id != null && id.equals(this.callId) && this.inCall()) {
               JsonObject data = Json.child(msg, "data");
               // Older games ignore a signal that is neither an offer, an answer nor a route.
               String view = Json.str(data, "view");
               if (view != null) {
                  this.peerFull = "full".equals(view);
               } else if (this.session != null) {
                  this.session.onSignal(data);
               } else {
                  // The caller's offer can overtake the reply to our "accept".
                  this.early.add(data);
               }
            }
            break;
         case "call.media":
            if (id == null || !id.equals(this.callId)) {
               return;
            }

            this.remoteMic = Json.bool(msg, "mic", true);
            this.remoteCam = Json.bool(msg, "cam", true);
            this.remoteSource = Json.str(msg, "source", "");
            break;
         case "call.peer_reconnecting":
            if (id != null && id.equals(this.callId)) {
               this.peerAway = true;
               if (this.phase == CallManager.Phase.ACTIVE && this.session != null && this.session.state() != RTCPeerConnectionState.CONNECTED) {
                  this.setPhase(CallManager.Phase.RECONNECTING);
               }
            }
            break;
         case "call.peer_resumed":
            if (id == null || !id.equals(this.callId)) {
               return;
            }

            this.peerAway = false;
            this.sendMediaState();
            if (this.watchingFull) {
               this.sendView();
            }

            if (this.caller && this.session != null) {
               this.session.createOffer(true);
               this.iceRestartAt = System.currentTimeMillis();
            }
            break;
         case "call.resumed":
            if (id != null && id.equals(this.callId)) {
               this.backendAway = false;
            }
      }
   }

   public void onBackendLost() {
      this.backendAway = true;
      if (this.phase == CallManager.Phase.DIALING || this.phase == CallManager.Phase.INCOMING) {
         this.phone.sounds.stopLoop();
         this.error = "Connection lost";
         this.end("connection_lost", false);
      }
   }

   public void onBackendReady() {
      this.backendAway = false;
   }

   private void openSession(JsonArray ice) {
      if (this.session != null) {
         this.session.close();
      }

      RtcSession s = new RtcSession(this.media, this.phone.config, ice, this.video, new RtcSession.Listener() {
         @Override
         public void signal(JsonObject data) {
            CallManager.this.phone.clientThread.execute(() -> {
               if (CallManager.this.callId != null && CallManager.this.inCall()) {
                  CallManager.this.phone.backend.request("call.signal", "callId", CallManager.this.callId, "data", data);
               }
            });
         }

         @Override
         public void connectionState(RTCPeerConnectionState state) {
            CallManager.this.phone.clientThread.execute(() -> CallManager.this.onConnectionState(state));
         }

         @Override
         public void error(String message) {
            CallManager.this.phone.clientThread.execute(() -> CallManager.this.error = message);
         }
      });
      this.session = s;
      this.early.forEach(s::onSignal);
      this.early.clear();
      s.setMicEnabled(this.micOn);
      s.setRemoteVolume(this.phone.config.callVolume);
      if (this.video) {
         if (!this.videoChosen) {
            this.videoMode = this.defaultVideoMode();
         }

         s.setVideoMode(this.videoMode);
      }

      this.sendMediaState();
   }

   private RtcSession.VideoMode defaultVideoMode() {
      if (!this.phone.config.cameraOnForCalls) {
         return RtcSession.VideoMode.OFF;
      } else {
         return this.phone.config.gameCapturePermission ? RtcSession.VideoMode.MINECRAFT : RtcSession.VideoMode.OFF;
      }
   }

   private void onConnectionState(RTCPeerConnectionState state) {
      if (this.live()) {
         switch (state) {
            case CONNECTED:
               if (!this.everConnected) {
                  this.everConnected = true;
                  this.connectedAt = System.currentTimeMillis();
                  this.phone.sounds.play(Sounds.Sound.CONNECTED);
               }

               this.setPhase(CallManager.Phase.ACTIVE);
               this.sendMediaState();
               break;
            case DISCONNECTED:
            case FAILED:
               this.setPhase(CallManager.Phase.RECONNECTING);
               if (this.caller) {
                  this.iceRestartAt = System.currentTimeMillis() + 1500L;
               }
         }
      }
   }

   private void sendMediaState() {
      if (this.callId != null && this.live()) {
         String src = this.videoMode == RtcSession.VideoMode.MINECRAFT ? (this.selfie ? "selfie" : "minecraft") : "";
         this.phone
            .backend
            .request("call.media", "callId", this.callId, "mic", this.micOn, "cam", this.video && this.videoMode != RtcSession.VideoMode.OFF, "source", src);
      }
   }

   public void tick() {
      long now = System.currentTimeMillis();
      if (this.phase == CallManager.Phase.ENDED && this.phaseAgeMs() > 2500L) {
         this.setPhase(CallManager.Phase.IDLE);
      } else if (this.session != null && this.live()) {
         if (this.videoMode != RtcSession.VideoMode.OFF && this.session.videoMode() == RtcSession.VideoMode.OFF) {
            this.videoMode = RtcSession.VideoMode.OFF;
            this.sendMediaState();
         }

         if (now - this.lastStats > 2000L) {
            this.lastStats = now;
            this.session.updateStats();
         }

         if (this.phase == CallManager.Phase.RECONNECTING) {
            if (this.caller && !this.peerAway && !this.backendAway && this.phone.online() && this.iceRestartAt > 0L && now > this.iceRestartAt) {
               this.session.createOffer(true);
               this.iceRestartAt = now + 5000L;
            }

            if (this.phaseAgeMs() > 45000L) {
               this.error = "Connection lost";
               this.hangup();
            }
         }

         if (this.phase == CallManager.Phase.CONNECTING) {
            // No answer means the offer or the answer was lost. With one, give the routes longer.
            long wait = this.session.answered() ? 20000L : 8000L;
            if (this.caller && !this.backendAway && this.phone.online() && now - this.offerAt > wait) {
               this.session.createOffer(true);
               this.offerAt = now;
            }

            if (this.phaseAgeMs() > 45000L) {
               this.error = "Could not connect the call. Try again.";
               this.hangup();
            }
         }
      }
   }

   private void reset(String peerUuid, boolean withVideo, boolean asCaller) {
      if (this.session != null) {
         this.session.close();
      }

      this.session = null;
      this.peer = peerUuid;
      this.video = withVideo;
      this.caller = asCaller;
      this.callId = null;
      this.error = null;
      this.everConnected = false;
      this.connectedAt = 0L;
      this.micOn = true;
      this.videoMode = withVideo && asCaller ? this.defaultVideoMode() : RtcSession.VideoMode.OFF;
      this.selfie = false;
      this.videoChosen = false;
      this.early.clear();
      this.remoteMic = true;
      this.remoteCam = withVideo;
      this.remoteSource = "";
      this.peerAway = false;
      this.peerFull = false;
      this.watchingFull = false;
      this.endReason = null;
      this.iceRestartAt = 0L;
   }

   private void setPhase(CallManager.Phase p) {
      if (this.phase != p) {
         this.phaseAt = System.currentTimeMillis();
      }

      this.phase = p;
   }

   private void fail(String message) {
      this.error = message;
      this.phone.notifier.post(Notifier.Kind.SYSTEM, "Call failed", message, null);
   }

   private void end(String reason, boolean playSound) {
      this.phone.sounds.stopLoop();
      if (playSound) {
         this.phone.sounds.play(Sounds.Sound.ENDED);
      }

      if (this.session != null) {
         this.session.close();
      }

      this.session = null;
      this.endReason = reason;
      System.out.println("[GlobalPhone] call ended: " + reason + (this.error == null ? "" : " (" + this.error + ")"));
      this.setPhase(CallManager.Phase.ENDED);
      this.phone.callHistoryLoaded = false;
   }

   public void shutdown() {
      if (this.inCall()) {
         this.hangup();
      }

      if (this.session != null) {
         this.session.close();
      }

      this.media.shutdown();
   }

   public static enum Phase {
      IDLE,
      DIALING,
      INCOMING,
      CONNECTING,
      ACTIVE,
      RECONNECTING,
      ENDED;
   }
}

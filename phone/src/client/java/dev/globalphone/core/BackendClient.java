package dev.globalphone.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.concurrent.CompletableFuture;

/** What the phone needs from whatever carries its texts and calls. River friends do, here. */
public interface BackendClient {
   enum Status {
      OFFLINE,
      CONNECTING,
      ONLINE,
      AUTH_ERROR,
      REJECTED,
      STOPPED
   }

   interface Handler {
      void onReady(JsonObject ready);

      void onEvent(String type, JsonObject message);

      void onStatus(Status status, String detail);
   }

   final class RequestException extends RuntimeException {
      public final String code;

      public RequestException(String code, String message) {
         super(message == null ? code : message);
         this.code = code;
      }
   }

   Status status();

   /** Whether messages and calls with this player are end-to-end encrypted. */
   default boolean encrypted(String uuid) {
      return false;
   }

   void start();

   void stop();

   void reconnectNow();

   /** Completes on the client thread. */
   CompletableFuture<JsonElement> request(String op, JsonObject args);

   default CompletableFuture<JsonElement> request(String op, Object... kv) {
      return this.request(op, Json.obj(kv));
   }
}

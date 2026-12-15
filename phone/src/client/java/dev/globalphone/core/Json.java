package dev.globalphone.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class Json {
   public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   public static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();

   private Json() {
   }

   public static JsonObject parse(String s) {
      JsonElement e = JsonParser.parseString(s);
      return e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
   }

   public static JsonObject obj(Object... kv) {
      JsonObject o = new JsonObject();

      for (int i = 0; i + 1 < kv.length; i += 2) {
         put(o, (String)kv[i], kv[i + 1]);
      }

      return o;
   }

   public static void put(JsonObject o, String k, Object v) {
      if (v == null) {
         o.add(k, null);
      } else if (v instanceof JsonElement je) {
         o.add(k, je);
      } else if (v instanceof String s) {
         o.addProperty(k, s);
      } else if (v instanceof Number n) {
         o.addProperty(k, n);
      } else if (v instanceof Boolean b) {
         o.addProperty(k, b);
      } else {
         o.addProperty(k, v.toString());
      }
   }

   public static String str(JsonObject o, String k) {
      if (o == null) {
         return null;
      } else {
         JsonElement e = o.get(k);
         return e != null && !e.isJsonNull() ? e.getAsString() : null;
      }
   }

   public static String str(JsonObject o, String k, String def) {
      String s = str(o, k);
      return s == null ? def : s;
   }

   public static long num(JsonObject o, String k, long def) {
      if (o == null) {
         return def;
      } else {
         JsonElement e = o.get(k);
         return e != null && !e.isJsonNull() ? e.getAsLong() : def;
      }
   }

   public static boolean bool(JsonObject o, String k, boolean def) {
      if (o == null) {
         return def;
      } else {
         JsonElement e = o.get(k);
         return e != null && !e.isJsonNull() ? e.getAsBoolean() : def;
      }
   }

   public static JsonObject child(JsonObject o, String k) {
      if (o == null) {
         return null;
      } else {
         JsonElement e = o.get(k);
         return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
      }
   }

   public static JsonArray arr(JsonObject o, String k) {
      if (o == null) {
         return new JsonArray();
      } else {
         JsonElement e = o.get(k);
         return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
      }
   }

   public static JsonArray arr(JsonElement e) {
      return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
   }
}

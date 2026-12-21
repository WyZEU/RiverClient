package dev.globalphone.core;

public interface Notifier {
   Notifier NONE = (k, t, b, s) -> {};

   void post(Notifier.Kind var1, String var2, String var3, String var4);

   public static enum Kind {
      MESSAGE,
      MISSED_CALL,
      INCOMING_CALL,
      CONTACT_ONLINE,
      CONTACT_OFFLINE,
      SYSTEM;
   }
}

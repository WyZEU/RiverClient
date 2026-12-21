package dev.globalphone.core.audio;

public interface Sounds {
   Sounds NONE = new Sounds() {
      @Override
      public void play(Sounds.Sound s) {
      }

      @Override
      public void loop(Sounds.Sound s) {
      }

      @Override
      public void stopLoop() {
      }
   };

   void play(Sounds.Sound var1);

   void loop(Sounds.Sound var1);

   void stopLoop();

   default void preview(Sounds.Sound s, int variant) {
      this.play(s);
   }

   public static enum Sound {
      RINGTONE,
      DIALING,
      CONNECTED,
      ENDED,
      BUSY,
      DECLINED,
      MESSAGE,
      NOTIFY;
   }
}

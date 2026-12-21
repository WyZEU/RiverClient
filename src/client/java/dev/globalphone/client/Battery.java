package dev.globalphone.client;

//? if <26.4 {
import java.util.List;
//?}
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
//? if <26.4 {
import oshi.SystemInfo;
//?}
//? if <26.4 {
import oshi.hardware.PowerSource;
//?}

@Environment(EnvType.CLIENT)
public final class Battery {
   private static volatile int percent = -1;
   private static volatile boolean charging = true;
   private static volatile long lastPoll;
   private static volatile boolean polling;

   private Battery() {
   }

   public static int percent() {
      poll();
      return percent;
   }

   public static boolean charging() {
      poll();
      return charging;
   }

   private static void poll() {
      long now = System.currentTimeMillis();
      if (!polling && now - lastPoll >= 60000L) {
         polling = true;
         lastPoll = now;
         CompletableFuture.runAsync(() -> {
            try {
//? if >=26.4 {
/*               percent = -1;
               charging = true;
*///?} else {
               List<PowerSource> sources = new SystemInfo().getHardware().getPowerSources();
               if (sources.isEmpty()) {
                  percent = -1;
                  charging = true;
               } else {
                  PowerSource p = sources.get(0);
                  double cap = p.getRemainingCapacityPercent();
                  percent = cap > 0.0 ? (int)Math.round(cap * 100.0) : -1;
                  charging = p.isCharging() || p.isPowerOnLine();
               }
//?}
            } catch (Throwable var7) {
               percent = -1;
            } finally {
               polling = false;
            }
         });
      }
   }
}

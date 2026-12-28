package dev.globalphone.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class TimeFmt {
   private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT);
   private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH);
   private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
   private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH);

   private TimeFmt() {
   }

   private static ZonedDateTime at(long ms) {
      return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault());
   }

   private static final DateTimeFormatter CLOCK_12 = DateTimeFormatter.ofPattern("h:mm", Locale.ROOT);
   /** Set from the phone's settings. */
   public static boolean twelveHour;

   public static String clock(long ms) {
      return (twelveHour ? CLOCK_12 : CLOCK).format(at(ms));
   }

   public static String longDate(long ms) {
      return LONG_DATE.format(at(ms));
   }

   public static String shortStamp(long ms) {
      if (ms <= 0L) {
         return "";
      } else {
         LocalDate d = at(ms).toLocalDate();
         LocalDate today = LocalDate.now();
         if (d.equals(today)) {
            return clock(ms);
         } else if (d.equals(today.minusDays(1L))) {
            return "Yesterday";
         } else {
            return d.isAfter(today.minusDays(7L)) ? DAY.format(at(ms)) : DATE.format(at(ms));
         }
      }
   }

   public static String relative(long ms) {
      long s = Math.max(0L, (System.currentTimeMillis() - ms) / 1000L);
      if (s < 60L) {
         return "just now";
      } else if (s < 3600L) {
         return s / 60L + " min ago";
      } else {
         return s < 86400L ? s / 3600L + " h ago" : shortStamp(ms);
      }
   }

   public static String duration(long ms) {
      long s = ms / 1000L;
      return s >= 3600L
         ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600L, s / 60L % 60L, s % 60L)
         : String.format(Locale.ROOT, "%d:%02d", s / 60L, s % 60L);
   }
}

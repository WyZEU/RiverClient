package dev.globalphone.core;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

/** The text behind "Report a bug": versions plus the end of the game log, with private things taken out. */
public final class BugReport {
   private static final int TAIL_BYTES = 256 * 1024;
   private static final int LAST_LINES = 60;
   private static final int EARLIER_PHONE_LINES = 30;
   private static final int LINE_CHARS = 400;
   private static final Pattern IPV4 = Pattern.compile("\\b(?!127\\.0\\.0\\.1\\b)(\\d{1,3}\\.){3}\\d{1,3}\\b");
   private static final Pattern SECRET = Pattern.compile("(?i)(access[_-]?token|token|session[_ -]?id|bearer|password|secret)([\"'=: ]+)\\S+");
   private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9._-]+");

   private BugReport() {
   }

   public static String build(List<String> facts, Path log, String userHome) {
      StringBuilder out = new StringBuilder("Global Phone bug report\n");

      for (String fact : facts) {
         out.append(redact(fact, userHome)).append('\n');
      }

      out.append("\nWhat happened:\n\n\n--- game log ---\n");

      for (String line : logLines(log)) {
         out.append(redact(line, userHome)).append('\n');
      }

      return out.toString();
   }

   /** The last lines of the log, preceded by earlier lines from this mod. Chat is left out. */
   static List<String> logLines(Path log) {
      Deque<String> last = new ArrayDeque<>();
      Deque<String> earlier = new ArrayDeque<>();

      try (RandomAccessFile file = new RandomAccessFile(log.toFile(), "r")) {
         long start = Math.max(0L, file.length() - TAIL_BYTES);
         byte[] bytes = new byte[(int)(file.length() - start)];
         file.seek(start);
         file.readFully(bytes);
         String[] lines = new String(bytes, StandardCharsets.UTF_8).split("\\R");

         for (int i = start > 0L ? 1 : 0; i < lines.length; i++) {
            if (!lines[i].contains("[CHAT]")) {
               last.add(lines[i]);
               if (last.size() > LAST_LINES) {
                  String old = last.removeFirst();
                  if (old.contains("GlobalPhone") || old.contains("globalphone")) {
                     earlier.add(old);
                     if (earlier.size() > EARLIER_PHONE_LINES) {
                        earlier.removeFirst();
                     }
                  }
               }
            }
         }
      } catch (IOException var11) {
         return List.of("(could not read the game log)");
      }

      List<String> out = new ArrayList<>(earlier);
      out.addAll(last);
      return out;
   }

   static String redact(String line, String userHome) {
      if (userHome != null && userHome.length() > 2) {
         line = line.replace(userHome, "~").replace(userHome.replace('\\', '/'), "~");
      }

      line = JWT.matcher(line).replaceAll("<token>");
      line = SECRET.matcher(line).replaceAll("$1$2<removed>");
      line = IPV4.matcher(line).replaceAll("<ip>");
      return line.length() > LINE_CHARS ? line.substring(0, LINE_CHARS) + "…" : line;
   }
}

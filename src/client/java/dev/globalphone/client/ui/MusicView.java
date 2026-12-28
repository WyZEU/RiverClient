package dev.globalphone.client.ui;

import dev.globalphone.client.CoverArt;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.wyz.clientcore.lyrics.LyricLine;
import dev.wyz.clientcore.lyrics.LyricWord;
import dev.wyz.clientcore.phone.PhoneMusic;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** The song playing on this PC, with its lyrics following along. */
@Environment(EnvType.CLIENT)
final class MusicView extends View {
   private static final int BRIGHT = 0xFFFFFFFF;
   private static final int QUIET = 0x80FFFFFF;
   /** Lyrics take the whole screen. */
   private boolean reading;

   MusicView(PhoneOS os) {
      super(os);
   }

   @Override
   public boolean darkStatusBar() {
      return true;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      PhoneMusic.Song song = PhoneMusic.song();
      CoverArt.backdrop(g, song == null ? "" : song.artFile, w, h);
      g.hit(0.0F, 24.0F, 34.0F, 24.0F, this.os::back);
      g.glyph(Textures.Glyph.BACK, 12.0F, 30.0F, 10.0F, BRIGHT);
      if (song == null) {
         g.glyph(Textures.Glyph.NOTE, w / 2.0F - 20.0F, 130.0F, 40.0F, QUIET);
         g.boldCentered("Nothing playing", w / 2.0F, 186.0F, BRIGHT, 1.0F);
         List<net.minecraft.util.FormattedCharSequence> lines = g.wrap(PhoneMusic.status(), w - 40.0F, 0.7F);
         for (int i = 0; i < lines.size(); i++) {
            g.text(lines.get(i), w / 2.0F - g.width(lines.get(i), 0.7F) / 2.0F, 204.0F + i * 10.0F, QUIET, 0.7F);
         }

         return;
      }

      if (this.reading) {
         CoverArt.draw(g, song.artFile, 36.0F, 27.0F, 18.0F, 4.0F, 0xFF101418);
         g.bold(g.ellipsize(song.title, w - 70.0F, 0.7F), 60.0F, 28.0F, BRIGHT, 0.7F);
         g.text(g.ellipsize(song.artist, w - 70.0F, 0.6F), 60.0F, 38.0F, QUIET, 0.6F);
         this.lyrics(g, song, w, 56.0F, h - 24.0F, 1.15F);
      } else {
         // The cover's corners are cut with the colour behind it, which the backdrop keeps dark.
         CoverArt.draw(g, song.artFile, (w - 118.0F) / 2.0F, 46.0F, 118.0F, 12.0F, 0xFF101418);
         g.boldCentered(g.ellipsize(song.title, w - 24.0F, 1.0F), w / 2.0F, 174.0F, BRIGHT, 1.0F);
         g.textCentered(g.ellipsize(song.artist, w - 24.0F, 0.72F), w / 2.0F, 188.0F, QUIET, 0.72F);
         this.progress(g, song, w);
         this.controls(g, song, w);
         this.lyrics(g, song, w, 258.0F, h - 24.0F, 0.85F);
      }
   }

   private void progress(Gfx g, PhoneMusic.Song song, float w) {
      float x = 20.0F;
      float width = w - 40.0F;
      float k = song.durationMs > 0L ? Math.min(1.0F, (float)song.positionMs / song.durationMs) : 0.0F;
      g.round(x, 204.0F, width, 2.4F, 1.2F, 0x40FFFFFF);
      g.round(x, 204.0F, width * k, 2.4F, 1.2F, BRIGHT);
      g.text(time(song.positionMs), x, 210.0F, QUIET, 0.55F);
      g.textRight(time(song.durationMs), x + width, 210.0F, QUIET, 0.55F);
   }

   private static String time(long ms) {
      long s = Math.max(0L, ms / 1000L);
      return s / 60L + (s % 60L < 10L ? ":0" : ":") + s % 60L;
   }

   private void controls(Gfx g, PhoneMusic.Song song, float w) {
      float cy = 232.0F;
      int tint = song.canControl ? BRIGHT : 0x40FFFFFF;
      g.glyph(Textures.Glyph.PREVIOUS, w / 2.0F - 52.0F, cy - 8.0F, 16.0F, tint);
      g.circle(w / 2.0F, cy, 16.0F, song.canControl ? BRIGHT : 0x40FFFFFF);
      g.glyph(song.playing ? Textures.Glyph.PAUSE : Textures.Glyph.PLAY, w / 2.0F - 7.0F, cy - 7.0F, 14.0F, 0xFF101418);
      g.glyph(Textures.Glyph.NEXT, w / 2.0F + 36.0F, cy - 8.0F, 16.0F, tint);
      if (song.canControl) {
         g.hit(w / 2.0F - 56.0F, cy - 13.0F, 26.0F, 26.0F, () -> PhoneMusic.control("prev"));
         g.hit(w / 2.0F - 16.0F, cy - 16.0F, 32.0F, 32.0F, () -> PhoneMusic.control("playpause"));
         g.hit(w / 2.0F + 30.0F, cy - 13.0F, 26.0F, 26.0F, () -> PhoneMusic.control("next"));
      }
   }

   private void lyrics(Gfx g, PhoneMusic.Song song, float w, float top, float bottom, float size) {
      PhoneMusic.Words words = PhoneMusic.words(song);
      g.hit(0.0F, top, w, bottom - top, () -> this.reading = !this.reading);
      if (words.lines.isEmpty()) {
         g.textCentered(words.note, w / 2.0F, top + 18.0F, QUIET, 0.7F);
         return;
      }

      float lh = 9.0F * size + 3.0F;
      float y = top + 2.0F;
      g.pushClip(0.0F, top, w, bottom - top);
      // The line before the current one stays at the top, then what is coming.
      for (int i = Math.max(0, words.index - 1); i < words.lines.size() && y < bottom - lh; i++) {
         LyricLine line = words.lines.get(i);
         String text = line.getText().isBlank() ? "♪" : line.getText();
         if (i == words.index && line.getWords() != null && !line.getWords().isEmpty()) {
            y = this.sung(g, line.getWords(), words.positionMs, w, y, size, lh);
         } else {
            int color = i == words.index ? BRIGHT : QUIET;
            for (net.minecraft.util.FormattedCharSequence part : g.wrap(text, w - 24.0F, size)) {
               g.text(part, 12.0F, y, color, size);
               y += lh;
            }
         }

         y += 5.0F;
      }

      g.popClip();
   }

   /** The current line word by word: each lights up in the chosen colour as it is sung. */
   private float sung(Gfx g, List<LyricWord> words, long position, float w, float y, float size, float lh) {
      float x = 12.0F;
      for (LyricWord word : words) {
         String text = word.getText().trim();
         if (text.isEmpty()) {
            continue;
         }

         float width = g.width(text, size);
         if (x > 12.0F && x + width > w - 12.0F) {
            x = 12.0F;
            y += lh;
         }

         g.bold(text, x, y, position >= word.getStartMs() ? Theme.mix(Theme.ACCENT, BRIGHT, 0.35F) : BRIGHT, size);
         x += width + g.width(" ", size);
      }

      return y + lh;
   }
}

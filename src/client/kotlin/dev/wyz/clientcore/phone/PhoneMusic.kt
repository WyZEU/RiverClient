package dev.wyz.clientcore.phone

import dev.wyz.clientcore.lyrics.LrcParser
import dev.wyz.clientcore.lyrics.LyricLine
import dev.wyz.clientcore.lyrics.LyricsService
import dev.wyz.clientcore.lyrics.LyricsState
import dev.wyz.clientcore.media.CoverLookup
import dev.wyz.clientcore.media.MediaSession
import dev.wyz.clientcore.media.MusicJam
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.LyricsModule
import dev.wyz.clientcore.module.impl.NowPlayingModule

/** What the phone's Music app shows: the song playing on this PC, from the same sources as River's HUD. */
object PhoneMusic {
    class Song(
        @JvmField val title: String,
        @JvmField val artist: String,
        @JvmField val album: String,
        @JvmField val positionMs: Long,
        @JvmField val durationMs: Long,
        @JvmField val playing: Boolean,
        @JvmField val artFile: String,
        @JvmField val canControl: Boolean
    )

    class Words(@JvmField val lines: List<LyricLine>, @JvmField val index: Int, @JvmField val positionMs: Long, @JvmField val note: String)

    @JvmStatic
    fun song(): Song? {
        val np = ModuleRegistry.get<NowPlayingModule>("now_playing")
        fun cover(file: String, title: String, artist: String) =
            file.ifBlank { if (np?.artAllowed() != false) CoverLookup.fileFor(title, artist) else "" }
        if (MusicJam.following) {
            val t = MusicJam.playback() ?: return null
            return Song(t.title, t.artist, t.album, t.positionMs, t.durationMs, t.playing, cover("", t.title, t.artist), false)
        }
        MediaSession.current()?.let {
            return Song(it.title, it.artist, it.album, it.positionMs, it.durationMs, it.playing, cover(it.artFile, it.title, it.artist), true)
        }
        // The launcher's feed, for when this game's own reader has nothing.
        val t = np?.playback() ?: return null
        return Song(t.title, t.artist, t.album, t.positionMs, t.durationSec * 1000L, t.playing, cover("", t.title, t.artist), false)
    }

    @JvmStatic
    fun words(song: Song): Words {
        val lines: List<LyricLine>? = if (MusicJam.following) MusicJam.lyrics() else
            when (val state = LyricsService.stateFor(song.title, song.artist, song.album, (song.durationMs / 1000L).toInt())) {
                is LyricsState.Ready -> state.lines
                LyricsState.Loading -> return Words(emptyList(), -1, 0L, "Looking for lyrics")
                LyricsState.Missing -> null
            }
        if (lines.isNullOrEmpty()) return Words(emptyList(), -1, 0L, "No lyrics for this song")
        val position = song.positionMs + (ModuleRegistry.get<LyricsModule>("lyrics")?.offsetMs() ?: 0)
        return Words(lines, LrcParser.indexAt(lines, position), position, "")
    }

    /** "prev", "playpause" or "next". */
    @JvmStatic
    fun control(action: String) {
        MediaSession.command(action)
    }

    @JvmStatic
    fun status(): String = MediaSession.status() ?: "Play a song in Spotify or YouTube Music"
}

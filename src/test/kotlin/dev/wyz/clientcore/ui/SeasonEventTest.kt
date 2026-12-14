package dev.wyz.clientcore.ui

import com.google.gson.JsonObject
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SeasonEventTest {
    @Test fun `Christmas returns for the holidays without a playtime reward`() {
        for (year in 2026..2027) {
            val start = LocalDate.of(year, 12, 1)
            val last = LocalDate.of(year + 1, 1, 2)
            assertNull(Seasons.forDate(start.minusDays(1)))
            assertEquals("christmas", Seasons.forDate(start)?.id)
            assertNull(Seasons.forDate(start)?.eventId)
            assertEquals("christmas", Seasons.forDate(last)?.id)
            assertNull(Seasons.forDate(last.plusDays(1)))
        }
        assertFalse(SeasonEvent.kept("christmas"))
    }

    @Test fun `legacy Christmas heartbeats cannot grant a permanent unlock`() {
        fun event(id: String, cosmetic: String) = JsonObject().apply {
            addProperty("id", id)
            addProperty("cosmetic", cosmetic)
            addProperty("playedMs", 36_000_000L)
            addProperty("goalMs", 36_000_000L)
            addProperty("endsAt", 1_800_000_000_000L)
            addProperty("done", true)
        }
        SeasonEvent.apply(event("halloween2026", "halloween"))
        assertEquals("halloween", SeasonEvent.status?.cosmetic)
        SeasonEvent.apply(event("christmas2026", "christmas"))
        assertNull(SeasonEvent.status)
        SeasonEvent.apply(event("halloween2026", "christmas"))
        assertNull(SeasonEvent.status)
    }
}

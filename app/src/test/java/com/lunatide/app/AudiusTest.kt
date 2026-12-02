package com.lunatide.app

import com.lunatide.app.data.Audius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudiusTest {
    private val body = """{"data":[
      {"id":"abc","title":"Lagu A","duration":125,"is_streamable":true,
       "user":{"name":"Artis A"},"artwork":{"150x150":"https://x/150.jpg","480x480":"https://x/480.jpg"}},
      {"id":"gated","title":"Premium","duration":10,"stream_conditions":{"usdc_purchase":{}}},
      {"id":"off","title":"Mati","duration":10,"is_streamable":false},
      {"id":"","title":"Tanpa id"}]}"""

    @Test fun parsesPlayableTracksOnly() {
        val tracks = Audius.parse(body)
        assertEquals(1, tracks.size)
        val t = tracks[0]
        assertEquals("au:abc", t.id)
        assertEquals("Artis A", t.artist)
        assertEquals(125_000L, t.durationMs)
        assertEquals("https://x/480.jpg", t.artwork)
        assertTrue(t.isOnline)
    }
}

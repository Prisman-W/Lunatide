package com.lunatide.app

import com.lunatide.app.data.YouTube
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeTest {
    @Test fun videoIdFromWatchUrl() {
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", YouTube.videoId("https://music.youtube.com/watch?list=x&v=dQw4w9WgXcQ"))
    }

    @Test fun videoIdRejectsOtherUrls() {
        assertNull(YouTube.videoId("https://www.youtube.com/channel/UC123"))
        assertNull(YouTube.videoId("https://example.com/watch?v=short"))
    }

    @Test fun watchUrlRoundTrip() {
        assertEquals("abcdefghijk", YouTube.videoId(YouTube.watchUrl("abcdefghijk")))
    }
}

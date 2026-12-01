package com.lunatide.app

import com.lunatide.app.audio.Synth
import com.lunatide.app.data.Catalog
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SynthTest {
    @Test fun renderIsDeterministicAndAudible() {
        val a = Synth.render(Catalog.songs[0])
        assertArrayEquals(a, Synth.render(Catalog.songs[0]), 0f)
        assertTrue(a.maxOf { kotlin.math.abs(it) } > 0.1f)
    }

    @Test fun wavSizeMatchesSamples() {
        val file = File.createTempFile("lunatide", ".wav").also { it.delete() }
        Synth.writeWav(FloatArray(100), file)
        assertEquals(244L, file.length())
        file.delete()
    }
}

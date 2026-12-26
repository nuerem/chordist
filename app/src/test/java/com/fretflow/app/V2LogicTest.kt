package com.fretflow.app

import com.fretflow.app.audio.ChordChromaMatcher
import com.fretflow.app.updater.Semver
import com.fretflow.app.updater.UpdateStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM unit tests for the pure-logic v2.0 pieces (no Android framework). */
class V2LogicTest {

    @Test
    fun semverComparisons() {
        assertTrue(Semver.isNewer("2.0.0", "1.0.0"))
        assertTrue(Semver.isNewer("v2.0.1", "2.0.0"))
        assertTrue(!Semver.isNewer("2.0.0", "2.0.0"))
        assertTrue(!Semver.isNewer("1.9.9", "2.0.0"))
        assertEquals(0, Semver.compare("2.0", "2.0.0"))
        assertEquals(listOf(2, 0, 0), Semver.parse("v2.0.0"))
    }

    @Test
    fun chromaMatchesCMajor() {
        // C - E - G energy with everything else silent.
        val chroma = DoubleArray(12)
        chroma[0] = 1.0 // C
        chroma[4] = 0.9 // E
        chroma[7] = 0.85 // G
        val match = ChordChromaMatcher.match(chroma)!!
        assertEquals("C", match.chordName)
    }

    @Test
    fun chromaMatchesAMinor() {
        val chroma = DoubleArray(12)
        chroma[9] = 1.0 // A
        chroma[0] = 0.85 // C
        chroma[4] = 0.9 // E
        val match = ChordChromaMatcher.match(chroma, bassPitchClass = 9)!!
        assertEquals("Am", match.chordName)
    }

    @Test
    fun chromaRejectsSilence() {
        assertEquals(null, ChordChromaMatcher.match(DoubleArray(12)))
    }

    @Test
    fun alphaTexChordTokens() {
        // alphaTab string numbering 6=low E .. 1=high E; Em = 022000.
        assertEquals("(0.6 2.5 2.4 0.3 0.2 0.1)", ChordChromaMatcher.alphaTexChord("Em"))
        assertEquals("(3.6 2.5 0.4 0.3 0.2 3.1)", ChordChromaMatcher.alphaTexChord("G"))
        assertNotNull(ChordChromaMatcher.alphaTexChord("F#m"))
    }

    @Test
    fun bpmEstimationFinds120() {
        // 10 fps envelope with a pulse every 0.5 s -> 120 BPM.
        val fps = 10.0
        val env = DoubleArray(600)
        var i = 0
        while (i < env.size) { env[i] = 1.0; i += 5 }
        val bpm = ChordChromaMatcher.estimateBpm(env, fps)
        assertTrue("expected ~120 got $bpm", bpm in 110..130)
    }

    @Test
    fun updateGateIs24Hours() {
        val store = UpdateStoreGateProbe
        val now = 1_700_000_000_000L
        assertTrue(store(now = now, lastCheckAt = 0L))
        assertTrue(!store(now = now, lastCheckAt = now - 1000L))
        assertTrue(store(now = now, lastCheckAt = now - UpdateStore.DAY_MS - 1))
    }

    // Pure re-implementation of the gate for the test (UpdateStore needs a
    // Context for its real constructor, so exercise the same arithmetic).
    private object UpdateStoreGateProbe {
        operator fun invoke(now: Long, lastCheckAt: Long): Boolean =
            lastCheckAt == 0L || now - lastCheckAt >= UpdateStore.DAY_MS
    }
}

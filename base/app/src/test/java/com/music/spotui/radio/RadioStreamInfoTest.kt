package com.music.spotui.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioStreamInfoTest {
    @Test fun noBitRateIsGivenBeforeEnoughSoundCameIn() {
        RadioStreamInfo.begin("https://radio.example.com/live")
        assertNull(RadioStreamInfo.measure(0))
        assertNull(RadioStreamInfo.measure(4_000))
    }

    @Test fun anAnnouncedBitRateTakesTheFirstNumber() {
        assertEquals(128, com.music.spotui.ui.components.RadioNerdStats.announced("128,128"))
        assertNull(com.music.spotui.ui.components.RadioNerdStats.announced("abc"))
        assertNull(com.music.spotui.ui.components.RadioNerdStats.announced(null))
    }

    @Test fun aCodecNamesItsProfile() {
        assertEquals("HE-AAC (AAC+) (mp4a.40.5)", com.music.spotui.ui.components.RadioNerdStats.codecLabel("audio/mp4a-latm", "mp4a.40.5"))
        assertEquals("MP3", com.music.spotui.ui.components.RadioNerdStats.codecLabel("audio/mpeg", null))
    }
}

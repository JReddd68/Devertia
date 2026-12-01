package com.music.spotui.data.preferences

import org.junit.Assert.*
import org.junit.Test

class PlayerCoverSizingTest {
    @Test fun roundedSizeIsTheNewMaximum() {
        val old = 0.45f
        val size = PlayerCoverSizing.migrateSize(old)
        assertEquals(1f, size, 0.000001f)
        assertEquals(old, PlayerCoverSizing.expansion(size, false, false), 0.000001f)
    }
    @Test fun smallerExistingSizesKeepTheirGeometry() {
        for (old in listOf(0f, .1f, .25f, .4f)) {
            assertEquals(old, PlayerCoverSizing.expansion(PlayerCoverSizing.migrateSize(old), false, false), .000001f)
        }
        assertEquals(1f, PlayerCoverSizing.migrateSize(.8f), .000001f)
        assertEquals(.45f, PlayerCoverSizing.expansion(PlayerCoverSizing.migrateSize(.48417947f), false, false), .000001f)
    }
    @Test fun sliderIsBoundedAndFullscreenIsIndependentOfItsPosition() {
        assertEquals(0f, PlayerCoverSizing.expansion(-1f, false, false), .000001f)
        assertEquals(PlayerCoverSizing.MAX_EXPANSION, PlayerCoverSizing.expansion(2f, false, false), .000001f)
        for (size in listOf(0f, .5f, 1f)) assertEquals(1f, PlayerCoverSizing.expansion(size, true, false), .000001f)
    }
    @Test fun largeWindowsRetainTheirContainedLayout() {
        assertEquals(0f, PlayerCoverSizing.expansion(1f, true, true), .000001f)
    }
}

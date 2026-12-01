package com.music.spotui.data.entity

import org.junit.Assert.assertEquals
import org.junit.Test

class YtmRecommendationsTest {
    private fun song(id: String) = SongsModel(1, id, "", "", "", "catalog:ytmusic:track:$id")
    @Test fun recommendationsExcludeCurrentAndManualQueueButCanReusePreviousSuggestions() {
        val current = song("current0001")
        val manual = song("manual00001")
        val oldSuggestion = song("suggest0001")
        val fresh = song("fresh000001")
        assertEquals(listOf(fresh, oldSuggestion), freshYtmRecommendations(current.url, listOf(manual),
            listOf(current, manual, fresh, fresh, oldSuggestion, fresh.copy(url = "track:spotify"), song("blocked0001").copy(playable = false))))
    }
}

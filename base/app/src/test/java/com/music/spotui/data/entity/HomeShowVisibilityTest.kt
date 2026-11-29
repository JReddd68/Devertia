package com.music.spotui.data.entity

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeShowVisibilityTest {
    private fun show(kind: String) = HomeItem.Show(kind, kind, "", "", kind in setOf("chapter", "episode"), "spotify:$kind:id")

    @Test fun independentSwitchesRemoveEmptyShelves() {
        val podcast = show("show")
        val episode = show("episode")
        val book = show("audiobook")
        val chapter = show("chapter")
        val music = HomeItem.Album(name = "Music", imageUrl = "", subtitle = "")
        val feed = listOf(HomeSection("Mixed", listOf(podcast, episode, book, chapter, music)), HomeSection("Books", listOf(book)))
        assertEquals(listOf(HomeSection("Mixed", listOf(podcast, episode, music))), feed.filterHomeShows(false, true))
        assertEquals(listOf(HomeSection("Mixed", listOf(book, chapter, music)), HomeSection("Books", listOf(book))), feed.filterHomeShows(true, false))
        assertEquals(listOf(HomeSection("Mixed", listOf(music))), feed.filterHomeShows(true, true))
        assertEquals(feed, feed.filterHomeShows(false, false))
    }
}

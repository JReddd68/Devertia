package com.music.spotui.data.entity

import com.music.spotui.data.api.Api
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeShortcutsTest {
    private fun playlist(id: String) = HomeItem.Playlist(name = id, imageUrl = "", subtitle = "", id = id)

    @Test fun likedSongsLeadsTheGridAndTheGridStaysAtEight() {
        val grid = (1..8).map { playlist("p$it") }
        val shown = grid.withLikedFirst("Liked Songs")
        assertEquals(8, shown.size)
        assertEquals(Api.HomeCache.LIKED_SONGS_ID, (shown[0] as HomeItem.Playlist).id)
        assertEquals("Liked Songs", shown[0].name)
        assertEquals(grid.take(7), shown.drop(1))
    }

    @Test fun aGridThatHasLikedSongsAlreadyGetsNoSecondTile() {
        val grid = listOf(playlist("p1"), playlist(Api.HomeCache.LIKED_SONGS_ID), playlist("p2"))
        assertEquals(grid, grid.withLikedFirst("Liked Songs"))
    }

    @Test fun ytmDoesNotInventLikedSongsOrTruncateTheServersGrid() {
        assertEquals(null, homeShortcuts(null, feedEmpty = false, facet = "", likedName = "Liked", includeLiked = false))
        val grid = (1..27).map { playlist("ytmusic:playlist:p$it") }
        assertEquals(grid, homeShortcuts(grid, feedEmpty = false, facet = "", likedName = "Liked", includeLiked = false))
    }

    @Test fun aFeedLedByATitledSectionStillShowsLikedSongs() {
        val alone = homeShortcuts(null, feedEmpty = false, facet = "", likedName = "Liked Songs")
        assertEquals(listOf(Api.HomeCache.LIKED_SONGS_ID), alone?.map { (it as HomeItem.Playlist).id })
        assertEquals(1, homeShortcuts(null, feedEmpty = false, facet = "music-chip", likedName = "L")?.size)
        assertEquals(null, homeShortcuts(null, feedEmpty = false, facet = "podcasts-chip", likedName = "L"))
        assertEquals(null, homeShortcuts(null, feedEmpty = true, facet = "", likedName = "L"))
    }
    @Test fun paginationPreservesRepeatedCardsAcrossShelvesAndOriginalFacets() {
        val card = playlist("ytmusic:playlist:p1")
        val original = HomeFeedModel(provider = "ytmusic", sections = listOf(HomeSection("First", listOf(card))),
            facets = listOf(HomeFacet("opaque", "Relax")), continuation = "one")
        val page = HomeFeedModel(provider = "ytmusic", sections = listOf(HomeSection("Second", listOf(card))), continuation = "two")
        val merged = original.appendPage(page)
        assertEquals(listOf("First", "Second"), merged.sections.map { it.title })
        assertEquals(listOf(card, card), merged.sections.flatMap { it.items })
        assertEquals(original.facets, merged.facets)
        assertEquals("two", merged.continuation)
    }
    @Test fun finalAndRepeatedContinuationPagesStopWithConcurrentTokenStorage() {
        val consumed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        consumed += "used"
        val feed = HomeFeedModel(provider = "ytmusic", continuation = "used")
        assertEquals(null, feed.appendPage(HomeFeedModel(provider = "ytmusic"), consumed).continuation)
        assertEquals(null, feed.appendPage(HomeFeedModel(provider = "ytmusic", continuation = "used"), consumed).continuation)
        assertEquals("next", feed.appendPage(HomeFeedModel(provider = "ytmusic", continuation = "next"), consumed).continuation)
    }

}

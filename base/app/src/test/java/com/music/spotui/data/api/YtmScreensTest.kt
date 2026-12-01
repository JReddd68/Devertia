package com.music.spotui.data.api

import app.myspoti.api.Album
import app.myspoti.api.Artist
import app.myspoti.api.ArtistRef
import app.myspoti.api.Image
import app.myspoti.api.Page
import app.myspoti.api.Playlist
import app.myspoti.api.Track
import app.myspoti.ytmusic.YtmParse
import com.music.spotui.data.entity.HomeFeedModel
import com.music.spotui.data.entity.HomeItem
import com.music.spotui.data.entity.SongsModel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class YtmScreensTest {
    private val artist = ArtistRef("ytmusic:artist:UCartist", "Artist")
    private val song = Track("ytmusic:track:abcdefghijk", "Song", 180_000, listOf(artist), null)

    @Test fun homeKeepsProviderUrisAndSongCardsThroughSerialization() {
        val images = listOf(Image("small", 100), Image("large", 640))
        val shelf = YtmParse.RecommendationShelf("For you", listOf(
            YtmParse.Item.Song(song),
            YtmParse.Item.AlbumItem(Album("ytmusic:album:MPRE1", "Album", listOf(artist), images, "ALBUM", null, 1)),
            YtmParse.Item.ArtistItem(Artist(artist.uri, artist.name, images)),
            YtmParse.Item.PlaylistItem(Playlist("ytmusic:playlist:PL1", "Playlist", null, "Owner", images, 1)),
        ))
        val feed = YtmScreens.homeFeed(listOf(shelf)) {
            SongsModel(1, it.name, "", artist.name, "cover", "catalog:${it.uri}")
        }
        val decoded = Json.decodeFromString(HomeFeedModel.serializer(), Json.encodeToString(HomeFeedModel.serializer(), feed))
        assertEquals(feed, decoded)
        val section = decoded.sections.single()
        assertEquals("For you", section.title)
        assertEquals("catalog:${song.uri}", (section.items[0] as HomeItem.Song).song.url)
        assertFalse((section.items[0] as HomeItem.Song).song.isEpisode)
        assertEquals("ytmusic:album:MPRE1", (section.items[1] as HomeItem.Album).id)
        assertEquals(artist.uri, (section.items[2] as HomeItem.Artist).id)
        assertEquals("ytmusic:playlist:PL1", (section.items[3] as HomeItem.Playlist).id)
        assertEquals("large", section.items[1].imageUrl)
    }

    @Test fun speedDialPreservesEveryCardAndPinAndArtworkWithoutAnAlbum() {
        val ordered = (0 until 27).map { YtmParse.Item.Song(song.copy(uri = "ytmusic:track:song${it.toString().padStart(7, '0')}", name = "Song $it")) }
        val pinnedUri = ordered[17].track.uri
        val shelf = YtmParse.RecommendationShelf("Server title", ordered, speedDial = true,
            pinnedUris = setOf(pinnedUri), artwork = mapOf(ordered[0].track.uri to listOf(Image("server-cover", 640))))
        val feed = YtmScreens.homeFeed(listOf(shelf)) { SongsModel(1, it.name, "", "", "", "catalog:${it.uri}") }
        val decoded = Json.decodeFromString(HomeFeedModel.serializer(), Json.encodeToString(HomeFeedModel.serializer(), feed))
        val dial = decoded.sections.single()
        assertEquals("ytmusic", decoded.provider)
        assertEquals(true, dial.speedDial)
        assertEquals(setOf(pinnedUri), dial.pinnedUris)
        assertEquals((0 until 27).map { "Song $it" }, dial.items.map { it.name })
        assertEquals("server-cover", dial.items[0].imageUrl)
    }

    @Test fun ytmLibraryOffersOnlyImplementedFilters() {
        val supported = com.music.spotui.data.local.LibraryChip.entries.filter {
            com.music.spotui.data.local.LibraryChips.supported(it, youtubeMusic = true, podcasts = true)
        }
        assertEquals(listOf(com.music.spotui.data.local.LibraryChip.ALL,
            com.music.spotui.data.local.LibraryChip.PLAYLISTS,
            com.music.spotui.data.local.LibraryChip.SONGS), supported)
    }

    @Test fun libraryReadsContinuationAndStopsWhenCappedOffsetDoesNotAdvance() = runBlocking {
        val offsets = mutableListOf<Int>()
        val songs = YtmScreens.songs { offset ->
            offsets += offset
            when (offset) {
                0 -> Page(listOf(song), 0, 3, 1)
                1 -> Page(listOf(song.copy(uri = "ytmusic:track:other000001")), 1, 3, 2)
                else -> Page(emptyList(), 2, 3, 2)
            }
        }
        assertEquals(listOf(0, 1, 2), offsets)
        assertEquals(2, songs.size)
    }
    @Test fun libraryUsesTheServersLikedMusicEntryInsteadOfSpotifyMetadata() {
        val uri = "ytmusic:playlist:LM"
        val cover = "https://www.gstatic.com/youtube/media/ytm/images/pbg/liked-songs-delhi-576.png"
        val entries = YtmScreens.libraryEntries(listOf(Playlist(uri, "Понравившаяся музыка", null, "YouTube Music", listOf(Image(cover, 576)), 12))) { it == uri }
        val liked = entries.single()
        assertEquals(uri, liked.spotifyId)
        assertEquals(uri, liked.uri)
        assertEquals("Понравившаяся музыка", liked.name)
        assertEquals(cover, liked.coverUri)
        assertEquals(true, liked.pinned)
        assertEquals(emptyList<com.music.spotui.data.entity.LibraryEntry>(), YtmScreens.libraryEntries(emptyList()))
    }

    @Test fun homeRequestsLargerYtmArtworkWithoutChangingProviderIdentity() {
        val cover = "https://yt3.googleusercontent.com/cover=w120-h120-l90-rj"
        val shelf = YtmParse.RecommendationShelf("Picks", listOf(YtmParse.Item.Song(song)),
            artwork = mapOf(song.uri to listOf(Image(cover, 120, 120))))
        val feed = YtmScreens.homeFeed(listOf(shelf)) { SongsModel(1, it.name, "", "", cover, "catalog:${it.uri}") }
        assertEquals("https://yt3.googleusercontent.com/cover=w1000-h1000-l90-rj", feed.sections.single().items.single().imageUrl)
    }
}

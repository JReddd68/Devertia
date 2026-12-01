package app.myspoti.ytmusic

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class YtmActionsTest {
    private val uri = "ytmusic:track:ZJRarGVsRGQ"
    private fun api(reply: (String, JsonObject) -> String): InnerTube {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = Json.parseToJsonElement(Buffer().also { request.body!!.writeTo(it) }.readUtf8()).jsonObject
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(reply(request.url.encodedPath.substringAfter("/v1/"), body).toResponseBody("application/json".toMediaType())).build()
        }.build()
        return InnerTube(http, cookies = { "SAPISID=test" })
    }
    @Test fun `ratings use the YTM video ID and confirm all three states from its own button`() = runTest {
        var server = "INDIFFERENT"
        val endpoints = mutableListOf<String>()
        val actions = YtmActions(api { endpoint, body ->
            endpoints += endpoint
            if (endpoint.startsWith("like/")) {
                assertEquals("ZJRarGVsRGQ", body["target"]!!.jsonObject["videoId"]!!.jsonPrimitive.content)
                server = when(endpoint) { "like/like" -> "LIKE"; "like/dislike" -> "DISLIKE"; "like/removelike" -> "INDIFFERENT"; else -> error(endpoint) }
                "{}"
            } else """{"items":[{"likeButtonRenderer":{"target":{"videoId":"other000001"},"likeStatus":"LIKE"}},
                {"likeButtonRenderer":{"target":{"videoId":"ZJRarGVsRGQ"},"likeStatus":"$server"}}]}"""
        })
        assertEquals(YtmActions.Rating.INDIFFERENT, actions.rating(uri))
        for (rating in listOf(YtmActions.Rating.LIKE, YtmActions.Rating.DISLIKE, YtmActions.Rating.INDIFFERENT)) {
            actions.rate(uri, rating)
            assertEquals(rating, actions.ratings.value[uri])
        }
        assertTrue(endpoints.containsAll(listOf("like/like", "like/dislike", "like/removelike")))
        assertTrue(runCatching { actions.rate("spotify:track:ZJRarGVsRGQ", YtmActions.Rating.LIKE) }.isFailure)
    }
    @Test fun `refused rating is not published as a successful like`() = runTest {
        val actions = YtmActions(api { endpoint, _ -> if (endpoint == "next")
            """{"likeButtonRenderer":{"target":{"videoId":"ZJRarGVsRGQ"},"likeStatus":"INDIFFERENT"}}""" else """{"error":{"code":400}}""" })
        actions.rating(uri)
        assertTrue(runCatching { actions.rate(uri, YtmActions.Rating.LIKE) }.isFailure)
        assertEquals(YtmActions.Rating.INDIFFERENT, actions.ratings.value[uri])
    }
    @Test fun `playlist mutations retain the server commands and reject refused edits`() = runTest {
        var fail = false
        var changed = 0
        val sent = mutableListOf<JsonObject>()
        val actions = YtmActions(api { endpoint, body -> when(endpoint) {
            "playlist/get_add_to_playlist" -> {
                assertEquals("ZJRarGVsRGQ", body["videoIds"]!!.jsonArray.single().jsonPrimitive.content)
                """{"playlistAddToOptionRenderer":{"playlistId":"PLtest","title":{"runs":[{"text":"Mine"}]},"containsSelectedVideos":"ALL",
                "addToPlaylistServiceEndpoint":{"playlistEditEndpoint":{"playlistId":"PLtest","actions":[{"action":"ACTION_ADD_VIDEO","addedVideoId":"ZJRarGVsRGQ","dedupeOption":"DEDUPE_OPTION_CHECK"}]}},
                "removeFromPlaylistServiceEndpoint":{"playlistEditEndpoint":{"playlistId":"PLtest","actions":[{"action":"ACTION_REMOVE_VIDEO_BY_VIDEO_ID","removedVideoId":"ZJRarGVsRGQ"}]}}}}"""
            }
            "browse/edit_playlist" -> { sent += body; """{"status":"${if(fail) "STATUS_FAILED" else "STATUS_SUCCEEDED"}"}""" }
            else -> error(endpoint)
        } }, { changed++ })
        val pl = actions.playlists(uri).single()
        assertTrue(pl.selected)
        actions.inPlaylist(uri, pl, false)
        assertEquals("ACTION_REMOVE_VIDEO_BY_VIDEO_ID", sent.last()["actions"]!!.jsonArray.single().jsonObject["action"]!!.jsonPrimitive.content)
        actions.inPlaylist(uri, pl, true)
        assertEquals("DEDUPE_OPTION_CHECK", sent.last()["actions"]!!.jsonArray.single().jsonObject["dedupeOption"]!!.jsonPrimitive.content)
        fail = true
        assertTrue(runCatching { actions.inPlaylist(uri, pl, false) }.isFailure)
        assertEquals(2, changed)
    }
    @Test fun `new playlists are private and rename delete target the returned YTM ID`() = runTest {
        val calls = mutableListOf<Pair<String,JsonObject>>()
        val actions = YtmActions(api { endpoint, body ->
            calls += endpoint to body
            if(endpoint == "playlist/create") """{"playlistId":"PLnew"}""" else "{}"
        })
        val created = actions.createPlaylist(" Test ", uri)
        assertEquals("ytmusic:playlist:PLnew", created)
        assertEquals("PRIVATE", calls[0].second["privacyStatus"]!!.jsonPrimitive.content)
        actions.renamePlaylist(created, "Renamed")
        assertEquals("ACTION_SET_PLAYLIST_NAME", calls[1].second["actions"]!!.jsonArray.single().jsonObject["action"]!!.jsonPrimitive.content)
        actions.deletePlaylist(created)
        assertEquals("PLnew", calls[2].second["playlistId"]!!.jsonPrimitive.content)
        assertTrue(runCatching { actions.deletePlaylist("ytmusic:playlist:LM") }.isFailure)
        actions.createPlaylist("Queue", listOf(uri, "ytmusic:track:6lKw8yaKlv8"))
        assertEquals(listOf("ZJRarGVsRGQ", "6lKw8yaKlv8"), calls.last().second["videoIds"]!!.jsonArray.map { it.jsonPrimitive.content })
    }
    @Test fun `playlist membership is read through continuations when the picker omits selection`() = runTest {
        var browseCalls = 0
        val actions = YtmActions(api { endpoint, body -> when(endpoint) {
            "playlist/get_add_to_playlist" -> """{"playlistAddToOptionRenderer":{"playlistId":"PLtest","title":{"runs":[{"text":"Mine"}]},
                "addToPlaylistServiceEndpoint":{"playlistEditEndpoint":{"playlistId":"PLtest","actions":[{"action":"ACTION_ADD_VIDEO","addedVideoId":"ZJRarGVsRGQ"}]}},
                "removeFromPlaylistServiceEndpoint":{"playlistEditEndpoint":{"playlistId":"PLtest","actions":[{"action":"ACTION_REMOVE_VIDEO_BY_VIDEO_ID","removedVideoId":"ZJRarGVsRGQ"}]}}}}"""
            "browse" -> {
                browseCalls++
                if (body["continuation"] == null) """{"musicPlaylistShelfRenderer":{"contents":[],"continuations":[{"nextContinuationData":{"continuation":"MORE"}}]}}"""
                else """{"musicPlaylistShelfContinuation":{"contents":[{"musicResponsiveListItemRenderer":{
                    "playlistItemData":{"videoId":"ZJRarGVsRGQ"},
                    "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Track","navigationEndpoint":{"watchEndpoint":{"videoId":"ZJRarGVsRGQ"}}}]}}}]
                }}]}}"""
            }
            "browse/edit_playlist" -> "{}"
            else -> error(endpoint)
        } })
        val pl = actions.playlists(uri).single()
        assertTrue(actions.contains(uri, pl))
        assertEquals(2, browseCalls)
        actions.inPlaylist(uri, pl, false)
        assertFalse(actions.contains(uri, pl))
        actions.inPlaylist(uri, pl, true)
        assertTrue(actions.contains(uri, pl))
        assertEquals(2, browseCalls)
    }

}

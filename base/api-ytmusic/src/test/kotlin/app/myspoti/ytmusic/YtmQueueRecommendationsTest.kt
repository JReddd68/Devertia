package app.myspoti.ytmusic

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class YtmQueueRecommendationsTest {
    private val source = "ytmusic:track:rie_ijfztgk"
    private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject
    private val answer = """{
      "chips":[
        {"chipCloudChipRenderer":{"text":{"runs":[{"text":"Save"}]},"navigationEndpoint":{"saveQueueToPlaylistCommand":{}}}},
        {"chipCloudChipRenderer":{"text":{"runs":[{"text":"Not a queue filter"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"elsewhere"}}}},
        {"chipCloudChipRenderer":{"text":{"runs":[{"text":"All"}]},"isSelected":true,"navigationEndpoint":{"queueUpdateCommand":{"fetchContentsCommand":{"watchEndpoint":{"playlistId":"RDAMVMrie_ijfztgk","params":"ALL"}}}}}},
        {"chipCloudChipRenderer":{"text":{"runs":[{"text":"Знакомое"}]},"navigationEndpoint":{"queueUpdateCommand":{"fetchContentsCommand":{"watchEndpoint":{"playlistId":"RDAMVMrie_ijfztgk","params":"opaque%3D%2B","loggingContext":{"private":"not a request parameter"}}}}}}}
      ],
      "playlistPanelVideoRenderer":{"videoId":"rie_ijfztgk","title":{"runs":[{"text":"Current"}]},"lengthText":{"simpleText":"1:47"}}
    }"""
    @Test fun `only server queue commands become filters and titles remain localized`() {
        val page = YtmQueueRecommendations.parse(source, obj(answer))
        assertEquals(listOf("All", "Знакомое"), page.filters.map { it.title })
        assertEquals(listOf(true, false), page.filters.map { it.selected })
        assertEquals(source, page.tracks.single().uri)
        assertEquals("opaque%3D%2B", page.filters.last().watch["params"]!!.jsonPrimitive.content)
        assertFalse(page.filters.last().watch.containsKey("loggingContext"))
    }
    @Test fun `selecting a filter executes its watch request without search or invented parameters`() = runTest {
        val sent = mutableListOf<JsonObject>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            assertTrue(chain.request().url.encodedPath.endsWith("/next"))
            sent += Json.parseToJsonElement(Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8()).jsonObject
            val response = if (sent.size == 1) answer else """{"playlistPanelVideoRenderer":{"videoId":"6lKw8yaKlv8","title":{"runs":[{"text":"Recommended"}]}}}"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(response.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val api = YtmQueueRecommendations(InnerTube(http, cookies = { "SAPISID=test" }))
        val initial = api.load(source)
        assertEquals("rie_ijfztgk", sent[0]["videoId"]!!.jsonPrimitive.content)
        val filtered = api.load(source, initial.filters.last())
        assertEquals("opaque%3D%2B", sent[1]["params"]!!.jsonPrimitive.content)
        assertFalse(sent[1].containsKey("videoId"))
        assertFalse(sent[1].containsKey("loggingContext"))
        assertEquals(true, sent[1]["isAudioOnly"]!!.jsonPrimitive.boolean)
        assertEquals("ytmusic:track:6lKw8yaKlv8", filtered.tracks.single().uri)
        assertTrue(filtered.filters.isEmpty()) // YTM doesn't repeat the chip strip on filtered responses.
        assertTrue(runCatching { api.load("ytmusic:track:6lKw8yaKlv8", initial.filters.last()) }.isFailure)
        assertEquals(2, sent.size)
    }
}

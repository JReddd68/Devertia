/* SPDX-License-Identifier: GPL-3.0-only */
package app.myspoti.ytmusic

import app.myspoti.api.Track
import kotlinx.serialization.json.*

/** YTM's queue filter commands; labels and opaque watch parameters come from the server. */
class YtmQueueRecommendations(private val api: InnerTube) {
    data class Filter(val id: String, val title: String, val selected: Boolean, val sourceUri: String,
        internal val watch: JsonObject)
    data class Page(val tracks: List<Track>, val filters: List<Filter>)

    suspend fun load(source: String, filter: Filter? = null): Page {
        val uri = source.removePrefix("catalog:")
        val video = YtmLibrary.idOf(uri, "track").also { require(Ytm.isVideoId(it)) }
        require(filter == null || filter.sourceUri == uri) { "Queue filter belongs to another seed" }
        val watch = filter?.watch ?: buildJsonObject { put("videoId", video); put("playlistId", "RDAMVM$video") }
        val answer = api.request("next", buildJsonObject {
            watch.forEach { (key, value) -> put(key, value) }
            put("isAudioOnly", true)
        })
        return parse(uri, answer)
    }

    companion object {
        internal fun parse(uri: String, answer: JsonElement): Page {
            val tracks = YtmParse.deep(answer, "playlistPanelVideoRenderer").mapNotNull { row ->
                row["videoId"]?.jsonPrimitive?.contentOrNull?.let { id ->
                    YtmParse.watchNextTrack(id, buildJsonObject { put("playlistPanelVideoRenderer", row) })
                }
            }.distinctBy { it.uri }
            val filters = YtmParse.deep(answer, "chipCloudChipRenderer").mapNotNull { chip ->
                val command = (chip["navigationEndpoint"] as? JsonObject)?.get("queueUpdateCommand") as? JsonObject
                    ?: return@mapNotNull null
                val watch = ((command["fetchContentsCommand"] as? JsonObject)?.get("watchEndpoint") as? JsonObject)
                    ?: return@mapNotNull null
                val playlist = watch["playlistId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val title = YtmParse.text(chip["text"] as? JsonObject)?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val params = watch["params"]?.jsonPrimitive?.contentOrNull.orEmpty()
                // Keep the watch request, not the unrelated client logging / UI commands.
                val payload = JsonObject(watch.filterKeys { it in setOf("playlistId", "params", "videoId", "index", "playlistSetVideoId") })
                Filter("$playlist|$params", title, chip["isSelected"]?.jsonPrimitive?.booleanOrNull == true, uri, payload)
            }.distinctBy { it.id }
            return Page(tracks, filters)
        }
    }
}

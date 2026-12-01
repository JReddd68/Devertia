/* SPDX-License-Identifier: GPL-3.0-only */
package app.myspoti.ytmusic

import app.myspoti.api.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** Browse links and service commands are server data; opaque action tokens stay in this session. */
object YtmHomeParse {
    data class Browse(val id: String, val params: String? = null) {
        val key: String get() = "$id|${params.orEmpty()}"
    }
    data class Chip(val title: String, val browse: Browse, val selected: Boolean)
    data class Actions(
        val pinned: Boolean? = null, val pin: JsonObject? = null, val unpin: JsonObject? = null,
        val saved: Boolean? = null, val save: JsonObject? = null, val unsave: JsonObject? = null,
        val liked: Boolean? = null, val like: JsonObject? = null, val unlike: JsonObject? = null,
        val hide: JsonObject? = null,
    )
    data class Page(
        val shelves: List<YtmParse.RecommendationShelf>, val chips: List<Chip>, val continuation: String?,
        val actions: Map<Uri, Actions>,
    )
    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun uri(item: YtmParse.Item): Uri = when (item) {
        is YtmParse.Item.Song -> item.track.uri
        is YtmParse.Item.AlbumItem -> item.album.uri
        is YtmParse.Item.ArtistItem -> item.artist.uri
        is YtmParse.Item.PlaylistItem -> item.playlist.uri
    }
    fun browse(endpoint: JsonObject?): Browse? = endpoint?.obj("browseEndpoint")?.let {
        it.str("browseId")?.takeIf(String::isNotBlank)?.let { id -> Browse(id, it.str("params")) }
    }
    fun actions(renderer: JsonObject): Actions {
        var result = Actions()
        for (toggle in YtmParse.deep(renderer, "toggleMenuServiceItemRenderer")) {
            val icon = toggle.obj("defaultIcon")?.str("iconType")
            val default = toggle.obj("defaultServiceEndpoint")
            val opposite = toggle.obj("toggledServiceEndpoint")
            result = when (icon) {
                "KEEP_OFF" -> result.copy(pinned = true, pin = opposite, unpin = default)
                "KEEP" -> result.copy(pinned = false, pin = default, unpin = opposite)
                "BOOKMARK", "LIBRARY_SAVED", "LIBRARY_REMOVE" -> result.copy(saved = true, save = opposite, unsave = default)
                "BOOKMARK_BORDER", "LIBRARY_ADD" -> result.copy(saved = false, save = default, unsave = opposite)
                "UNFAVORITE" -> result.copy(liked = true, like = opposite, unlike = default)
                "FAVORITE" -> result.copy(liked = false, like = default, unlike = opposite)
                else -> result
            }
        }
        result = result.copy(hide = YtmParse.deep(renderer, "menuServiceItemRenderer").firstOrNull {
            it.obj("icon")?.str("iconType") == "NOT_INTERESTED" && it.obj("serviceEndpoint")?.obj("feedbackEndpoint") != null
        }?.obj("serviceEndpoint"))
        return result
    }
    fun page(answer: JsonElement): Page {
        val chips = YtmParse.deep(answer, "chipCloudChipRenderer").mapNotNull { chip ->
            val title = YtmParse.text(chip.obj("text")) ?: return@mapNotNull null
            val link = browse(chip.obj("navigationEndpoint")) ?: return@mapNotNull null
            Chip(title, link, (chip["isSelected"] as? JsonPrimitive)?.booleanOrNull == true)
        }.distinctBy { it.browse.key }
        val sectionLists = YtmParse.deep(answer, "sectionListRenderer") + YtmParse.deep(answer, "sectionListContinuation") + YtmParse.deep(answer, "gridRenderer")
        // A card's own continuation is not the home feed's next page.
        val continuation = sectionLists.firstNotNullOfOrNull { it["continuations"]?.let(YtmParse::continuation) }
        val actionsByUri = linkedMapOf<Uri, Actions>()
        for (renderer in YtmParse.deep(answer, "musicTwoRowItemRenderer"))
            YtmParse.twoRow(renderer)?.let { actionsByUri[uri(it)] = actions(renderer) }
        for (renderer in YtmParse.deep(answer, "musicResponsiveListItemRenderer"))
            YtmParse.row(renderer)?.let { actionsByUri[uri(it)] = actions(renderer) }
        val carousels = YtmParse.home(answer)
        val shelves = if (carousels.isNotEmpty()) carousels else {
            val cards = YtmParse.cards(answer).ifEmpty { YtmParse.rows(answer) }.distinctBy(::uri)
            val artwork = linkedMapOf<Uri, List<app.myspoti.api.Image>>()
            for (renderer in YtmParse.deep(answer, "musicTwoRowItemRenderer")) {
                YtmParse.twoRow(renderer)?.let { item ->
                    artwork[uri(item)] = YtmParse.images(renderer.obj("thumbnailRenderer"))
                }
            }
            if (cards.isEmpty()) emptyList() else listOf(YtmParse.RecommendationShelf("", cards,
                pinnedUris = actionsByUri.filterValues { it.pinned == true }.keys, artwork = artwork))
        }
        return Page(shelves, chips, continuation, actionsByUri)
    }
}

/** A single account's home browsing and menu actions, independent of Spotify and the playback engine. */
class YtmHome(private val api: InnerTube) {
    private val commands = java.util.concurrent.ConcurrentHashMap<Uri, YtmHomeParse.Actions>()
    private val filters = java.util.concurrent.ConcurrentHashMap<String, YtmHomeParse.Browse>()
    private val writes = Mutex()
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version

    suspend fun page(filter: String = "", continuation: String? = null, browse: YtmHomeParse.Browse? = null): YtmHomeParse.Page {
        val link = browse ?: if (filter.isBlank()) YtmHomeParse.Browse("FEmusic_home") else
            filters[filter] ?: throw IllegalArgumentException("YouTube Music filter expired; refresh Home")
        val answer = if (continuation == null) api.browse(link.id, link.params) else api.browseMore(continuation)
        return remember(answer)
    }

    fun remember(answer: JsonElement): YtmHomeParse.Page = YtmHomeParse.page(answer).also { page ->
        commands.putAll(page.actions)
        page.chips.forEach { filters[it.browse.key] = it.browse }
    }
    fun cachedActions(uri: Uri): YtmHomeParse.Actions? = commands[uri]

    suspend fun actions(uri: Uri): YtmHomeParse.Actions {
        commands[uri]?.let { return it }
        if (uri.startsWith("ytmusic:track:")) {
            val id = YtmLibrary.idOf(uri, "track")
            val answer = api.next(id)
            val renderer = YtmParse.deep(answer, "playlistPanelVideoRenderer").firstOrNull {
                (it["videoId"] as? JsonPrimitive)?.contentOrNull == id
            }
            return renderer?.let(YtmHomeParse::actions)?.also { commands[uri] = it } ?: YtmHomeParse.Actions()
        }
        val browse = when {
            uri.startsWith("ytmusic:playlist:") -> "VL" + uri.removePrefix("ytmusic:playlist:")
            uri.startsWith("ytmusic:album:") -> uri.removePrefix("ytmusic:album:")
            uri.startsWith("ytmusic:artist:") -> uri.removePrefix("ytmusic:artist:")
            else -> return YtmHomeParse.Actions()
        }
        val answer = api.browse(browse)
        val header = (YtmParse.deep(answer, "musicDetailHeaderRenderer") + YtmParse.deep(answer, "musicResponsiveHeaderRenderer")).firstOrNull()
        return header?.let(YtmHomeParse::actions)?.also { commands[uri] = it } ?: YtmHomeParse.Actions()
    }

    enum class Action { PIN, UNPIN, SAVE, UNSAVE, LIKE, UNLIKE, HIDE }
    suspend fun act(uri: Uri, action: Action) = writes.withLock {
        val state = actions(uri)
        val command = when (action) {
            Action.PIN -> state.pin; Action.UNPIN -> state.unpin
            Action.SAVE -> state.save; Action.UNSAVE -> state.unsave
            Action.LIKE -> state.like; Action.UNLIKE -> state.unlike; Action.HIDE -> state.hide
        } ?: throw IllegalStateException("YouTube Music did not offer this action")
        api.execute(command)
        commands[uri] = when (action) {
            Action.PIN -> state.copy(pinned = true); Action.UNPIN -> state.copy(pinned = false)
            Action.SAVE -> state.copy(saved = true); Action.UNSAVE -> state.copy(saved = false)
            Action.LIKE -> state.copy(liked = true); Action.UNLIKE -> state.copy(liked = false)
            Action.HIDE -> state
        }
        _version.value++
    }
    fun changed() { _version.value++ }
    fun clear() { commands.clear(); filters.clear(); _version.value++ }
}

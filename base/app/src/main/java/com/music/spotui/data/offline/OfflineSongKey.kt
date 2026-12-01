package com.music.spotui.data.offline

import com.music.spotui.data.entity.SongsModel

/** Stable file/index identity, independent of the recording an extension finds on another service. */
object OfflineSongKey {
    private val videoId = Regex("[A-Za-z0-9_-]{11}")
    private const val YTM = "ytmusic:track:"
    private const val PREFIX = "ytm-"

    fun of(song: SongsModel): String {
        val uri = song.url.removePrefix("catalog:")
        if (uri.startsWith(YTM)) return ytmKey(uri)
        return song.spotifyTrackId
    }

    fun ytmKey(uri: String): String = uri.removePrefix("catalog:").takeIf { it.startsWith(YTM) }
        ?.removePrefix(YTM)?.takeIf(videoId::matches)?.let { PREFIX + it }.orEmpty()

    fun ytmUri(key: String): String? = key.takeIf { it.startsWith(PREFIX) }
        ?.removePrefix(PREFIX)?.takeIf(videoId::matches)?.let { YTM + it }
}

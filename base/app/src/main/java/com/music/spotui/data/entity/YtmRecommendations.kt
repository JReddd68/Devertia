package com.music.spotui.data.entity

/** The provider's next songs replace recommendations; manually queued songs retain their place. */
internal fun freshYtmRecommendations(currentUri: String, manual: List<SongsModel>, candidates: List<SongsModel>): List<SongsModel> {
    val keep = manual.map { it.url.removePrefix("catalog:") }.toSet() + currentUri.removePrefix("catalog:")
    return candidates.filter {
        val uri = it.url.removePrefix("catalog:")
        it.playable && uri.startsWith("ytmusic:track:") && uri !in keep
    }.distinctBy { it.url.removePrefix("catalog:") }
}

/** Avoid immediately recycling the just-finished track or the last 50 songs of the session. */
internal fun freshYtmAutoplay(currentUri: String, history: List<SongsModel>, candidates: List<SongsModel>): List<SongsModel> =
    freshYtmRecommendations(currentUri, history.takeLast(50), candidates)

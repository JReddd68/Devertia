package com.music.spotui.di

import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.entity.freshYtmAutoplay
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YtmAutoplayTest {
    private fun song(id: String) = SongsModel(1, id, "", "", "", "catalog:ytmusic:track:$id")
    @Test fun switchOnlyControlsRadioAfterQueueAndRepeatHaveFinished() {
        assertEquals(YtmQueueEnd.RADIO, ytmQueueEnd(true, false, 0, true, false))
        assertEquals(YtmQueueEnd.STOP, ytmQueueEnd(true, false, 0, false, false))
        assertEquals(YtmQueueEnd.STOP, ytmQueueEnd(true, false, 0, true, true))
        assertEquals(YtmQueueEnd.NEXT, ytmQueueEnd(true, true, 0, false, false))
        assertEquals(YtmQueueEnd.REPEAT_QUEUE, ytmQueueEnd(true, false, 1, true, false))
        assertEquals(YtmQueueEnd.REPEAT_TRACK, ytmQueueEnd(true, true, 2, true, false))
        assertEquals(YtmQueueEnd.REPEAT_ONCE, ytmQueueEnd(true, true, 3, true, false))
        assertEquals(YtmQueueEnd.STOP, ytmQueueEnd(false, true, 2, true, false))
    }
    @Test fun finalMediaPauseRetainsPlayIntentButAnExplicitPauseCannotStartRadio() {
        assertTrue(ytmPlayIntent(true, true, 99_900, 100_000))
        assertFalse(ytmPlayIntent(false, true, 99_900, 100_000))
        assertFalse(ytmPlayIntent(true, true, 50_000, 100_000))
        assertEquals(YtmQueueEnd.RADIO, ytmQueueEnd(ytmPlayIntent(true, true, 99_900, 100_000), false, 0, true, false))
        assertEquals(YtmQueueEnd.STOP, ytmQueueEnd(ytmPlayIntent(false, true, 99_900, 100_000), false, 0, true, false))
    }
    @Test fun radioSkipsCurrentAndRecentSongsAndDeduplicatesCandidates() {
        val history = (0..60).map { song("history$it") }
        val current = song("current0001")
        val fresh = song("new00000001")
        assertEquals(listOf(history.first(), fresh), freshYtmAutoplay(current.url, history,
            listOf(current, history.last(), history.first(), fresh, fresh)))
    }
    @Test fun disabledSwitchMakesNoRequestAndDuplicateEndEventsShareOneRequest() = runTest {
        var enabled = false
        var reads = 0
        var applied = 0
        val response = CompletableDeferred<List<SongsModel>>()
        val radio = YtmAutoplayRequest(this, { enabled }, { reads++; response.await() })
        assertFalse(radio.start("seed", { true }, { applied++ }, {}, { throw it }))
        enabled = true
        assertTrue(radio.start("seed", { true }, { applied++ }, {}, { throw it }))
        assertFalse(radio.start("seed", { true }, { applied++ }, {}, { throw it }))
        runCurrent()
        assertEquals(1, reads)
        response.complete(listOf(song("new00000001")))
        advanceUntilIdle()
        assertEquals(1, applied)
        assertFalse(radio.pending)
    }
    @Test fun pausingOrChangingTrackWhileRadioLoadsCannotStartAnOldResponse() = runTest {
        var applied = 0
        var current = true
        val responses = listOf(CompletableDeferred<List<SongsModel>>(), CompletableDeferred())
        var request = 0
        val radio = YtmAutoplayRequest(this, { true }, { responses[request++].await() })
        radio.start("first", { current }, { applied++ }, {}, { throw it })
        runCurrent()
        radio.cancel() // Pause, stop or a new play request.
        responses[0].complete(listOf(song("old00000001")))
        advanceUntilIdle()
        assertEquals(0, applied)
        radio.start("second", { current }, { applied++ }, {}, { throw it })
        runCurrent()
        current = false
        responses[1].complete(listOf(song("old00000002")))
        advanceUntilIdle()
        assertEquals(0, applied)
    }
    @Test fun turningTheSwitchOffDuringFetchAndTimeoutBothLeaveThePlayerStopped() = runTest {
        var enabled = true
        var stopped = 0
        var failures = 0
        var applied = 0
        val response = CompletableDeferred<List<SongsModel>>()
        val radio = YtmAutoplayRequest(this, { enabled }, { response.await() }, timeoutMs = 100)
        radio.start("seed", { true }, { applied++ }, { stopped++ }, { failures++ })
        runCurrent()
        enabled = false
        response.complete(listOf(song("new00000001")))
        advanceUntilIdle()
        assertEquals(0, applied)
        assertEquals(1, stopped)
        enabled = true
        val timeout = YtmAutoplayRequest(this, { true }, { awaitCancellation() }, timeoutMs = 100)
        timeout.start("seed", { true }, { applied++ }, { stopped++ }, { failures++ })
        advanceUntilIdle()
        assertEquals(1, failures)
        assertEquals(0, applied)
        assertFalse(timeout.pending)
    }
    @Test fun disablingAutoplayKeepsHistoryCurrentAndManualRowsButDropsFutureRadio() {
        val ids = listOf("played-radio", "current-radio", "manual", "future-radio", "playlist")
        assertEquals(listOf(0, 1, 2, 4), ytmWithoutAutoplayTail(1, ids,
            setOf("played-radio", "current-radio", "manual", "future-radio"), setOf("manual")))
    }

    @Test fun downloadRadioNeedsInternetAndRespectsAutoplayRepeatAndDataSaver() {
        assertTrue(ytmDownloadRadioAllowed(true, true, 0, false, true))
        assertFalse(ytmDownloadRadioAllowed(true, true, 0, false, false))
        assertFalse(ytmDownloadRadioAllowed(true, false, 0, false, true))
        assertFalse(ytmDownloadRadioAllowed(true, true, 0, true, true))
        assertFalse(ytmDownloadRadioAllowed(false, true, 0, false, true))
        for (repeat in 1..3) assertFalse(ytmDownloadRadioAllowed(true, true, repeat, false, true))
    }

    @Test fun playlistsNeedOptInWhileSingleSongsAndExplicitRadioRemainAvailable() {
        assertFalse(ytmContinueAfterPlaylist("ytmusic:playlist:PLtest", false))
        assertFalse(ytmContinueAfterPlaylist("ytmusic:playlist:LM", false))
        assertTrue(ytmContinueAfterPlaylist("ytmusic:playlist:PLtest", true))
        assertTrue(ytmContinueAfterPlaylist("", false))
        assertTrue(ytmContinueAfterPlaylist("ytmusic:radio:abcdefghijk", false))
    }

}

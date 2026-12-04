# YTM playback pauses — 2026-12-04

## Observed on emerald over ADB

The audible music.youtube.com WebView contained an open `tp-yt-paper-dialog`
(`opened === true`) with `ytmusic-you-there-renderer` and the Russian text
“Воспроизведение приостановлено. Продолжить?”. The dialog is invisible to the
Revera user because the official page occupies one pixel. Playback was later
observed paused at 124.866233 s (YouTube state 2, media readyState 4).
Clicking its `[dialog-confirm] button` closed the dialog but left the media
paused. Calling the player's `playVideo()` then resumed playback from the same
position; a later observation showed 133.548949 s, state 1, media unpaused.

Notification audio-focus duck/gain events were also present. They do not prove
a cause of the persistent pause and are not bypassed by this change.

## Change

The page bridge tracks explicit resume/pause intent and, on its existing tick,
confirms only an open `ytmusic-you-there-renderer` dialog for the requested song,
then calls `playVideo()`. A reentrancy guard covers synchronous media events.
Explicit pause and clearing the wanted song disable confirmation. Ordinary
pauses without this dialog are not automatically resumed.

## Validation and delivery

- Regression harness covers dialog confirmation, media restart, closed/disabled
  dialogs, explicit pause, clearing playback, wrong song and an ordinary pause.
- `:api-ytmusic:test`: 53 tests, no failures/errors/skips.
- `:app:assembleDebug`: successful, Java 21 / Gradle 9.8.2, CPUs 0 and 1,
  in-process Kotlin and no Gradle daemon in the successful build.
- Debug APK checked with aapt and apksigner: `app.revera.dev`, debuggable, valid
  existing debug -> Caruno signing lineage. Installed with `adb install -r`.
- Installed artifact: `/mnt/secssd/revera-ytm-fixed-debug.apk`.
- Full original log snapshot: `/mnt/secssd/revera-ytm-logcat-20261204.txt`.

The real dialog and restart behavior were observed before installation. A long
playback soak with the installed fix has not been completed. After restart the
app restored this track through its downloaded/local source, so that restoration
is not an end-to-end test of the YTM WebView fix. Other pre-existing workspace
changes were preserved; no commit or push was made.

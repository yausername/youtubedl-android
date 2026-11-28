# Music app prototype (Java)

A standalone Android application module in this repository. It uses the existing
youtubedl-android :library module for yt-dlp extraction and AndroidX Media3 for
playback/background media controls.

## Open and run

Open the repository root in Android Studio. The module is included from
settings.gradle.kts as :music-app. Select the music-app app configuration to run.

## Included in this first prototype

- Java 17 Android app module; minimum Android API 24.
- yt-dlp's ytsearch1: search extractor (one result).
- Resolves the selected result to a best-audio stream URL.
- MediaSessionService-based playback for background audio and system controls.

## Not implemented yet

This is a starter, not a full YouTube Music catalogue client. It does not yet
include account integration, playlists, queue management, artwork, lyrics, or a
persistent library. YouTube extraction can break when YouTube changes its
delivery mechanisms; keep yt-dlp updated.

No ad-blocking behavior or ad-free playback is promised. Use content and
playback sources in accordance with YouTube's terms and applicable copyright law.

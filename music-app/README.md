# Music app (Java / native Android)

A native Android music-player prototype in `:music-app`. It uses the fork's
`:library` module for yt-dlp extraction and AndroidX Media3 for playback and
background media controls. The home screen follows the supplied Gemini HTML
mockup, rebuilt with Android Views (not a WebView).

## What's wired up

- Dark YouTube Music-inspired Home screen with teal header, category chips,
  3-column music tiles, Forgotten favorites, mini-player and bottom navigation.
- Search with yt-dlp's `ytsearch1:` extractor and best-audio format selection.
- Media3 playback service for background playback and system media controls.
- Sign in with Google using Android Credential Manager.
- Separate YouTube OAuth consent using the `youtube.readonly` scope.
- Library tab reads the signed-in channel and lists the account's YouTube
  playlists using YouTube Data API v3.

## One-time Google Cloud setup

Google sign-in and YouTube data access are separate permissions. Configure both
for this Android app before the Google button can work.

1. Open [Google Cloud Console](https://console.cloud.google.com/), create/select
   a project, and enable **YouTube Data API v3**.
2. Configure the Google Auth Platform consent screen. While testing, add your
   Google account as a test user if the app is in Testing mode.
3. Create an **Android OAuth client** with package name
   `com.everett.music` and the SHA-1 fingerprint for the key that signs your
   build. For a local debug build, get it with:
   ```bash
   ./gradlew :music-app:signingReport
   ```
   Use the SHA-1 shown for the `debug` variant.
4. Create a **Web application OAuth client ID** in the same Google Cloud
   project. Copy its client ID (not a client secret).
5. Replace `YOUR_WEB_CLIENT_ID.apps.googleusercontent.com` in
   `music-app/src/main/res/values/strings.xml` with that Web client ID.
6. Build and install the app. Tap **Sign in**; choose your Google account and
   approve the separate YouTube read-only access prompt.

For public distribution, complete Google's OAuth app verification requirements
for the scopes and branding you request. Do not put a Web client secret in the
Android app.

## Build

Open the repository root in Android Studio and select the `music-app` run
configuration, or run:

```bash
./gradlew :music-app:assembleDebug
```

The debug APK, if the build succeeds, is written to
`music-app/build/outputs/apk/debug/music-app-debug.apk`.

## Important boundaries / current limitations

- Google sign-in identifies the selected Google account in the app. YouTube
  authorization separately grants read-only YouTube Data API access.
- The Library currently lists YouTube playlists returned by
  `playlists.list(mine=true)`; it does not yet sync the YouTube Music Liked
  Music collection, listening history, recommendations, or full Music library.
- yt-dlp search/playback is a separate public-content extraction path. The
  Google OAuth token is **not** passed to yt-dlp, and signing in does not unlock
  private, age-restricted, or account-only streams.
- YouTube Data API provides account and playlist metadata; it does not provide
  audio stream URLs or an official YouTube Music playback API.
- Stream extraction can break when YouTube changes its delivery mechanisms.
  The app has not yet been built or tested on a physical Android device.
- No ad-blocking or ad-free playback behavior is included or promised. Ensure
  your use of YouTube content and stream extraction complies with applicable
  YouTube terms and copyright requirements.


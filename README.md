# MUSE — Android App

Native Kotlin + Jetpack Compose Android client for the **MUSE** Persian music streaming platform.

## Features

- **Playback & Media3**: Background audio streaming via `MusePlaybackService` (`MediaSessionService` + `ExoPlayer`), custom notification controls (Shuffle, Repeat, Like), HTTP Range streaming, and 250 MB persistent LRU offline audio cache in `filesDir`.
- **Fullscreen & Lock-Screen Players**: Cover-derived dynamic accent colors, swipe gestures, synced LRC line-by-line lyrics (plain lyrics shown only in the Lyrics panel), sleep timer, queue management, and Samsung Music–style `LockScreenPlayerActivity`.
- **Discovery & Search**: Personalized Home feed (`For You`, `Because You Listened`, `Discover Weekly`, `Popular`, `Featured`, `New Releases`), genre browsing (`recommendations/genre/{slug}`), recent searches, and instant multi-type search.
- **Library & Profiles**: Liked Songs (optimistically synced across all players and notifications), Recently Played, Playlists (create/rename/delete/reorder), Followed Artists, Guest mode, and phone + OTP authentication with serialized `401` token refresh.
- **Cross-Device Sync**: Real-time WebSocket + REST Connect & Transfer with the MUSE web app (`DeviceSyncManager`).
- **Material 3 Design**: Unified floating pill bottom dock, dynamic user-selectable accent colors (`turquoise`, `amber`, `violet`, `coral`), RTL-first Persian typography, and adaptive long track title sizing.

## Requirements

- JDK 17+
- Android SDK (API 35)
- Gradle wrapper (`./gradlew`)

## Common Commands

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest --no-daemon

# Build debug APK
./gradlew :app:assembleDebug --no-daemon

# Install & launch on a connected device
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n ir.muse.app.debug/ir.muse.app.MainActivity
```

## Architecture

```
app/src/main/java/ir/muse/app/
├── core/
│   ├── datastore/      # UserPreferencesStore (RTL, accent color, quality, recent searches)
│   ├── designsystem/   # Material 3 theme, dynamic colors, shared Compose components
│   ├── network/        # AuthInterceptor, TokenRefreshAuthenticator, ApiEnvelope
│   └── security/       # SecureTokenStorage
├── data/
│   ├── auth/           # Phone + OTP auth API & repository
│   └── music/          # MusicApi, MusicRepository, LrcParser
├── domain/model/       # Domain models (Track, Artist, Album, Playlist, Lyrics, PlaybackState)
├── feature/
│   ├── auth/           # Login / OTP / profile setup
│   ├── detail/         # Artist, Album & Playlist detail screens
│   ├── home/           # Personalized discovery Home feed
│   ├── library/        # Liked, Recently Played, Playlists, Followed Artists
│   ├── onboarding/     # Welcome tour dialog
│   ├── player/         # MiniPlayerBar, FullscreenPlayerScreen, LockScreenPlayerActivity
│   ├── profile/        # Settings, accent picker, cache management, overlay permission
│   └── search/         # Search, suggestions & genre browse
├── playback/
│   ├── controller/     # PlaybackController (MediaController bridge & auto-retry)
│   ├── service/        # MusePlaybackService (ExoPlayer + MediaSessionService)
│   └── sync/           # DeviceSyncManager (WebSocket Connect & Transfer)
├── AppContainer.kt     # Manual DI container
└── MainActivity.kt     # Single-activity shell & floating pill dock
```

## CI / CD

- **CI** ([ci.yml](.github/workflows/ci.yml)): Runs `:app:testDebugUnitTest` and `:app:assembleDebug` on pushes and pull requests to `main`.
- **Release** ([release.yml](.github/workflows/release.yml)): Builds signed release artifacts on `vMAJOR.MINOR.PATCH` tags and derives Android `versionCode` from the tag to prevent older releases from being installed as upgrades.

## Notes

- Do **not** commit machine-local `org.gradle.java.home` paths into `gradle.properties`; set `JAVA_HOME` in your shell or `~/.gradle/gradle.properties` instead.
- For the automatic full-screen lock-screen player on Android 10–15, enable **Display over other apps** (`SYSTEM_ALERT_WINDOW`) from Profile → Settings.

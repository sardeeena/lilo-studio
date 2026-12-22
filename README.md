# Lilo Studio

Lilo Studio is an Android media player for local video and audio libraries, with playlist management, playback controls, lyrics support, and a dedicated music-player experience.

## Highlights

- Local media library with audio/video browsing, playlists, favorites, and playback history.
- Media3-based playback with queue controls, repeat, shuffle, playback speed, and equalizer controls.
- Lyrics display with manual per-song lyrics import and a reading mode with adjustable scrolling and text size.
- Dedicated MP3 player artwork and an app-wide studio background.
- Android document-picker integration for importing media and lyrics.

## Project

- Android application ID: `com.lilostudio.player`
- Source namespace: `com.example`
- Minimum Android version: API 24
- Target SDK: 36
- Main source: `app/src/main/java/com/example`

## Build locally

1. Open the repository root in a recent Android Studio version.
2. Allow Gradle sync to complete.
3. Run the `app` configuration on an Android device or emulator.

The CI workflow builds the debug APK and runs unit/Robolectric tests and lint. Release builds are created by pushing a version tag after updating `versionName` and incrementing `versionCode` in `app/build.gradle.kts`.

## Releases

See [GitHub Releases](https://github.com/sardeeena/lilo-studio/releases). Each successful tagged release should include a signed `app-release.apk` and `app-release.aab`.

Before tagging a release:

- Update `versionName` to exactly match the tag (for example, tag `v1.0.18` requires `versionName = "1.0.18"`).
- Increase `versionCode` above the previous release.
- Ensure the Android CI workflow passes on the commit being tagged.
- Confirm the release signing secrets described in [RELEASING.md](RELEASING.md) are configured.

The release workflow validates the tag and Gradle version metadata before building or publishing.

## Data and privacy

The app is designed around local media playback. Imported media remains in Android-managed storage; the app may store library metadata and preferences locally. Review the Android manifest and source before making privacy or network-behavior claims for a particular build.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Security issues should be reported privately; see [SECURITY.md](SECURITY.md).

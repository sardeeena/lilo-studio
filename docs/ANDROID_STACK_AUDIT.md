# Android dependency and toolchain audit — December 2026

This document records the stable versions checked against the official AndroidX, Kotlin, Gradle, Android Gradle Plugin, and upstream project release documentation on 24 December 2026.

## Application technology inventory

The source-tree review covered every Kotlin source file under `app/src/main` and the unit/instrumented test sources.

| Area | What the app actually uses |
|---|---|
| UI | Jetpack Compose UI/Foundation, Material 3, Material icons, Activity Compose, Navigation Compose, AndroidView interop for Media3 PlayerView. |
| Lifecycle | Lifecycle-aware Compose state collection, ViewModels, ViewModel scope, Activity lifecycle callbacks. |
| Local database | Room over Android SQLite, entities/DAOs/relations/type converters, explicit migrations, KSP-generated database code. |
| Preferences | Preferences DataStore and Kotlin Flow. |
| Playback | Media3 ExoPlayer, MediaSessionService, MediaController, PlayerView, Android audio focus/noisy-route handling, platform Equalizer effect. |
| Local media access | Storage Access Framework / DocumentsContract, content URIs, MediaStore, MediaMetadataRetriever, bitmap thumbnails. |
| Background work | WorkManager CoroutineWorker for optional reminder notifications; Android notification channels and notification permission handling. |
| Concurrency | kotlinx.coroutines (dispatchers, structured concurrency, flows, mutexes, cancellation). |
| Downloader | yt-dlp-android 2.0.2, embedding CPython 3.13 and native runtime binaries for its supported ABIs. |
| Lyrics | Direct HTTP/JSON access using platform `HttpURLConnection` and `org.json`, plus document-picker import for local lyrics. |
| Tests | JUnit 4, AndroidX Test Core/Runner/JUnit, Espresso, Compose UI test APIs, and Robolectric. |
| Build | Gradle Kotlin DSL, version catalog, AGP, Kotlin Compose compiler plugin, KSP, GitHub Actions CI/release workflows. |

### Network and permission observations

The app is primarily local-library based, but it is not strictly offline-only in its current source:
- The manifest declares `INTERNET`; the downloader uses yt-dlp for online media downloads and the lyrics UI performs HTTP requests for lyrics lookup.
- Playback and library storage use Android content URIs and local media APIs.
- The manifest also declares foreground media playback, wake lock, audio settings modification, and notification permissions. No Firebase SDK or analytics dependency appears in the reviewed Gradle dependency declarations or source imports.

## Version decisions

| Component | Previous | Selected stable version | Reason |
|---|---:|---:|---|
| Android Gradle Plugin | 9.5.3 | 9.5.3 | Latest stable release. AGP 9.6.0 is still a release candidate, so it is not used in this production upgrade. |
| Gradle wrapper | 9.9.4 | 9.9.4 | Latest stable release; already current and exceeds AGP 9.5.3's minimum Gradle version. |
| Kotlin / Compose compiler plugin | 2.4.21 | 2.5.0 | Latest stable Kotlin; Compose compiler plugin must track Kotlin. |
| KSP | 2.3.14 | 2.3.16 | Latest stable KSP; KSP 2.3.x is no longer tied to a Kotlin version and recent release includes AGP built-in Kotlin fixes. |
| Compose BOM | 2024.09.00 | 2026.06.01 | Latest stable Compose BOM compatible with stable SDK 36.1; provides Compose UI 1.11.4. Newer stable Compose releases require API 37/37.1 preview SDKs, so they are intentionally not selected for this production build. |
| AndroidX Core / Core-KTX | 1.18.0 | 1.19.1 | Latest stable release compatible with compileSdk 36.1. Core 1.20.0 requires API 37. |
| Lifecycle Runtime / ViewModel Compose | 2.8.7 | 2.10.0 | Latest stable release compatible with compileSdk 36.1. Lifecycle 2.11.1 requires API 37 for the Compose artifacts. |
| Activity Compose | 1.10.1 | 1.13.1 | Latest stable Activity artifacts. |
| Navigation Compose | 2.8.9 | 2.9.8 | Latest stable Navigation release compatible with compileSdk 36.1. Navigation 2.10.x requires API 37 for navigation-compose. |
| Room runtime / KTX / compiler | 2.8.5 / 2.7.0 / 2.8.5 | 2.8.5 across all | Aligns every Room artifact to the current stable release. |
| DataStore Preferences | 1.1.7 | 1.3.0 | Latest stable DataStore. |
| WorkManager | 2.10.5 | 2.12.0 | Latest stable; minimum SDK is API 24, matching this app. |
| Media3 | 1.11.1 | 1.11.2 | Latest stable release available on 21 December 2026. |
| kotlinx.coroutines | mixed 1.10.2 / 1.11.0 | 1.11.0 | Latest stable; 1.12.0-rc01 is pre-release and intentionally excluded. |
| AndroidX Test Core | 1.6.1 | 1.7.0 | Latest stable. |
| AndroidX Test Runner | 1.6.2 | 1.7.0 | Latest stable. |
| Espresso | 3.7.0 | 3.7.0 | Already current stable. |
| AndroidX Test JUnit | 1.3.0 | 1.3.0 | Already current stable. |
| Robolectric | 4.18.1 | 4.18.1 | Latest stable; 4.19 is still beta. |
| yt-dlp-android | 2.0.2 | 2.0.2 | Latest upstream release; no newer stable release was published. |

## Android SDK policy

- **AAR metadata compatibility is enforced by CI.** The initial upgrade run exposed five libraries that required API 37 while the app compiles against stable API 36.1: Navigation Compose 2.10.2, Core/Core-KTX 1.20.0, Lifecycle ViewModel Compose 2.11.1, and Lifecycle Runtime Compose 2.11.1. The catalog has been corrected to Core 1.19.1, Lifecycle 2.10.0, and Navigation 2.9.8. These are the latest stable releases that remain compatible with the selected stable compile SDK; the newer stable releases are intentionally deferred until the stable API 37 SDK is available.

- AGP 9.5.3 is the latest stable AGP release; AGP 9.6.0 is still a release candidate. AGP 9.5.3 supports up to API 37, but Android 17 / API 37 is still distributed as a preview SDK in the current Android setup documentation and is not available as a stable SDK Manager platform package. This project therefore stays on the latest stable compile SDK, API 36.1, with the latest stable Build Tools 37.0.0 explicitly pinned.
- Target SDK remains API 36. Android 17 background-audio hardening applies to all apps running on Android 17: background audio interactions require a visible activity or a non-short foreground service. Apps targeting API 37 have the additional while-in-use capability requirement. Android recommends Media3 `MediaSessionService` for background playback; Lilo already uses it and declares `foregroundServiceType=mediaPlayback`. Still, verify that playback starts from a visible user action and that the service remains foreground while playing. Android 17 also ignores orientation/resizability restrictions on large displays for apps targeting API 37. Raise target SDK to 37 only after Android 17 reaches stable SDK availability and dedicated physical-device regression testing, especially background audio, media-session foreground-service behavior, PiP, orientation, and tablet/foldable resizing.
- Minimum SDK remains API 24. This also matches WorkManager 2.12's minimum SDK.
- CI and release workflows install Android SDK Platform 36.1 and Build Tools 37.0.0. Build Tools 37.0.0 is a stable tool package even though the API 37 platform package remains preview. CI uses JDK 25 (the current LTS); Gradle 9.9.4 supports running on JDK 25, and AGP 9.5.3 requires JDK 17 or newer.

## Dependency and platform notes

- Gradle configuration cache was explicitly tested and is currently disabled: AGP 9.5.3's internal `ProcessNavigationXmlTask` fails to serialize a `DefaultConfigurableFileCollection` under Gradle 9.9.4. CI now keeps configuration cache off so normal builds are reliable; re-enable it after a stable AGP release fixes the task. Gradle build caching and parallel execution remain enabled.
- Room 2.8.5 documents the Room Gradle Plugin as the preferred way to make schema exports reproducible/cacheable. This project currently stores its versioned schema history under `app/schemas/com.example.data.local.db.LiloDatabase/`; switching to the plugin would change the per-variant schema layout, so it is recorded as a follow-up migration rather than silently relocating database history in this dependency PR.

- WorkManager's Kotlin/coroutine APIs were moved into `work-runtime`; the separate `work-runtime-ktx` artifact is empty in modern WorkManager. The app now depends on `work-runtime` directly.
- The yt-dlp Android dependency embeds Python and native code. Its upstream documentation currently lists only `arm64-v8a` and `x86_64`; 32-bit `armeabi-v7a` devices are not supported by that downloader dependency. The dependency is kept because it is already the latest stable release and changing it would alter the downloader implementation.
- R8/minification remains disabled intentionally. The downloader bundle uses Python/native and reflective entry points; minification should only be enabled after release APK testing on real devices, including downloader and playback regression checks.
- The Android GitHub Actions used by CI/release were checked against their upstream latest releases and were already current: checkout v7.0.1, setup-java v6.3.0, setup-android v4.0.4, gradle/actions v6.5.0, upload-artifact v7.0.2, and softprops/action-gh-release v3.1.0.

## Official references

- [AndroidX stable releases](https://developer.android.com/jetpack/androidx/versions/stable-channel)
- [Core release notes](https://developer.android.com/jetpack/androidx/releases/core)
- [Navigation release notes](https://developer.android.com/jetpack/androidx/releases/navigation)
- [Lifecycle release notes](https://developer.android.com/jetpack/androidx/releases/lifecycle)
- [Compose BOM](https://developer.android.com/develop/ui/compose/bom)
- [Compose compiler and SDK compatibility](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler) (Compose 1.12+ requires API 37; 1.13 requires API 37.1)
- [Android Gradle Plugin release notes](https://developer.android.com/build/releases/gradle-plugin) (9.5.3 stable; 9.6.0 release candidate)
- [Kotlin releases](https://kotlinlang.org/releases.html)
- [KSP releases](https://github.com/google/ksp/releases)
- [Gradle compatibility matrix](https://docs.gradle.org/current/userguide/compatibility.html) (Gradle 9.9.4 supports JDK 25)
- [Gradle build security best practices](https://docs.gradle.org/current/userguide/best_practices_security.html)
- [Android 17 setup and SDK](https://developer.android.com/about/versions/17/setup-sdk)
- [Android 17 background-audio hardening](https://developer.android.com/about/versions/17/changes/bg-audio)
- [Android 17 large-screen orientation and resizability changes](https://developer.android.com/about/versions/17/changes/ff-restrictions-ignored)
- [WorkManager release notes](https://developer.android.com/jetpack/androidx/releases/work)
- [yt-dlp-android upstream documentation](https://github.com/ffmpegkit-maintained/yt-dlp-android)

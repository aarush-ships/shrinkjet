# ShrinkJet

100% offline, hardware-accelerated FOSS Android video compressor and trimmer built with **Kotlin + Jetpack Compose + AndroidX Media3 Transformer** (`MediaCodec`).

## Why ShrinkJet?

- **Zero deprecated FFmpegKit:** Uses native AndroidX Media3 Transformer + hardware `MediaCodec` with automatic H.264 fallback if a device's HEVC encoder throws `ExportException`.
- **Background-safe batch queue:** Runs inside a `WorkManager` `ForegroundInfo` (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`) service so switching apps never corrupts encodes.
- **No cache data loss:** Writes outputs atomically to `Movies/ShrinkJet/` via `MediaStore` instead of auto-purging temporary caches.
- **Zero `INTERNET` permission:** Strict offline privacy, F-Droid-ready.

## Download

**Latest APK: ShrinkJet v1.0.0 (debug build)** → [`app-debug.apk`](https://github.com/aarush-ships/shrinkjet/actions/runs/47130110920/artifacts/15733109159)

- Built by GitHub Actions from tag [`v1.0.0`](https://github.com/aarush-ships/shrinkjet/tree/v1.0.0) (commit `5a02c96`)
- Package `com.aarush.shrinkjet`, version 1.0.0, Android 8.0+ (API 26), targets API 35
- Signed with the Android debug key (v2 signature)
- SHA-256: `2614a177933cf764c0b365248f59fecca21ba573e54a37e5a37f6ff8a220f141`
- The download comes as `shrinkjet-debug-apk.zip`; unzip it to get `app-debug.apk`. You need to be signed in to GitHub, and the artifact expires on 3 March 2027.

See all versions on the [Releases page](https://github.com/aarush-ships/shrinkjet/releases).

## Build APK

Push to GitHub to trigger `.github/workflows/build-apk.yml` (outputs `app-debug.apk`), or run locally with Android SDK 35 + JDK 17:

```bash
gradle testDebugUnitTest assembleDebug
```

## License

GPL-3.0-or-later

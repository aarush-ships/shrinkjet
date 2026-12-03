# ShrinkJet

100% offline, hardware-accelerated FOSS Android video compressor and trimmer built with **Kotlin + Jetpack Compose + AndroidX Media3 Transformer** (`MediaCodec`).

## Why ShrinkJet?

- **Zero deprecated FFmpegKit:** Uses native AndroidX Media3 Transformer + hardware `MediaCodec` with automatic H.264 fallback if a device's HEVC encoder throws `ExportException`.
- **Background-safe batch queue:** Runs inside a `WorkManager` `ForegroundInfo` (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`) service so switching apps never corrupts encodes.
- **No cache data loss:** Writes outputs atomically to `Movies/ShrinkJet/` via `MediaStore` instead of auto-purging temporary caches.
- **Zero `INTERNET` permission:** Strict offline privacy, F-Droid-ready.

## Build APK

Push to GitHub to trigger `.github/workflows/build-apk.yml` (outputs `app-debug.apk`), or run locally with Android SDK 35 + JDK 17:

```bash
gradle testDebugUnitTest assembleDebug
```

## License

GPL-3.0-or-later

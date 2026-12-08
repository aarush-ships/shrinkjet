<p align="center"><img src="docs/logo.svg" width="112" height="112" alt="ShrinkJet logo"></p>

<h1 align="center">ShrinkJet</h1>

<p align="center"><strong>Compress and trim videos on Android, fully offline, using your phone's hardware encoder.</strong></p>

<p align="center">
  <a href="https://github.com/aarush-ships/shrinkjet/actions/workflows/build-apk.yml"><img alt="Build" src="https://img.shields.io/github/actions/workflow/status/aarush-ships/shrinkjet/build-apk.yml?branch=main&color=1D4ED8&style=flat-square&label=build"></a>
  <a href="https://github.com/aarush-ships/shrinkjet/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/aarush-ships/shrinkjet?color=1D4ED8&style=flat-square&label=release"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/android-8.0%2B-1D4ED8?style=flat-square">
  <a href="#why-shrinkjet"><img alt="No internet permission" src="https://img.shields.io/badge/internet%20permission-none-1D4ED8?style=flat-square"></a>
  <img alt="FOSS" src="https://img.shields.io/badge/FOSS-F--Droid%20ready-1D4ED8?style=flat-square">
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-1D4ED8?style=flat-square"></a>
  <a href="https://github.com/aarush-ships/shrinkjet/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/aarush-ships/shrinkjet?color=1D4ED8&style=flat-square"></a>
</p>

<p align="center"><a href="#why-shrinkjet">Why ShrinkJet</a> · <a href="#download">Download</a> · <a href="#build-apk">Build</a></p>

---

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

<!-- more-from-aarush-ships -->

---

<p align="center">
  Built by <a href="https://github.com/aarush-ships"><strong>Aarush Gupta</strong></a> · <a href="https://github.com/aarush-ships?tab=repositories">See all projects</a>
</p>

<p align="center"><sub><strong>Developer tools:</strong> <a href="https://github.com/aarush-ships/mcpfort">MCP Fort</a> · <a href="https://github.com/aarush-ships/branchaudit">BranchAudit</a> · <a href="https://github.com/aarush-ships/jlc-lint">jlc-lint</a><br><strong>Android apps:</strong> <a href="https://github.com/aarush-ships/monoalarm">MonoAlarm</a> · <a href="https://github.com/aarush-ships/monofocus">MonoFocus</a> · <a href="https://github.com/aarush-ships/MonoSpend">MonoSpend</a> · <a href="https://github.com/aarush-ships/SplitSheet">SplitSheet</a><br><strong>Self-hosted:</strong> <a href="https://github.com/aarush-ships/partigo">PartiGo</a></sub></p>

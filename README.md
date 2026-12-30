# Saki.Android

English | [简体中文](README_zh.md)

An Android music player for Subsonic / OpenSubsonic servers, built with Material 3 Expressive.

> [!NOTE]
> Saki.Android is under active development and makes heavy use of AI-assisted coding. Some parts are not thoroughly tested yet and behavior may change. Bug reports and feature requests are welcome in Issues.

![Saki.Android preview](image/README/preview.png)

## Overview

- **Multi-endpoint server profiles**: store LAN and remote addresses under one server profile, test connectivity, and switch cleanly.
- **Offline downloads & stream cache**: persistent track and playlist downloads alongside a configurable stream cache, collection pre-caching, and offline degraded browsing.
- **Playback & audio control**: separate Wi-Fi, mobile, and download quality settings, auto-transcode fallback when an original format cannot be decoded, a bundled 16/24-bit ALAC decoder, configurable buffering, and sound balancing.
- **Lyrics**: synced lyrics view (via OpenSubsonic) and experimental notification / Bluetooth / car lyrics with adjustable lead time.
- **Adaptive UI & localization**: Material 3 Expressive layouts for portrait and landscape screens, dynamic or preset color palettes, text scaling, and English / Simplified Chinese UI.

## Requirements & Download

- **Android**: 7.0 (API 24) or higher
- **Server**: Any Subsonic-compatible server (OpenSubsonic recommended for synced lyrics and multi-artist metadata)

Download APKs from [Releases](../../releases) or recent [GitHub Actions](../../actions) runs.

Debug and Release APKs share the same package ID but use different signing keys—uninstall the existing build before switching between them.

## Documentation

For detailed usage—including multi-endpoint setup, downloads vs. stream cache, decoder options, and troubleshooting—see the **[Wiki](../../wiki)**.

## Building & Contributing

Requires JDK 21 and the Android SDK:

```bash
./gradlew assembleDebug
```

- Release builds, versioning, and CI delivery: [docs/release.md](docs/release.md)
- Translations and string guidelines: [docs/i18n.md](docs/i18n.md)
- Tech stack: Kotlin, Jetpack Compose, Media3 (ExoPlayer), Room, Hilt, Retrofit/OkHttp, Coil — exact dependency versions live in [gradle/libs.versions.toml](gradle/libs.versions.toml).

## Credits

The bundled Java ALAC decoder in `decoder-alac-java/` is derived from [Java-Apple-Lossless-decoder](https://github.com/soiaf/Java-Apple-Lossless-decoder) (BSD license).

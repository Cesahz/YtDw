<div align="center">

![YtDw](docs/assets/banner.gif)

# YtDw

**English** · [**Español**](README.es.md)

**Offline Media3 music & video player, full-screen Clip Studio, and local `yt-dlp` library manager for Android.**  
*100% on-device. No mandatory accounts. Zero telemetry. Zero ads.*

[![Latest Release](https://img.shields.io/github/v/release/Cesahz/YtDw?style=for-the-badge&color=FF3B4E&label=Release)](https://github.com/Cesahz/YtDw/releases/latest)
[![Obtainium](https://img.shields.io/badge/Obtainium-Install%20%2F%20Follow-6C47FF?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Cesahz/YtDw)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-F4F4F7?style=for-the-badge)](LICENSE)

[**Download Latest APK**](https://github.com/Cesahz/YtDw/releases/latest) · [**Release Notes**](docs/releases/v1.0.0.md) · [**Privacy**](docs/PRIVACY_POLICY.md) · [**Contributing**](CONTRIBUTING.md) · [**Security**](SECURITY.md)

</div>

---

## Why YtDw

Most Android downloaders stop at saving loose files, while cloud-first players lock everyday listening behind accounts and subscriptions. **YtDw** combines the full local workflow in a single native, dark-first Compose app: search, play, trim clips, import and sync playlists, track local listening history, and organize audio and video without duplicating files on disk.

| Area | What YtDw provides |
| :--- | :--- |
| **Daily Media3 Player** | Audio Offload on local tracks with flat EQ, subtractive multi-band Equalizer + Bass Boost, crossfade, `0.75x–2x` playback speed, sleep timer, synced `.lrc` lyrics with **live timing offset shifter (`±s`)** and manual candidate picker, vertical `9:16` fullscreen for Shorts/TikTok, cumulative double-tap seek (`±10s`), and ephemeral *"Open with YtDw"* playback without polluting the library. |
| **Smart Local Vault & Virtual Playlists** | Lightweight startup reading only the Vault and user-linked folders, physical folders strictly separated from zero-duplicate virtual playlists, modern `VerticalFastScrollbar`, `Now Playing` highlight + 1-tap `Sonando #N` jump pill, in-playlist search filter, **in-place Track Version Replacement** (search/preview variants such as Official, Acoustic, Cover, Slowed, Live, or direct URL and swap audio atomically via isolated staging preserving all playlists, Favorites, order, `.lrc`, and metadata), non-destructive metadata cleaner, exact (SHA-256) + semantic duplicate detectors, and crossed-metadata repair. |
| **Playlist Importer & Non-Destructive Sync** | Import public playlist links or `.csv`/`.txt` files with no 100-track cap (Exportify auto-detection), offline-first Vault matching, variant-aware scoring (`slowed`, `cover`, `live`), snippet preview, and non-destructive diff sync that adds new tracks without deleting local ones. |
| **Lifetime Local Listening Stats** | 100% on-device listening history (`7d`, `30d`, `year`, `all-time`), top tracks, top artists, and annual breakdown, excluding short clips, videos, and external ephemeral files. |
| **Clip Studio** | Full-screen online & local trimming with interactive timeline, draggable handles, loop preview, and fast stream-copy or frame-accurate cutting. |
| **Engine & Add-ons** | Embedded `yt-dlp` + `FFmpeg`, 1–4 concurrent downloads, unified quick-share bottom sheet with free folder picker, hardware-codec priority for high-res video, optional SponsorBlock, `loudnorm` EBU R128 normalization, and on-demand HD cover & lyrics scanners. |
| **Backup, Optional Cloud Sync & Signed Delta OTA** | Portable `.ytdw-backup` v2 codec, optional private Google Drive (`appDataFolder`, invisible in My Drive, isolated from YouTube), global update prompt, and signed APK updates with SHA-256 + certificate verification and `.ydelta` binary patches. |

---

## Installation & Updates

1. **Direct from GitHub:** open the [**latest stable release**](https://github.com/Cesahz/YtDw/releases/latest) and install the `arm64-v8a` APK (Android 8.0 / API 26 or newer).
2. **Via Obtainium:** tap [**Obtainium**](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Cesahz/YtDw) to track and update YtDw directly from GitHub Releases without third-party stores.
3. **In-app updater:** open **Ajustes → Actualizaciones → Buscar actualización**; when a `.ydelta` patch exists for your installed version, only the diff is downloaded and verified against both SHA-256 and the signing certificate before installation.

> **Interface language & flavors:** **`v1.0.0`** ships with full **`English` / `Español`** live UI switching (in **Settings → Appearance**), bilingual Fastlane metadata, flavor-aware delta OTA updates, and two signed APK builds: **`full`** (`YtDw-v1.0.0-arm64-v8a.apk`, with optional Google Drive `appDataFolder` sync) and **`foss`** (`YtDw-v1.0.0-foss-arm64-v8a.apk`, zero Google Play Services dependencies). See [v1.0.0 notes](docs/releases/v1.0.0.md) and [CONTRIBUTING.md](CONTRIBUTING.md).

---

## Features in Detail

### Search, Downloads & Add-ons
- Native YouTube search with live suggestions, clearable history, and direct link support for **YouTube**, **YouTube Shorts**, **TikTok**, **Twitch** (VODs/Clips), and public playlists.
- Unified Android **Share** sheet (`Descargar con YtDw`) with contextual titles, Audio/Video toggle, and a free folder picker (including **+ Nueva** and existing playlist names), plus direct opening of `.csv` playlist files.
- Configurable formats: `M4A`, `OPUS`, `MP3` (`128` to `320 kbps`), `MP4` (`360p` up to maximum resolution), and `1` to `4` concurrent downloads.
- Pre-download duplicate protection (skip, copy, or move locally instead of redownloading), in-flight queue deduplication, bulk retry for failed tasks, and immediate subprocess cancellation.
- Hardware-codec decoding priority for high-resolution video (`H.264` > `VP9` > `AV1`) and asynchronous `MediaCodec` queueing.
- Optional **Add-ons** (all disabled by default): **SponsorBlock**, **EBU R128 loudness normalization (`loudnorm`)**, **on-demand HD cover scanner**, and **missing lyrics scanner**.

### Player & Clip Studio
- **Video streaming & fullscreen (`SurfaceView` + `TextureView`):** verified InnerTube clients (`IOS_PRODUCER`, `VISIONOS`) with `Range: bytes=0-` anti-403 probing, native HLS/DASH support (`media3-exoplayer-hls`/`dash`), `720p`/`1080p` vertical Shorts and `4K`/`QHD` labels, smooth fullscreen with **Fit/Fill** toggle, swipe-up/swipe-down gestures, `keepScreenOn`, cutout `shortEdges`, cumulative lateral double-tap seek (`-10 s` / `+10 s`), and **Preview before downloading** in Home and QuickShare.
- **Audio & lyrics:** Audio Offload on local tracks when EQ is flat (`Normal`), `1.0x` speed, and crossfade is off; subtractive Equalizer + Bass Boost with automatic DSP pause/release; HD cover art with optional uncropped original aspect ratio; tap cover to toggle synced `.lrc` lyrics; **live timing offset shifter (`-10 s` to `+10 s` slider, `±0.1 s` / `±0.5 s` buttons up to `±30 s`)** persisting shifted timestamps directly to `.lrc`; manual lyrics candidate picker; draggable queue; instant Favorites; and ephemeral *"Open with YtDw"* (`ACTION_VIEW`) with optional *"Save to Vault"*.
- **Clip Studio:** online and local full-screen trimming with interactive timeline, draggable handles, loop preview, and stream-copy or frame-accurate cutting. Confirmed online clips enter the official download queue with progress tracking, notification controls, cancellation, and retry.
- **Themes & battery discipline:** pure black (`#000000`, suited for OLED displays), Light, and Dynamic Material You themes; 7 curated accents (Crimson Red default) plus a free HSV color wheel; and 4 animated backgrounds (**Cintas**, **Burbujas**, **Aurora**, **Constelación**). UI and video run at native display refresh rates while decorative backgrounds are capped at `<= 30 FPS` and pause decorative rendering when the player is open, screen is off, or Battery Saver is active.

### Vault, Organization & Storage Layout
- **In-place Track Version Replacement:** open the `⋮` menu on any Vault track, virtual playlist entry, or the local audio player to search alternative versions (Official, Covers, Other Artists, Slowed/Reverb, Acoustic, Live, Remix) or paste a YouTube URL, preview candidates inline, and swap the audio file atomically via isolated `.tmp/swap_*` staging. Optionally keep existing cover, title, and artist; all playlist positions, Favorites, metadata, `.lrc`, `.m3u8`, and the active queue stay intact.
- **Fast navigation & playlist tools:** `VerticalFastScrollbar` with floating position bubble, `Now Playing` accent highlight and 1-tap `Sonando #N` / `Pausada #N` jump pill, instant in-playlist search filter preserving original track indices, and full per-row `⋮` menus inside virtual playlists.
- **Integrity & cleanup:** 1-to-1 physical file to `videoId` mapping in `downloaded_media_index`, structured post-processing (`[MV_PP]` / `[MoveFiles]`), strict metadata/cover validation (`MetadataIntegrityGuard`), automatic and on-demand crossed-metadata repair, anti-clutter shielding (WhatsApp/ringtones), non-destructive metadata cleaner, and exact (SHA-256) + semantic duplicate detectors.

```text
Download/YtDw/
├── audio/<Folder>/       # Downloaded audio tracks and .m3u8 playlists
├── video/<Folder>/       # Downloaded MP4 videos
├── clips/
│   ├── audio/            # Trimmed audio clips
│   └── video/            # Trimmed video clips
├── .meta/covers/         # Cached local cover artwork
└── .tmp/                 # Staging & temporary files (cleanable in Storage settings)
```

*(Existing files under `Download/media/` are migrated automatically without data loss.)*

---

## Architecture & Build

The repository is organized into two Gradle modules and packaging scripts:

- **`:core`** (pure Kotlin/JVM, no Android dependencies): URL extraction, deterministic `yt-dlp`/`FFmpeg` command builder, queue/concurrency engine, `.csv`/`.txt` playlist importer and parser, metadata cleaner & integrity guard, exact/semantic duplicate detectors, `.ytdw-backup` v2 codec, `.lrc` offset shifter, track-swap planner, and streaming binary delta patcher `DeltaApkPatcher` (`YTDWDLT1`).
- **`:app`** (Android, `minSdk 26`, `compileSdk 36`, `targetSdk 36`, `arm64-v8a`): **Jetpack Compose + Material 3**, **AndroidX Media3** (`ExoPlayer` + `MediaSessionService`), **`youtubedl-android`** (`yt-dlp` + `FFmpeg`), **Room + DataStore** with strictly additive migrations and exported schemas, foreground services, optional `play-services-auth` for private Google Drive `appDataFolder` sync, and R8 minification/resource shrinking on release builds (`dependenciesInfo` disabled in APK/bundle).
- **`scripts/build_apk_delta.py`**: deterministic `.ydelta` binary patch generator run in GitHub Actions.

Local requirements: **JDK 17** and **Android SDK** (`platforms;android-36`, `build-tools;35.0.0` or newer).

```bash
# Linux / macOS
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug --no-daemon
python3 -m unittest discover -s scripts -p "test_*.py" -v
```

```bat
:: Windows
gradlew.bat :core:test :app:testDebugUnitTest :app:lintDebug --no-daemon
python3 -m unittest discover -s scripts -p "test_*.py" -v
```

---

## Release History

| Version | Release notes |
| :--- | :--- |
| `v1.0.0` | [docs/releases/v1.0.0.md](docs/releases/v1.0.0.md) |
| `v0.5.4` | [docs/releases/v0.5.4.md](docs/releases/v0.5.4.md) |
| `v0.5.3` | [docs/releases/v0.5.3.md](docs/releases/v0.5.3.md) |
| `v0.5.2` | [docs/releases/v0.5.2.md](docs/releases/v0.5.2.md) |
| `v0.5.1` | [docs/releases/v0.5.1.md](docs/releases/v0.5.1.md) |
| `v0.5.0` | [docs/releases/v0.5.0.md](docs/releases/v0.5.0.md) |
| `v0.4.0` | [docs/releases/v0.4.0.md](docs/releases/v0.4.0.md) |
| `v0.3.2` | [docs/releases/v0.3.2.md](docs/releases/v0.3.2.md) |
| `v0.3.1` | [docs/releases/v0.3.1.md](docs/releases/v0.3.1.md) |
| `v0.3.0` | [docs/releases/v0.3.0.md](docs/releases/v0.3.0.md) |
| `v0.2.3` | [docs/releases/v0.2.3.md](docs/releases/v0.2.3.md) |
| `v0.2.2` | [docs/releases/v0.2.2.md](docs/releases/v0.2.2.md) |
| `v0.2.1` | [docs/releases/v0.2.1.md](docs/releases/v0.2.1.md) |
| `v0.2.0` | [docs/releases/v0.2.0.md](docs/releases/v0.2.0.md) |
| `v0.1.2` | [docs/releases/v0.1.2.md](docs/releases/v0.1.2.md) |
| `v0.1.1` | [docs/releases/v0.1.1.md](docs/releases/v0.1.1.md) |
| `v0.1.0` | [docs/releases/v0.1.0.md](docs/releases/v0.1.0.md) |

---

## Contributing, Code of Conduct, Security & License

- **Contributing:** Read [CONTRIBUTING.md](CONTRIBUTING.md) for branching, testing, and pull request conventions.
- **Code of Conduct:** Participation is governed by [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).
- **Security:** To report a vulnerability responsibly, follow [SECURITY.md](SECURITY.md).
- **Privacy:** See [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) for local storage and optional network/cloud details.
- **License:** **Made by Cesahz** — Released under the **GNU General Public License v3.0 (GPLv3)**. Copyright (C) 2026 Cesahz. See [LICENSE](LICENSE).

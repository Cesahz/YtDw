<div align="center">

<img src="docs/assets/ytdw-icon.png" width="112" alt="YtDw Icon" />

# YtDw

**Native Android Audio & Video Download Manager**  
Pure OLED Dark (`#000000`) & Crimson (`#FF3B4E`) Material 3 · Embedded `yt-dlp` + `FFmpeg` · Signed In-App OTA Updates

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-API%2026%20--%2036-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Architecture](https://img.shields.io/badge/Target-arm64--v8a-121217?style=for-the-badge)](https://developer.android.com/ndk/guides/abis)
[![License: MIT](https://img.shields.io/badge/License-MIT-F4F4F7?style=for-the-badge)](LICENSE)

[Descargas (Releases)](https://github.com/Cesahz/YtDw/releases) · [Notas de versión](docs/releases/v1.0.0.md) · [Guía de contribución](CONTRIBUTING.md)

</div>

---

## Descripción general

**YtDw** es una aplicación nativa de Android diseñada por **Cesahz** para descargar, organizar y mantener una biblioteca local de audio y video sin intermediarios ni servicios externos. Combina un núcleo modular puro en Kotlin/JVM (`:core`) con una interfaz Jetpack Compose Material 3 de estética **Negro OLED puro** (`#000000`) y acento **Rojo Carmesí** (`#FF3B4E`).

La aplicación integra un flujo completo de **auto-actualización directa (OTA)** respaldado por GitHub Releases y firmas criptográficas estables: cada nueva versión publicada mediante un tag `v*` puede descargarse, verificarse por `SHA-256` e instalarse directamente desde dentro de **YtDw** sin desinstalar la app ni perder datos.

---

## Stack tecnológico

| Capa | Tecnología | Rol en el proyecto |
| :--- | :--- | :--- |
| **Lenguaje** | Kotlin `2.1.20` · Coroutines `1.10.2` | Código 100% Kotlin y concurrencia estructurada (`StateFlow`) |
| **Interfaz (UI)** | Jetpack Compose (BOM `2025.04.01`) · Material 3 | Diseño OLED adaptativo (`NavigationBar` / `NavigationRail`), `ModalBottomSheet` y sub-ventanas |
| **Motor multimedia** | `youtubedl-android` (`0.18.1`) · `yt-dlp` · `FFmpeg` | Extracción de medios, remuxing y conversión nativa `arm64-v8a` |
| **Persistencia** | Room `2.7.1` (KSP) · DataStore Preferences `1.1.4` | Historial de descargas, preferencias reactivas y configuración OTA |
| **Ejecución en segundo plano** | Android `ForegroundService` (`dataSync`) | Descargas largas y listas de reproducción resistentes al reposo del sistema |
| **Pruebas** | JUnit 4 · Robolectric `4.14.1` · Compose UI Test | Pruebas unitarias en `:core` y pruebas reales de interfaz Compose en JVM |
| **CI/CD y Releases** | GitHub Actions · Gradle `8.11.1` · JDK 17 | Compilación, pruebas, firma APK release, `SHA256SUMS.txt` y publicación automática |

---

## Arquitectura modular

```mermaid
flowchart LR
    subgraph CORE[":core (Kotlin JVM puro)"]
        M[DownloadConfig & Models]
        U[UrlExtractor]
        P[VaultPathPolicy & M3U8]
        Q[DownloadQueueEngine]
        R[SplitMediaRepairer]
        UPD[AtomicEngineUpdater & GitHubReleaseParser]
    end

    subgraph APP[":app (Android Jetpack Compose)"]
        UI[Home / Queue / Vault / Settings]
        VM[VaultViewModel]
        ENG[AndroidEngineBridge]
        SVC[DownloadForegroundService]
        DB[Room + DataStore + VaultLibrary]
        OTA[AppUpdateManager + FileProvider]
    end

    UI --> VM
    VM --> Q
    VM --> DB
    VM --> OTA
    Q --> ENG
    ENG --> M
    ENG --> P
    ENG --> R
    SVC --> Q
    OTA --> UPD
```

```text
YtDw/
├── core/                                # Biblioteca pura Kotlin/JVM sin dependencias Android
│   └── src/
│       ├── main/kotlin/com/mediavault/core/
│       │   ├── engine/                  # CommandBuilder, ProgressParser
│       │   ├── model/                   # DownloadConfig, AudioFormat, VideoQuality
│       │   ├── queue/                   # DownloadQueueEngine
│       │   ├── repair/                  # SplitMediaRepairer
│       │   ├── storage/                 # VaultPathPolicy, PlaylistM3u8Builder
│       │   ├── update/                  # AtomicEngineUpdater, SemanticVersion, GitHubReleaseParser
│       │   └── url/                     # UrlExtractor
│       └── test/                        # 9 suites de pruebas unitarias JVM
├── app/                                 # Aplicación Android (applicationId: com.ytdw.app)
│   └── src/
│       ├── main/kotlin/com/mediavault/app/
│       │   ├── data/                    # ConfigRepository, VaultDatabase, VaultLibraryRepository
│       │   ├── engine/                  # AndroidEngineBridge
│       │   ├── service/                 # DownloadForegroundService
│       │   ├── update/                  # AppUpdateManager (GitHub Releases + SHA-256 + FileProvider)
│       │   └── ui/                      # MainActivity, VaultViewModel, Screens, Components, OLED Theme
│       └── test/                        # Pruebas de interfaz Jetpack Compose (Robolectric)
├── docs/releases/                       # Notas de versión estructuradas por tag
└── .github/workflows/release.yml        # Pipeline CI/CD de pruebas y publicación firmada
```

---

## Características clave

- **Captura sin fricción**: pegado directo desde el portapapeles, soporte de lotes/playlists y recepción desde el menú *Compartir* de Android.
- **Opciones limpias en hoja modal**: selector directo Audio/Video y `ModalBottomSheet` dedicado para formato (`M4A`, `OPUS`, `MP3`), bitrate, resolución (`360p` a `Máxima`) y carpeta de destino.
- **Bóveda local organizada**: almacenamiento estructurado en `Download/media/` con búsqueda instantánea, generación de listas `.m3u8`, hoja modal de acciones por archivo y reparación de descargas incompletas.
- **Ajustes por sub-ventanas**: navegación despejada hacia *Descargas*, *Almacenamiento*, *Actualizaciones*, *Apariencia* y *Acerca de YtDw*.
- **Auto-actualización OTA verificada**: consulta silenciosa a GitHub Releases, descarga con progreso real, validación `SHA-256` e instalación in-place sobre la versión existente.
- **Motor `yt-dlp` actualizable**: actualización integrada desde la app (canales *Estable* y *Nightly*) con respaldo atómico y rollback.

---

## Instalación para usuarios

1. Descarga el archivo `YtDw-vX.Y.Z-arm64-v8a.apk` más reciente desde la sección [**Releases**](https://github.com/Cesahz/YtDw/releases).
2. Abre el APK en tu dispositivo Android (Android 8.0 o superior, arquitectura `arm64-v8a`) y concede el permiso de instalación si el sistema lo solicita.
3. Al abrir **YtDw**, habilita el acceso al almacenamiento cuando aparezca el aviso para guardar tus archivos en `Download/media/`.
4. Para futuras versiones, solo abre **Ajustes → Actualizaciones → Buscar actualización** y toca **Descargar e instalar**.

---

## Compilación y pruebas locales

Requisitos: **JDK 17** y **Android SDK** (`platform-tools`, `platforms;android-36`, `build-tools;36.0.0`).

```bat
gradlew.bat :core:test
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:assembleDebug
gradlew.bat :app:assembleRelease
```

Para firmar `assembleRelease` localmente, define las variables de entorno `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD`.

---

## Releases y automatización CI/CD

Cada vez que se publica un tag semántico (`v*`), el workflow [`.github/workflows/release.yml`](.github/workflows/release.yml) ejecuta:

1. Pruebas unitarias de núcleo (`:core:test`).
2. Pruebas de interfaz Jetpack Compose en JVM (`:app:testDebugUnitTest`).
3. Compilación y firma de producción (`:app:assembleRelease`).
4. Generación de `SHA256SUMS.txt` y publicación automática en **GitHub Releases**.

| Versión | Estado | Notas |
| :--- | :--- | :--- |
| `v1.0.0` | Estable | [docs/releases/v1.0.0.md](docs/releases/v1.0.0.md) |
| `v0.1.0-alpha.2` | Preliminar | [docs/releases/v0.1.0-alpha.2.md](docs/releases/v0.1.0-alpha.2.md) |
| `v0.1.0-alpha.1` | Preliminar | [docs/releases/v0.1.0-alpha.1.md](docs/releases/v0.1.0-alpha.1.md) |

---

## Contribuciones y licencia

- Consulta [CONTRIBUTING.md](CONTRIBUTING.md) para el flujo de ramas, pruebas obligatorias y convención de commits.
- Distribuido bajo licencia **MIT**. Copyright (c) 2026 **Cesahz**. Consulta [LICENSE](LICENSE).

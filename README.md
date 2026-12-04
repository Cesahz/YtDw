<div align="center">

![YtDw](docs/assets/banner.gif)

# YtDw

**Aplicación Android de código abierto para buscar, reproducir, recortar, descargar y organizar audio y video directamente en el dispositivo.**

[![Latest Release](https://img.shields.io/github/v/release/Cesahz/YtDw?style=for-the-badge&color=FF3B4E&label=Release)](https://github.com/Cesahz/YtDw/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Obtainium](https://img.shields.io/badge/Obtainium-GitHub%20Releases-6C47FF?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Cesahz/YtDw)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-F4F4F7?style=for-the-badge)](LICENSE)

[Descargar última versión (Releases)](https://github.com/Cesahz/YtDw/releases/latest) · [Historial de versiones](docs/releases/) · [Contribuir](CONTRIBUTING.md)

</div>

---

## Descripción general

**YtDw** es una aplicación Android nativa diseñada para funcionar tanto como reproductor multimedia diario sin conexión como gestor rápido de descargas y recortes de audio y video. Opera íntegramente en el dispositivo, sin cuentas obligatorias, sin rastreadores y sin servidores intermedios.

---

## Funciones principales

- **Buscador nativo y soporte multiplataforma**:
  - Búsqueda directa en YouTube desde **Inicio** con sugerencias en tiempo real, historial local borrable y detección automática de enlaces de **YouTube**, **TikTok** y **Twitch**.
  - Integración con la hoja **Compartir** de Android (*Descargar con YtDw*) para enviar enlaces directamente desde otras aplicaciones.
  - Interruptor segmentado de alto contraste **Solo Audio** / **Video MP4** y botón **+ Nueva** carpeta disponible directamente en cada flujo de descarga.
- **Reproductor integrado de audio y video (Media3 / ExoPlayer)**:
  - **Modo video unificado (`TextureView`)**: transiciones suaves entre vista normal y pantalla completa sin recrear la superficie, soporte nativo de **pantalla completa vertical** para TikTok y YouTube Shorts, gesto de deslizar hacia abajo para minimizar y **doble toque lateral acumulativo** (`-10 s` / `+10 s`).
  - **Modo audio y reproducción en segundo plano**: carátulas en alta resolución con acento dinámico y opción de **portada original sin recorte**, vista de **Letras** sincronizadas (`.lrc` local y caché offline), cola reordenable por arrastre, modo aleatorio, repetición, temporizador de apagado con desvanecimiento suave, ecualizador integrado (`Equalizer` + `BassBoost`), selector de velocidad (`0.75x` a `2x`), transición suave (`crossfade`) y controles nativos en notificación y pantalla de bloqueo.
  - **Menú offline `⋮`**: acceso directo desde cualquier pista local en reproducción a **Recortar clip**, **Compartir archivo**, **Mover a otra carpeta** y **Detalles del archivo**.
- **Clip Studio en pantalla completa (en línea y local)**:
  - Editor de recortes con vista previa superior 100 % despejada, línea de tiempo interactiva con aguja `playhead`, manijas arrastrables, **Inicio aquí** / **Fin aquí**, ajuste fino `-1 s` / `+1 s`, vista previa en bucle y selección entre corte rápido sin recodificar o corte exacto.
- **Descarga flexible, Importador Inteligente y Complementos**:
  - Extracción de audio (`M4A`, `OPUS`, `MP3` de `128` a `320 kbps`) y video `MP4` (`360p` hasta máxima resolución), hasta **4 descargas simultáneas** configurables en **Ajustes → Descargas**, detección previa de duplicados, deduplicación en vuelo, reintento masivo de fallidas y progreso en MB reales.
  - **Importador Inteligente de Playlists**: importa playlists públicas por enlace (Spotify) o archivos `.csv`/`.txt` sin límite de 100 canciones (con autodetección de Exportify), reutilizando primero la Bóveda offline, respetando artista/variante, con preescucha rápida e iterador de versiones.
  - **Complementos opcionales (Ajustes → Complementos)**: SponsorBlock para YouTube, normalización de volumen (`loudnorm` EBU R128) y escáner bajo demanda de portadas HD.
  - **Respaldo portable (`.ytdw-backup`)**: exporta y restaura playlists virtuales, metadatos, letras cacheadas, carpetas vinculadas y preferencias en segundos.
- **Bóveda inteligente y playlists virtuales (`Download/YtDw/`)**:
  - Organización por pestañas (**Carpetas**, **Canciones**, **Playlists**, **Videos**, **Clips**) con selector interno **`Todo | Canciones | Videos`** dentro de carpetas abiertas, insignias explícitas de audio/video/variante, playlists virtuales con 0 bytes duplicados, orden manual persistente por arrastre, **Favoritas** y continuidad automática de sesión.
  - Explorador local OLED con **detección automática de todas las carpetas con música del teléfono** (vinculación en 1 toque o masiva) y escudo anti-basura configurable en **Ajustes → Almacenamiento** y en vivo al importar.
  - Movimiento físico real separado de **Copiar**, gestión completa de carpetas (fijar, **renombrar**, eliminar de forma segura o desvincular), limpiador no destructivo de títulos y metadatos (**Antes → Después**), rescate de archivos sin identificar, editor de título/artista/portada (**Cambiar portada** / **Portada original**) y detectores de duplicados exactos (SHA-256) y canciones similares.
- **Personalización OLED y eficiencia energética**:
  - Base Negro OLED puro (`#000000`), 7 presets de acento + esfera de color HSV libre y 4 estilos de fondo animado (**Cintas OLED**, **Burbujas**, **Aurora** y **Constelación**).
  - La interfaz, desplazamientos y video corren a la tasa nativa del dispositivo (60 / 90 / 120 Hz), mientras el fondo decorativo se adapta a `<= 30 FPS` en fase de dibujo y se pausa automáticamente al abrir el reproductor, apagar la pantalla o activar el modo **Ahorro de batería**.
- **Actualizaciones OTA con parches delta y diagnóstico local**:
  - Actualizaciones firmadas dentro de la app (canal estable y preliminar) con descarga incremental `.ydelta` (`YTDWDLT1`) verificada por SHA-256, actualización del motor `yt-dlp`, historial de cambios sin conexión y exportación local de reporte de diagnóstico.

---

## Estructura de almacenamiento en el dispositivo

```text
Download/YtDw/
├── audio/<Carpeta>/      # Pistas de audio descargadas y playlists .m3u8
├── video/<Carpeta>/      # Videos MP4 descargados
├── clips/
│   ├── audio/            # Clips de audio recortados
│   └── video/            # Clips de video recortados
├── .meta/covers/         # Carátulas locales cacheadas
└── .tmp/                 # Archivos temporales limpiables desde Ajustes
```

*(Si existían archivos previos en `Download/media/`, YtDw los migra automáticamente al primer inicio sin pérdida de datos.)*

---

## Instalación

1. Abrir el [**último lanzamiento estable**](https://github.com/Cesahz/YtDw/releases/latest) y descargar el APK `arm64-v8a` (Android 8.0 o superior), o añadir el repositorio directamente en **Obtainium**.
2. Instalar el APK en el dispositivo y conceder el permiso de almacenamiento cuando se solicite.
3. Para actualizaciones futuras, abrir **Ajustes → Actualizaciones → Buscar actualización** (descarga automática de parche delta reducido cuando esté disponible).

---

## Arquitectura y stack tecnológico

El proyecto se divide en dos módulos Gradle y utilidades de empaquetado:

- **`:core`** (Kotlin/JVM puro, sin dependencias Android): extracción de URLs y detección de plataformas, generador de comandos `yt-dlp` y `FFmpeg`, lógica de recorte (`ClipRange`), cola de descargas y reproducción, detector de duplicados, parcheador binario en streaming `DeltaApkPatcher` (`YTDWDLT1`) y parser de GitHub Releases.
- **`:app`** (Android, `minSdk 26`, `compileSdk 36`): interfaz en **Jetpack Compose + Material 3**, reproductor **AndroidX Media3** (`ExoPlayer` + `MediaSessionService`), motor nativo **`yt-dlp` + `FFmpeg`** (`youtubedl-android`), persistencia con **Room + DataStore** y servicios en primer plano.
- **`scripts/build_apk_delta.py`**: generador determinístico de parches delta `.ydelta` ejecutado en el pipeline de GitHub Actions.

---

## Compilación y pruebas locales

Requisitos: **JDK 17** y **Android SDK** (`platforms;android-36`, `build-tools;35.0.0` o superior).

```bash
./gradlew :core:test
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

En Windows:

```bat
gradlew.bat :core:test :app:testDebugUnitTest :app:assembleDebug
```

---

## Versiones

| Versión | Notas |
| :--- | :--- |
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
| `v0.1.0-alpha.2` | [docs/releases/v0.1.0-alpha.2.md](docs/releases/v0.1.0-alpha.2.md) |
| `v0.1.0-alpha.1` | [docs/releases/v0.1.0-alpha.1.md](docs/releases/v0.1.0-alpha.1.md) |

---

## Contribuciones y licencia

- Para lineamientos de desarrollo, flujo de ramas, pruebas y estándares de calidad, revisar [CONTRIBUTING.md](CONTRIBUTING.md).
- **Made by Cesahz** — Distribuido bajo licencia **GNU General Public License v3.0 (GPLv3)**. Copyright (C) 2026 **Cesahz**. Consultar [LICENSE](LICENSE).

<div align="center">

![YtDw](docs/assets/banner.jpg)

# YtDw

**Aplicación Android para buscar, reproducir, descargar y organizar audio y video directamente en el dispositivo.**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-F4F4F7?style=for-the-badge)](LICENSE)

[Descargar APK (Releases)](https://github.com/Cesahz/YtDw/releases) · [Notas de versión](docs/releases/v0.2.3.md) · [Contribuir](CONTRIBUTING.md)

</div>

---

## ¿Qué hace YtDw?

**YtDw** permite buscar contenido de YouTube con sugerencias en vivo, reproducir audio y video en HD tanto en línea como sin conexión, descargar pistas o listas de reproducción completas con protección contra duplicados, organizar la biblioteca local con portadas reales y recibir actualizaciones firmadas directamente desde GitHub Releases.

---

## Funciones principales

- **Buscador nativo con autocompletado**: búsqueda directa en YouTube desde **Inicio**, sugerencias en tiempo real al escribir, historial local borrable, vista previa instantánea y selección de calidad y carpeta antes de descargar.
- **Reproductor integrado de audio y video (Media3 / ExoPlayer)**:
  - Modo video estilo YouTube con lienzo 16:9, controles táctiles (`-10s`, `+10s`, pantalla completa horizontal), selector de resolución en vivo (`360p` a `1080p`), cambio instantáneo a **Solo audio** y videos relacionados en **A continuación**.
  - Reproducción en segundo plano con controles en pantalla de bloqueo, **Cola de reproducción** reordenable mediante arrastre, modo aleatorio, repetición y liberación total de recursos al cerrar.
- **Descarga de audio y video con preferencias globales**: extracción de audio (`M4A`, `OPUS`, `MP3` de `128` a `320 kbps`) o video `MP4` (`360p` hasta máxima resolución) configurable globalmente en **Ajustes → Descargas** o por descarga individual.
- **Playlists y protección contra duplicados**: organización automática por carpetas y detección previa de archivos existentes con opciones de omitir, copiar o mover localmente sin volver a descargar.
- **Cola en segundo plano y Bóveda local con portadas**: progreso en tiempo real, acceso directo a reproducción al tocar descargas completadas, portadas embebidas y fotogramas locales en **Bóveda**, listas `.m3u8` automáticas y reparación de archivos incompletos.
- **Actualizaciones e historial en la aplicación**: comprobación e instalación OTA de versiones firmadas (canal estable y preliminar), actualización del motor `yt-dlp` e historial de cambios sin conexión en **Acerca de YtDw**.

---

## Instalación

1. Abrir la sección [**Releases**](https://github.com/Cesahz/YtDw/releases) y descargar el archivo `.apk` más reciente (`arm64-v8a`).
2. Instalar en un dispositivo Android (Android 8.0 o superior).
3. Al abrir **YtDw**, conceder el permiso de almacenamiento cuando se solicite.
4. Para futuras versiones, ingresar en **Ajustes → Actualizaciones** y seleccionar **Buscar actualización**.

---

## Stack tecnológico

- **Kotlin** + **Coroutines**
- **Jetpack Compose** + **Material 3**
- **AndroidX Media3** (`ExoPlayer` + `MediaSessionService`)
- **yt-dlp** + **FFmpeg** (`youtubedl-android`)
- **Room** + **DataStore**
- **GitHub Actions** (pruebas automáticas y publicación de releases firmados)

---

## Versiones

| Versión | Notas |
| :--- | :--- |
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

- Para proponer mejoras o correcciones, revisar [CONTRIBUTING.md](CONTRIBUTING.md).
- Distribuido bajo licencia **MIT**. Copyright (c) 2026 **Cesahz**. Consultar [LICENSE](LICENSE).

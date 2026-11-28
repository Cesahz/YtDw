<div align="center">

# YtDw

**Aplicación Android para buscar, reproducir, descargar y organizar audio y video directamente en el dispositivo.**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-F4F4F7?style=for-the-badge)](LICENSE)

[Descargar APK (Releases)](https://github.com/Cesahz/YtDw/releases) · [Notas de versión](docs/releases/v0.2.0.md) · [Contribuir](CONTRIBUTING.md)

</div>

---

## ¿Qué hace YtDw?

**YtDw** permite buscar contenido de YouTube sin salir de la aplicación, reproducir audio y video tanto en línea como sin conexión, descargar pistas o listas de reproducción completas con protección contra duplicados, organizar la biblioteca local por carpetas y recibir actualizaciones firmadas directamente desde GitHub Releases.

---

## Funciones principales

- **Buscador nativo de YouTube**: busca canciones, artistas o videos directamente desde **Inicio**, con historial local borrable, vista previa instantánea y descarga en un toque.
- **Reproductor integrado de audio y video**: basado en Media3 / ExoPlayer con reproducción en segundo plano, controles en pantalla de bloqueo, modo aleatorio (Shuffle), repetición, mini reproductor y video en pantalla completa horizontal.
- **Descarga de audio y video**: extrae audio (`M4A`, `OPUS`, `MP3` con calidad configurable) o descarga video en `MP4` desde `360p` hasta la máxima resolución disponible.
- **Playlists y protección contra duplicados**: organiza listas de reproducción en carpetas y detecta archivos ya descargados antes de repetir descargas, permitiendo omitir, copiar o mover localmente sin volver a descargar.
- **Descargas en segundo plano**: cola activa con progreso en tiempo real, velocidad, tiempo estimado, portadas y reintento en el mismo bloque.
- **Bóveda local organizada**: guarda las descargas por carpetas en `Download/media/`, genera listas `.m3u8` para reproductores externos y permite buscar, mover, compartir o reproducir sin conexión.
- **Reparación de archivos incompletos**: une automáticamente pistas de audio y video separadas si una descarga se interrumpe.
- **Actualizaciones e historial en la app**: comprueba e instala versiones firmadas desde GitHub Releases, permite actualizar `yt-dlp` (canal estable o nightly) e incluye el historial de cambios sin conexión en **Acerca de YtDw**.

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

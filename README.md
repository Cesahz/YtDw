<div align="center">

# YtDw

**Aplicación Android para descargar y organizar audio y video directamente en tu dispositivo.**

[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-F4F4F7?style=for-the-badge)](LICENSE)

[Descargar APK (Releases)](https://github.com/Cesahz/YtDw/releases) · [Notas de versión](docs/releases/v0.1.2.md) · [Contribuir](CONTRIBUTING.md)

</div>

---

## ¿Qué hace YtDw?

**YtDw** permite descargar videos, pistas de audio y listas de reproducción completas directamente a tu teléfono Android, mantener todo ordenado por carpetas y recibir nuevas versiones directamente dentro de la aplicación.

---

## Funciones principales

- **Descarga de audio y video**: extrae audio (`M4A`, `OPUS`, `MP3` con calidad configurable) o descarga video en `MP4` desde `360p` hasta la máxima resolución disponible.
- **Lotes y listas de reproducción**: pega uno o varios enlaces a la vez, o comparte directamente desde YouTube hacia **YtDw**.
- **Descargas en segundo plano**: cola activa con progreso en tiempo real, velocidad, tiempo estimado y soporte para descargas largas con la pantalla apagada.
- **Bóveda local organizada**: guarda tus descargas por carpetas en `Download/media/`, busca archivos al instante, muévelos entre carpetas, compártelos o ábrelos con tu reproductor favorito.
- **Listas de reproducción automáticas**: genera archivos `.m3u8` para que reproductores externos reconozcan tus carpetas de música como playlists.
- **Reparación de archivos incompletos**: une automáticamente pistas de audio y video separadas si una descarga se interrumpe.
- **Actualizaciones directas desde la app**: comprueba nuevas versiones publicadas en GitHub Releases y las instala directamente sin desinstalar la aplicación ni perder datos.
- **Motor actualizable**: actualiza `yt-dlp` desde los ajustes (canal estable o nightly) cuando las plataformas cambian.

---

## Instalación

1. Abre la sección [**Releases**](https://github.com/Cesahz/YtDw/releases) y descarga el archivo `.apk` más reciente (`arm64-v8a`).
2. Instálalo en tu dispositivo Android (Android 8.0 o superior).
3. Al abrir **YtDw**, concede el permiso de almacenamiento cuando se solicite.
4. Para futuras versiones, entra en **Ajustes → Actualizaciones** y toca **Buscar actualización**.

---

## Stack tecnológico

- **Kotlin** + **Coroutines**
- **Jetpack Compose** + **Material 3**
- **yt-dlp** + **FFmpeg** (`youtubedl-android`)
- **Room** + **DataStore**
- **GitHub Actions** (pruebas automáticas y publicación de releases firmados)

---

## Versiones

| Versión | Notas |
| :--- | :--- |
| `v0.1.2` | [docs/releases/v0.1.2.md](docs/releases/v0.1.2.md) |
| `v0.1.1` | [docs/releases/v0.1.1.md](docs/releases/v0.1.1.md) |
| `v0.1.0` | [docs/releases/v0.1.0.md](docs/releases/v0.1.0.md) |
| `v0.1.0-alpha.2` | [docs/releases/v0.1.0-alpha.2.md](docs/releases/v0.1.0-alpha.2.md) |
| `v0.1.0-alpha.1` | [docs/releases/v0.1.0-alpha.1.md](docs/releases/v0.1.0-alpha.1.md) |

---

## Contribuciones y licencia

- Si deseas proponer mejoras o correcciones, revisa [CONTRIBUTING.md](CONTRIBUTING.md).
- Distribuido bajo licencia **MIT**. Copyright (c) 2026 **Cesahz**. Consulta [LICENSE](LICENSE).

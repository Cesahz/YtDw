<div align="center">

![YtDw](docs/assets/banner.gif)

# YtDw

**Reproductor multimedia sin conexión, Clip Studio y gestor local de descargas para Android.**  
*100 % en el dispositivo. Sin cuentas obligatorias. Sin telemetría. Sin anuncios.*

[![Latest Release](https://img.shields.io/github/v/release/Cesahz/YtDw?style=for-the-badge&color=FF3B4E&label=Release)](https://github.com/Cesahz/YtDw/releases/latest)
[![Obtainium](https://img.shields.io/badge/Obtainium-Instalar%20%2F%20Seguir-6C47FF?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Cesahz/YtDw)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-F4F4F7?style=for-the-badge)](LICENSE)

[**Descargar último APK**](https://github.com/Cesahz/YtDw/releases/latest) · [**Notas de versión**](docs/releases/v0.5.2.md) · [**Privacidad**](docs/PRIVACY_POLICY.md) · [**Contribuir**](CONTRIBUTING.md)

</div>

---

## Por qué YtDw

La mayoría de las aplicaciones se limitan a descargar archivos sueltos o dependen de servicios en la nube que limitan el uso diario. **YtDw** reúne en una sola aplicación nativa, rápida y de diseño oscuro minimalista todo el ciclo completo: buscar, reproducir, recortar clips, importar y sincronizar playlists completas, llevar estadísticas personales de escucha y organizar toda la música y videos locales del teléfono sin duplicar archivos.

| Área | Qué ofrece YtDw |
| :--- | :--- |
| **Reproductor diario** | Audio y video nativo con Media3/ExoPlayer, modo efímero *Abrir con YtDw* para archivos externos (con guardado opcional en Bóveda), letras sincronizadas `.lrc`, ecualizador + refuerzo de graves, `crossfade`, velocidad `0.75x–2x`, temporizador de apagado y pantalla completa vertical para Shorts/TikTok. |
| **Bóveda inteligente** | Arranque instantáneo leyendo únicamente la Bóveda y carpetas vinculadas, carpetas físicas separadas de playlists virtuales (0 bytes duplicados), escudo anti-basura (WhatsApp/tonos), limpiador no destructivo de metadatos y detector de duplicados exactos (SHA-256) y semánticos. |
| **Importador y sincronización** | Importa enlaces públicos de playlists o archivos `.csv`/`.txt` sin límite de 100 canciones (autodetección de Exportify), sincroniza novedades sin borrar tus pistas locales, respeta artista/variante (`slowed`, `cover`, `live`) y ofrece preescucha rápida e iterador de versiones. |
| **Estadísticas de por vida** | Historial musical 100 % local en el dispositivo (7 días, 30 días, este año o de por vida) con registro en vivo, canciones más escuchadas, artistas principales y evolución anual, excluyendo clips cortos, videos y archivos externos. |
| **Clip Studio** | Recorte en línea y local a pantalla completa con línea de tiempo interactiva, manijas arrastrables, vista previa en bucle y corte rápido sin recodificar o corte exacto. |
| **Motor y Complementos** | `yt-dlp` + `FFmpeg` embebidos, hasta 4 descargas simultáneas, SponsorBlock opcional, normalización de volumen (`loudnorm` EBU R128) y escáneres bajo demanda de portadas HD y letras sincronizadas. |
| **Respaldo, nube opcional y OTA** | Respaldo portable `.ytdw-backup` v2, sincronización opcional y privada con Google Drive (`appDataFolder`, invisible en Mi unidad y aislada de YouTube), aviso global de nuevas versiones y actualizaciones firmadas con parches delta `.ydelta`. |

---

## Instalación y actualizaciones

1. **Directo desde GitHub:** abre el [**último lanzamiento estable**](https://github.com/Cesahz/YtDw/releases/latest) y descarga el APK `arm64-v8a` (Android 8.0 o superior).
2. **Con Obtainium:** toca el botón [**Obtainium**](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Cesahz/YtDw) para seguir y actualizar YtDw directamente desde GitHub Releases sin tiendas intermediarias.
3. **Actualizador integrado:** abre **Ajustes → Actualizaciones → Buscar actualización** dentro de la app; cuando existe un parche delta `.ydelta` desde tu versión instalada, descarga solo la diferencia verificada por SHA-256.

---

## Funciones en detalle

### Búsqueda, descargas y Complementos
- Buscador nativo en YouTube con sugerencias en vivo, historial borrable y soporte de enlaces de **YouTube**, **TikTok**, **Twitch** y playlists públicas.
- Integración con la hoja **Compartir** de Android (*Descargar con YtDw*) y apertura directa de archivos `.csv` de playlists.
- Formatos configurables en **Ajustes → Descargas**: audio `M4A`, `OPUS`, `MP3` (`128` a `320 kbps`), video `MP4` (`360p` hasta máxima resolución) y de `1` a `4` descargas simultáneas.
- Protección previa contra duplicados (omitir, copiar o mover localmente sin descargar de nuevo), deduplicación en vuelo en Cola, reintento masivo de tareas fallidas y cancelación instantánea de subprocesos.
- Apartado **Ajustes → Complementos** (todos apagados por defecto): **SponsorBlock**, **Normalización de audio (`loudnorm`)**, **Escáner bajo demanda de portadas HD** y **Escáner de letras faltantes**.

### Reproductor y Clip Studio
- **Video unificado (`TextureView`):** cambio fluido a pantalla completa sin recrear la superficie, pantalla completa vertical para formatos `9:16`, gesto de deslizar hacia abajo para minimizar y doble toque lateral acumulativo (`-10 s` / `+10 s`).
- **Audio de alta fidelidad y reproducción efímera:** carátulas HD con opción de **portada original sin recorte**, toque directo sobre la portada para alternar **Letras** sincronizadas, cola reordenable por arrastre, **Favoritas** instantáneas, soporte *Abrir con YtDw* para audios/videos externos sin ensuciar la Bóveda y controles nativos en notificación y pantalla de bloqueo.
- **Personalización y batería:** tema **Negro puro** (`#000000`, ideal para pantallas OLED), modo **Claro** y **Dinámico**, 7 acentos curados (Rojo Carmesí predeterminado) + esfera HSV libre y 4 fondos animados (**Cintas**, **Burbujas**, **Aurora**, **Constelación**). La UI y el video corren a 60/90/120 Hz nativos mientras el fondo decorativo se limita a `<= 30 FPS` y se congela a 0 % CPU cuando el reproductor está abierto, con pantalla apagada o en **Ahorro de batería**.

### Organización de almacenamiento

```text
Download/YtDw/
├── audio/<Carpeta>/      # Pistas de audio descargadas y playlists .m3u8
├── video/<Carpeta>/      # Videos MP4 descargados
├── clips/
│   ├── audio/            # Clips de audio recortados
│   └── video/            # Clips de video recortados
├── .meta/covers/         # Carátulas locales cacheadas
└── .tmp/                 # Temporales limpiables desde Ajustes -> Almacenamiento
```

*(Si existían archivos previos en `Download/media/`, YtDw los migra automáticamente sin pérdida de datos.)*

---

## Arquitectura y compilación

El repositorio se divide en dos módulos Gradle y utilidades de empaquetado:

- **`:core`** (Kotlin/JVM puro, sin dependencias Android): extracción de URLs, constructor determinístico de comandos `yt-dlp`/`FFmpeg`, motor de cola y concurrencia, importador y parser `.csv`/`.txt`, limpiador de metadatos, detectores de duplicados exactos/semánticos, códec `.ytdw-backup` y parcheador binario en streaming `DeltaApkPatcher` (`YTDWDLT1`).
- **`:app`** (Android, `minSdk 26`, `compileSdk 36`): interfaz **Jetpack Compose + Material 3**, **AndroidX Media3** (`ExoPlayer` + `MediaSessionService`), **`yt-dlp` + `FFmpeg`** (`youtubedl-android`), persistencia **Room + DataStore** con migraciones estrictamente aditivas y servicios en primer plano.
- **`scripts/build_apk_delta.py`**: generador determinístico de parches `.ydelta` ejecutado automáticamente en GitHub Actions.

Requisitos locales: **JDK 17** y **Android SDK** (`platforms;android-36`, `build-tools;35.0.0` o superior).

```bash
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

```bat
gradlew.bat :core:test :app:testDebugUnitTest :app:assembleDebug
```

---

## Historial de lanzamientos

| Versión | Notas de versión |
| :--- | :--- |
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

## Contribuciones y licencia

- Consulta [CONTRIBUTING.md](CONTRIBUTING.md) para el flujo de ramas, pruebas y estándares del proyecto.
- **Made by Cesahz** — Distribuido bajo licencia **GNU General Public License v3.0 (GPLv3)**. Copyright (C) 2026 **Cesahz**. Consultar [LICENSE](LICENSE).

<div align="center">

![YtDw](docs/assets/banner.gif)

# YtDw

[**English**](README.md) · **Español**

**Reproductor offline Media3 de música y video, Clip Studio a pantalla completa y gestor local de biblioteca con `yt-dlp` para Android.**  
*100 % en el dispositivo. Sin cuentas obligatorias. Sin telemetría. Sin anuncios.*

[![Latest Release](https://img.shields.io/github/v/release/Cesahz/YtDw?style=for-the-badge&color=FF3B4E&label=Release)](https://github.com/Cesahz/YtDw/releases/latest)
[![Obtainium](https://img.shields.io/badge/Obtainium-Instalar%20%2F%20Seguir-6C47FF?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Cesahz/YtDw)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=black)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-FF3B4E?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-F4F4F7?style=for-the-badge)](LICENSE)

[**Descargar último APK**](https://github.com/Cesahz/YtDw/releases/latest) · [**Notas de versión**](docs/releases/v1.0.0.md) · [**Privacidad**](docs/PRIVACY_POLICY.md) · [**Contribuir**](CONTRIBUTING.md) · [**Seguridad**](SECURITY.md)

</div>

---

## Por qué YtDw

La mayoría de las apps de descarga en Android se limitan a guardar archivos sueltos, mientras que los reproductores en la nube condicionan el uso diario a cuentas y suscripciones. **YtDw** reúne el flujo local completo en una sola aplicación nativa, rápida y de diseño oscuro minimalista en Compose: buscar, reproducir, recortar clips, importar y sincronizar playlists, llevar estadísticas locales de escucha y organizar audio y video sin duplicar archivos en disco.

| Área | Qué ofrece YtDw |
| :--- | :--- |
| **Reproductor diario Media3** | Audio Offload en pistas locales con ecualizador plano, ecualizador multibanda sustractivo + refuerzo de graves, `crossfade`, velocidad `0.75x–2x`, temporizador de apagado, letras sincronizadas `.lrc` con **sincronizador de tiempo en vivo (`±s`)** y selector manual de candidatos, pantalla completa vertical `9:16` para Shorts/TikTok, doble toque acumulativo (`±10 s`) y reproducción efímera *Abrir con YtDw* sin ensuciar la biblioteca. |
| **Bóveda inteligente y playlists virtuales** | Arranque ligero leyendo únicamente la Bóveda y carpetas vinculadas, carpetas físicas separadas de playlists virtuales sin duplicados, barra `VerticalFastScrollbar` moderna, resaltado *Sonando ahora* + cápsula `Sonando #N` de 1 toque, filtro rápido dentro de playlists, **reemplazo en sitio de versión de canción** (buscar/preescuchar variantes como Oficial, Acústica, Cover, Slowed, En vivo o URL directa y sustituir el audio atómicamente mediante staging aislado preservando playlists, Favoritas, orden, `.lrc` y metadatos), limpiador no destructivo de metadatos, detectores de duplicados exactos (SHA-256) y semánticos, y reparador de metadatos cruzados. |
| **Importador y sincronización no destructiva** | Importa enlaces públicos de playlists o archivos `.csv`/`.txt` sin límite de 100 canciones (autodetección de Exportify), emparejamiento offline-first contra la Bóveda, puntuación consciente de variante (`slowed`, `cover`, `live`), preescucha rápida y sincronización diferencial no destructiva que añade pistas nuevas sin borrar las locales. |
| **Estadísticas locales de por vida** | Historial musical 100 % en el dispositivo (`7 días`, `30 días`, `Este año`, `De por vida`), canciones más escuchadas, artistas principales y evolución anual, excluyendo clips cortos, videos y archivos externos efímeros. |
| **Clip Studio** | Recorte en línea y local a pantalla completa con línea de tiempo interactiva, manijas arrastrables, vista previa en bucle y corte rápido sin recodificar o corte exacto. |
| **Motor y Complementos** | `yt-dlp` + `FFmpeg` embebidos, de 1 a 4 descargas simultáneas, hoja rápida unificada al compartir con selector libre de carpeta, prioridad de códecs por hardware para video en alta resolución, SponsorBlock opcional, normalización `loudnorm` EBU R128 y escáneres bajo demanda de portadas HD y letras. |
| **Respaldo, nube opcional y OTA delta firmado** | Códec portable `.ytdw-backup` v2, sincronización opcional y privada con Google Drive (`appDataFolder`, invisible en Mi unidad y aislada de YouTube), aviso global de actualizaciones y actualizaciones firmadas con verificación SHA-256 + certificado y parches binarios `.ydelta`. |

---

## Instalación y actualizaciones

1. **Directo desde GitHub:** abre el [**último lanzamiento estable**](https://github.com/Cesahz/YtDw/releases/latest) e instala el APK `arm64-v8a` (Android 8.0 / API 26 o superior).
2. **Con Obtainium:** toca [**Obtainium**](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Cesahz/YtDw) para seguir y actualizar YtDw directamente desde GitHub Releases sin tiendas de terceros.
3. **Actualizador integrado:** abre **Ajustes → Actualizaciones → Buscar actualización**; cuando existe un parche `.ydelta` desde tu versión instalada, descarga solo la diferencia y valida tanto el hash SHA-256 como el certificado de firma antes de instalar.

> **Idioma de la interfaz y variantes:** **`v1.0.0`** incluye cambio en vivo entre **`English` / `Español`** (en **Ajustes → Apariencia**), metadatos Fastlane bilingües, OTA delta consciente de sabor y dos compilaciones firmadas: **`full`** (`YtDw-v1.0.0-arm64-v8a.apk`, con sincronización opcional en Google Drive `appDataFolder`) y **`foss`** (`YtDw-v1.0.0-foss-arm64-v8a.apk`, cero dependencias de Google Play Services). Consulta las [notas de v1.0.0](docs/releases/v1.0.0.md) y [CONTRIBUTING.md](CONTRIBUTING.md).

---

## Funciones en detalle

### Búsqueda, descargas y Complementos
- Buscador nativo en YouTube con sugerencias en vivo, historial borrable y soporte directo de enlaces de **YouTube**, **YouTube Shorts**, **TikTok**, **Twitch** (VODs y clips) y playlists públicas.
- Hoja **Compartir** unificada de Android (`Descargar con YtDw`) con título contextual, selector Audio/Video y selector libre de carpeta (incluyendo **+ Nueva** y nombres de playlists), además de apertura directa de archivos `.csv` de playlists.
- Formatos configurables: `M4A`, `OPUS`, `MP3` (`128` a `320 kbps`), `MP4` (`360p` hasta resolución máxima) y de `1` a `4` descargas simultáneas.
- Protección previa contra duplicados (omitir, copiar o mover localmente en lugar de volver a descargar), deduplicación en vuelo en Cola, reintento masivo de tareas fallidas y cancelación inmediata de subprocesos.
- Prioridad de decodificación por hardware para video en alta resolución (`H.264` > `VP9` > `AV1`) y encolado asíncrono de `MediaCodec`.
- Apartado **Complementos** (todos apagados por defecto): **SponsorBlock**, **normalización de volumen EBU R128 (`loudnorm`)**, **escáner bajo demanda de portadas HD** y **escáner de letras faltantes**.

### Reproductor y Clip Studio
- **Streaming de video y pantalla completa (`SurfaceView` + `TextureView`):** clientes InnerTube verificados (`IOS_PRODUCER`, `VISIONOS`) con sonda `Range: bytes=0-` anti-403, soporte nativo HLS/DASH (`media3-exoplayer-hls`/`dash`), Shorts verticales `720p`/`1080p` y etiquetas `4K`/`QHD`, pantalla completa fluida con alternador **Ajustar/Llenar**, gestos deslizar arriba/abajo, `keepScreenOn`, recorte `shortEdges`, doble toque lateral acumulativo (`-10 s` / `+10 s`) y **Previsualizar antes de descargar** en Inicio y *QuickShare*.
- **Audio y letras:** Audio Offload en pistas locales cuando el ecualizador está plano (`Normal`), velocidad `1.0x` y `crossfade` desactivado; ecualizador sustractivo + refuerzo de graves con pausa y liberación automática del DSP; carátulas HD con opción de portada original sin recorte; toque sobre la portada para alternar letras `.lrc`; **sincronizador de tiempo en vivo (deslizador `-10 s` a `+10 s`, botones `±0,1 s` / `±0,5 s` hasta `±30 s`)** que persiste las marcas desplazadas en `.lrc`; selector manual de candidatos de letra; cola reordenable por arrastre; Favoritas instantáneas; y modo efímero *Abrir con YtDw* (`ACTION_VIEW`) con guardado opcional en Bóveda.
- **Clip Studio:** recorte en línea y local a pantalla completa con línea de tiempo interactiva, manijas arrastrables, vista previa en bucle y corte rápido sin recodificar o corte exacto. Los clips en línea confirmados entran en la Cola oficial con progreso, notificación, cancelación y reintento.
- **Temas y disciplina de batería:** tema **Negro puro** (`#000000`, ideal para pantallas OLED), **Claro** y **Dinámico** (Material You); 7 acentos curados (Rojo Carmesí predeterminado) más esfera HSV libre; y 4 fondos animados (**Cintas**, **Burbujas**, **Aurora**, **Constelación**). La UI y el video corren a la tasa de refresco nativa mientras los fondos decorativos se limitan a `<= 30 FPS` y pausan su renderizado decorativo con el reproductor abierto, pantalla apagada o en **Ahorro de batería**.

### Bóveda, organización y almacenamiento
- **Cambiar versión de canción en sitio:** desde el menú `⋮` de cualquier pista en Bóveda, playlist virtual o reproductor local de audio puedes buscar variantes alternativas (Oficial, Covers, Otros artistas, Slowed/Reverb, Acústica, En vivo, Remix) o pegar una URL de YouTube, preescuchar candidatos en línea y sustituir el archivo atómicamente mediante staging aislado `.tmp/swap_*`. Permite conservar portada, título y artista existentes; las posiciones en playlists, Favoritas, metadatos, `.lrc`, `.m3u8` y la cola activa se mantienen intactos.
- **Navegación rápida y utilidades en playlists:** barra `VerticalFastScrollbar` con burbuja flotante de posición, resaltado *Sonando ahora* y cápsula `Sonando #N` / `Pausada #N` de 1 toque, filtro rápido dentro de playlists preservando los índices originales y menú `⋮` completo por fila dentro de playlists virtuales.
- **Integridad y limpieza:** relación exclusiva 1 a 1 entre archivo físico y `videoId` en `downloaded_media_index`, post-procesamiento estructurado (`[MV_PP]` / `[MoveFiles]`), validación estricta de metadatos y portadas (`MetadataIntegrityGuard`), reparación automática y bajo demanda de nombres/portadas cruzadas, escudo anti-basura (WhatsApp/tonos), limpiador no destructivo de metadatos y detectores de duplicados exactos (SHA-256) y semánticos.

```text
Download/YtDw/
├── audio/<Carpeta>/      # Pistas de audio descargadas y playlists .m3u8
├── video/<Carpeta>/      # Videos MP4 descargados
├── clips/
│   ├── audio/            # Clips de audio recortados
│   └── video/            # Clips de video recortados
├── .meta/covers/         # Carátulas locales cacheadas
└── .tmp/                 # Staging y temporales (limpiables desde Ajustes -> Almacenamiento)
```

*(Los archivos existentes en `Download/media/` se migran automáticamente sin pérdida de datos.)*

---

## Arquitectura y compilación

El repositorio se divide en dos módulos Gradle y scripts de empaquetado:

- **`:core`** (Kotlin/JVM puro, sin dependencias Android): extracción de URLs, constructor determinista de comandos `yt-dlp`/`FFmpeg`, motor de cola y concurrencia, importador y parser de playlists `.csv`/`.txt`, limpiador de metadatos y `MetadataIntegrityGuard`, detectores de duplicados exactos y semánticos, códec `.ytdw-backup` v2, desplazador de marcas `.lrc`, planificador de reemplazo de versión y parcheador binario en streaming `DeltaApkPatcher` (`YTDWDLT1`).
- **`:app`** (Android, `minSdk 26`, `compileSdk 36`, `targetSdk 36`, `arm64-v8a`): **Jetpack Compose + Material 3**, **AndroidX Media3** (`ExoPlayer` + `MediaSessionService`), **`youtubedl-android`** (`yt-dlp` + `FFmpeg`), **Room + DataStore** con migraciones estrictamente aditivas y esquemas exportados, servicios en primer plano, dependencia opcional `play-services-auth` para sincronización privada con Google Drive (`appDataFolder`), y minificación R8 / reducción de recursos en builds release (`dependenciesInfo` desactivado en APK/bundle).
- **`scripts/build_apk_delta.py`**: generador determinista de parches binarios `.ydelta` ejecutado en GitHub Actions.

Requisitos locales: **JDK 17** y **Android SDK** (`platforms;android-36`, `build-tools;35.0.0` o superior).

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

## Historial de lanzamientos

| Versión | Notas de versión |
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

## Contribuciones, código de conducta, seguridad y licencia

- **Contribuciones:** consulta [CONTRIBUTING.md](CONTRIBUTING.md) para el flujo de ramas, pruebas y convenciones de pull requests.
- **Código de conducta:** la participación en el proyecto se rige por [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).
- **Seguridad:** para reportar una vulnerabilidad de forma responsable, sigue [SECURITY.md](SECURITY.md).
- **Privacidad:** consulta [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) para conocer el manejo local de datos y las conexiones opcionales.
- **Licencia:** **Made by Cesahz** — Distribuido bajo licencia **GNU General Public License v3.0 (GPLv3)**. Copyright (C) 2026 Cesahz. Consultar [LICENSE](LICENSE).

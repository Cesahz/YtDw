# Changelog

Todas las versiones relevantes de **YtDw** mantienen sus notas detalladas en [`docs/releases/`](docs/releases/).

## [v1.0.0] — Estable actual (`main`)

- Interfaz bilingüe completa (`English` / `Español`, `1,101` claves pareadas) con selector en vivo en **Ajustes → Apariencia**, flavors duales **`full`** (Drive opcional) y **`foss`** puro (`0` refs Google Play Services en DEX), actualizador OTA/delta consciente de sabor y metadatos **Fastlane** (`en-US`/`es-ES`).
- Corrección integral de reproducción de video en línea: clientes InnerTube (`IOS_PRODUCER`, `VISIONOS`), sonda `Range: bytes=0-` anti-403, soporte nativo `media3-exoplayer-hls`/`dash`, `SurfaceView` en pantalla completa con **Ajustar/Llenar**, swipe-up, `keepScreenOn`, recorte `shortEdges`, Shorts verticales `720p`/`1080p` y etiquetas `4K`/`QHD`.
- Blindaje de motor y datos: `executionId` por intento en cola, `DownloadForegroundService` seguro en Android 12–16, backup/rollback en **Cambiar versión**, protección transaccional de Favoritas, `ReplaceFileCorruptionHandler` en DataStore y verificación de firma *fail-closed* en `AppUpdateManager`.
- Pulido UI/UX: `Context.findActivity()`, Tema Claro en explorador/importador, Clip Studio `<30 s` y `dp`, confirmación en dos pasos al eliminar carpetas no vacías y duplicados semánticos, barra de scroll sin interferencias, vista previa en enlaces directos y *QuickShare*, y aislamiento de `MediaVaultApp` en pruebas Robolectric. Ver [notas completas](docs/releases/v1.0.0.md).

## [v0.5.4] — Estable anterior

- Nueva función **Cambiar versión** desde el menú `⋮` de canciones en Bóveda, playlists virtuales y reproductor local de audio: busca alternativas por variante (**Original / Oficial**, **Covers**, **Otros artistas**, **Slowed / Reverb**, **Acústica**, **En vivo**, **Remix**), texto libre o enlace directo de YouTube, con preescucha integrada por candidato e insignia `Actual`.
- Reemplazo atómico en cola vía directorio temporal aislado (cero pérdida si falla o se cancela), conservando intactas todas las playlists virtuales, Favoritas, orden exacto, archivos `.lrc`, metadatos opcionales y cola activa del reproductor.
- Blindaje del orden de inicialización de `VaultViewModel` con prueba dedicada de arranque en hilo principal. Ver [notas completas](docs/releases/v0.5.4.md).

## [v0.5.3] — Estable anterior

- Sincronizador en vivo de tiempo de letras (`±s`) dentro del reproductor con control deslizante, botones de ajuste fino (`±0,1 s`, `±0,5 s`), retroalimentación en tiempo real y guardado permanente de marcas `.lrc` desplazadas.
- Indicador visual de canción en reproducción en Bóveda y playlists virtuales, con cápsula táctil **Sonando #N** para saltar directo a la pista activa.
- Búsqueda rápida integrada dentro de playlists virtuales preservando índice original de reproducción y menú `⋮` completo.
- Hoja rápida unificada con selector libre de carpeta (`+ Nueva` y nombres de playlists) para enlaces individuales compartidos desde YouTube, Twitch VOD/Clip, TikTok y otras plataformas compatibles. Ver [notas completas](docs/releases/v0.5.3.md).

## [v0.5.2] — Estable anterior

- Erradicación del cruce de nombres y portadas en descargas paralelas e importaciones: captura exacta de ruta final tras `[MoveFiles]`/`[MV_PP]` y remapeo `.tmp/`, inyección previa de metadatos en Cola, propiedad exclusiva 1 a 1 en `downloaded_media_index`, claves únicas de portada, validación estricta de coincidencias (`MetadataIntegrityGuard`) y reparación automática + bajo demanda en **Ajustes → Almacenamiento**.
- Barra vertical moderna de desplazamiento rápido (`VerticalFastScrollbar`) con burbuja flotante de posición en playlists virtuales, selector de añadir canciones y listas largas de Bóveda.
- Menú `⋮` completo de configuración por canción dentro de playlists virtuales (incluido *Quitar de esta playlist*, edición de título/artista, portada, clip y detalles).
- Selector libre de carpeta con creación **+ Nueva** y sugerencias de carpetas y playlists en *Descargar desde TikTok* e Inicio, preservando la carpeta al alternar entre Audio y Video. Ver [notas completas](docs/releases/v0.5.2.md).

## [v0.5.1] — Estable anterior

- Optimización de autonomía y reproducción en segundo plano: Audio Offload en pistas locales con ecualizador plano, pausa/liberación de efectos DSP, `WakeMode` dinámico, liberación de cola pausada y `DataStore` aislado para estado de sesión.
- Compactación del APK de release con R8 y depuración de recursos, aislamiento de flujos de alta frecuencia en Compose, caché de miniaturas acotada por kilobytes reales y reglas de estabilidad del compilador.
- Clips online siempre enrutados por la Cola oficial con progreso, cancelación y reintento; vistas previas YouTube HD (H.264 y VP9) con clientes `ANDROID_VR`/`TVHTML5_SIMPLY_EMBEDDED_PLAYER`; descargas en calidad máxima priorizando codecs con decodificación por hardware y MediaCodec asíncrono en ExoPlayer.
- Validación estricta de artista y duración en letras, selector manual de versiones dentro del panel de letras, escáner opcional de letras en lote en **Ajustes → Complementos** y ecualizador con curvas sustractivas sin saturación.
- Endurecimiento de integridad y seguridad en actualizaciones (SHA-256 y certificado de firma obligatorios), respaldos, transacciones Room y esquema exportado. Ver [notas completas](docs/releases/v0.5.1.md).

## [v0.5.0] — Estable anterior

- Estadísticas personales de escucha locales (`listening_events`), sincronización no destructiva de playlists, reproducción efímera *Abrir con YtDw*, respaldo opcional en Google Drive (`appDataFolder`) y aviso global de actualizaciones. Ver [notas completas](docs/releases/v0.5.0.md).

## Versiones anteriores

- Consulta el historial completo en [docs/releases/](docs/releases/).

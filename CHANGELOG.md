# Changelog

Todas las versiones relevantes de **YtDw** mantienen sus notas detalladas en [`docs/releases/`](docs/releases/).

## [v0.5.2-rc.2] — En validación (`develop`)

- Barra vertical deslizable moderna (`VerticalFastScrollbar`) con burbuja de posición en playlists virtuales y listas largas de Bóveda.
- Menú `⋮` completo de configuración por canción dentro de playlists (editar título/artista, portada, clip, Favoritas, mover/copiar, detalles y quitar de la lista).
- Selector libre de carpeta con creación **+ Nueva** y sugerencias de carpetas/playlists en la hoja *Descargar desde TikTok* y al cambiar entre Audio y Video en Inicio.

## [v0.5.2-rc.1] — Pre-release previa (`develop`)

- Corrección integral del cruce de nombres y portadas en descargas paralelas e importaciones: captura exacta de ruta final tras `[MoveFiles]`/`[MV_PP]`, inyección previa de metadatos en Cola, exclusión de rutas ya reclamadas, propiedad 1 a 1 en `downloaded_media_index`, validación estricta de coincidencia antes de escribir metadatos/portadas HD y reparación automática + manual en **Ajustes → Almacenamiento**.

## [v0.5.1] — Estable actual (`main`)

- Optimización de autonomía y reproducción en segundo plano: Audio Offload en pistas locales con ecualizador plano, pausa/liberación de efectos DSP, `WakeMode` dinámico, liberación de cola pausada y `DataStore` aislado para estado de sesión.
- Compactación del APK de release con R8 y depuración de recursos, aislamiento de flujos de alta frecuencia en Compose, caché de miniaturas acotada por kilobytes reales y reglas de estabilidad del compilador.
- Clips online siempre enrutados por la Cola oficial con progreso, cancelación y reintento; vistas previas YouTube HD (H.264 y VP9) con clientes `ANDROID_VR`/`TVHTML5_SIMPLY_EMBEDDED_PLAYER`; descargas en calidad máxima priorizando codecs con decodificación por hardware y MediaCodec asíncrono en ExoPlayer.
- Validación estricta de artista y duración en letras, selector manual de versiones dentro del panel de letras, escáner opcional de letras en lote en **Ajustes → Complementos** y ecualizador con curvas sustractivas sin saturación.
- Endurecimiento de integridad y seguridad en actualizaciones (SHA-256 y certificado de firma obligatorios), respaldos, transacciones Room y esquema exportado. Ver [notas completas](docs/releases/v0.5.1.md).

## [v0.5.0] — Estable anterior

- Estadísticas personales de escucha locales (`listening_events`), sincronización no destructiva de playlists, reproducción efímera *Abrir con YtDw*, respaldo opcional en Google Drive (`appDataFolder`) y aviso global de actualizaciones. Ver [notas completas](docs/releases/v0.5.0.md).

## Versiones anteriores

- Consulta el historial completo en [docs/releases/](docs/releases/).

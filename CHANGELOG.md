# Changelog

Todas las versiones relevantes de **YtDw** mantienen sus notas detalladas en [`docs/releases/`](docs/releases/).

## [v0.5.1-rc.3] — En validación (`develop`)

- Enrutamiento inmediato de todos los clips online a través de la Cola oficial (tarjeta con progreso, cancelación, reintento, video HD con `yt-dlp --download-sections` y recorte rápido de audio con respaldo transparente).
- Priorización de clientes InnerTube `ANDROID_VR` y `TVHTML5_SIMPLY_EMBEDDED_PLAYER` para vistas previas de YouTube, respaldo multi-cliente en `yt-dlp --get-url` y memoria temporal de sesión para reducir demoras tras respuestas 429/bot.
- Curvas sustractivas en el ecualizador para mayor claridad entre perfiles sin saturación y recuperación automática frente a cambios de efectos del sistema.

## [v0.5.1-rc.2] — Pre-release previa (`develop`)

- Corrección de descarga de clips online (selección estricta de stream compatible, timeout acotado con respaldo inmediato a `yt-dlp` en Cola).
- Transición limpia de Audio Offload al activar el ecualizador y reequilibrio de ganancias para eliminar saturación temporal.
- Validación estricta de artista/duración en letras automáticas, selector manual de versiones dentro del panel de letras y escáner opcional de letras en lote en **Ajustes → Complementos**.

## [v0.5.1-rc.1] — Pre-release previa (`develop`)

- Optimización profunda de autonomía y reproducción en segundo plano (audio offload en pistas locales con ecualizador plano y sin crossfade, pausa automática de efectos DSP, wake mode dinámico por origen, liberación de cola en pausa al cerrar tarea y eliminación de bucles periódicos innecesarios).
- Fluidez de interfaz y menor consumo de memoria (aislamiento de flujos de alta frecuencia respecto a la raíz, caché de miniaturas acotada por kilobytes reales, reglas de estabilidad Compose y escaneo único de Bóveda).
- Endurecimiento de integridad y seguridad (verificación obligatoria SHA-256 y de certificado de firma en actualizaciones, validación estricta en respaldos, parches delta acotados, transacciones Room, cierres HTTP deterministas y sincronización segura con `appDataFolder`).
- Compactación del APK de release mediante R8 y depuración automática de recursos no utilizados.

## [v0.5.0] — Estable actual (`main`)

- Estadísticas personales de escucha locales (`listening_events`), sincronización no destructiva de playlists, reproducción efímera *Abrir con YtDw*, respaldo opcional en Google Drive (`appDataFolder`) y aviso global de actualizaciones. Ver [notas completas](docs/releases/v0.5.0.md).

## Versiones anteriores

- Consulta el historial completo en [docs/releases/](docs/releases/).

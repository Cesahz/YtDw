# Changelog

Todas las versiones relevantes de **YtDw** mantienen sus notas detalladas en [`docs/releases/`](docs/releases/).

## [v0.5.1-rc.2] — En validación (`develop`)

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

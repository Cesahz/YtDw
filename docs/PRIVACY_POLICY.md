# Política de Privacidad — YtDw

**Última actualización:** 2026-12-19  
**Aplicación:** YtDw (`com.ytdw.app`, GNU GPLv3, Made by Cesahz)

## 1. Filosofía de privacidad local

YtDw funciona íntegramente en tu dispositivo Android. No recopila telemetría, no muestra publicidad, no incluye rastreadores de terceros y no opera servidores propios para almacenar tus archivos, historial de búsqueda ni estadísticas.

## 2. Datos almacenados únicamente en tu dispositivo

- Playlists virtuales, orden manual, favoritas y carpetas vinculadas.
- Metadatos locales, índice de relación archivo-`videoId` (`downloaded_media_index`), letras cacheadas, archivos `.lrc` (incluyendo los ajustes manuales de sincronización de tiempo `±s` aplicados por el usuario) y preferencias de interfaz/descarga.
- Estadísticas personales de escucha (`listening_events`).
- Archivos temporales de descarga y reemplazo atómico de versión en `.tmp/` (incluyendo `.tmp/swap_*`), que se limpian automáticamente al finalizar o manualmente desde **Ajustes → Almacenamiento**.
- Registro técnico de diagnóstico local (sin historial de búsqueda ni datos personales), exportable y borrable manualmente desde **Ajustes → Acerca de YtDw**.

La auditoría y reparación de metadatos o portadas cruzadas lee únicamente los archivos físicos locales y la base de datos local sin enviar datos a terceros.

## 3. Consultas de red bajo demanda

YtDw realiza peticiones directas y sin servidores intermediarios únicamente cuando tú inicias una acción o verificas actualizaciones:

- **YouTube / oEmbed / yt-dlp** (`youtube.com`, `i.ytimg.com`, `suggestqueries.google.com`): búsqueda, autocompletado, metadatos, stream directo, descarga, miniaturas, preescucha y descarga directa desde la fuente elegida por el usuario al usar **Cambiar versión** o **Clip Studio**.
- **Spotify público y portadas** (`open.spotify.com`, `spotify.link`, `spoti.fi`, `itunes.apple.com`): resolución de metadatos públicos y portadas HD cuando importas o sincronizas una playlist de Spotify sin requerir cuenta ni API key.
- **Letras sincronizadas** (`lrclib.net`): consulta opcional bajo demanda cuando abres el panel de letras de una canción que aún no tiene `.lrc` local o registro en caché, o cuando ejecutas el escáner bajo demanda de letras faltantes.
- **Actualizaciones de la app y motor** (`api.github.com`, `github.com`): verificación periódica o manual de nuevas versiones de `YtDw` (con validación obligatoria SHA-256 y de certificado de firma del APK) y del binario `yt-dlp`.

## 4. Sincronización opcional con Google Drive (`appDataFolder`)

La vinculación con Google Drive es **100 % opcional** y permanece desactivada por defecto. Si decides activarla en **Ajustes → Almacenamiento → Nube privada (Google Drive)**:

- **Permiso solicitado:** exclusivamente `https://www.googleapis.com/auth/drive.appdata` (scope no sensible).
- **Qué puede ver YtDw:** únicamente su propio archivo de respaldo privado (`ytdw_cloud_sync.json`) dentro de la carpeta oculta `appDataFolder` de tu cuenta. YtDw **no puede leer, listar ni modificar** ningún otro archivo o carpeta de tu Google Drive ("Mi unidad").
- **Qué se guarda en ese archivo:** playlists virtuales, orden manual, metadatos limpios, letras cacheadas, carpetas vinculadas, preferencias y estadísticas de escucha de por vida (no se suben tus archivos `.m4a`/`.mp4`).
- **Aislamiento:** el token de acceso de Google Drive se utiliza exclusivamente contra la API de Google Drive y jamás se comparte con terceros ni con el motor de descargas.
- **Control y revocación:** puedes desconectar la sincronización en cualquier momento desde **Ajustes → Almacenamiento**, y revocar o borrar los datos ocultos de YtDw directamente desde la configuración de aplicaciones conectadas de tu cuenta de Google Drive.

## 5. Contacto

Para dudas o consultas sobre privacidad, abre un issue en el repositorio público del proyecto: https://github.com/Cesahz/YtDw.

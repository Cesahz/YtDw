# Política de Privacidad — YtDw

**Última actualización:** 2026-12-04  
**Aplicación:** YtDw (`com.ytdw.app`, GNU GPLv3, Made by Cesahz)

## 1. Filosofía de privacidad local

YtDw funciona íntegramente en tu dispositivo Android. No recopila telemetría, no muestra publicidad, no incluye rastreadores de terceros y no opera servidores propios para almacenar tus archivos, historial de búsqueda ni estadísticas.

## 2. Datos almacenados únicamente en tu dispositivo

- Playlists virtuales, orden manual, favoritas y carpetas vinculadas.
- Metadatos locales, letras cacheadas y preferencias de interfaz/descarga.
- Estadísticas personales de escucha (`listening_events`).
- Registro técnico de diagnóstico local (sin historial de búsqueda ni datos personales), exportable y borrable manualmente desde **Ajustes → Acerca de YtDw**.

## 3. Sincronización opcional con Google Drive (`appDataFolder`)

La vinculación con Google Drive es **100 % opcional** y permanece desactivada por defecto. Si decides activarla en **Ajustes → Almacenamiento → Nube privada (Google Drive)**:

- **Permiso solicitado:** exclusivamente `https://www.googleapis.com/auth/drive.appdata` (scope no sensible).
- **Qué puede ver YtDw:** únicamente su propio archivo de respaldo privado (`ytdw_cloud_sync.json`) dentro de la carpeta oculta `appDataFolder` de tu cuenta. YtDw **no puede leer, listar ni modificar** ningún otro archivo o carpeta de tu Google Drive ("Mi unidad").
- **Qué se guarda en ese archivo:** playlists virtuales, orden manual, metadatos limpios, letras cacheadas, carpetas vinculadas, preferencias y estadísticas de escucha de por vida (no se suben tus archivos `.m4a`/`.mp4`).
- **Aislamiento:** el token de acceso de Google Drive se utiliza exclusivamente contra la API de Google Drive y jamás se comparte con terceros ni con el motor de descargas.
- **Control y revocación:** puedes desconectar la sincronización en cualquier momento desde **Ajustes → Almacenamiento**, y revocar o borrar los datos ocultos de YtDw directamente desde la configuración de aplicaciones conectadas de tu cuenta de Google Drive.

## 4. Contacto

Para dudas o consultas sobre privacidad, abre un issue en el repositorio público del proyecto: https://github.com/Cesahz/YtDw.

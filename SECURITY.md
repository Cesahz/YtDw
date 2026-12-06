# Política de Seguridad — YtDw

## Reporte de vulnerabilidades

Si detectas una vulnerabilidad de seguridad, fallo de integridad en actualizaciones, fuga de permisos o comportamiento inesperado en **YtDw**:

1. **No publiques detalles reproducibles en issues públicos** si el problema permite interceptar actualizaciones o acceder a archivos del dispositivo.
2. Utiliza la pestaña **Security → Advisories → Report a vulnerability** del repositorio en GitHub (`Cesahz/YtDw`), o contacta al mantenedor indicando pasos de reproducción, versión afectada y entorno.

## Controles de integridad vigentes

- **Actualizaciones firmadas y verificadas:** las descargas de APK y parches `.ydelta` exigen esquema `https://`, ruta canónica confinada al directorio de caché, validación SHA-256 contra `SHA256SUMS.txt` y coincidencia del certificado de firma respecto a la aplicación instalada.
- **Respaldo portátil y nube privada:** la importación `.ytdw-backup` valida gramática JSON estricta y tamaño acotado antes de aplicar transacciones Room atómicas; la sincronización opcional en Google Drive usa exclusivamente `drive.appdata` y aborta ante lecturas corruptas para no sobrescribir datos remotos.
- **Sin secretos en repositorio:** las llaves de firma (`.jks`/`.keystore`), credenciales y artefactos generados están excluidos del control de versiones.

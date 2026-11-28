# YtDw

Aplicación nativa Android de gestión y descarga local de audio y video con estética **OLED Negro Puro + Rojo Carmesí (Material 3 / Jetpack Compose)**, motor integrado `yt-dlp` + `FFmpeg` para `arm64-v8a` y sistema de **auto-actualización in-app desde GitHub Releases**.

## Características principales

- **Interfaz OLED Material 3**: diseño limpio de alto contraste (`#000000` + `#FF3B4E`), navegación adaptable (`NavigationBar` en móvil / `NavigationRail` en pantallas amplias), hojas modales para opciones rápidas y ajustes organizados en sub-ventanas dedicadas.
- **Descarga de audio y video**: soporte para enlaces individuales, lotes y listas de reproducción (incluyendo captura directa desde el menú *Compartir* de Android).
- **Organización en bóveda local**: estructura ordenada por carpetas en `Download/media/` con generación automática de listas `.m3u8`, búsqueda instantánea y reparación de archivos incompletos.
- **Ejecución confiable en segundo plano**: `ForegroundService` con cola concurrente configurable y post-procesamiento serializado.
- **Auto-actualización directa (OTA)**: verifica nuevas versiones publicadas en GitHub Releases, descarga el APK firmado con barra de progreso, valida integridad `SHA-256` contra `SHA256SUMS.txt` e invoca el instalador nativo sin desinstalar la aplicación ni perder datos.
- **Actualización atómica del motor `yt-dlp`**: actualización integrada (Estable / Nightly) con fallback atómico y rollback.

## Arquitectura modular

```text
YtDw/
├── core/   # Biblioteca pura Kotlin/JVM (sin dependencias Android, 100% testeable)
│   ├── engine/   # CommandBuilder, ProgressParser
│   ├── model/    # DownloadConfig, AudioFormat, VideoQuality
│   ├── queue/    # DownloadQueueEngine
│   ├── repair/   # SplitMediaRepairer
│   ├── storage/  # VaultPathPolicy, PlaylistM3u8Builder
│   ├── update/   # AtomicEngineUpdater, SemanticVersion, GitHubReleaseParser
│   └── url/      # UrlExtractor
└── app/    # Aplicación Android (Jetpack Compose, Room, DataStore, yt-dlp/FFmpeg, OTA)
    ├── data/     # ConfigRepository, VaultDatabase, VaultLibraryRepository
    ├── engine/   # AndroidEngineBridge
    ├── service/  # DownloadForegroundService
    ├── update/   # AppUpdateManager (GitHub Releases + FileProvider)
    └── ui/       # MainActivity, VaultViewModel, Screens, Components, OLED Theme
```

## Compilación y pruebas

```bat
gradlew.bat :core:test
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:assembleDebug
gradlew.bat :app:assembleRelease
```

## Publicación de Releases firmados (GitHub Actions)

El flujo [`.github/workflows/release.yml`](.github/workflows/release.yml) ejecuta pruebas unitarias y de interfaz Compose, compila el APK `arm64-v8a` firmado, genera `SHA256SUMS.txt` y publica el GitHub Release automáticamente al subir cualquier tag `v*` (ej. `v1.0.0`, `v1.0.1`, `v1.1.0-beta.1`).

### Configuración inicial del repositorio remoto

1. Crea el repositorio en GitHub (por defecto la app apunta a `Cesahz/YtDw`, modificable desde **Ajustes → Actualizaciones → Repositorio**).
2. En **Settings → Secrets and variables → Actions**, añade estos 4 secrets (generados fuera del repositorio en `keys/`):
   - `KEYSTORE_BASE64`: contenido de `keystore_base64.txt`
   - `KEYSTORE_PASSWORD`: contraseña del keystore
   - `KEY_ALIAS`: alias de la clave (`ytdw-release`)
   - `KEY_PASSWORD`: contraseña de la clave
3. Conecta el remoto y sube la rama `main` junto con los tags:

```bash
git remote add origin https://github.com/Cesahz/YtDw.git
git push -u origin main
git push origin --tags
```

A partir de ese momento, cada vez que subas un nuevo tag (`git tag -a v1.0.1 -m "Release v1.0.1" && git push origin v1.0.1`), GitHub Actions generará el Release firmado y todos los teléfonos con **YtDw** instalado recibirán el aviso de actualización dentro de la propia aplicación para instalarla en un toque.

## Contribuciones y licencia

- Consulta [CONTRIBUTING.md](CONTRIBUTING.md) para guías de desarrollo, pruebas y formato de commits.
- Distribuido bajo licencia MIT. Copyright (c) 2026 **Cesahz**. Consulta [LICENSE](LICENSE).

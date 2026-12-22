# Guía de contribución — YtDw

Este documento define la arquitectura, el flujo de ramas, los contratos de rendimiento y los criterios de verificación requeridos para proponer mejoras, correcciones o nuevas funcionalidades en **YtDw** (mantenido por **Cesahz** bajo licencia **GNU GPLv3**).

---

## Requisitos del entorno

- **JDK 17** (Eclipse Temurin recomendado).
- **Android SDK** con `platform-tools`, `platforms;android-36` y `build-tools;35.0.0` (o superior).
- **Python 3.10+** (necesario si se modifican los parches delta en `scripts/` o el actualizador OTA para ejecutar la suite de pruebas en Python).
- Todas las pruebas unitarias (`:core`) y de interfaz Jetpack Compose + Robolectric (`:app`) se ejecutan desde línea de comandos mediante Gradle, sin requerir emulador ni Android Studio.

---

## Estructura del repositorio

```text
YtDw/
├── core/                       # Lógica pura Kotlin/JVM (URLs, yt-dlp/FFmpeg, cola, ClipRange, DeltaApkPatcher)
├── app/                        # Aplicación Android (Compose M3, Media3, Room, DataStore, flavors full/foss)
├── fastlane/                   # Metadatos bilingües de tienda (en-US / es-ES) para distribución FOSS
├── scripts/                    # Utilidades de build y generación de parches delta (.ydelta)
├── docs/releases/              # Notas de versión sincronizadas automáticamente dentro de la app
└── .github/workflows/          # Integración continua (ci.yml) y publicación firmada + delta (release.yml)
```

---

## Política de ramas y ciclo de publicación

La rama `main` contiene exclusivamente código estable y validado en dispositivo real. No se realizan commits ni desarrollo directo sobre `main`.

1. **Ramas de trabajo**: todo cambio debe partir de `develop` utilizando una rama descriptiva (`feat/*`, `fix/*`, `perf/*`, `refactor/*` o `docs/*`):
   ```bash
   git checkout develop
   git checkout -b fix/nombre-descriptivo
   ```
2. **Separación arquitectónica**:
   - **`:core`**: lógica de negocio pura en Kotlin/JVM (`com.mediavault.core.*`) sin dependencias de Android. Todo cambio debe incluir pruebas unitarias determinísticas en `core/src/test/`.
   - **`:app`**: capa Android (`com.mediavault.app.*`, publicada con `applicationId = "com.ytdw.app"`), con Jetpack Compose Material 3, Media3, Room, DataStore y servicios en segundo plano. Toda pantalla nueva, hoja modal o flujo crítico debe cubrirse en `app/src/test/kotlin/com/mediavault/app/ui/YtDwUiTest.kt` y pruebas unitarias específicas.
3. **Verificación previa obligatoria**: antes de abrir un Pull Request hacia `develop` o etiquetar una versión preliminar, se deben aprobar con cero errores y cero advertencias de compilación Kotlin (`allWarningsAsErrors = true` en `:core` y `:app`), incluyendo las pruebas de gobernanza (`RepoGovernanceTest` en `core/src/test/kotlin/com/mediavault/core/governance/RepoGovernanceTest.kt`):
   ```bash
   ./gradlew :core:test :app:testDebugUnitTest :app:lintDebug --no-daemon
   ```
   (En Windows, usar `gradlew.bat` en lugar de `./gradlew`).
   Si se modificaron `scripts/` o el flujo de actualizaciones OTA, ejecutar también las pruebas de Python:
   ```bash
   python3 -m unittest discover -s scripts -p "test_*.py" -v
   ```
4. **Integración continua**: cada envío a `develop` y cada Pull Request ejecuta automáticamente [`.github/workflows/ci.yml`](.github/workflows/ci.yml).
5. **Validación mediante Release Candidate (`vX.Y.Z-rc.N`)**: antes de promover una versión a `main`, se publica un tag preliminar desde `develop` (`vX.Y.Z-rc.1`, `vX.Y.Z-rc.2`, ...). El `versionCode` se deriva automáticamente de `versionName` en `app/build.gradle.kts` (base `100000`, con RCs monotónicos antes de la versión estable). GitHub Actions construye el APK firmado con R8 y el parche delta `.ydelta` desde la versión previa para probarlo en dispositivo real con el canal preliminar habilitado.
6. **Promoción estable (`vX.Y.Z`)**: una vez validado en hardware real, se actualizan las notas en `docs/releases/vX.Y.Z.md`, `CHANGELOG.md`, [README.md](README.md), [README.es.md](README.es.md) (espejo en español) y `CONTRIBUTING.md` (si aplica); al eliminar el sufijo `-rc.N`, `versionCode` avanza automáticamente por encima del último RC; luego se fusiona `develop` en `main` mediante `git merge --ff-only develop` y se publica el tag anotado `vX.Y.Z`.

---

## Contratos técnicos y de rendimiento

Para preservar la fluidez y la autonomía del dispositivo, toda contribución debe respetar estos principios:

- **Consumo de batería y CPU**:
  - Nunca ejecutar dos fondos animados de forma simultánea: si una pantalla modal o el reproductor expandido cubren la raíz, el fondo inferior debe quedar pausado.
  - Las animaciones ambientales decorativas deben ejecutarse en fase de dibujo (`Canvas` sin recomposiciones Compose), alineadas a `<= 30 FPS` según la tasa real del panel, y detenerse por completo en segundo plano, con pantalla apagada, con *Reducir animaciones* o con el modo **Ahorro de batería** del sistema.
  - No realizar sondeos periódicos de reproducción (`positionMs`) mientras la actividad esté en `onStop`. Aislar flujos de alta frecuencia para no recomponer la raíz (`YtDwRoot`).
  - Liberar efectos nativos de audio (`Equalizer` / `BassBoost`) cuando el perfil activo sea `Normal`.
- **Evolución de almacenamiento y caché**:
  - Toda evolución de esquema en Room debe usar migraciones estrictamente aditivas (`ALTER TABLE ... ADD COLUMN ... DEFAULT ...` o tablas nuevas). Está prohibido usar `fallbackToDestructiveMigration()` en producción.
  - Respetar la raíz unificada `Download/YtDw/` y mantener compatibilidad con archivos existentes.
- **Pruebas UI en Robolectric**:
  - Evitar apilar `AlertDialog` encima de `ModalBottomSheet` (usar secciones desplegables en línea dentro de la hoja modal) para prevenir bloqueos de sincronización en Compose/Espresso y ofrecer una experiencia más fluida.

---

## Estándar de estilo y redacción

- **Commits**: utilizar [Conventional Commits](https://www.conventionalcommits.org/) en minúsculas y sin emojis (`feat(scope): ...`, `fix(scope): ...`, `perf(scope): ...`, `refactor(scope): ...`, `test(scope): ...`, `docs(scope): ...`, `ci(scope): ...`, `chore(scope): ...`).
- **Documentación y notas de versión**: redacción impersonal, precisa y profesional, sin emojis ni promesas sobre funciones aún no publicadas.
- **Interfaz y localización**: soporte bilingüe (`English` por defecto en `app/src/main/res/values/` y `Español` en `app/src/main/res/values-es/`), estética de alto contraste Negro puro (`#000000`, favorable en pantallas OLED) con acento personalizable (Carmesí `#FF3B4E` por defecto). Toda cadena nueva o editada debe mantener paridad exacta de claves y marcadores posicionales (`%1$s`, `%2$d`, etc.) entre ambos idiomas; `RepoGovernanceTest` valida automáticamente esta regla.
- **Variantes (`full` y `foss`)**: el módulo `:app` define los product flavors `full` (incluye sincronización opcional con Google Drive `appDataFolder`) y `foss` (sin Google Play Services). Cualquier integración dependiente de GMS debe permanecer aislada en `app/src/full/` con su implementación neutra correspondiente en `app/src/foss/`.

---

## Seguridad, integridad de lanzamientos y licencia

- Está estrictamente prohibido incluir archivos `.jks`, `.keystore`, binarios `.apk`/`.aab`, contraseñas, tokens o rutas locales de equipos en el control de versiones.
- Todos los lanzamientos oficiales y preliminares firmados (`v*`) se construyen y firman con el certificado de producción mediante [`.github/workflows/release.yml`](.github/workflows/release.yml), garantizando compatibilidad de actualizaciones directas y generación automática de parches delta `.ydelta`.
- Al contribuir a **YtDw**, aceptas respetar el [Código de Conducta](CODE_OF_CONDUCT.md) y que tus aportes se distribuyan bajo la licencia **GNU General Public License v3.0 (GPLv3)** descrita en [LICENSE](LICENSE).
- Para reportar vulnerabilidades o fallos de integridad de forma privada, consulta [SECURITY.md](SECURITY.md).

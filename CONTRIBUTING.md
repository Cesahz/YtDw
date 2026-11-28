# Guía de contribución — YtDw

Este documento establece los lineamientos técnicos, el flujo de ramas y los criterios de verificación requeridos para proponer mejoras, correcciones o nuevas funcionalidades en **YtDw** (mantenido por **Cesahz**).

---

## Requisitos del entorno

- **JDK 17** (Eclipse Temurin recomendado).
- **Android SDK** con `platform-tools`, `platforms;android-36` y `build-tools;36.0.0`.
- La compilación y la ejecución completa de pruebas unitarias y de interfaz se realizan desde línea de comandos mediante Gradle, sin requerir emulador ni Android Studio.

---

## Política de ramas y ciclo de publicación

La rama `main` contiene exclusivamente código estable y validado en dispositivo real. No se aceptan commits ni desarrollo directo sobre `main`.

1. **Ramas de trabajo**: todo cambio debe partir de `develop` utilizando una rama descriptiva (`feat/*`, `fix/*`, `refactor/*` o `docs/*`):
   ```bash
   git checkout develop
   git checkout -b fix/nombre-descriptivo
   ```
2. **Separación arquitectónica**:
   - `:core`: lógica de negocio pura en Kotlin/JVM sin dependencias de Android. Cualquier modificación debe incluir cobertura unitaria en `core/src/test/`.
   - `:app`: capa Android (Jetpack Compose Material 3, Media3, Room, DataStore y servicios en segundo plano). Toda pantalla nueva, hoja modal o flujo crítico debe cubrirse en `app/src/test/kotlin/com/mediavault/app/ui/YtDwUiTest.kt`.
3. **Verificación previa obligatoria**: antes de abrir un Pull Request hacia `develop` o preparar una compilación preliminar, se deben ejecutar y aprobar sin errores ni advertencias de compilación:
   ```bat
   gradlew.bat :core:test
   gradlew.bat :app:testDebugUnitTest
   gradlew.bat :app:assembleDebug
   ```
4. **Integración continua**: los envíos a `develop` y los Pull Requests ejecutan automáticamente el workflow [`.github/workflows/ci.yml`](.github/workflows/ci.yml).
5. **Validación mediante Release Candidate (`vX.Y.Z-rc.N`)**: antes de promover una versión a `main`, el mantenedor publica un tag preliminar desde `develop` (`vX.Y.Z-rc.1`). GitHub Actions genera un pre-release firmado destinado únicamente a dispositivos con el canal preliminar habilitado.
6. **Promoción estable (`vX.Y.Z`)**: una vez verificado el Release Candidate en dispositivo real, se documentan las notas de versión en `docs/releases/vX.Y.Z.md`, se actualiza `README.md`, se fusiona `develop` en `main` y se publica el tag estable `vX.Y.Z`.

---

## Estándar de estilo y redacción

- **Commits**: utilizar [Conventional Commits](https://www.conventionalcommits.org/) en minúsculas y sin emojis (`feat(scope): ...`, `fix(scope): ...`, `refactor(scope): ...`, `test(scope): ...`, `docs(scope): ...`, `ci(scope): ...`, `chore(scope): ...`).
- **Documentación y notas de versión**: redacción impersonal, precisa y profesional, sin emojis ni compromisos sobre versiones no publicadas.
- **Interfaz**: español universal con ortografía completa y estética Negro OLED (`#000000`) con acento carmesí (`#FF3B4E`), respetando el ajuste *Reducir animaciones*.

---

## Seguridad e integridad de lanzamientos

- Está estrictamente prohibido incluir archivos `.jks`, `.keystore`, binarios `.apk`/`.aab`, contraseñas, tokens o rutas locales de equipos en el control de versiones.
- Todos los lanzamientos oficiales y preliminares firmados (`v*`) se construyen y firman exclusivamente a través de GitHub Actions con el certificado de producción, preservando la compatibilidad de actualizaciones directas dentro de la aplicación.

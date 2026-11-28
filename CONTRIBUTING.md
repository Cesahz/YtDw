# Guía de contribución — YtDw

Esta guía describe el flujo de trabajo, los requisitos técnicos y las reglas de publicación para contribuir a **YtDw** (mantenido por **Cesahz**).

## Requisitos del entorno

- **JDK 17** (Eclipse Temurin recomendado).
- **Android SDK** con `platform-tools`, `platforms;android-36` y `build-tools;36.0.0`.
- No se requiere Android Studio ni emulador; toda la compilación y las pruebas de interfaz se ejecutan desde consola mediante Gradle.

## Flujo de trabajo y ramas

**Nunca se trabaja directamente sobre `main`.** La rama `main` representa únicamente código estable y verificado en dispositivo real.

1. Desarrollar siempre sobre `develop` o en una rama descriptiva creada desde `develop`:
   ```bash
   git checkout develop
   git checkout -b fix/nombre-del-cambio
   ```
2. Respetar la separación de módulos:
   - `:core`: lógica de negocio pura en Kotlin/JVM sin dependencias de Android. Todo cambio en `:core` debe incluir pruebas unitarias en `core/src/test/`.
   - `:app`: capa Android, interfaz Jetpack Compose Material 3 (Negro OLED `#000000` + Rojo Carmesí `#FF3B4E`), reproductor Media3, Room, DataStore y servicios.
3. Antes de abrir un Pull Request o publicar una versión preliminar, verificar en verde sin advertencias:
   ```bat
   gradlew.bat :core:test
   gradlew.bat :app:testDebugUnitTest
   gradlew.bat :app:assembleDebug
   ```
4. Al subir cambios a `develop` o abrir un Pull Request, el workflow [`.github/workflows/ci.yml`](.github/workflows/ci.yml) ejecuta todas las pruebas unitarias y de interfaz Compose.
5. **Canal Release Candidate (`vX.Y.Z-rc.N`)**: antes de fusionar a `main`, los cambios se publican como pre-release etiquetado desde `develop` (`vX.Y.Z-rc.1`) para validación OTA en dispositivos con *Incluir versiones preliminares* activado.
6. **Promoción a estable (`vX.Y.Z`)**: únicamente tras validar el Release Candidate se documentan las notas en `docs/releases/vX.Y.Z.md`, se fusiona `develop` en `main` y se publica el tag estable `vX.Y.Z`.

## Convención de commits

Usar [Conventional Commits](https://www.conventionalcommits.org/) en minúsculas y sin emojis:

- `feat(scope): descripción breve`
- `fix(scope): descripción breve`
- `refactor(scope): descripción breve`
- `test(scope): descripción breve`
- `docs(scope): descripción breve`
- `ci(scope): descripción breve`
- `chore(scope): descripción breve`

## Reglas de seguridad y releases

- Nunca incluir claves `.jks`, `.keystore`, contraseñas ni binarios `.apk` en los commits.
- Los lanzamientos oficiales y preliminares firmados (`v*`) se generan mediante GitHub Actions a partir de tags aprobados por el mantenedor, garantizando compatibilidad con la actualización directa in-app.

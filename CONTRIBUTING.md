# Guía de contribución — YtDw

Gracias por tu interés en contribuir a **YtDw** (mantenido por **Cesahz**). Esta guía describe el flujo de trabajo recomendado para proponer mejoras, correcciones de errores o ajustes de interfaz.

## Requisitos del entorno

- **JDK 17** (Eclipse Temurin recomendado).
- **Android SDK** con `platform-tools`, `platforms;android-36` y `build-tools;36.0.0`.
- No se requiere Android Studio ni emulador; toda la compilación y las pruebas de interfaz se ejecutan desde consola mediante Gradle.

## Flujo de trabajo y ramas

**Nunca se trabaja directamente sobre `main`.** La rama `main` representa únicamente código estable y verificado listo para publicación.

1. Trabaja siempre sobre `develop` o crea una rama descriptiva a partir de `develop`:
   ```bash
   git checkout develop
   git checkout -b fix/nombre-del-cambio
   ```
2. Realiza tus cambios respetando la separación de módulos:
   - `:core`: lógica de negocio pura en Kotlin/JVM (sin dependencias de Android). Todo cambio en `:core` debe incluir pruebas unitarias en `core/src/test/`.
   - `:app`: capa Android, UI Jetpack Compose (estética Negro OLED `#000000` + Rojo Carmesí `#FF3B4E`), persistencia y servicios.
3. Antes de abrir un Pull Request hacia `develop` o `main`, verifica que todas las pruebas y compilaciones pasen sin errores ni advertencias:
   ```bat
   gradlew.bat :core:test
   gradlew.bat :app:testDebugUnitTest
   gradlew.bat :app:assembleDebug
   ```
4. Al subir a `develop` o abrir un Pull Request, el workflow automático [`.github/workflows/ci.yml`](.github/workflows/ci.yml) ejecuta todas las pruebas unitarias y de interfaz Compose.
5. Una vez integrado en `main` y verificado, el mantenedor publica el tag semántico (`vX.Y.Z`); GitHub Actions compila y firma el APK y los usuarios reciben la notificación de actualización directamente dentro de **YtDw**.

## Convención de commits

Usa [Conventional Commits](https://www.conventionalcommits.org/) en minúsculas:

- `feat(scope): descripción breve`
- `fix(scope): descripción breve`
- `refactor(scope): descripción breve`
- `test(scope): descripción breve`
- `docs(scope): descripción breve`
- `chore(scope): descripción breve`

## Reglas de seguridad y releases

- Nunca incluyas claves `.jks`, `.keystore`, contraseñas ni binarios `.apk` en los commits.
- Los lanzamientos oficiales firmados (`v*`) se generan exclusivamente mediante GitHub Actions a partir de tags aprobados por el mantenedor, garantizando compatibilidad con la actualización directa in-app.

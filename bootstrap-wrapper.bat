@echo off
setlocal
set "WRAPPER_DIR=%~dp0gradle\wrapper"
set "WRAPPER_JAR=%WRAPPER_DIR%\gradle-wrapper.jar"
set "GRADLEW_BAT=%~dp0gradlew.bat"

if not exist "%WRAPPER_DIR%" mkdir "%WRAPPER_DIR%"

if not exist "%WRAPPER_JAR%" (
    echo Descargando gradle-wrapper.jar oficial v8.11.1...
    powershell -NoProfile -Command "Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/gradle/gradle/v8.11.1/gradle/wrapper/gradle-wrapper.jar' -OutFile '%WRAPPER_JAR%'"
)

if not exist "%GRADLEW_BAT%" (
    echo Descargando gradlew.bat oficial v8.11.1...
    powershell -NoProfile -Command "Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/gradle/gradle/v8.11.1/gradlew.bat' -OutFile '%GRADLEW_BAT%'"
)

echo Listo. Ejecuta ahora: gradlew.bat :core:test
endlocal

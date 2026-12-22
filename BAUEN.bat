@echo off
cd /d "%~dp0"
call gradlew.bat build
if errorlevel 1 (
  echo.
  echo FEHLER. Bitte den Text oben kopieren und an Claude schicken.
) else (
  echo.
  echo FERTIG. Die Mod liegt in build\libs\blockbeat-1.0.0.jar
)
pause

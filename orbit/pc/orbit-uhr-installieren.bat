@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Orbit auf die Pixel Watch

if not exist orbit-uhr.apk (
  echo orbit-uhr.apk fehlt. Bitte in denselben Ordner wie dieses Skript legen.
  pause
  exit /b
)

if not exist platform-tools\adb.exe (
  echo ADB wird von Google geladen ...
  powershell -NoProfile -Command "Invoke-WebRequest https://dl.google.com/android/repository/platform-tools-latest-windows.zip -OutFile pt.zip; Expand-Archive pt.zip -DestinationPath . -Force; Remove-Item pt.zip"
)
set ADB=platform-tools\adb.exe
if not exist %ADB% (
  echo ADB konnte nicht geladen werden. Internet pruefen.
  pause
  exit /b
)

echo.
echo === Schritt 1: Koppeln ===
echo Auf der Uhr: Entwickleroptionen - Kabelloses Debugging - Neues Geraet koppeln
echo.
set /p PAIR=IP-Adresse:Port vom Kopplungsbildschirm, z.B. 192.168.1.57:37251 :
set /p CODE=Kopplungscode, 6 Ziffern :
%ADB% pair %PAIR% %CODE%

echo.
echo === Schritt 2: Verbinden ===
echo Auf der Uhr zurueck zu "Kabelloses Debugging". Oben steht IP-Adresse:Port (anderer Port).
echo.
set /p CONN=IP-Adresse:Port, z.B. 192.168.1.57:39875 :
%ADB% connect %CONN%
echo Falls die Uhr "Debugging zulassen?" fragt: Immer zulassen.
timeout /t 5 >nul

echo.
echo === Schritt 3: Installieren ===
%ADB% -s %CONN% install -r orbit-uhr.apk
if errorlevel 1 (
  echo Alte Version wird entfernt und neu installiert ...
  %ADB% -s %CONN% uninstall app.orbit
  %ADB% -s %CONN% install orbit-uhr.apk
)

echo.
echo Fertig, wenn oben "Success" steht. Orbit ist dann in der App-Liste der Uhr.
pause

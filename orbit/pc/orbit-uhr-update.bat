@echo off
chcp 65001 >nul
cd /d "%~dp0"
title Orbit-Update auf die Pixel Watch
set ADB=platform-tools\adb.exe

if not exist %ADB% (
  echo ADB wird von Google geladen ...
  powershell -NoProfile -Command "Invoke-WebRequest https://dl.google.com/android/repository/platform-tools-latest-windows.zip -OutFile pt.zip; Expand-Archive pt.zip -DestinationPath . -Force; Remove-Item pt.zip"
)

echo.
echo Auf der Uhr muss "Kabelloses Debugging" an sein.
echo Suche die Uhr im WLAN ...
%ADB% start-server >nul 2>&1
timeout /t 6 >nul

set DEV=
for /f "skip=1 tokens=1,2" %%a in ('%ADB% devices') do if "%%b"=="device" if not defined DEV set DEV=%%a

if not defined DEV (
  echo Uhr nicht automatisch gefunden.
  echo Auf der Uhr unter "Kabelloses Debugging" steht oben IP-Adresse:Port.
  set /p CONN=IP-Adresse:Port eingeben:
  call %ADB% connect %%CONN%%
  timeout /t 3 >nul
  for /f "skip=1 tokens=1,2" %%a in ('%ADB% devices') do if "%%b"=="device" if not defined DEV set DEV=%%a
)
if not defined DEV (
  echo Keine Verbindung. Ist die Uhr im selben WLAN und Kabelloses Debugging an?
  pause
  exit /b
)

echo Uhr gefunden: %DEV%

rem Passende Uhr-App fuer den Prozessor der Uhr direkt laden.
set BASE=https://github.com/SkrinVal/os-claude/releases/download/orbit-latest/
set ABI=
for /f "delims=" %%a in ('%ADB% -s %DEV% shell getprop ro.product.cpu.abi') do if not defined ABI set "ABI=%%a"
echo Prozessor der Uhr: %ABI%
set FILE=orbit-uhr.apk
if "%ABI%"=="arm64-v8a" set FILE=orbit-uhr-arm64-v8a.apk
if "%ABI%"=="armeabi-v7a" set FILE=orbit-uhr-armeabi-v7a.apk
set APK=
echo Lade %FILE% ...
curl -L --fail -o orbit-uhr-neu.apk %BASE%%FILE% && set "APK=orbit-uhr-neu.apk" || del orbit-uhr-neu.apk 2>nul

rem Ohne Internet: neueste orbit-uhr*.apk aus Downloads oder diesem Ordner nehmen.
if not defined APK for /f "delims=" %%f in ('dir /b /o-d "%USERPROFILE%\Downloads\orbit-uhr*.apk" 2^>nul') do if not defined APK set "APK=%USERPROFILE%\Downloads\%%f"
if not defined APK for /f "delims=" %%f in ('dir /b /o-d "orbit-uhr*.apk" 2^>nul') do if not defined APK set "APK=%%f"
if not defined APK (
  echo Keine Uhr-App gefunden.
  pause
  exit /b
)
echo Datei: %APK%
echo Installiere ...
%ADB% -s %DEV% install -r "%APK%"
if errorlevel 1 (
  echo.
  echo Update ging nicht direkt, meist wegen eines neuen Signaturschluessels.
  echo Alte Version wird entfernt und neu installiert. Zaehler wie Trinken beginnen dann neu.
  %ADB% -s %DEV% uninstall app.orbit
  %ADB% -s %DEV% install "%APK%"
)
rem Erlaubnis, dass Orbit spaeter selbst Updates installieren darf (Wear OS zeigt dafuer keine Einstellung).
%ADB% -s %DEV% shell appops set app.orbit REQUEST_INSTALL_PACKAGES allow
echo Orbit darf jetzt Updates selbst installieren.
echo.
echo Fertig, wenn oben "Success" steht.
pause

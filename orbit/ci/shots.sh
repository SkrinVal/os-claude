#!/usr/bin/env bash
# Öffnet jeden Bildschirm im Emulator und speichert Screenshot und Absturzprotokoll.
# Aufruf: bash orbit/ci/shots.sh uhr|handy
set -u
kind="$1"
out="shots/$kind"
mkdir -p "$out"
adb wait-for-device
adb shell settings put global window_animation_scale 0 || true
if [ "$kind" = uhr ]; then
  adb install -r apks/orbit-uhr.apk
  pkg=app.orbit/app.orbit.wear.MainActivity
  routes="home apps voice camera control battery findphone mirror pc pcmore plan calc formulas units molar pse talk teams mathq capitals lconj ldecl lpron lgram lstamm lvok stopwatch timer focus breathe water habits counter decide split world light compass level noise metro hiit"
else
  adb install -r apks/orbit-handy.apk
  pkg=app.orbit/app.orbit.mobile.MainActivity
  routes="start school setup pc untis feed"
fi
adb logcat -c
for r in $routes; do
  if [ "$kind" = uhr ]; then
    adb shell am start -S -W -n "$pkg" --es route "$r" >/dev/null
  else
    if [ "$r" = start ]; then adb shell am start -S -W -n "$pkg" >/dev/null; else adb shell am start -S -W -n "$pkg" --es sheet "$r" >/dev/null; fi
  fi
  sleep 3
  adb exec-out screencap -p > "$out/$r.png"
  if adb shell pidof app.orbit >/dev/null; then echo "OK $r"; else echo "ABSTURZ $r"; fi
done
# Scroll-Test: Startseite bzw. App-Liste einmal hochwischen
if [ "$kind" = uhr ]; then
  adb shell am start -S -W -n "$pkg" --es route apps >/dev/null; sleep 2
  adb shell input swipe 225 380 225 120 400; sleep 1
  adb exec-out screencap -p > "$out/apps-gescrollt.png"
  adb shell am start -S -W -n "$pkg" --es route apps --es view list >/dev/null; sleep 2
  adb exec-out screencap -p > "$out/apps-liste.png"
else
  adb shell am start -S -W -n "$pkg" >/dev/null; sleep 2
  adb shell input swipe 540 1800 540 500 400; sleep 1
  adb exec-out screencap -p > "$out/start-gescrollt.png"
fi
adb logcat -d -b crash > "$out/abstuerze.txt" || true
adb logcat -d | grep -E "AndroidRuntime|app\.orbit|FATAL" | tail -400 > "$out/log.txt" || true
exit 0

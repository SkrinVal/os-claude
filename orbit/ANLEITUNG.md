# Orbit installieren (Version 0.2)

## 1. Dateien holen
GitHub → Repository → Actions → „Orbit Uhr- und Handy-App“ → neuester grüner Lauf → unten „orbit-apks“ herunterladen und entpacken.
Darin: `orbit-uhr.apk` (Pixel Watch) und `orbit-handy.apk` (Galaxy).
Beide Dateien immer aus demselben Lauf nehmen, sonst finden sich Uhr und Handy nicht.

## 2. Handy-App
1. `orbit-handy.apk` auf dem Galaxy öffnen und installieren. Eine ältere Version vorher deinstallieren, falls die Installation abbricht.
2. Orbit öffnen → Kachel „Einrichtung“ → jede Zeile auf „Erlauben“:
   - Benachrichtigungen
   - Kamera
   - Zugriff auf „Nicht stören“ (Schulmodus, Lautlos)
   - Über anderen Apps einblenden (Kamera startet von der Uhr aus)
   - Akku nicht einschränken (Samsung, damit der Schulmodus pünktlich startet)

## 3. Uhr-App
1. Uhr: Einstellungen → System → Info → 7× auf „Build-Nummer“ tippen.
2. Uhr: Einstellungen → Entwickleroptionen → „ADB-Debugging“ und „Kabelloses Debugging“ an. Uhr und Handy im selben WLAN.
3. Handy: aus dem Play Store „Wear Installer 2“ oder „Bugjaeger“ laden.
4. Dort mit dem Kopplungscode der Uhr verbinden und `orbit-uhr.apk` installieren.

Danach steht Orbit in der App-Liste der Uhr (Krone drücken).

## Was geht
| Uhr | Funktion |
|---|---|
| Kamera | Live-Bild vom Galaxy, Krone = Zoom, gezoomt mit dem Finger verschieben, doppelt tippen = 2,5× oder zurück, Selbstauslöser 3 s / 10 s, Blitz, Front/Rück. Fotos landen in Galerie › Orbit, im gewählten Ausschnitt. |
| Galaxy steuern | Taschenlampe, Nicht stören, Schulmodus, Klingelton (laut, Vibration, aus), Musik Start/Pause/Weiter/Zurück, Lautstärke |
| Handy-Akku, Handy finden | wie bisher; im Schulmodus klingelt das Handy nicht |
| Rechner | + − × ÷, Klammern, Potenz, Wurzel, sin/cos/tan und Umkehrung, ln, log, π, e, Fakultät, Prozent, Grad/Bogenmaß |
| Formeln | Mathematik, Physik, Chemie |

Schulmodus auf dem Handy: Kachel antippen → Zeiten pro Wochentag. Er startet 2 Minuten vor Beginn und stellt danach alles zurück.
Während er läuft, sind auch Wecker stumm.

Noch nicht in der echten App, nur im Mockup: PC-Steuerung, WebUntis-Stundenplan, Latein, Handy-Bildschirm auf der Uhr.

## Automatische Updates (ab 0.5)
Voraussetzung, einmalig: GitHub-Geheimnis `ORBIT_KEYSTORE` (Settings → Secrets and variables → Actions) mit dem Inhalt von `ORBIT_KEYSTORE.txt`.
Dann legt jeder Build die Apps unter Releases → „orbit-latest“ ab.

- Die Handy-App sieht alle 6 Stunden und beim Öffnen nach. Gibt es eine neue Version: Mitteilung „Orbit-Update bereit“ oder grüne Kachel oben.
- Ein Tipp: Die Uhr-App geht per Funk an die Uhr und installiert sich dort, danach die Handy-App.
- Einmalig in Orbit → Einrichtung „Updates installieren“ erlauben.
- Klappt die Installation auf der Uhr nicht (manche Wear-OS-Versionen erlauben das nicht), bleibt `orbit-uhr-update.bat` am PC als Ersatz.

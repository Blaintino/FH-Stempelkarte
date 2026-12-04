# FH Stempelkarte

(Repo und Paketname ohne Leerzeichen: `FH-Stempelkarte`, `de.fhstempelkarte`.)

Android-App, die ans Einstempeln in **ZEUS** an der FH erinnert – über das Hintergrundbild.
Morgens im Zeitfenster (Standard Mo–Fr 7:00–9:00) erkennt die App, dass du an der FH bist
(FH-WLAN oder Geofence), und setzt den Hintergrund auf **„Nicht eingeloggt“** (rot) plus
eine Meldung. Nach dem Anmelden wird er **„Eingeloggt“** (grün), nach dem Abmelden kommt
dein eigenes Bild zurück. Alles lokal: keine Google-Dienste, kein Netzwerk, keine Konten.

## Funktionen

- **Erkennung nur im Zeitfenster** (Beginn, Ende, Wochentage einstellbar). Zwei Auslöser,
  der erste gewinnt:
  - **WLAN**: SSID(s) einstellbar, z. B. `eduroam`, mit „Aktuelles WLAN übernehmen“.
  - **Standort**: FH-Position per „Aktuellen Standort übernehmen“, Radius (Standard 200 m).
    Ohne Google über den Android-eigenen Proximity-Alert plus Standort-Updates alle 2 Min.
- Beide Erkennungsarten lassen sich einzeln ein- und ausschalten, der FH-Standort lässt sich
  löschen.
- Ausgelöst wird höchstens **einmal am Tag** und nur aus dem Zustand *Neutral*.
- **Ablauf**: Erinnerung antippen **oder** App öffnen → Auswahl *Einloggen* / *Ausloggen* /
  *Abbrechen* → ZEUS startet. Die Einstellungen erreichst du über den Knopf
  *Einstellungen* in der Auswahl (beim allerersten Start, solange keine ZEUS-App gewählt ist,
  direkt). Dort gibt es dieselben Knöpfe noch einmal ohne ZEUS-Start.
- **Widget** für den Startbildschirm: Farbe zeigt den Zustand, *Einloggen* / *Ausloggen*
  wirken sofort (ohne Auswahl) und öffnen danach ZEUS. Tipp auf den Zustand öffnet die Auswahl.
- **Ausloggen-Erinnerung** (zum Ausprobieren, abschaltbar): Beim Einloggen merkt sich die App
  den Ort. Verlässt du ihn, während du noch eingeloggt bist, kommt einmal die Meldung „Noch
  eingeloggt“ (Geofence, dazu alle 15 Minuten eine Messung). Sonst ist der grüne Hintergrund
  die Erinnerung. *Eingeloggt* bleibt über Nacht, bis du abmeldest; solange wird morgens nichts
  ausgelöst.
- **Drei Hintergründe** in den Einstellungen, jeweils mit Vorschau: *Normal* (dein eigenes
  Bild, einmal auswählen – Android lässt Apps den aktuellen Hintergrund nicht zuverlässig
  auslesen), *Einloggen-Erinnerung* und *Eingeloggt* (Farbe mit großem Text oder eigenes
  Bild). Für Start- und/oder Sperrbildschirm, auf Wunsch mit eigenem Bild bzw. eigener Farbe
  für den Sperrbildschirm (sonst wie Startbildschirm). Änderungen am gerade aktiven Zustand
  werden sofort übernommen.
- **Abwechslung beim „Eingeloggt“-Hintergrund** (abschaltbar): damit man sich nicht an das
  Grün gewöhnt, kommt bei jedem Einloggen und danach etwa alle 30 Minuten ein neues Bild –
  wechselnder Text (z. B. „Schon ausgeloggt?“, „Eingeloggt seit 7:42“), Grünton/Verlauf,
  Größe, Lage und leichte Schräge. Der Text wird nie abgeschnitten (Test). Nur bei Farbe, ein
  eigenes Bild bleibt, wie es ist.
- **Akzentfarbe im Kartei Launcher** (eigener Launcher, optional): je Zustand eine frei
  gewählte Farbe für *Nicht eingeloggt* und *Eingeloggt*; bei *Neutral* gilt dort wieder die
  eigene Farbe. Den Launcher **vor** dieser App installieren/aktualisieren.
- **Transponder aufladen**: zweite Meldung, die zusammen mit der Einloggen-Erinnerung kommt
  (gleiche Auslösung), aber beim Einloggen **nicht** verschwindet – sie bleibt, bis du sie
  wegwischst oder antippst. Eigener Benachrichtigungskanal, in den Einstellungen abschaltbar.
- **Prüfliste** (in den Einstellungen) mit Links in die Systemeinstellungen und *Test auslösen*.

Hinweis: Für den pünktlichen Start nutzt die App einen Wecker-Alarm. Deshalb zeigt Android
für die Startzeit des Fensters (7:00) ein Wecker-Symbol bzw. „nächster Wecker“ an.

**Für andere eigene Apps** (z. B. das Widget der Kalender-App Chip): Status lesen, bei
Änderungen benachrichtigt werden und ein-/ausloggen – nur für Apps mit demselben
Signaturschlüssel. Details in [`INTEROP.md`](INTEROP.md).

## Einrichten

1. Prüfliste durchgehen: Benachrichtigungen, exakte Alarme, Standort „genau“ und
   **„Immer erlauben“**, Akku-Optimierung aus, auf Samsung zusätzlich Akku →
   Hintergrundnutzungslimits → „Nie schlafende Apps“.
2. ZEUS-App wählen (Liste aller Apps, Kandidaten mit „zeus“/„isgus“ stehen oben).
3. Hintergründe einstellen, mindestens *Normal* wählen.
4. An der FH: *Aktuelles WLAN übernehmen* **und** *Aktuellen Standort übernehmen*. WLAN allein
   reicht oft nicht: Samsung verbindet sich bei ausgeschaltetem Bildschirm meist erst beim
   Entsperren mit dem WLAN.

## Installieren und aktualisieren

Voraussetzung: Android 8.0 oder neuer.

- **Mit automatischen Updates über [Obtainium](https://obtainium.imranr.dev/):** App
  hinzufügen mit der URL `https://github.com/Blaintino/FH-Stempelkarte`, unter „Filter release
  titles by regular expression“ `^fhstempelkarte-v` eintragen.
- **Direkt:** neueste `FH-Stempelkarte-….apk` unter
  [Releases](https://github.com/Blaintino/FH-Stempelkarte/releases/latest).

## Lokal bauen

JDK 21 + Android SDK (`ANDROID_HOME` oder `local.properties`), dann:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Release-Signatur nur über Umgebungsvariablen (`ANDROID_KEYSTORE_PATH`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`); im CI aus den
gleichnamigen Secrets (`ANDROID_KEYSTORE_BASE64` statt Pfad). Derselbe Schlüssel wie
[Quälgeist](https://github.com/Blaintino/Quaelgeist).

## Dateien

| Datei | Inhalt |
|---|---|
| `TimeWindow.kt` | Zeitfenster-Rechnung (rein, getestet) |
| `StateLogic.kt` | Zustände und Auslöse-Regel (rein, getestet) |
| `Ssid.kt` | SSID-Vergleich (rein, getestet) |
| `WallpaperLayout.kt` | Textanordnung der erzeugten Bilder (rein, getestet) |
| `WallpaperVariant.kt` | Zufällige Abwandlung „Eingeloggt“: Text, Farbton, Anordnung (rein, getestet) |
| `WallpaperPlan.kt` | Welcher Hintergrund auf Start-/Sperrbildschirm (rein, getestet) |
| `Stempel.kt` | `setState` – einziger Ort für Zustandswechsel |
| `Scheduler.kt` | Alarme für Fensterbeginn/-ende, startet/stoppt Erkennung |
| `Detector.kt` | Geofence, Standort-Updates, WLAN-Callback, SSID lesen |
| `Receivers.kt` | Fenster-, Erkennungs- und Boot-Receiver |
| `Wallpapers.kt` | Hintergrund setzen, Bilder erzeugen/importieren |
| `EventLog.kt` | Protokoll und Auslöse-Protokoll (Prüfliste) |
| `Notifier.kt` | Meldung „Einstempeln nicht vergessen“ |
| `LeaveWatch.kt`, `LeaveLogic.kt` | Ausloggen-Erinnerung beim Verlassen des Einlogg-Orts (Regeln rein, getestet) |
| `Transponder.kt` | Erinnerung „Transponder aufladen“ (zweite Meldung beim Auslösen) |
| `Widget.kt` | Startbildschirm-Widget (RemoteViews) |
| `Zeus.kt` | ZEUS starten, Auswahl-Dialog (Startpunkt der App) |
| `Store.kt` | SharedPreferences (Einstellungen + Zustand) |
| `WorkTime.kt` | Arbeitszeit pro Tag (rein, getestet) |
| `InteropContract.kt`, `Interop.kt` | Schnittstelle für eigene Apps (Chip-Widget), siehe `INTEROP.md` |
| `KarteiSchnittstelle.kt`, `KarteiAkzent.kt`, `KarteiUi.kt` | Akzentfarbe im Kartei Launcher (Vertrag kopiert aus `Blaintino/Launcher`, Senden, Einstellungen mit Farbwähler) |
| `Ui.kt`, `Reliability.kt` | Einstellungen, Prüfliste |

## Lizenz

GPL-3.0, siehe `LICENSE`.

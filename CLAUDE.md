# FH Stempelkarte – Hinweise für Claude Code

Android-App (Kotlin, Jetpack Compose, minSdk 26, targetSdk 37): erinnert per Hintergrundbild
ans Einstempeln in ZEUS an der FH. Schwester-App von Quälgeist (`Blaintino/Quaelgeist`),
Werkzeuge und Muster von dort übernommen. Funktionen und Dateiübersicht in `README.md`.

## Status und Werkzeuge

Stand 2026-10-14: kompiliert, Lint ohne echte Befunde (nur Versions-Hinweise,
`InlinedApi` für die Alarm-Berechtigungs-Aktion – harmlos, wie in Quälgeist), 22 Unit-Tests
grün (`TimeWindowTest`, `StateLogicTest`, `SsidTest`, `WallpaperLayoutTest`; Zeitzone fest
`Europe/Berlin`). **Auf dem Gerät noch nicht getestet.** Der Nutzer installiert über
Obtainium, nicht per USB/adb. Erstes Release `fhstempelkarte-v2` (CI grün, signiert). Offen zu prüfen: App-Start/Meldung →
Auswahl → ZEUS startet und Hintergrund wechselt; WLAN- und Geofence-Auslösung im (vorgezogenen) Zeitfenster; nach Neustart neu
geplante Alarme; ob Huawei den Sperrbildschirm-Hintergrund übernimmt.
ZEUS-Paketname ist unbekannt (wird in der App aus den installierten Apps gewählt; Kandidaten
mit `zeus`/`isgus` stehen oben) – nicht raten und nicht fest eintragen.

- Toolchain wie Quälgeist: Gradle 9.8, AGP 9.4 mit eingebautem Kotlin (kein
  `org.jetbrains.kotlin.android`, nur `org.jetbrains.kotlin.plugin.compose`), Versionen in
  `gradle/libs.versions.toml`, JDK 21.
- Befehle: `./gradlew testDebugUnitTest lintDebug assembleDebug`.
- `.github/workflows/build-apk.yml`: Tests + Lint, signierte Release-APK aus den Secrets
  `ANDROID_KEYSTORE_BASE64` usw.; nur auf `main` mit Secrets ein Release
  `fhstempelkarte-v<run_number>` (Obtainium filtert auf `^fhstempelkarte-v`). Ohne Secrets
  Debug-APK mit Warnung. Nie auf Debug-Signatur umstellen.
- **Gleicher Keystore wie Quälgeist** (Voraussetzung für die spätere
  `signature`-Berechtigung, siehe unten). Nie einen Keystore einchecken oder neu erzeugen.
- `versionCode` aus `VERSION_CODE`; Debug: App-ID `de.fhstempelkarte.debug`, Name über
  Manifest-Platzhalter `appLabel`.

## Verhalten, das erhalten bleiben muss

- Zustände `NEUTRAL` / `NICHT_EINGELOGGT` / `EINGELOGGT` in SharedPreferences, geschrieben
  mit `commit()`. Laufzeit-Zustand und `Config` werden getrennt geschrieben (sonst
  überschreibt die Oberfläche mit alter Kopie einen gerade ausgelösten Zustand).
- **Alle Zustandswechsel nur über `Stempel.setState`** (Meldung, Erkennung neu
  planen, Hintergrund). Blockiert wegen des Hintergrunds – nie im Hauptthread.
- Auslösen nur über `Stempel.maybeTrigger` → `StateLogic.shouldTrigger`: im Fenster, aus
  `NEUTRAL`, höchstens einmal am Tag. „Test auslösen“ umgeht Fenster und Tagessperre und
  setzt `lastTriggerDay` nicht.
- Ursprünglich **keine Erinnerung zum Abmelden/Gehen** (der grüne Hintergrund ist die
  Erinnerung). Seit 2026-12-01 **zum Ausprobieren** die abschaltbare Ausloggen-Erinnerung
  beim Verlassen des Einlogg-Orts (siehe unten) – keine weiteren Abmelde-Meldungen ohne Nachfrage.
  `EINGELOGGT` bleibt über Nacht; dann wird morgens nichts ausgelöst.
- `Scheduler.planAll` ist idempotent und wird bei jedem Alarm, Boot/Update/Zeitänderung und
  App-Start aufgerufen. Fensterbeginn mit `setAlarmClock` (Fallback ohne Exakt-Berechtigung),
  Ende mit `setExactAndAllowWhileIdle` (kein zweites Wecker-Symbol).
- Erkennung nur im Fenster, danach alles abmelden (Akku). Keine Google-Dienste:
  `addProximityAlert` + `requestLocationUpdates` (Fused, sonst Netzwerk, sonst GPS, alle
  2 Min, eigene Entfernungsprüfung) + `registerNetworkCallback(…, PendingIntent)`. Diese
  PendingIntents müssen `FLAG_MUTABLE` sein (System hängt Extras an).
- Standort- und WLAN-Erkennung einzeln abschaltbar (`Config.useLocation`/`useWifi`, Wunsch des
  Nutzers); überall `locationActive`/`wifiActive` prüfen, auch in den Receivern (alte
  Registrierungen). `Detector.start` meldet zuerst alles ab. FH-Standort lässt sich löschen.
- SSID: zuerst `NetworkCapabilities.transportInfo`, ab Android 12 oft geschwärzt, dann
  `WifiManager.connectionInfo` (braucht Standort-Recht, im Hintergrund „Immer erlauben“).
- **Ablauf (Wunsch des Nutzers, 2026-10-14):** Meldung antippen oder App
  öffnen → `ZeusActivity` (durchsichtiger Dialog, Launcher-Activity) mit *Einloggen* /
  *Ausloggen* / *Abbrechen* / *Einstellungen* → ZEUS. `MainActivity` sind nur noch die
  Einstellungen (nicht exportiert); ohne gewählte ZEUS-App springt der Start direkt dorthin.
- **Widget wieder da (Wunsch des Nutzers, 2026-10-19)**: `StempelWidget` (`Widget.kt`,
  klassische RemoteViews, kein Glance). Hintergrund in Zustandsfarbe (feste Rot/Grün-Drawables,
  nicht die Hintergrund-Farben aus `Config`), Knöpfe *Einloggen*/*Ausloggen* starten
  die geschützte Alias `.ExternZeus` (Aktionen `EINLOGGEN`/`AUSLOGGEN`, wie Chip) → sofort
  `setState` + ZEUS, ohne Auswahl (früher Extra `EXTRA_DIRECT` am offenen Launcher-Eintrag –
  damit konnte jede App stempeln, deshalb entfernt); Ausloggen ohne
  Original fragt trotzdem (`LogoutNoOriginalDialog`). Tipp auf die Fläche = normale Auswahl.
  `Stempel.setState` und `BootReceiver` rufen `StempelWidget.updateAll`.
- Meldung: Kanal `einstempeln`, Kategorie `REMINDER`, nicht `ongoing`, `cancel` + `notify`
  (Huawei Health), kein Vollbild-Intent, keine Knöpfe – Antippen öffnet die Auswahl.
- Originalhintergrund wird nie vom System gelesen, sondern per Photo Picker gewählt und nach
  `files/original` kopiert. Ohne Original beim Abmelden **immer erst fragen**, bevor
  `WallpaperManager.clear()` läuft (`LogoutNoOriginalDialog`).
- Einstellungen → Hintergründe: drei Plätze *Normal* (`files/original`), *Einloggen-Erinnerung*
  und *Eingeloggt* (Farbe oder eigenes Bild `files/bild_<zustand>`), mit Vorschau
  (`Wallpapers.preview`). Änderung am aktiven Zustand wird sofort angewendet (Wunsch des
  Nutzers: alle drei in der App einstellbar).
- Start- und Sperrbildschirm getrennt (Wunsch des Nutzers, 2026-10-16): pro Zustand eigenes
  Bild für die Sperre (`files/original_sperre`, `files/bild_<zustand>_sperre`) bzw. eigene
  Farbe (`Config.colorOutLock`/`colorInLock`, null = wie Start). Ohne Eigenes übernimmt die
  Sperre den Startbildschirm (`WallpaperPlan.source`, `WallpaperPlanTest`); die Dateien des
  Startbildschirms behalten die alten Namen. `Wallpapers.apply`: gleiche Quelle → ein Aufruf
  mit beiden Flags, sonst erst `FLAG_SYSTEM`, dann `FLAG_LOCK`. `hasOriginal` prüft alle
  eingeschalteten Bildschirme.
  Oberfläche (Wunsch des Nutzers: eine Auswahl „Bearbeiten für“ war verwirrend): einfach
  untereinander 3× Startbildschirm, 3× Sperrbildschirm, gleiche Slots wie vorher. Die Vorschau
  zeigt, was wirklich gesetzt wird (auch die Übernahme vom Start).
- Erster Gerätetest 2026-10-16: Meldung kam erst beim Öffnen der App, die
  Hintergrund-Erkennung griff nicht. Deshalb: `EventLog` (Protokoll in der Prüfliste,
  `files/protokoll.txt`) an allen Hintergrund-Stellen und im Fenster eine 5-Min-Prüfung per
  Alarm (`Scheduler.ACTION_POLL` → `Detector.checkNow`). Protokoll beibehalten.
  Befund per adb (Samsung S26, Android 17): alle Rechte erteilt (inkl. Hintergrund-Standort,
  exakte Alarme), Akku-Ausnahme aktiv, Standby-Bucket „exempted“; der 7:00-Alarm kam
  pünktlich. Das Handy verband sich aber erst um 7:23:54 mit eduroam (beim Entsperren),
  14 s später öffnete der Nutzer die App. Samsung verbindet WLAN bei ausgeschaltetem
  Bildschirm oft spät → WLAN allein reicht nicht, Standort-Erkennung als zweiter Auslöser
  wichtig. Hintergrund-Standort wurde an dem Morgen nicht abgefragt (Standort-Erkennung
  vermutlich aus/kein FH-Standort). ZEUS-Paket auf dem Gerät: `de.isgus.zeusmobile`.
  USB/adb ist inzwischen möglich (Gerät `SM-S948B`).
- **Transponder aufladen (Wunsch des Nutzers, 2026-11-23)**: zweite Meldung (`Transponder.kt`,
  Kanal `transponder`, ID 2), **gleiche Auslösung** wie die Einloggen-Erinnerung (aus
  `Stempel.maybeTrigger` und `testTrigger` nach `setState`), aber eine *eigene* Meldung, damit
  sie beim Einloggen stehen bleibt (`Notifier.cancel` betrifft nur ID 1). Der Transponder wird
  an der Gebäudeaußenseite aufgeladen. Kein eigener Zeitplan (erster Entwurf mit eigener Uhrzeit
  war nicht gewünscht). Antippen/Wegwischen schließt sie; abschaltbar über
  `Config.transponderOn`. Auf dem Gerät noch nicht getestet.
- **Abwechslung „Eingeloggt“ (Wunsch des Nutzers, 2026-11-29)**: Ausloggen mehrmals vergessen,
  weil man sich an den grünen Hintergrund gewöhnt. `WallpaperVariant.kt` (rein,
  `WallpaperVariantTest`): aus `Store.variantSeed` Text (feste Liste + „EINGELOGGT SEIT H:mm“),
  Grünton (±15°, Verlauf), Größe, Lage, Drehung ±8°. **Text darf nie abgeschnitten werden** –
  `layout` rechnet mit der echten Messung (`Paint.measureText`) und dem gedrehten Rechteck, der
  Test prüft alle Ecken; Kontrast zu Weiß nie schlechter als die gewählte Farbe (min. 4,5).
  Neuer Seed bei jedem Einloggen (`setState`) und alle 30 Min per ungenauem Alarm
  (`Scheduler.ACTION_VARY` → `Wallpapers.vary`, nicht protokolliert), nur solange `EINGELOGGT`
  und ein erzeugtes Bild im Spiel ist (`Wallpapers.varies`). `Wallpapers.apply`/`vary` sind
  `@Synchronized`, damit ein Wechsel ein gleichzeitiges Ausloggen nicht überschreibt.
  Abschaltbar (`Config.varyIn`). Nicht gewünscht: Wechsel bei jedem Entsperren
  (bräuchte Vordergrund-Dienst mit Dauer-Meldung), Steigerung im Tagesverlauf, Abwechslung beim
  roten „Nicht eingeloggt“. Auf dem Gerät noch nicht getestet.
- **Ausloggen-Erinnerung (Wunsch des Nutzers, 2026-12-01, zum Ausprobieren)**: `LeaveWatch.kt`
  (+ reine Regeln `LeaveLogic.kt`, `LeaveLogicTest`). Beim echten Wechsel nach `EINGELOGGT`
  (`setState` → `onLogin`, vor `planAll`) wird der Ort gemerkt – auch im Homeoffice (Wunsch
  des Nutzers): frischer Standort (≤ 2 Min, ±300 m), sonst die erste brauchbare angeforderte
  Messung. **Kein** Rückfall auf den FH-Standort (zuhause eingeloggt wäre man sonst sofort weg). Radius = FH-Radius (mind. 150 m) + Ungenauigkeit des Mittelpunkts. Geofence
  (`addProximityAlert`, nur neu angemeldet bei neuem Mittelpunkt/Systemstart, `Store.leaveProxKey`)
  plus ungenauer Prüf-Alarm alle 15 Min (`LeaveWatch.ACTION_POLL`), beide über `LeaveReceiver`;
  Geofence-„verlassen“ wird mit einer Messung bestätigt. Weg nur, wenn `Entfernung − Genauigkeit >
  Radius` (`LeaveLogic.isAway`). **Eine** Meldung pro Sitzung (Kanal `ausloggen`, ID 3, Antippen →
  Auswahl), danach ruht alles; Ausloggen entfernt sie. `LeaveWatch.plan` aus `planAll`,
  abschaltbar (`Config.leaveOn`). Auf dem Gerät noch nicht getestet.
- **Auslöse-Protokoll (Wunsch des Nutzers, 2026-12-04)**: zweimal Fehlauslösung unterwegs (Bahn,
  einige hundert Meter von der FH, Verdacht: fremdes eduroam). `Stempel.maybeTrigger` schreibt nach
  „AUSGELÖST“ eine Momentaufnahme (`Detector.snapshot`: SSID, BSSID, Signal, Frequenz; letzter
  Standort ≤ 30 Min mit Alter, Genauigkeit, Entfernung zur FH) ins Protokoll und in die eigene
  Datei `TriggerLog` (`files/ausloesungen.txt`, 100 Einträge, Karte „Auslösungen“ in der Prüfliste).
  Passende WLAN-Meldungen loggen dieselben Details auch ohne Auslösen. Abhilfe (z. B. WLAN nur mit
  Standort-Plausibilität oder BSSID-Liste) erst nach Auswertung.
- Prüfliste (`Reliability.kt`): neue Voraussetzungen dort ergänzen.
- **Akzentfarbe im Kartei Launcher (Wunsch des Nutzers, 2026-11-12, umgesetzt)**: die Stempelkarte
  nutzt die *offene* Schnittstelle des eigenen Launchers (`Blaintino/Launcher`, `SCHNITTSTELLE.md`
  dort). `KarteiSchnittstelle.kt` ist eine **Kopie** des Launcher-Vertrags (nur `package` geändert;
  Namen nie abweichen lassen, `KarteiAkzentTest.vertragWieImLauncher`). `KarteiAkzent.senden`:
  expliziter Broadcast `AKZENT_SETZEN` (Extra `farbe`) bzw. `AKZENT_ZURUECKNEHMEN` (NEUTRAL oder
  Option aus), ab Android 14 mit `setShareIdentityEnabled(true)` (Launcher zeigt den App-Namen).
  Gesendet nur beim **echten** Zustandswechsel in `setState` (sonst überstimmt ein erneutes Setzen
  „eigene Farbe verwenden“ im Launcher), aus `BootReceiver` bei Boot/Update und bei Änderung der
  Einstellung (`KarteiUi.kt`, freier HSV-Farbwähler; beim Ausschalten wird zurückgenommen).
  Option aus: keine Sendung bei Zustandswechseln. Farben bewusst selbst gewählt, nicht die
  Rot/Grün-Hintergrundfarben. Manifest: `uses-permission de.blaintino.kartei.permission.AKZENT`
  (signature) + `<queries>`-Paket. **Reihenfolge:** Launcher vor der Stempelkarte installieren.
  Nicht gewünscht: Zustand/Arbeitszeit im Launcher. Auf dem Gerät noch nicht getestet.
- **Schnittstelle für eigene Apps (Wunsch des Nutzers, 2026-11-03)**: Vorbereitung, damit das
  Widget der Kalender-App Chip (`Blaintino/Chip`) perspektivisch die Stempelkarte anzeigt und
  bedient; Gestaltung dort noch offen, Chip noch nicht angepasst. Vertrag in `InteropContract.kt`
  (rein, Test `InteropContractTest`), Beschreibung für die Gegenseite in `INTEROP.md`. Drei Wege,
  alle hinter der `signature`-Berechtigung `${applicationId}.permission.INTEROP` (applicationId
  im Namen, sonst Installationskonflikt mit der anders signierten Debug-App):
  nur lesbarer `StatusProvider` (`content://de.fhstempelkarte.status/status`, eine Zeile),
  expliziter Broadcast `ZUSTAND_GEAENDERT` an `InteropContract.CONSUMERS` (aus
  `Stempel.setState` vor dem Hintergrund und aus `BootReceiver`, über `Interop.notifyChanged`),
  Activity-Alias `.ExternZeus` mit Aktionen `EINLOGGEN`/`AUSLOGGEN`/`AUSWAHL`. Direkt-Aktionen
  nimmt `ZeusActivity` nur an, wenn sie über diese Alias kam (`Interop.directFromExtern`
  prüft den Komponentennamen) – nicht über den offenen Launcher-Eintrag. Öffentliche Namen nie
  still ändern (`oeffentlicheNamenStabil`), nur ergänzen. `Store.stateSince` wird in
  `setState` beim echten Wechsel gesetzt. Auf dem Gerät noch nicht getestet.
- **Arbeitszeit pro Tag (Wunsch des Nutzers, 2026-11-03, für das Chip-Widget)**: `WorkTime.kt` (rein,
  `WorkTimeTest`), Zeit in `EINGELOGGT` aufsummiert über mehrmaliges Ein-/Ausloggen; beim Verlassen von
  `EINGELOGGT` schließt `setState` die Sitzung ab (`Store.workDay` = Tag + Summe). Nur der heutige Tag,
  Sitzung über Mitternacht zählt ab 0:00. Über den Provider als `arbeit_heute_ms` +
  `arbeit_laeuft_seit` (zusätzliche Spalten, Version bleibt 1). Die Stempelkarte zeigt sie selbst
  (noch) nicht an.
- **Pausen nach § 4 ArbZG (Wunsch des Nutzers, 2026-11-04)**: > 6 h → 30 min, > 9 h → 45 min insgesamt
  (der Nutzer meinte zuerst „bei 10 h“ – gesetzlich sind es 9 h; 10 h ist die Höchstarbeitszeit). Ausloggen
  ≥ 15 min zählt als genommene Pause (`WorkTime.open` beim Wiedereinloggen, `Day.breakMs`/`lastEnd`).
  `WorkTime.net` zieht nur die fehlende Pause ab, gleitend (Zeit steht bei 6:00/9:00, kein Sprung). Provider-
  Spalte `arbeit_pausen_ms`; das Netto rechnet der Leser (Chip) mit derselben Regel.

## Rahmenbedingungen

- Nur lokal: keine Google-Dienste, kein Netzwerk, keine Tracker, keine Konten.
- Abhängigkeiten nur Compose, Core-KTX, Activity-Compose, Coroutines.
- Oberfläche und Texte deutsch. Öffentliches Repo, GPL-3.0.
- Privater Gebrauch (`USE_EXACT_ALARM` gesetzt). Handy: **Samsung Galaxy S26** (nicht Huawei –
  der ursprüngliche Auftrag sprach fälschlich von Huawei; Huawei Health/Band gibt es trotzdem).

## Mögliche nächste Schritte (nur auf Nachfrage)

- **Chip-Widget** an die Schnittstelle anbinden (in `Blaintino/Chip`, siehe Skizze in `INTEROP.md`).
- **Quälgeist**: z. B. „30 Min nach Auslösen noch nicht eingeloggt → Quälgeist nervt, bis
  angemeldet“. Der Broadcast `ZUSTAND_GEAENDERT` geht schon an `de.quaelgeist`/`.beta`;
  Quälgeist braucht nur noch Berechtigung + Empfänger.
- Eigenes App-Icon statt des Uhr-Symbols.
- Feiertage/Semesterferien überspringen.

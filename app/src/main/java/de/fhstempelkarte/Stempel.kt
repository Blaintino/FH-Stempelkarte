package de.fhstempelkarte

import android.content.Context
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Zentrale Stelle für Zustandswechsel. Blockiert (Hintergrundbild) – nicht im Hauptthread. */
object Stempel {

    /**
     * Der einzige Weg, den Zustand zu ändern: speichern, Meldung, Widget, andere Apps
     * ([Interop], `INTEROP.md`), Erkennung, Hintergrund.
     * [clearIfNoOriginal]: bei `NEUTRAL` ohne gespeichertes Original den Systemhintergrund
     * wiederherstellen – nur nach Rückfrage beim Nutzer.
     */
    fun setState(ctx: Context, state: StempelState, clearIfNoOriginal: Boolean = false): Wallpapers.Result {
        val store = Store(ctx)
        if (store.state != state) {
            EventLog.add(ctx, "Zustand: ${store.state.label} → ${state.label}")
            // Arbeitszeit: laufende Sitzung beim Verlassen von EINGELOGGT abschließen.
            if (store.state == StempelState.EINGELOGGT) {
                store.workDay = WorkTime.close(store.workDay, store.stateSince, ZonedDateTime.now())
            } else if (state == StempelState.EINGELOGGT) {
                // Wieder eingeloggt: Unterbrechung seit dem Ausloggen als Pause anrechnen (ab 15 min).
                store.workDay = WorkTime.open(store.workDay, ZonedDateTime.now())
            }
            store.stateSince = System.currentTimeMillis()
        }
        val changed = store.state != state
        store.state = state
        // Neu eingeloggt: neue Abwandlung des Hintergrunds (gesetzt unten von Wallpapers.apply).
        if (changed && state == StempelState.EINGELOGGT) runCatching { Wallpapers.newVariant(ctx) }
        // Ausloggen-Erinnerung: Ort merken (vor planAll, das den Geofence anmeldet); sonst Meldung weg.
        if (changed && state == StempelState.EINGELOGGT) {
            runCatching { LeaveWatch.onLogin(ctx) }
        } else if (state != StempelState.EINGELOGGT) {
            runCatching { LeaveWatch.cancelNotification(ctx) }
        }
        if (state == StempelState.NICHT_EINGELOGGT) {
            runCatching { Notifier.show(ctx) }
        } else {
            Notifier.cancel(ctx)
        }
        runCatching { StempelWidget.updateAll(ctx) }
        runCatching { Interop.notifyChanged(ctx) }
        // Nur beim echten Wechsel: sonst überstimmt ein erneutes Setzen „eigene Farbe“ im Launcher.
        if (changed) runCatching { KarteiAkzent.senden(ctx) }
        runCatching { Scheduler.planAll(ctx) }
        return Wallpapers.apply(ctx, state, clearIfNoOriginal)
    }

    /** Aus einem Auslöser (WLAN, Standort): nur, wenn [StateLogic.shouldTrigger] es erlaubt. */
    @Synchronized
    fun maybeTrigger(ctx: Context, reason: String): Boolean {
        val store = Store(ctx)
        val now = ZonedDateTime.now()
        if (!StateLogic.shouldTrigger(store.state, store.lastTriggerDay, now, store.config.window)) {
            return false
        }
        store.lastTriggerDay = now.toLocalDate()
        store.lastTriggerInfo = "${now.format(INFO_FORMAT)} · $reason"
        EventLog.add(ctx, "AUSGELÖST: $reason")
        // Momentaufnahme, um Fehlauslösungen (z. B. fremdes eduroam unterwegs) zu finden.
        val snap = runCatching { Detector.snapshot(ctx) }.getOrElse { "Momentaufnahme FEHLER ${it.javaClass.simpleName}" }
        EventLog.add(ctx, "  Auslöser-Details: $snap")
        TriggerLog.add(ctx, "$reason · $snap")
        setState(ctx, StempelState.NICHT_EINGELOGGT)
        Transponder.showIfOn(ctx)
        return true
    }

    /** „Test auslösen“ in der Prüfliste: ohne Zeitfenster und ohne Tagessperre. */
    fun testTrigger(ctx: Context) {
        Store(ctx).lastTriggerInfo = "${ZonedDateTime.now().format(INFO_FORMAT)} · Test"
        setState(ctx, StempelState.NICHT_EINGELOGGT)
        Transponder.showIfOn(ctx)
    }

    private val INFO_FORMAT = DateTimeFormatter.ofPattern("EE dd.MM. HH:mm")
}

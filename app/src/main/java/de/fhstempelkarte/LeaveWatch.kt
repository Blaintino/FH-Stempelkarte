package de.fhstempelkarte

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import kotlin.concurrent.thread

/**
 * Ausloggen-Erinnerung (Wunsch des Nutzers, 2026-12-01, zum Ausprobieren; abschaltbar über
 * [Config.leaveOn]). Beim Einloggen wird der Ort gemerkt (frischer Standort, sonst vorläufig der
 * FH-Standort, bis eine Messung kommt). Darum ein Geofence (`addProximityAlert`, ohne
 * Google-Dienste) und als Rückfall alle 15 Min eine Messung per Alarm. Wer sicher draußen ist
 * ([LeaveLogic.isAway]) und noch eingeloggt, bekommt **eine** Meldung; danach ruht alles bis zum
 * nächsten Einloggen. Beim Ausloggen verschwindet die Meldung.
 */
object LeaveWatch {

    const val CHANNEL = "ausloggen"
    const val ACTION_EXIT = "de.fhstempelkarte.LEAVE_EXIT"
    const val ACTION_FIX = "de.fhstempelkarte.LEAVE_FIX"
    const val ACTION_POLL = "de.fhstempelkarte.LEAVE_POLL"
    private const val ID = 3
    private const val POLL_MS = 15 * 60_000L
    private const val FRESH_MS = 2 * 60_000L

    /** Geofence und Standort-Updates müssen veränderbar sein (das System hängt Extras an). */
    private fun pi(ctx: Context, action: String, code: Int, mutable: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, LeaveReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE),
        )

    private fun exitPi(ctx: Context) = pi(ctx, ACTION_EXIT, 20, true)
    private fun fixPi(ctx: Context) = pi(ctx, ACTION_FIX, 21, true)
    private fun pollPi(ctx: Context) = pi(ctx, ACTION_POLL, 22, false)

    private fun Location.toFix() = LeaveLogic.Fix(latitude, longitude, if (hasAccuracy()) accuracy else Float.MAX_VALUE)

    private fun watching(store: Store) =
        store.config.leaveOn && store.state == StempelState.EINGELOGGT && !store.leaveWarned

    /** Aus [Stempel.setState] beim echten Wechsel nach `EINGELOGGT`, vor [Scheduler.planAll]. */
    fun onLogin(ctx: Context) {
        val store = Store(ctx)
        val cfg = store.config
        store.leaveWarned = false
        store.leaveAnchor = null
        store.nextLeavePoll = 0
        cancelNotification(ctx)
        if (!cfg.leaveOn || !Detector.hasFineLocation(ctx)) return
        val fresh = Detector.lastFreshLocation(ctx, FRESH_MS)?.toFix()
        if (fresh != null && LeaveLogic.usableAsAnchor(fresh)) {
            setAnchor(ctx, store, fresh, provisional = false, "Einlogg-Ort")
            return
        }
        if (cfg.hasLocation) setAnchor(ctx, store, LeaveLogic.Fix(cfg.lat!!, cfg.lon!!, 0f), provisional = true, "FH-Standort (vorläufig)")
        requestFix(ctx)
    }

    private fun setAnchor(ctx: Context, store: Store, fix: LeaveLogic.Fix, provisional: Boolean, what: String) {
        val r = LeaveLogic.radius(store.config.radiusM, fix.accuracy)
        store.leaveAnchor = Store.LeaveAnchor(fix.lat, fix.lon, r, provisional)
        EventLog.add(ctx, "Ausloggen-Erinnerung: Mittelpunkt $what, Radius $r m")
    }

    /** Eine Messung anfordern; kommt als [ACTION_FIX] (auch wenn der Prozess inzwischen beendet ist). */
    @SuppressLint("MissingPermission")
    private fun requestFix(ctx: Context) {
        if (!Detector.hasFineLocation(ctx)) return
        val lm = ctx.getSystemService(LocationManager::class.java)
        val provider = Detector.bestProvider(lm) ?: return
        runCatching { lm.requestLocationUpdates(provider, 0L, 0f, fixPi(ctx)) }
            .onFailure { EventLog.add(ctx, "Ausloggen-Prüfung: Messung FEHLER ${it.javaClass.simpleName}") }
    }

    /**
     * Idempotent, aus [Scheduler.planAll]: solange eingeloggt und nicht schon erinnert, Geofence
     * (nur neu angemeldet, wenn Mittelpunkt oder Systemstart sich geändert haben – sonst gälte man
     * nach jedem App-Start wieder als „drinnen“) und Prüf-Alarm alle 15 Min; sonst alles abmelden.
     */
    @SuppressLint("MissingPermission")
    fun plan(ctx: Context) {
        val store = Store(ctx)
        if (!watching(store) || !Detector.hasFineLocation(ctx)) {
            stop(ctx, store)
            return
        }
        val am = ctx.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        var next = store.nextLeavePoll
        if (next <= now || next > now + POLL_MS) {
            next = now + POLL_MS
            store.nextLeavePoll = next
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pollPi(ctx))

        val a = store.leaveAnchor ?: return
        val key = "${a.lat},${a.lon},${a.radiusM},${bootCount(ctx)}"
        if (key != store.leaveProxKey) {
            val lm = ctx.getSystemService(LocationManager::class.java)
            runCatching { lm.removeProximityAlert(exitPi(ctx)) }
            val r = runCatching { lm.addProximityAlert(a.lat, a.lon, a.radiusM.toFloat(), -1, exitPi(ctx)) }
            if (r.isSuccess) store.leaveProxKey = key
            else EventLog.add(ctx, "Ausloggen-Geofence FEHLER ${r.exceptionOrNull()?.javaClass?.simpleName}")
        }
    }

    private fun bootCount(ctx: Context) =
        runCatching { Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(0)

    private fun stop(ctx: Context, store: Store) {
        if (store.leaveProxKey == null && store.nextLeavePoll == 0L) return
        val lm = ctx.getSystemService(LocationManager::class.java)
        runCatching { lm.removeProximityAlert(exitPi(ctx)) }
        runCatching { lm.removeUpdates(fixPi(ctx)) }
        ctx.getSystemService(AlarmManager::class.java).cancel(pollPi(ctx))
        store.leaveProxKey = null
        store.nextLeavePoll = 0
    }

    /** Geofence meldet „verlassen“: mit einer Messung bestätigen (Geofence-Ränder springen). */
    fun onExit(ctx: Context) {
        if (!watching(Store(ctx))) return
        EventLog.add(ctx, "Ausloggen-Geofence: verlassen")
        val fresh = Detector.lastFreshLocation(ctx, FRESH_MS)
        if (fresh != null) onFix(ctx, fresh, "Geofence") else requestFix(ctx)
    }

    /** Prüf-Alarm alle 15 Min. */
    fun onPoll(ctx: Context) {
        val store = Store(ctx)
        store.nextLeavePoll = 0
        if (watching(store)) {
            val fresh = Detector.lastFreshLocation(ctx, FRESH_MS)
            if (fresh != null) onFix(ctx, fresh, "15-Min-Prüfung") else requestFix(ctx)
        }
        Scheduler.planAll(ctx)
    }

    /** Eine Messung ist da: Mittelpunkt festlegen (falls noch offen/vorläufig) oder prüfen. */
    fun onFix(ctx: Context, loc: Location, source: String = "Messung") {
        val lm = ctx.getSystemService(LocationManager::class.java)
        runCatching { lm.removeUpdates(fixPi(ctx)) }
        val store = Store(ctx)
        if (!watching(store)) return
        val fix = loc.toFix()
        val a = store.leaveAnchor
        if (a == null || a.provisional) {
            if (LeaveLogic.usableAsAnchor(fix)) {
                setAnchor(ctx, store, fix, provisional = false, "Einlogg-Ort (${loc.provider})")
                Scheduler.planAll(ctx)
                return
            }
        }
        if (a == null) {
            EventLog.add(ctx, "Ausloggen-Erinnerung: Standort zu ungenau (±${fix.accuracy.toInt()} m), warte")
            return
        }
        val d = LeaveLogic.distance(a.lat, a.lon, fix.lat, fix.lon)
        val away = LeaveLogic.isAway(d, fix.accuracy, a.radiusM)
        EventLog.add(ctx, "Ausloggen-Prüfung ($source): ${d.toInt()} m (±${fix.accuracy.toInt()} m), Radius ${a.radiusM} m" + if (away) " → WEG" else "")
        if (away) warn(ctx, store)
    }

    private fun warn(ctx: Context, store: Store) {
        store.leaveWarned = true
        show(ctx)
        Scheduler.planAll(ctx)
    }

    fun ensureChannel(ctx: Context) {
        val channel = NotificationChannel(CHANNEL, "Ausloggen", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Erinnerung, wenn du den Ort des Einloggens verlässt und noch eingeloggt bist"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
        }
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Wie [Notifier]: `cancel` + `notify`, nicht `ongoing`, Antippen öffnet die Auswahl. */
    @SuppressLint("MissingPermission")
    fun show(ctx: Context) {
        ensureChannel(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) {
            EventLog.add(ctx, "Ausloggen-Meldung NICHT gezeigt: Benachrichtigungen aus")
            return
        }
        val open = PendingIntent.getActivity(
            ctx, 3,
            Intent(ctx, ZeusActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stempel)
            .setContentTitle("Noch eingeloggt")
            .setContentText("Du bist vom Ort des Einloggens weg – ausloggen nicht vergessen.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setOngoing(false)
            .setContentIntent(open)
            .build()
        nm.cancel(ID)
        nm.notify(ID, n)
        EventLog.add(ctx, "Ausloggen-Meldung gezeigt")
    }

    fun cancelNotification(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID)
}

/** Geofence, Messung und Prüf-Alarm der Ausloggen-Erinnerung. */
class LeaveReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        thread {
            try {
                when (intent.action) {
                    LeaveWatch.ACTION_EXIT ->
                        if (!intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, true)) LeaveWatch.onExit(ctx)
                    LeaveWatch.ACTION_FIX ->
                        IntentCompat.getParcelableExtra(intent, LocationManager.KEY_LOCATION_CHANGED, Location::class.java)
                            ?.let { LeaveWatch.onFix(ctx, it) }
                    LeaveWatch.ACTION_POLL -> LeaveWatch.onPoll(ctx)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

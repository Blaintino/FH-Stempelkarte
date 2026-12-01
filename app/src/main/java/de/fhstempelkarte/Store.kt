package de.fhstempelkarte

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/** Einstellungen (vom Nutzer gesetzt). */
data class Config(
    val window: WindowConfig = WindowConfig(),
    val lat: Double? = null,
    val lon: Double? = null,
    val radiusM: Int = 200,
    val ssids: List<String> = emptyList(),
    val useLocation: Boolean = true,
    val useWifi: Boolean = true,
    val zeusPackage: String? = null,
    val colorOut: Int = COLOR_OUT,
    val colorIn: Int = COLOR_IN,
    /** Eigene Farbe für den Sperrbildschirm; null = wie Startbildschirm. */
    val colorOutLock: Int? = null,
    val colorInLock: Int? = null,
    val onHome: Boolean = true,
    val onLock: Boolean = true,
    /** Akzentfarbe im Kartei Launcher setzen ([KarteiAkzent]); Farben frei gewählt. */
    val karteiAkzent: Boolean = false,
    val karteiOut: Int = KARTEI_OUT,
    val karteiIn: Int = KARTEI_IN,
    /** Zweite Meldung „Transponder aufladen“ beim Auslösen ([Transponder]). */
    val transponderOn: Boolean = true,
    /** Erzeugten „Eingeloggt“-Hintergrund regelmäßig abwandeln ([WallpaperVariant]). */
    val varyIn: Boolean = true,
    /** Ausloggen-Erinnerung beim Verlassen des Einlogg-Orts ([LeaveWatch]). */
    val leaveOn: Boolean = true,
) {
    val hasLocation get() = lat != null && lon != null

    /** Standort-Erkennung eingeschaltet und FH-Position gesetzt. */
    val locationActive get() = useLocation && hasLocation

    /** WLAN-Erkennung eingeschaltet und mindestens eine SSID eingetragen. */
    val wifiActive get() = useWifi && ssids.isNotEmpty()

    companion object {
        const val COLOR_OUT = 0xFFC62828.toInt()
        const val COLOR_IN = 0xFF2E7D32.toInt()
        const val KARTEI_OUT = 0xFFFF7043.toInt()
        const val KARTEI_IN = 0xFF66BB6A.toInt()
    }
}

/**
 * Alles in SharedPreferences, geschrieben mit commit() statt apply(): Receiver-Prozesse können
 * direkt danach sterben. Laufzeit-Zustand und Einstellungen werden getrennt geschrieben, damit
 * die Oberfläche mit veralteter Kopie nie einen gerade ausgelösten Zustand überschreibt.
 */
class Store(ctx: Context) {
    private val p: SharedPreferences =
        ctx.applicationContext.getSharedPreferences("stempel", Context.MODE_PRIVATE)

    @SuppressLint("ApplySharedPref")
    private fun put(block: SharedPreferences.Editor.() -> Unit) {
        p.edit().apply(block).commit()
        version.value = version.value + 1
    }

    var state: StempelState
        get() = runCatching { StempelState.valueOf(p.getString(K_STATE, null)!!) }
            .getOrDefault(StempelState.NEUTRAL)
        set(v) = put { putString(K_STATE, v.name) }

    /** Zeitpunkt (ms) des letzten Zustandswechsels, 0 = unbekannt (vor dieser Version). */
    var stateSince: Long
        get() = p.getLong(K_SINCE, 0)
        set(v) = put { putLong(K_SINCE, v) }

    /** Abgeschlossene Arbeitszeit des gespeicherten Tages ([WorkTime]). */
    var workDay: WorkTime.Day
        get() = WorkTime.Day(
            p.getString(K_WORK_DAY, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            p.getLong(K_WORK_MS, 0),
            p.getLong(K_WORK_BREAK, 0),
            p.getLong(K_WORK_LAST_END, 0),
        )
        set(v) = put {
            putString(K_WORK_DAY, v.day?.toString())
            putLong(K_WORK_MS, v.closedMs)
            putLong(K_WORK_BREAK, v.breakMs)
            putLong(K_WORK_LAST_END, v.lastEnd)
        }

    var lastTriggerDay: LocalDate?
        get() = p.getString(K_LAST_DAY, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        set(v) = put { putString(K_LAST_DAY, v?.toString()) }

    /** Für die Anzeige: wann und wodurch zuletzt ausgelöst. */
    var lastTriggerInfo: String?
        get() = p.getString(K_LAST_INFO, null)
        set(v) = put { putString(K_LAST_INFO, v) }

    /** Ende der laufenden Erkennung (0 = keine). */
    var detectingUntil: Long
        get() = p.getLong(K_DETECTING, 0)
        set(v) = put { putLong(K_DETECTING, v) }

    /** Zuletzt geplanter Fensterbeginn, nur damit das Protokoll Änderungen vermerkt. */
    var plannedStart: Long
        get() = p.getLong("plannedStart", 0)
        set(v) = put { putLong("plannedStart", v) }

    /** Seed der aktuellen Abwandlung des „Eingeloggt“-Hintergrunds ([WallpaperVariant]). */
    var variantSeed: Long
        get() = p.getLong("variantSeed", 0)
        set(v) = put { putLong("variantSeed", v) }

    /** Geplanter nächster Wechsel der Abwandlung (ms, 0 = keiner). */
    var nextVary: Long
        get() = p.getLong("nextVary", 0)
        set(v) = put { putLong("nextVary", v) }

    /** Mittelpunkt der Ausloggen-Erinnerung; [provisional] = FH-Standort, bis eine Messung kommt. */
    data class LeaveAnchor(val lat: Double, val lon: Double, val radiusM: Int, val provisional: Boolean)

    var leaveAnchor: LeaveAnchor?
        get() {
            val lat = p.getString("leaveLat", null)?.toDoubleOrNull() ?: return null
            val lon = p.getString("leaveLon", null)?.toDoubleOrNull() ?: return null
            return LeaveAnchor(lat, lon, p.getInt("leaveRadius", 200), p.getBoolean("leaveProvisional", false))
        }
        set(v) = put {
            if (v == null) {
                remove("leaveLat")
                remove("leaveLon")
            } else {
                putString("leaveLat", v.lat.toString())
                putString("leaveLon", v.lon.toString())
                putInt("leaveRadius", v.radiusM)
                putBoolean("leaveProvisional", v.provisional)
            }
        }

    /** Ausloggen-Meldung für diese Sitzung schon gezeigt. */
    var leaveWarned: Boolean
        get() = p.getBoolean("leaveWarned", false)
        set(v) = put { putBoolean("leaveWarned", v) }

    /** Nächster Prüf-Alarm der Ausloggen-Erinnerung (ms, 0 = keiner). */
    var nextLeavePoll: Long
        get() = p.getLong("nextLeavePoll", 0)
        set(v) = put { putLong("nextLeavePoll", v) }

    /** Wofür der Geofence angemeldet ist (Mittelpunkt + Systemstart), null = nicht angemeldet. */
    var leaveProxKey: String?
        get() = p.getString("leaveProxKey", null)
        set(v) = put { putString("leaveProxKey", v) }

    var config: Config
        get() = Config(
            window = WindowConfig(
                p.getInt("start", 7 * 60),
                p.getInt("end", 9 * 60),
                p.getInt("days", WindowConfig.WORKDAYS),
            ),
            lat = p.getString("lat", null)?.toDoubleOrNull(),
            lon = p.getString("lon", null)?.toDoubleOrNull(),
            radiusM = p.getInt("radius", 200),
            ssids = p.getString("ssids", "")!!.split('\n').filter { it.isNotBlank() },
            useLocation = p.getBoolean("useLocation", true),
            useWifi = p.getBoolean("useWifi", true),
            zeusPackage = p.getString("zeus", null),
            colorOut = p.getInt("colorOut", Config.COLOR_OUT),
            colorIn = p.getInt("colorIn", Config.COLOR_IN),
            colorOutLock = if (p.contains("colorOutLock")) p.getInt("colorOutLock", 0) else null,
            colorInLock = if (p.contains("colorInLock")) p.getInt("colorInLock", 0) else null,
            onHome = p.getBoolean("onHome", true),
            onLock = p.getBoolean("onLock", true),
            karteiAkzent = p.getBoolean("karteiAkzent", false),
            karteiOut = p.getInt("karteiOut", Config.KARTEI_OUT),
            karteiIn = p.getInt("karteiIn", Config.KARTEI_IN),
            transponderOn = p.getBoolean("transponderOn", true),
            varyIn = p.getBoolean("varyIn", true),
            leaveOn = p.getBoolean("leaveOn", true),
        )
        set(c) = put {
            putInt("start", c.window.startMinute)
            putInt("end", c.window.endMinute)
            putInt("days", c.window.weekdayMask)
            putString("lat", c.lat?.toString())
            putString("lon", c.lon?.toString())
            putInt("radius", c.radiusM)
            putString("ssids", c.ssids.joinToString("\n"))
            putBoolean("useLocation", c.useLocation)
            putBoolean("useWifi", c.useWifi)
            putString("zeus", c.zeusPackage)
            putInt("colorOut", c.colorOut)
            putInt("colorIn", c.colorIn)
            c.colorOutLock?.let { putInt("colorOutLock", it) } ?: remove("colorOutLock")
            c.colorInLock?.let { putInt("colorInLock", it) } ?: remove("colorInLock")
            putBoolean("onHome", c.onHome)
            putBoolean("onLock", c.onLock)
            putBoolean("karteiAkzent", c.karteiAkzent)
            putInt("karteiOut", c.karteiOut)
            putInt("karteiIn", c.karteiIn)
            putBoolean("transponderOn", c.transponderOn)
            putBoolean("varyIn", c.varyIn)
            putBoolean("leaveOn", c.leaveOn)
        }

    fun update(change: (Config) -> Config) {
        config = change(config)
    }

    companion object {
        private const val K_STATE = "state"
        private const val K_SINCE = "stateSince"
        private const val K_WORK_DAY = "workDay"
        private const val K_WORK_MS = "workClosedMs"
        private const val K_WORK_BREAK = "workBreakMs"
        private const val K_WORK_LAST_END = "workLastEnd"
        private const val K_LAST_DAY = "lastTriggerDay"
        private const val K_LAST_INFO = "lastTriggerInfo"
        private const val K_DETECTING = "detectingUntil"

        /** Zählt jede Änderung hoch, damit die Oberfläche neu liest. */
        val version = MutableStateFlow(0)
    }
}

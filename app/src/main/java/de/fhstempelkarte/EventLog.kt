package de.fhstempelkarte

import android.content.Context
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Kleine Textdatei mit Zeitstempel je Zeile, höchstens [max] Zeilen, neueste zuletzt. */
open class LogFile(private val name: String, private val max: Int) {
    private val format = DateTimeFormatter.ofPattern("dd.MM. HH:mm:ss")

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, name)

    @Synchronized
    fun add(ctx: Context, msg: String) {
        runCatching {
            val f = file(ctx)
            val lines = (if (f.exists()) f.readLines() else emptyList()) +
                "${ZonedDateTime.now().format(format)}  $msg"
            f.writeText(lines.takeLast(max).joinToString("\n", postfix = "\n"))
        }
    }

    /** Neueste zuerst. */
    @Synchronized
    fun read(ctx: Context): List<String> =
        runCatching { file(ctx).readLines().filter { it.isNotBlank() }.reversed() }.getOrDefault(emptyList())

    @Synchronized
    fun clear(ctx: Context) {
        file(ctx).delete()
    }
}

/**
 * Kleines Protokoll der Hintergrund-Ereignisse (Alarme, WLAN-/Standort-Meldungen, Auslösen),
 * sichtbar in der Prüfliste. Zur Fehlersuche ohne USB: der Nutzer installiert über Obtainium.
 */
object EventLog : LogFile("protokoll.txt", 300)

/**
 * Nur die Auslösungen der Einloggen-Erinnerung mit Momentaufnahme (WLAN samt BSSID, Standort,
 * Entfernung zur FH) – Wunsch des Nutzers (2026-12-04) nach zwei Fehlauslösungen unterwegs.
 * Eigene Datei, damit sie nicht vom laufenden Protokoll verdrängt wird.
 */
object TriggerLog : LogFile("ausloesungen.txt", 100)

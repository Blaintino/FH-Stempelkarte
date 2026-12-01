package de.fhstempelkarte

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Regeln der Ausloggen-Erinnerung ([LeaveWatch]), ohne Android, getestet (`LeaveLogicTest`).
 * Um den Ort des Einloggens liegt ein Kreis; wer ihn sicher verlassen hat, wird erinnert.
 */
object LeaveLogic {

    /** Ein Ort mit Genauigkeit (m). */
    data class Fix(val lat: Double, val lon: Double, val accuracy: Float)

    /** Mindestradius; der FH-Radius aus den Einstellungen gilt, wenn er größer ist. */
    const val MIN_RADIUS_M = 150

    /** Ungenauere Standorte taugen nicht als Mittelpunkt (Netzwerk-Ortung in Gebäuden: oft 500 m+). */
    const val MAX_ANCHOR_ACCURACY_M = 300f

    /** Noch ungenauere Messungen werden zum Prüfen gar nicht verwendet. */
    const val MAX_CHECK_ACCURACY_M = 1000f

    fun usableAsAnchor(fix: Fix) = fix.accuracy in 0f..MAX_ANCHOR_ACCURACY_M

    /** Radius um den Mittelpunkt: FH-Radius (mind. [MIN_RADIUS_M]) plus Ungenauigkeit des Mittelpunkts. */
    fun radius(configRadiusM: Int, anchorAccuracy: Float): Int =
        maxOf(configRadiusM, MIN_RADIUS_M) + anchorAccuracy.coerceIn(0f, MAX_ANCHOR_ACCURACY_M).toInt()

    /**
     * Sicher weg: auch wenn die Messung um ihre ganze Ungenauigkeit zu weit liegt, ist sie noch
     * außerhalb. Sehr ungenaue Messungen zählen nie (lieber eine Prüfung später erinnern als falsch).
     */
    fun isAway(distanceM: Double, fixAccuracy: Float, radiusM: Int): Boolean =
        fixAccuracy in 0f..MAX_CHECK_ACCURACY_M && distanceM - fixAccuracy > radiusM

    /** Entfernung in Metern (Haversine; für ein paar hundert Meter genau genug). */
    fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = p2 - p1
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2).pow(2) + cos(p1) * cos(p2) * sin(dl / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}

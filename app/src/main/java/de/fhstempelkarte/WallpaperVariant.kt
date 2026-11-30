package de.fhstempelkarte

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zufällige Abwandlung des erzeugten „Eingeloggt“-Hintergrunds (Wunsch des Nutzers, 2026-11-29:
 * an den immer gleichen grünen Hintergrund gewöhnt man sich und vergisst das Ausloggen).
 * Text, Farbton und Anordnung wechseln; Grün bleibt Grün. Alles aus einem [seed] abgeleitet,
 * damit Vorschau und gesetzter Hintergrund übereinstimmen. Ohne Android, getestet
 * (`WallpaperVariantTest`: nie abgeschnittener Text, Kontrast nie schlechter als die gewählte Farbe).
 */
object WallpaperVariant {

    /** Feste Texte; dazu, wenn bekannt, „EINGELOGGT SEIT 7:42“ ([sinceText]). Nur Großbuchstaben. */
    val TEXTS = listOf(
        "EINGELOGGT",
        "NOCH\nEINGELOGGT",
        "AUSLOGGEN\nNICHT\nVERGESSEN",
        "SCHON\nAUSGELOGGT?",
        "ZEUS:\nEINGELOGGT",
        "VOR DEM GEHEN\nAUSLOGGEN",
        "FEIERABEND?\nERST\nAUSLOGGEN",
        "DU BIST\nEINGELOGGT",
    )

    fun sinceText(hhmm: String) = "EINGELOGGT\nSEIT $hhmm"

    /** Seitenrand und senkrechter Bereich für den Text (oben Uhr/Datum der Sperre, unten Schnellzugriffe). */
    const val MARGIN_X = 0.06f
    const val BAND_TOP = 0.30f
    const val BAND_BOTTOM = 0.86f
    const val MAX_ANGLE = 8f
    private const val HUE_SHIFT = 15f

    /** Mindestkontrast zu weißer Schrift (WCAG AA); schlechter als die gewählte Farbe wird es nie. */
    const val MIN_CONTRAST = 4.5

    /**
     * [colorTop]/[colorBottom]: senkrechter Verlauf (gleich = einfarbig). [sizeFactor]: Anteil der
     * größtmöglichen Schrift. [posX]/[posY]: Lage im noch freien Bereich (0 = links/oben, 1 = rechts/unten).
     */
    data class Variant(
        val text: String,
        val colorTop: Int,
        val colorBottom: Int,
        val angleDeg: Float,
        val sizeFactor: Float,
        val posX: Float,
        val posY: Float,
    )

    fun texts(since: String?) = if (since == null) TEXTS else TEXTS + sinceText(since)

    fun textIndex(seed: Long, since: String?) = Random(seed).nextInt(texts(since).size)

    fun pick(seed: Long, base: Int, since: String?): Variant {
        val r = Random(seed)
        val list = texts(since)
        val text = list[r.nextInt(list.size)]
        val top = shade(base, r)
        val bottom = if (r.nextBoolean()) top else shade(base, r)
        return Variant(
            text = text,
            colorTop = top,
            colorBottom = bottom,
            angleDeg = (r.nextFloat() * 2 - 1) * MAX_ANGLE,
            sizeFactor = 0.65f + r.nextFloat() * 0.35f,
            posX = r.nextFloat(),
            posY = r.nextFloat(),
        )
    }

    /** Neuer Seed, dessen Text sich vom bisherigen unterscheidet. */
    fun nextSeed(previous: Long, since: String?, random: Random = Random.Default): Long {
        val old = textIndex(previous, since)
        var seed = random.nextLong()
        repeat(50) {
            if (seed != previous && textIndex(seed, since) != old) return seed
            seed = random.nextLong()
        }
        return seed
    }

    // ---- Farbe ----

    /** Abgewandelter Farbton von [base]: Ton ±15°, Sättigung und Helligkeit etwas anders. */
    fun shade(base: Int, r: Random): Int {
        val (h, s, v) = toHsv(base)
        val nh = (h + (r.nextFloat() * 2 - 1) * HUE_SHIFT + 360f) % 360f
        val ns = (s * (0.8f + r.nextFloat() * 0.35f)).coerceIn(0f, 1f)
        var nv = (v * (0.75f + r.nextFloat() * 0.4f)).coerceIn(0f, 1f)
        val need = min(MIN_CONTRAST, contrastWithWhite(base))
        var c = fromHsv(nh, ns, nv)
        while (contrastWithWhite(c) < need && nv > 0f) {
            nv = max(0f, nv - 0.03f)
            c = fromHsv(nh, ns, nv)
        }
        return c
    }

    fun toHsv(color: Int): Triple<Float, Float, Float> {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        val h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }.let { if (it < 0) it + 360f else it }
        val s = if (mx == 0f) 0f else d / mx
        return Triple(h, s, mx)
    }

    /** Deckende Farbe aus Ton (0–360), Sättigung und Helligkeit (0–1). */
    fun fromHsv(h: Float, s: Float, v: Float): Int {
        val c = v * s
        val x = c * (1 - abs((h / 60f) % 2f - 1))
        val m = v - c
        val (r, g, b) = when ((h / 60f).toInt().coerceIn(0, 5)) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun ch(f: Float) = ((f + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    fun luminance(color: Int): Double {
        fun lin(c: Int): Double {
            val f = c / 255.0
            return if (f <= 0.03928) f / 12.92 else ((f + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(color shr 16 and 0xFF) + 0.7152 * lin(color shr 8 and 0xFF) + 0.0722 * lin(color and 0xFF)
    }

    fun contrastWithWhite(color: Int) = 1.05 / (luminance(color) + 0.05)

    // ---- Anordnung ----

    /**
     * Platzierter Text: um ([centerX], [centerY]) um [angleDeg] gedreht; Zeile i mit Grundlinie bei
     * `centerY + baselineOffsets[i]` (vor der Drehung), waagerecht mittig.
     */
    data class Placed(
        val textSize: Float,
        val lines: List<String>,
        val centerX: Float,
        val centerY: Float,
        val angleDeg: Float,
        val baselineOffsets: List<Float>,
    )

    /** Platz pro Zeile: Grundlinie bei 1,0 × Schriftgröße, darunter 0,2 für Unterlängen. */
    const val LINE_HEIGHT = 1.2f

    /**
     * Ordnet [v] auf einem [width]×[height]-Bild an. [measure]: Breite einer Zeile bei einer
     * Schriftgröße (in der App `Paint.measureText`). Die Größe wird so gewählt, dass der gedrehte
     * Textblock samt Rand ganz im Bild und im Band [BAND_TOP]–[BAND_BOTTOM] liegt.
     */
    fun layout(width: Int, height: Int, v: Variant, measure: (String, Float) -> Float): Placed {
        val lines = v.text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(" ") }
        val rad = abs(v.angleDeg) * PI.toFloat() / 180f
        val cs = cos(rad)
        val sn = sin(rad)
        val availW = width * (1 - 2 * MARGIN_X)
        val bandTop = height * BAND_TOP
        val bandH = height * (BAND_BOTTOM - BAND_TOP)
        val n = lines.size

        fun blockW(size: Float) = lines.maxOf { measure(it, size) }
        fun rotW(size: Float) = blockW(size) * cs + n * LINE_HEIGHT * size * sn
        fun rotH(size: Float) = blockW(size) * sn + n * LINE_HEIGHT * size * cs

        // Breite wächst (nahezu) linear mit der Schriftgröße: aus einer Messung hochrechnen …
        val probe = 100f
        val k = blockW(probe) / probe
        val maxSize = minOf(
            availW / (k * cs + n * LINE_HEIGHT * sn),
            bandH / (k * sn + n * LINE_HEIGHT * cs),
            width * 0.2f,
        )
        var size = maxSize * v.sizeFactor.coerceIn(0.1f, 1f)
        // … und mit der echten Messung nachprüfen (Rundung, Kerning).
        while (size > 1f && (rotW(size) > availW || rotH(size) > bandH)) size *= 0.97f

        val rw = rotW(size)
        val rh = rotH(size)
        val minX = width * MARGIN_X + rw / 2
        val maxX = width * (1 - MARGIN_X) - rw / 2
        val minY = bandTop + rh / 2
        val maxY = bandTop + bandH - rh / 2
        val cx = minX + (maxX - minX).coerceAtLeast(0f) * v.posX.coerceIn(0f, 1f)
        val cy = minY + (maxY - minY).coerceAtLeast(0f) * v.posY.coerceIn(0f, 1f)
        val blockTop = -n * LINE_HEIGHT * size / 2
        val baselines = lines.indices.map { blockTop + LINE_HEIGHT * size * it + size }
        return Placed(size, lines, cx, cy, v.angleDeg, baselines)
    }
}

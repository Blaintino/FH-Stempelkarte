package de.fhstempelkarte

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class WallpaperVariantTest {

    /**
     * Großzügige Breite fetter Großbuchstaben (breiter als Roboto Bold, „W“/„M“ extra breit),
     * damit der Test auch hält, wenn die echte Schrift etwas breiter ist als geschätzt.
     */
    private val measure: (String, Float) -> Float = { s, size ->
        s.sumOf { c ->
            when (c) {
                'W', 'M' -> 1.0
                ' ', ':', '?', '.' -> 0.4
                else -> 0.78
            }
        }.toFloat() * size
    }

    private val sizes = listOf(1080 to 2400, 1440 to 3120, 720 to 1280, 1080 to 1920, 1812 to 2176, 108 to 240)
    private val bases = listOf(Config.COLOR_IN, 0xFF1B5E20.toInt(), 0xFF43A047.toInt(), 0xFF00897B.toInt(), 0xFFA5D6A7.toInt())

    /** Ecken jeder Zeile (Grundlinie − 1,0 bis + 0,2 Schriftgröße) gedreht – alle müssen im Rand liegen. */
    private fun assertInside(w: Int, h: Int, p: WallpaperVariant.Placed, what: String) {
        val rad = p.angleDeg * PI / 180
        val left = w * WallpaperVariant.MARGIN_X - 0.5
        val right = w * (1 - WallpaperVariant.MARGIN_X) + 0.5
        val top = h * WallpaperVariant.BAND_TOP - 0.5
        val bottom = h * WallpaperVariant.BAND_BOTTOM + 0.5
        p.lines.forEachIndexed { i, line ->
            val half = measure(line, p.textSize) / 2.0
            val y0 = p.baselineOffsets[i] - p.textSize.toDouble()
            val y1 = p.baselineOffsets[i] + 0.2 * p.textSize
            for (x in listOf(-half, half)) for (y in listOf(y0, y1)) {
                val rx = p.centerX + x * cos(rad) - y * sin(rad)
                val ry = p.centerY + x * sin(rad) + y * cos(rad)
                assertTrue("$what: x=$rx außerhalb ($line)", rx in left..right)
                assertTrue("$what: y=$ry außerhalb ($line)", ry in top..bottom)
            }
        }
    }

    @Test
    fun textNieAbgeschnitten() {
        for ((w, h) in sizes) for (seed in 0L until 3000L) {
            val v = WallpaperVariant.pick(seed, Config.COLOR_IN, "23:59")
            val p = WallpaperVariant.layout(w, h, v, measure)
            assertInside(w, h, p, "${w}x$h seed $seed")
        }
    }

    @Test
    fun jederTextInExtremlagen() {
        // Alle Texte mit größter Schrift, größtem Winkel (beide Richtungen) und allen Ecken.
        for ((w, h) in sizes) for (text in WallpaperVariant.texts("23:59")) {
            for (angle in listOf(-WallpaperVariant.MAX_ANGLE, 0f, WallpaperVariant.MAX_ANGLE)) {
                for (px in listOf(0f, 1f)) for (py in listOf(0f, 1f)) {
                    val v = WallpaperVariant.Variant(text, 0, 0, angle, 1f, px, py)
                    assertInside(w, h, WallpaperVariant.layout(w, h, v, measure), "${w}x$h „$text“ $angle°")
                }
            }
        }
    }

    @Test
    fun schriftBleibtLesbar() {
        for ((w, h) in sizes) for (seed in 0L until 500L) {
            val p = WallpaperVariant.layout(w, h, WallpaperVariant.pick(seed, Config.COLOR_IN, "7:42"), measure)
            assertTrue("${w}x$h seed $seed: ${p.textSize}", p.textSize >= w * 0.045f)
        }
    }

    @Test
    fun zeilenUntereinander() {
        val v = WallpaperVariant.Variant("AUSLOGGEN\nNICHT\nVERGESSEN", 0, 0, 0f, 1f, 0.5f, 0.5f)
        val p = WallpaperVariant.layout(1080, 2400, v, measure)
        assertEquals(listOf("AUSLOGGEN", "NICHT", "VERGESSEN"), p.lines)
        assertTrue(p.baselineOffsets.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun kontrastNieSchlechterAlsGewaehlt() {
        for (base in bases) {
            val need = minOf(WallpaperVariant.MIN_CONTRAST, WallpaperVariant.contrastWithWhite(base))
            for (seed in 0L until 2000L) {
                val v = WallpaperVariant.pick(seed, base, null)
                for (c in listOf(v.colorTop, v.colorBottom)) {
                    assertTrue("Basis ${Integer.toHexString(base)} seed $seed", WallpaperVariant.contrastWithWhite(c) >= need - 1e-9)
                    assertEquals("deckend", 0xFF, c ushr 24)
                }
            }
        }
    }

    @Test
    fun gruenBleibtGruen() {
        val (baseHue, _, _) = WallpaperVariant.toHsv(Config.COLOR_IN)
        for (seed in 0L until 2000L) {
            val v = WallpaperVariant.pick(seed, Config.COLOR_IN, null)
            val (hue, _, _) = WallpaperVariant.toHsv(v.colorTop)
            assertTrue("seed $seed: $hue", kotlin.math.abs(hue - baseHue) <= 16f)
        }
    }

    @Test
    fun hsvHinUndZurueck() {
        for (c in bases + listOf(0xFFFF0000.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF123456.toInt())) {
            val (h, s, v) = WallpaperVariant.toHsv(c)
            assertEquals(Integer.toHexString(c), c, WallpaperVariant.fromHsv(h, s, v))
        }
    }

    @Test
    fun gleicherSeedGleichesBild() {
        assertEquals(
            WallpaperVariant.pick(42, Config.COLOR_IN, "8:00"),
            WallpaperVariant.pick(42, Config.COLOR_IN, "8:00"),
        )
    }

    @Test
    fun abwechslung() {
        // Neuer Seed: anderer Text als zuvor; über viele Wechsel kommen alle Texte und verschiedene Farben vor.
        val r = Random(1)
        var seed = 0L
        val seenTexts = mutableSetOf<String>()
        val seenColors = mutableSetOf<Int>()
        repeat(300) {
            val next = WallpaperVariant.nextSeed(seed, "7:42", r)
            assertNotEquals(WallpaperVariant.textIndex(seed, "7:42"), WallpaperVariant.textIndex(next, "7:42"))
            seed = next
            val v = WallpaperVariant.pick(seed, Config.COLOR_IN, "7:42")
            seenTexts += v.text
            seenColors += v.colorTop
        }
        assertEquals(WallpaperVariant.texts("7:42").toSet(), seenTexts)
        assertTrue(seenColors.size > 50)
    }
}

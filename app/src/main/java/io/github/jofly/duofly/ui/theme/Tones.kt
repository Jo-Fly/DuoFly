package io.github.jofly.duofly.ui.theme

import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Farben aus Farbton und Buntheit (OKLCH) und empfundener Helligkeit (CIE L*, 0 bis 100).
 *
 * Der Kontrast zweier Farben hängt fast nur vom Abstand ihrer Helligkeit ab. Darum lässt sich die
 * Lesbarkeit einmal festlegen und gilt für die Farbtöne aller neun Sprachen.
 */
object Tones {
    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    fun argb(hue: Float, chroma: Float, tone: Float): Int {
        if (tone <= 0f) return BLACK
        if (tone >= 100f) return WHITE
        val luminance = if (tone > 8) ((tone + 16.0) / 116).pow(3) else tone / 903.3
        val angle = Math.toRadians(hue.toDouble())
        var c = chroma.toDouble()
        while (true) {
            val rgb = solve(luminance, c * cos(angle), c * sin(angle))
            // Zu bunt für den Bildschirm: Buntheit zurücknehmen, Farbton und Helligkeit behalten.
            if (c < 0.002 || rgb.all { it in -0.0005..1.0005 }) return pack(rgb)
            c *= 0.96
        }
    }

    /** Kontrast nach WCAG: 1 (gleich) bis 21 (Schwarz auf Weiß). */
    fun contrast(a: Int, b: Int): Double {
        val first = luminance(a)
        val second = luminance(b)
        return (max(first, second) + 0.05) / (min(first, second) + 0.05)
    }

    /** CIE L* einer Farbe. */
    fun toneOf(argb: Int): Float {
        val y = luminance(argb)
        return (if (y > 0.008856) 116 * cbrt(y) - 16 else y * 903.3).toFloat()
    }

    private fun solve(luminance: Double, a: Double, b: Double): DoubleArray {
        var low = 0.0
        var high = 1.0
        repeat(20) {
            val middle = (low + high) / 2
            if (luminance(linear(middle, a, b)) < luminance) low = middle else high = middle
        }
        return linear((low + high) / 2, a, b)
    }

    /** OKLab nach linearem sRGB (Björn Ottosson). */
    private fun linear(lightness: Double, a: Double, b: Double): DoubleArray {
        val l = (lightness + 0.3963377774 * a + 0.2158037573 * b).pow(3)
        val m = (lightness - 0.1055613458 * a - 0.0638541728 * b).pow(3)
        val s = (lightness - 0.0894841775 * a - 1.2914855480 * b).pow(3)
        return doubleArrayOf(
            4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
            -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
            -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s,
        )
    }

    private fun luminance(rgb: DoubleArray) = 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2]

    private fun luminance(argb: Int) = luminance(
        DoubleArray(3) { i ->
            val value = (argb shr (16 - 8 * i) and 0xFF) / 255.0
            if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        },
    )

    private fun pack(rgb: DoubleArray): Int = rgb.fold(0xFF) { packed, channel ->
        val value = channel.coerceIn(0.0, 1.0)
        val encoded = if (value <= 0.0031308) value * 12.92 else 1.055 * value.pow(1 / 2.4) - 0.055
        packed shl 8 or (encoded * 255).roundToInt()
    }
}

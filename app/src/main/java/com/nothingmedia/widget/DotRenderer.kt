package com.nothingmedia.widget

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Draws every widget element (pills, circles, dot-matrix text, icons, segmented bar)
 * straight onto Canvas bitmaps, so there is no font dependency at all.
 */
object DotRenderer {

    const val RED = 0xFFD71921.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val MUTED = 0x80FFFFFF.toInt()
    const val BAR_OFF = 0x33FFFFFF
    const val CARD_FILL = 0x73141414
    const val CARD_STROKE = 0x33FFFFFF

    enum class Icon { PLAY, PAUSE, PREV, NEXT }

    class Glyph(val w: Int, val rows: List<String>) {
        val blank: Boolean get() = rows.none { it.contains('1') }
    }

    // ---------------------------------------------------------------- glyph table (7 rows each)

    private val TABLE = """
A 01110 10001 10001 11111 10001 10001 10001
B 11110 10001 10001 11110 10001 10001 11110
C 01110 10001 10000 10000 10000 10001 01110
D 11110 10001 10001 10001 10001 10001 11110
E 11111 10000 10000 11110 10000 10000 11111
F 11111 10000 10000 11110 10000 10000 10000
G 01110 10001 10000 10111 10001 10001 01111
H 10001 10001 10001 11111 10001 10001 10001
I 01110 00100 00100 00100 00100 00100 01110
J 00111 00010 00010 00010 00010 10010 01100
K 10001 10010 10100 11000 10100 10010 10001
L 10000 10000 10000 10000 10000 10000 11111
M 10001 11011 10101 10101 10001 10001 10001
N 10001 11001 10101 10011 10001 10001 10001
O 01110 10001 10001 10001 10001 10001 01110
P 11110 10001 10001 11110 10000 10000 10000
Q 01110 10001 10001 10001 10101 10010 01101
R 11110 10001 10001 11110 10100 10010 10001
S 01111 10000 10000 01110 00001 00001 11110
T 11111 00100 00100 00100 00100 00100 00100
U 10001 10001 10001 10001 10001 10001 01110
V 10001 10001 10001 10001 10001 01010 00100
W 10001 10001 10001 10101 10101 11011 10001
X 10001 10001 01010 00100 01010 10001 10001
Y 10001 10001 01010 00100 00100 00100 00100
Z 11111 00001 00010 00100 01000 10000 11111
0 01110 10001 10011 10101 11001 10001 01110
1 00100 01100 00100 00100 00100 00100 01110
2 01110 10001 00001 00010 00100 01000 11111
3 11110 00001 00001 01110 00001 00001 11110
4 00010 00110 01010 10010 11111 00010 00010
5 11111 10000 11110 00001 00001 10001 01110
6 00110 01000 10000 11110 10001 10001 01110
7 11111 00001 00010 00100 01000 01000 01000
8 01110 10001 10001 01110 10001 10001 01110
9 01110 10001 10001 01111 00001 00010 01100
a 00000 00000 01110 00001 01111 10001 01111
b 10000 10000 10110 11001 10001 10001 11110
c 00000 00000 01110 10000 10000 10001 01110
d 00001 00001 01101 10011 10001 10001 01111
e 00000 00000 01110 10001 11111 10000 01110
f 00110 01001 01000 11100 01000 01000 01000
g 00000 01111 10001 10001 01111 00001 01110
h 10000 10000 10110 11001 10001 10001 10001
i 00100 00000 01100 00100 00100 00100 01110
j 00010 00000 00110 00010 00010 10010 01100
k 10000 10000 10010 10100 11000 10100 10010
l 01100 00100 00100 00100 00100 00100 01110
m 00000 00000 11010 10101 10101 10001 10001
n 00000 00000 10110 11001 10001 10001 10001
o 00000 00000 01110 10001 10001 10001 01110
p 00000 00000 11110 10001 11110 10000 10000
q 00000 00000 01101 10011 01111 00001 00001
r 00000 00000 10110 11001 10000 10000 10000
s 00000 00000 01110 10000 01110 00001 11110
t 01000 01000 11100 01000 01000 01001 00110
u 00000 00000 10001 10001 10001 10011 01101
v 00000 00000 10001 10001 10001 01010 00100
w 00000 00000 10001 10001 10101 10101 01010
x 00000 00000 10001 01010 00100 01010 10001
y 00000 00000 10001 10001 01111 00001 01110
z 00000 00000 11111 00010 00100 01000 11111
. 00 00 00 00 00 11 11
, 00 00 00 00 11 01 10
: 00 11 11 00 11 11 00
! 1 1 1 1 1 0 1
' 1 1 0 0 0 0 0
- 000 000 000 111 000 000 000
( 001 010 100 100 100 010 001
) 100 010 001 001 001 010 100
& 01100 10010 10100 01000 10101 10010 01101
? 01110 10001 00001 00010 00100 00000 00100
/ 00001 00001 00010 00100 01000 10000 10000
_ 00000 00000 00000 00000 00000 00000 11111
+ 00000 00100 00100 11111 00100 00100 00000
* 00000 00100 10101 01110 10101 00100 00000
# 01010 01010 11111 01010 11111 01010 01010
"""

    private val GLYPHS: Map<Int, Glyph> by lazy {
        val m = HashMap<Int, Glyph>()
        val ws = Regex("\\s+")
        TABLE.lineSequence().forEach { line ->
            val t = line.trim().split(ws)
            if (t.size == 8) m[t[0][0].code] = Glyph(t[1].length, t.subList(1, 8))
        }
        m[' '.code] = Glyph(3, List(7) { "000" })
        m
    }

    private val fallbackCache = ConcurrentHashMap<Int, Glyph>()

    /** Any character outside the table (Hindi, CJK, emoji...) is rasterised by the system font and sampled into a 7x7 dot grid. */
    private fun fallback(cp: Int): Glyph = fallbackCache.getOrPut(cp) {
        val n = 7
        val s = 4
        val side = n * s
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = side * 0.92f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val fm = p.fontMetrics
        cv.drawText(String(Character.toChars(cp)), side / 2f, side / 2f - (fm.ascent + fm.descent) / 2f, p)
        val px = IntArray(side * side)
        bmp.getPixels(px, 0, side, 0, 0, side, side)
        bmp.recycle()
        val rows = List(n) { r ->
            buildString {
                for (k in 0 until n) {
                    var sum = 0
                    for (yy in 0 until s) for (xx in 0 until s) {
                        sum += Color.alpha(px[(r * s + yy) * side + k * s + xx])
                    }
                    append(if (sum * 100 > 255 * s * s * 30) '1' else '0')
                }
            }
        }
        Glyph(n, rows)
    }

    private fun glyphFor(cp: Int): Glyph = GLYPHS[cp] ?: fallback(cp)

    fun cols(g: List<Glyph>): Int = if (g.isEmpty()) 0 else g.sumOf { it.w } + g.size - 1

    /** Converts text to glyphs, ellipsizing with "..." so it fits in [maxCols] dot columns. */
    fun layout(text: String, maxCols: Int): List<Glyph> {
        val all = ArrayList<Glyph>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            all.add(glyphFor(cp))
            i += Character.charCount(cp)
        }
        if (cols(all) <= maxCols) return all
        val dot = glyphFor('.'.code)
        val ell = listOf(dot, dot, dot)
        val out = ArrayList<Glyph>(all)
        while (out.isNotEmpty() && cols(out + ell) > maxCols) out.removeAt(out.lastIndex)
        while (out.isNotEmpty() && out.last().blank) out.removeAt(out.lastIndex)
        val result = out + ell
        return if (cols(result) <= maxCols) result else emptyList()
    }

    private fun drawText(c: Canvas, g: List<Glyph>, x: Float, y: Float, cell: Float, color: Int, p: Paint) {
        p.style = Paint.Style.FILL
        p.color = color
        var cx = x
        for (gl in g) {
            for (r in 0 until 7) {
                val row = gl.rows[r]
                for (k in row.indices) {
                    if (row[k] == '1') c.drawCircle(cx + (k + 0.5f) * cell, y + (r + 0.5f) * cell, cell * 0.42f, p)
                }
            }
            cx += (gl.w + 1) * cell
        }
    }

    // ---------------------------------------------------------------- icon patterns

    private val PAUSE = List(9) { "###.###" }
    private val PLAY = List(9) { i -> "#".repeat(5 - abs(i - 4)).padEnd(5, '.') }
    private val PREV = List(9) { i ->
        val k = abs(i - 4)
        CharArray(6) { '.' }.also { it[k] = '#'; it[k + 1] = '#' }.concatToString()
    }
    private val NEXT = PREV.map { it.reversed() }

    private fun patternFor(icon: Icon): List<String> = when (icon) {
        Icon.PLAY -> PLAY
        Icon.PAUSE -> PAUSE
        Icon.PREV -> PREV
        Icon.NEXT -> NEXT
    }

    // ---------------------------------------------------------------- shared helpers

    private fun newBitmap(w: Int, h: Int, density: Float): Bitmap =
        Bitmap.createBitmap(max(1, w), max(1, h), Bitmap.Config.ARGB_8888).also {
            it.density = (density * 160f).toInt()
        }

    /** Translucent dark capsule (a circle when w == h) with a 1dp hairline border. */
    private fun drawPill(c: Canvas, w: Float, h: Float, density: Float, p: Paint) {
        val r = min(w, h) / 2f
        p.style = Paint.Style.FILL
        p.color = CARD_FILL
        c.drawRoundRect(0f, 0f, w, h, r, r, p)
        val sw = max(1f, density)
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = CARD_STROKE
        c.drawRoundRect(sw / 2f, sw / 2f, w - sw / 2f, h - sw / 2f, r - sw / 2f, r - sw / 2f, p)
        p.style = Paint.Style.FILL
    }

    // ---------------------------------------------------------------- public renderers

    fun circleButton(d: Int, density: Float, icon: Icon, color: Int): Bitmap {
        val bmp = newBitmap(d, d, density)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        drawPill(c, d.toFloat(), d.toFloat(), density, p)
        val rows = patternFor(icon)
        val cell = d * 0.40f / rows.size
        val w = rows[0].length * cell
        val h = rows.size * cell
        var x0 = (d - w) / 2f
        if (icon == Icon.PLAY) x0 += cell * 0.4f
        val y0 = (d - h) / 2f
        p.style = Paint.Style.FILL
        p.color = color
        for (r in rows.indices) for (k in rows[r].indices) {
            if (rows[r][k] == '#') c.drawCircle(x0 + (k + 0.5f) * cell, y0 + (r + 0.5f) * cell, cell * 0.46f, p)
        }
        return bmp
    }

    fun trackPill(
        w: Int, d: Int, density: Float,
        appName: String, title: String, artist: String, art: Bitmap?
    ): Bitmap {
        val bmp = newBitmap(w, d, density)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        drawPill(c, w.toFloat(), d.toFloat(), density, p)

        val r = d * 0.40f
        val cx = d / 2f
        val cy = d / 2f
        drawArt(c, art, cx, cy, r, density, p)

        val left = cx + r + d * 0.13f
        val right = w - d * 0.30f
        val maxW = right - left
        if (maxW > 0f) {
            val cellApp = d * 0.125f / 7f
            val cellTitle = d * 0.18f / 7f
            val cellArtist = d * 0.13f / 7f
            val gap = d * 0.07f
            val total = 7f * (cellApp + cellTitle + cellArtist) + 2f * gap
            var y = (d - total) / 2f
            drawText(c, layout(appName, (maxW / cellApp).toInt()), left, y, cellApp, RED, p)
            y += 7f * cellApp + gap
            drawText(c, layout(title, (maxW / cellTitle).toInt()), left, y, cellTitle, WHITE, p)
            y += 7f * cellTitle + gap
            drawText(c, layout(artist, (maxW / cellArtist).toInt()), left, y, cellArtist, MUTED, p)
        }
        return bmp
    }

    private fun drawArt(c: Canvas, art: Bitmap?, cx: Float, cy: Float, r: Float, density: Float, p: Paint) {
        if (art != null) {
            val shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val m = Matrix()
            val s = (2f * r) / max(art.width, art.height)
            m.setScale(s, s)
            m.postTranslate(cx - r, cy - r)
            shader.setLocalMatrix(m)
            val ap = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            ap.shader = shader
            c.drawCircle(cx, cy, r, ap)
        } else {
            // dark vinyl placeholder
            val ink = 0xFF1A1A1A.toInt()
            p.style = Paint.Style.FILL
            p.color = ink
            c.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = max(1f, density * 0.8f)
            p.color = 0x26FFFFFF
            for (f in floatArrayOf(0.88f, 0.74f, 0.60f)) c.drawCircle(cx, cy, r * f, p)
            p.style = Paint.Style.FILL
            p.color = RED
            c.drawCircle(cx, cy, r * 0.28f, p)
            p.color = ink
            c.drawCircle(cx, cy, r * 0.06f, p)
        }
        val sw = max(1f, density)
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = CARD_STROKE
        c.drawCircle(cx, cy, r - sw / 2f, p)
        p.style = Paint.Style.FILL
    }

    fun progressPill(
        w: Int, d: Int, density: Float,
        progress: Float, elapsed: String, total: String
    ): Bitmap {
        val bmp = newBitmap(w, d, density)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        drawPill(c, w.toFloat(), d.toFloat(), density, p)

        // 20 segmented bars inside a capsule concentric with the pill's left cap
        val cy = d / 2f
        val rad = d * 0.36f
        val barsLeft = d / 2f - rad
        val barsRight = w * 0.54f
        val n = 20
        val pitch = (barsRight - barsLeft) / n
        val barW = pitch * 0.52f
        val capL = barsLeft + rad
        val capR = barsRight - rad
        val filled = floor(progress.coerceIn(0f, 1f) * n).toInt()
        p.style = Paint.Style.FILL
        for (i in 0 until n) {
            val x = barsLeft + pitch * (i + 0.5f)
            val dx = when {
                x < capL -> capL - x
                x > capR -> x - capR
                else -> 0f
            }
            val hh = sqrt(max(0f, rad * rad - dx * dx))
            p.color = if (i < filled) RED else BAR_OFF
            c.drawRoundRect(x - barW / 2f, cy - hh, x + barW / 2f, cy + hh, barW / 2f, barW / 2f, p)
        }

        // elapsed (red) / dashed divider / total (white)
        val eg = layout(elapsed, Int.MAX_VALUE)
        val tg = layout(total, Int.MAX_VALUE)
        val maxC = max(1, max(cols(eg), cols(tg)))
        val tLeft = barsRight + d * 0.20f
        val tW = w - d * 0.30f - tLeft
        val cell = max(1f, min(tW / maxC, d * 0.74f / 17f))
        val y0 = (d - 17f * cell) / 2f
        drawText(c, eg, tLeft, y0, cell, RED, p)
        p.style = Paint.Style.FILL
        p.color = MUTED
        for (k in 0 until 5) c.drawCircle(tLeft + (k * 1.6f + 0.5f) * cell, y0 + 8.5f * cell, cell * 0.3f, p)
        drawText(c, tg, tLeft, y0 + 10f * cell, cell, WHITE, p)
        return bmp
    }
}

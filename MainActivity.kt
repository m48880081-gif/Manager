package com.example.kalkulatorjeli

import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { JellyCalculator() }
    }
}

val KEYS = listOf("⌫", "AC", "%", "÷", "7", "8", "9", "×", "4", "5", "6", "−", "1", "2", "3", "+", "±", "0", ".", "=")
val OPS = listOf("÷", "×", "−", "+", "=")
val FNS = listOf("⌫", "AC", "%")

class Btn(val k: String, val col: Int, val row: Int) {
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var s = 1f; var vs = 0f
    var dn = false; var px = 0f; var py = 0f; var ox = 0f; var oy = 0f; var mv = 0f
    var hx = 0f; var hy = 0f; var r = 0f
}

// Fisika jeli: pegas balik ke posisi, membal saat ditekan, saling dorong saat bersenggolan
fun step(bs: List<Btn>) {
    for (b in bs) {
        if (!b.dn) { b.vx = (b.vx - b.x * .09f) * .84f; b.vy = (b.vy - b.y * .09f) * .84f; b.x += b.vx; b.y += b.vy }
        b.vs = (b.vs + ((if (b.dn) 1.18f else 1f) - b.s) * .18f) * .78f; b.s += b.vs
    }
    for (i in bs.indices) for (j in i + 1 until bs.size) {
        val a = bs[i]; val c = bs[j]
        val dx = c.hx + c.x - a.hx - a.x; val dy = c.hy + c.y - a.hy - a.y
        val d = max(hypot(dx, dy), 1f); val m = a.r * a.s + c.r * c.s + 2f - d
        if (m > 0) {
            val ux = dx / d * m * .22f; val uy = dy / d * m * .22f
            if (!a.dn) { a.vx -= ux; a.vy -= uy }
            if (!c.dn) { c.vx += ux; c.vy += uy }
        }
    }
}

fun DrawScope.jelly(b: Btn, block: DrawScope.() -> Unit) {
    val st = min(hypot(b.vx, b.vy) * .004f, .25f)
    val an = Math.toDegrees(atan2(b.vy, b.vx).toDouble()).toFloat()
    val w = b.vs * 2.2f
    withTransform({
        translate(b.hx + b.x, b.hy + b.y); rotate(an, Offset.Zero)
        scale(b.s * (1 + st) + w, b.s * (1 - st * .6f) - w, Offset.Zero); rotate(-an, Offset.Zero)
    }, block)
}

class Calc {
    var cur by mutableStateOf("0"); var op by mutableStateOf<String?>(null); var fresh by mutableStateOf(false)
    private var prev = 0.0
    private fun num(n: Double) = when {
        !n.isFinite() -> "Error"
        abs(n) >= 1e15 || (n != 0.0 && abs(n) < 1e-9) -> String.format(Locale.US, "%.5e", n)
        else -> BigDecimal(n).round(MathContext(12)).stripTrailingZeros().toPlainString()
    }
    private fun calc(a: Double, b: Double, o: String) = when (o) { "+" -> a + b; "−" -> a - b; "×" -> a * b; else -> a / b }
    fun press(k: String) {
        if (cur == "Error" && k != "AC") { cur = "0"; op = null }
        when {
            k[0].isDigit() -> { if (fresh || cur == "0") cur = k else if (cur.count { it.isDigit() } < 9) cur += k; fresh = false }
            k == "." -> { if (fresh) { cur = "0."; fresh = false } else if ('.' !in cur) cur += "." }
            k == "⌫" -> { if (!fresh) cur = if (cur.length > 1 && !Regex("-\\d").matches(cur)) cur.dropLast(1) else "0" }
            k == "AC" -> { if (cur != "0" && !fresh) cur = "0" else { cur = "0"; op = null }; fresh = false }
            k == "±" -> { cur = if (cur.startsWith("-")) cur.drop(1) else if (cur == "0") cur else "-$cur" }
            k == "%" -> { cur = num(cur.toDouble() / 100) }
            k == "=" -> { op?.let { cur = num(calc(prev, cur.toDouble(), it)); op = null; fresh = true } }
            else -> {
                op?.let { if (!fresh) cur = num(calc(prev, cur.toDouble(), it)) }
                if (cur == "Error") op = null else { prev = cur.toDouble(); op = k; fresh = true }
            }
        }
    }
    fun acLabel() = if (cur != "0" && !fresh) "C" else "AC"
    fun shown(): String {
        if (cur == "Error" || 'e' in cur) return cur
        val i = cur.substringBefore('.'); val neg = i.startsWith("-")
        val d = i.removePrefix("-").reversed().chunked(3).joinToString(",").reversed()
        return (if (neg) "-" else "") + d + (if ('.' in cur) "." + cur.substringAfter('.') else "")
    }
}

@Composable
fun JellyCalculator() {
    val dark = isSystemInDarkTheme() // ikut tema HP
    val bg = if (dark) Color.Black else Color(0xFFECECEC)
    val numC = if (dark) Color(0xFF262626) else Color(0xFFF7F7F7)
    val fnC = if (dark) Color(0xFF5C5C5E) else Color(0xFFDCDCDC)
    val opC = Color(0xFFFF9500)
    val txt = if (dark) Color.White else Color(0xFF1C1C1E)
    val ring = if (dark) Color(0x33FFFFFF) else Color(0x14000000)
    val hi = if (dark) Color(0x22FFFFFF) else Color(0xEEFFFFFF)

    val calc = remember { Calc() }
    val bs = remember { KEYS.mapIndexed { i, k -> Btn(k, i % 4, i / 4) } }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameNanos { step(bs); frame = it } }
    val view = LocalView.current
    val den = LocalDensity.current
    val tm = rememberTextMeasurer()

    // Efek nyambung (metaball): blur + ambang alpha, Android 12+
    val goo = remember {
        if (Build.VERSION.SDK_INT >= 31) {
            val r = with(den) { 11.dp.toPx() }
            android.graphics.RenderEffect.createColorFilterEffect(
                android.graphics.ColorMatrixColorFilter(floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 18f, -1785f)),
                android.graphics.RenderEffect.createBlurEffect(r, r, android.graphics.Shader.TileMode.DECAL)
            ).asComposeRenderEffect()
        } else null
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(bg)) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val navB = WindowInsets.navigationBars.getBottom(den).toFloat()
        val g = W * .045f
        val s = min((W - 5 * g) / 4, (H - with(den) { 220.dp.toPx() }) / 6.4f)
        val left = (W - (4 * s + 3 * g)) / 2
        val top = H - navB - g * 1.6f - (5 * s + 4 * g)
        bs.forEach { it.r = s / 2; it.hx = left + s / 2 + it.col * (s + g); it.hy = top + s / 2 + it.row * (s + g) }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (icon in 0..1) Canvas(Modifier.size(44.dp)) {
                drawCircle(numC); drawCircle(ring, style = Stroke(1.dp.toPx()))
                val u = 1.dp.toPx(); val c = center
                if (icon == 0) for (i in -1..1) {
                    val y = c.y + i * 6 * u
                    drawCircle(txt, 1.6f * u, Offset(c.x - 8 * u, y))
                    drawLine(txt, Offset(c.x - 4 * u, y), Offset(c.x + 9 * u, y), 2 * u, StrokeCap.Round)
                } else {
                    drawRoundRect(txt, Offset(c.x - 7 * u, c.y - 10 * u), Size(14 * u, 20 * u), androidx.compose.ui.geometry.CornerRadius(3 * u), style = Stroke(1.8f * u))
                    drawRect(txt, Offset(c.x - 4 * u, c.y - 7 * u), Size(8 * u, 4 * u))
                    for (r in 0..2) for (q in 0..2) drawCircle(txt, 1.1f * u, Offset(c.x - 3.5f * u + q * 3.5f * u, c.y + r * 3.5f * u))
                }
            }
        }

        val shown = calc.shown()
        Box(Modifier.fillMaxWidth().height(with(den) { (top - g * .3f).toDp() }).padding(horizontal = with(den) { (left + g * .3f).toDp() }), contentAlignment = Alignment.BottomEnd) {
            Text(shown, color = txt, fontWeight = FontWeight.Light, maxLines = 1,
                fontSize = with(den) { (s * 1.05f * min(1f, 8f / max(shown.length, 1))).toSp() })
        }

        // Lapisan 1: badan tombol yang bisa nyatu
        Canvas(Modifier.fillMaxSize().graphicsLayer { renderEffect = goo }) {
            frame
            bs.forEach { b ->
                val on = b.k == calc.op && calc.fresh
                val col = if (b.k in OPS) (if (on) Color.White else opC) else if (b.k in FNS) fnC else numC
                jelly(b) { drawCircle(col, b.r, Offset.Zero) }
            }
        }
        // Lapisan 2: kilau kaca, garis tepi, label + sentuhan
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            val map = HashMap<PointerId, Btn>()
            val R = 150.dp.toPx(); val slop = 12.dp.toPx()
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    for (c in e.changes) {
                        val p = c.position
                        if (c.changedToDown()) {
                            bs.firstOrNull { !it.dn && hypot(p.x - it.hx - it.x, p.y - it.hy - it.y) < it.r * it.s }?.let { b ->
                                map[c.id] = b; b.dn = true; b.px = p.x - b.x; b.py = p.y - b.y
                                b.ox = p.x; b.oy = p.y; b.mv = 0f; b.vs += .05f
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                        } else if (c.pressed) {
                            map[c.id]?.let { b ->
                                val nx = R * tanh((p.x - b.px) / R); val ny = R * tanh((p.y - b.py) / R)
                                b.vx = nx - b.x; b.vy = ny - b.y; b.x = nx; b.y = ny
                                b.mv = max(b.mv, hypot(p.x - b.ox, p.y - b.oy))
                            }
                        } else map.remove(c.id)?.let { b -> b.dn = false; if (b.mv < slop) calc.press(b.k) }
                        c.consume()
                    }
                }
            }
        }) {
            frame
            bs.forEach { b ->
                jelly(b) {
                    drawCircle(Brush.radialGradient(listOf(hi, Color.Transparent), Offset(-b.r * .35f, -b.r * .55f), b.r * 1.1f), b.r, Offset.Zero)
                    drawCircle(ring, b.r - .5f, Offset.Zero, style = Stroke(1.dp.toPx()))
                    val on = b.k == calc.op && calc.fresh
                    val label = if (b.k == "AC") calc.acLabel() else b.k
                    val st = TextStyle(color = if (on) opC else if (b.k in OPS) Color.White else txt,
                        fontSize = (b.r * if (b.k in OPS) .9f else .74f).toSp())
                    val l = tm.measure(label, st)
                    drawText(l, topLeft = Offset(-l.size.width / 2f, -l.size.height / 2f))
                }
            }
        }
    }
}

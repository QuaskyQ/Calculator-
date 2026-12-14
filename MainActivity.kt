package com.example.nothingcalc

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.*

val NBlack = Color(0xFF000000)
val NGray = Color(0xFF1A1A1A)
val NWhite = Color(0xFFFFFFFF)
val NDim = Color(0xFF8A8A8A)
val ACC = listOf(Color(0xFFD71921), Color(0xFFFFFFFF), Color(0xFF3DDC84), Color(0xFF3B82F6), Color(0xFFFFB300))
val NFont = FontFamily.Monospace

/* ---------- Настройки и история ---------- */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("nc", 0)
    private val defs = mapOf(
        "haptic" to 1, "hStr" to 30, "hDur" to 12, "hOp" to 1, "hEq" to 1, "hNav" to 1,
        "glyph" to 1, "dot" to 80, "shape" to 0, "grid" to 1, "bright" to 100, "led" to 1, "accent" to 0,
        "dec" to 8, "sep" to 0, "comma" to 0, "deg" to 1, "autoClose" to 1, "hMax" to 100, "save" to 1,
        "btn" to 0, "scale" to 100, "awake" to 0, "preview" to 1, "bg" to 0
    )
    private val m = mutableStateMapOf<String, Int>().apply { defs.forEach { (k, d) -> put(k, sp.getInt(k, d)) } }
    fun i(k: String): Int = m[k] ?: defs[k]!!
    fun b(k: String) = i(k) == 1
    fun set(k: String, v: Int) { m[k] = v; sp.edit().putInt(k, v).apply() }
    fun reset() { defs.forEach { (k, d) -> set(k, d) } }

    val history = mutableStateListOf<Pair<String, String>>().apply {
        sp.getString("hist", "")!!.split('\u001E').filter { it.isNotEmpty() }.forEach {
            val x = it.split('\u001F'); if (x.size == 2) add(x[0] to x[1])
        }
    }
    private fun saveHist() {
        sp.edit().putString("hist", history.joinToString("\u001E") { "${it.first}\u001F${it.second}" }).apply()
    }
    fun addHist(e: String, r: String) {
        if (!b("save")) return
        history.add(0, e to r)
        while (history.size > i("hMax")) history.removeAt(history.lastIndex)
        saveHist()
    }
    fun clearHist() { history.clear(); saveHist() }
    var routes: String
        get() = sp.getString("routes", "")!!
        set(v) { sp.edit().putString("routes", v).apply() }
}

fun buzz(ctx: Context, p: Prefs, strong: Boolean = false) {
    if (!p.b("haptic")) return
    val v = ctx.getSystemService(Vibrator::class.java) ?: return
    val k = if (strong) 2 else 1
    v.vibrate(VibrationEffect.createOneShot((p.i("hDur") * k).toLong(), (p.i("hStr") * k).coerceIn(1, 255)))
}

/* ---------- Парсер выражений со скобками ---------- */
class Parser(private val s: String, private val deg: Boolean) {
    private var p = 0
    private fun pk() = if (p < s.length) s[p] else '\u0000'
    fun run(): Double { val v = expr(); if (p != s.length) throw IllegalArgumentException(); return v }

    private fun expr(): Double {
        var v = term()
        while (true) {
            when (pk()) {
                '+' -> { p++; v += term() }
                '−', '-' -> { p++; v -= term() }
                else -> return v
            }
        }
    }
    private fun term(): Double {
        var v = unary()
        while (true) {
            val c = pk()
            when {
                c == '×' || c == '*' -> { p++; v *= unary() }
                c == '÷' || c == '/' -> { p++; v /= unary() }
                c.isDigit() || c == '.' || c == '(' || c.isLetter() || c == '√' || c == 'π' -> v *= unary()
                else -> return v
            }
        }
    }
    private fun unary(): Double = when (pk()) {
        '−', '-' -> { p++; -unary() }
        '+' -> { p++; unary() }
        else -> power()
    }
    private fun power(): Double {
        val b = post()
        if (pk() == '^') { p++; return b.pow(unary()) }
        return b
    }
    private fun post(): Double {
        var v = atom()
        while (pk() == '%') { p++; v /= 100 }
        return v
    }
    private fun atom(): Double {
        val c = pk()
        if (c == '(') { p++; val v = expr(); if (pk() == ')') p++; return v }
        if (c == 'π') { p++; return PI }
        if (c == '√') { p++; return sqrt(post()) }
        if (c.isDigit() || c == '.') {
            val st = p
            while (pk().isDigit() || pk() == '.') p++
            return s.substring(st, p).toDouble()
        }
        if (c.isLetter()) {
            val st = p
            while (pk().isLetter()) p++
            val n = s.substring(st, p)
            if (n == "pi") return PI
            if (n == "e") return E
            if (pk() != '(') throw IllegalArgumentException()
            p++
            val a = expr(); if (pk() == ')') p++
            val r = if (deg) Math.toRadians(a) else a
            return when (n) {
                "sin" -> sin(r); "cos" -> cos(r); "tan" -> tan(r)
                "ln" -> ln(a); "log" -> log10(a); "abs" -> abs(a); "sqrt" -> sqrt(a)
                else -> throw IllegalArgumentException()
            }
        }
        throw IllegalArgumentException()
    }
}

fun evalExpr(e: String, p: Prefs): Double? = try {
    var t = e
    while (t.isNotEmpty() && "+−-×÷*/^".contains(t.last())) t = t.dropLast(1)
    if (p.b("autoClose")) t += ")".repeat(max(0, t.count { it == '(' } - t.count { it == ')' }))
    Parser(t, p.b("deg")).run().takeIf { it.isFinite() }
} catch (ex: Exception) { null }

fun fmtNum(d: Double, p: Prefs, group: Boolean): String {
    var s = BigDecimal(d).setScale(p.i("dec"), RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    s = s.replace('-', '−')
    if (group && p.i("sep") > 0) {
        val neg = s.startsWith("−")
        val body = s.removePrefix("−")
        val ip = body.substringBefore('.')
        val fp = body.substringAfter('.', "")
        val sc = if (p.i("sep") == 1) " " else ","
        val g = ip.reversed().chunked(3).joinToString(sc).reversed()
        s = (if (neg) "−" else "") + g + (if (fp.isNotEmpty()) ".$fp" else "")
    }
    return s
}
fun disp(s: String, p: Prefs) = if (p.b("comma")) s.replace('.', ',') else s

/* ---------- Точечный Glyph-шрифт 5x7 ---------- */
val GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to listOf(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
    '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
    '2' to listOf(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
    '3' to listOf(".###.", "#...#", "....#", "..##.", "....#", "#...#", ".###."),
    '4' to listOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
    '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
    '6' to listOf("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
    '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
    '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
    '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
    '+' to listOf(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
    '−' to listOf(".....", ".....", ".....", "#####", ".....", ".....", "....."),
    '-' to listOf(".....", ".....", ".....", "#####", ".....", ".....", "....."),
    '×' to listOf(".....", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "....."),
    '÷' to listOf(".....", "..#..", ".....", "#####", ".....", "..#..", "....."),
    '=' to listOf(".....", ".....", "#####", ".....", "#####", ".....", "....."),
    '.' to listOf(".....", ".....", ".....", ".....", ".....", "..##.", "..##."),
    ',' to listOf(".....", ".....", ".....", ".....", "..##.", "..##.", "..#.."),
    '(' to listOf("...#.", "..#..", ".#...", ".#...", ".#...", "..#..", "...#."),
    ')' to listOf(".#...", "..#..", "...#.", "...#.", "...#.", "..#..", ".#..."),
    '%' to listOf("##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"),
    '^' to listOf("..#..", ".#.#.", "#...#", ".....", ".....", ".....", "....."),
    '√' to listOf("...##", "...#.", "...#.", "#..#.", "#.#..", ".##..", "..#.."),
    'π' to listOf(".....", "#####", ".#.#.", ".#.#.", ".#.#.", ".#..#", "....."),
    '±' to listOf("..#..", "..#..", "#####", "..#..", "..#..", ".....", "#####"),
    'A' to listOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
    'C' to listOf(".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."),
    'E' to listOf("#####", "#....", "####.", "#....", "#....", "#....", "#####"),
    'r' to listOf(".....", ".....", "#.##.", "##..#", "#....", "#....", "#...."),
    'o' to listOf(".....", ".....", ".###.", "#...#", "#...#", "#...#", ".###."),
    ' ' to List(7) { "....." }
)

@Composable
fun DotText(text: String, color: Color, p: Prefs, modifier: Modifier, center: Boolean = false) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val n = max(text.length, 1)
        var bestL = 1; var step = 0f
        for (l in 1..3) {
            val per = ceil(n / l.toFloat())
            val s = min(h / (8f * l), w / (6f * per))
            if (s > step + 0.01f) { step = s; bestL = l }
        }
        var per = ceil(n / bestL.toFloat()).toInt()
        var t = text
        val minStep = 4.dp.toPx()
        if (step < minStep) {
            step = minStep
            per = (w / (6f * step)).toInt().coerceAtLeast(1)
            bestL = (h / (8f * step)).toInt().coerceIn(1, 3)
            t = t.takeLast(per * bestL)
        }
        val lines = t.chunked(per).ifEmpty { listOf("") }
        val r = step * 0.5f * p.i("dot") / 100f
        val sq = p.i("shape") == 1
        val on = color.copy(alpha = p.i("bright") / 100f)
        val yTop = h - (lines.size * 8 - 1) * step
        fun dot(cx: Float, cy: Float, c: Color) {
            if (sq) drawRect(c, Offset(cx - r, cy - r), Size(2 * r, 2 * r))
            else drawCircle(c, r, Offset(cx, cy))
        }
        lines.forEachIndexed { li, line ->
            val top = yTop + li * 8 * step
            if (p.b("grid") && !center) {
                val kmax = (w / step).toInt()
                for (k in 0 until kmax) for (row in 0 until 7)
                    dot(w - (k + 0.5f) * step, top + (row + 0.5f) * step, Color.White.copy(alpha = 0.09f))
            }
            val lw = 6f * step * line.length
            val x0 = if (center) (w - lw) / 2f else w - lw
            line.forEachIndexed { ci, ch ->
                val g = GLYPHS[ch] ?: GLYPHS[' ']!!
                for (row in 0 until 7) for (col in 0 until 5) if (g[row][col] == '#') {
                    val cx = x0 + (6 * ci + col + 0.5f) * step
                    val cy = top + (row + 0.5f) * step
                    if (!sq) drawCircle(on.copy(alpha = on.alpha * 0.22f), r * 1.7f, Offset(cx, cy))
                    dot(cx, cy, on)
                }
            }
        }
    }
}

/* ---------- Главное приложение ---------- */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val p = Prefs(applicationContext)
        setContent { App(p) }
    }
}

@Composable
fun App(p: Prefs) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val acc = ACC[p.i("accent")]
    val bg = if (p.i("bg") == 0) NBlack else Color(0xFF0E0E10)
    var tab by remember { mutableIntStateOf(0) }
    var expr by remember { mutableStateOf("") }
    var fresh by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    SideEffect { view.keepScreenOn = p.b("awake") }

    val onKey: (String) -> Unit = onKey@{ k ->
        val isOp = k in listOf("+", "−", "×", "÷", "^")
        if (!(k == "=" && !p.b("hEq"))) buzz(ctx, p, (isOp && p.b("hOp")) || (k == "=" && p.b("hEq")))
        tick++
        if (expr == "Error") expr = ""
        val wasFresh = fresh
        fresh = false
        if (wasFresh && (k[0].isDigit() || k in listOf(".", "(", "π", "√"))) expr = ""
        val last = expr.lastOrNull()
        when {
            k == "AC" -> expr = ""
            k == "⌫" -> expr = expr.dropLast(1)
            k == "±" -> expr = when {
                expr.isEmpty() -> ""
                expr.startsWith("−(") && expr.endsWith(")") -> expr.drop(2).dropLast(1)
                else -> "−($expr)"
            }
            k == "=" -> {
                if (expr.isEmpty()) return@onKey
                val r = evalExpr(expr, p)
                if (r == null) expr = "Error" else {
                    val s = fmtNum(r, p, false)
                    p.addHist(expr, s); expr = s; fresh = true
                }
            }
            k[0].isDigit() -> expr += k
            k == "." -> if (!expr.takeLastWhile { it.isDigit() || it == '.' }.contains('.'))
                expr += if (last != null && last.isDigit()) "." else "0."
            isOp -> when {
                expr.isEmpty() -> if (k == "−") expr = "−"
                expr == "−" -> {}
                last != null && "+−×÷^".contains(last) -> expr = expr.dropLast(1) + k
                last == '(' -> if (k == "−") expr += k
                else -> expr += k
            }
            k == "(" -> expr += k
            k == ")" -> if (expr.count { it == '(' } > expr.count { it == ')' } &&
                last != null && last != '(' && !"+−×÷^".contains(last)) expr += k
            k == "%" -> if (last != null && (last.isDigit() || last == ')')) expr += k
            k == "√" -> expr += "√("
            k == "π" -> expr += "π"
        }
    }

    Column(Modifier.fillMaxSize().background(bg).systemBarsPadding()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> CalcTab(p, acc, expr, tick, onKey)
                1 -> HistoryTab(p, acc) { text -> expr = text; fresh = false; tab = 0 }
                2 -> BusTab(p, acc)
                else -> SettingsTab(p, acc)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            listOf("CALC", "HISTORY", "BUS", "SET").forEachIndexed { i, t ->
                Column(
                    Modifier.weight(1f).clickable { if (p.b("hNav")) buzz(ctx, p); tab = i }.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (tab == i) acc else Color.Transparent))
                    Spacer(Modifier.height(4.dp))
                    Text(t, color = if (tab == i) NWhite else NDim, fontFamily = NFont, fontSize = 12.sp, letterSpacing = 2.sp)
                }
            }
        }
    }
}

/* ---------- Калькулятор ---------- */
@Composable
fun CalcTab(p: Prefs, acc: Color, expr: String, tick: Int, onKey: (String) -> Unit) {
    var ledOn by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { if (tick > 0) { ledOn = true; delay(130); ledOn = false } }
    val ledA by animateFloatAsState(if (ledOn || !p.b("led")) 1f else 0.25f, label = "led")
    val hasOp = expr.any { "+−×÷^%√(".contains(it) }
    val preview = if (p.b("preview") && hasOp && expr != "Error")
        evalExpr(expr, p)?.let { disp(fmtNum(it, p, true), p) } ?: "" else ""
    val sc = p.i("scale") / 100f

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(acc.copy(alpha = ledA)))
            Spacer(Modifier.width(8.dp))
            Text("CALCULATOR", color = NDim, fontFamily = NFont, fontSize = 12.sp, letterSpacing = 3.sp)
        }
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
            val shown = disp(expr.ifEmpty { "0" }, p)
            if (p.b("glyph")) {
                DotText(shown, NWhite, p, Modifier.fillMaxWidth().height((110 * sc).dp))
                Spacer(Modifier.height(8.dp))
                DotText(preview, acc, p, Modifier.fillMaxWidth().height((28 * sc).dp))
            } else {
                Text(
                    shown, color = NWhite, fontFamily = NFont, fontWeight = FontWeight.Bold,
                    fontSize = (if (shown.length > 24) 24 else if (shown.length > 12) 36 else 60).times(sc).sp,
                    maxLines = 3, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth()
                )
                Text(preview, color = acc, fontFamily = NFont, fontSize = (24 * sc).sp,
                    textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(8.dp))
        val rows = listOf(
            listOf("√", "^", "%", "π"),
            listOf("AC", "(", ")", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("0", ".", "⌫", "=")
        )
        Column(Modifier.weight(1.9f)) {
            rows.forEachIndexed { ri, row ->
                Row(Modifier.weight(if (ri == 0) 0.6f else 1f).fillMaxWidth()) {
                    row.forEach { k -> CalcButton(k, p, acc, Modifier.weight(1f).fillMaxHeight()) { onKey(k) } }
                }
            }
        }
    }
}

@Composable
fun CalcButton(k: String, p: Prefs, acc: Color, modifier: Modifier, onClick: () -> Unit) {
    val isOp = k in listOf("+", "−", "×", "÷")
    val isEq = k == "="
    val small = k in listOf("√", "^", "%", "π")
    val fg = when { isEq -> NWhite; isOp || k == "AC" -> acc; small -> NDim; else -> NWhite }
    val shape = when (p.i("btn")) { 0 -> CircleShape; 1 -> RoundedCornerShape(18.dp); else -> RoundedCornerShape(4.dp) }
    Box(modifier.padding(4.dp).clip(shape)
        .background(if (isEq) acc else if (small) Color.Transparent else NGray)
        .then(if (isOp || small) Modifier.border(1.dp, if (isOp) acc else NGray, shape) else Modifier)
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (p.b("glyph") && k.all { GLYPHS.containsKey(it) })
            DotText(k, fg, p, Modifier.width(if (k.length > 1) 56.dp else 34.dp).height(if (small) 18.dp else 26.dp), center = true)
        else Text(k, color = fg, fontFamily = NFont, fontSize = 24.sp)
    }
}

/* ---------- История ---------- */
@Composable
fun HistoryTab(p: Prefs, acc: Color, load: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("HISTORY", color = NDim, fontFamily = NFont, fontSize = 12.sp, letterSpacing = 3.sp, modifier = Modifier.weight(1f))
            Pill("ОЧИСТИТЬ", NGray) { p.clearHist() }
        }
        Spacer(Modifier.height(12.dp))
        if (p.history.isEmpty()) Text("Пока пусто", color = NDim, fontFamily = NFont)
        LazyColumn {
            items(p.history) { (e, r) ->
     

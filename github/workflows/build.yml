package com.example.nothingcalc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NBlack = Color(0xFF000000)
val NGray = Color(0xFF1A1A1A)
val NWhite = Color(0xFFFFFFFF)
val NRed = Color(0xFFD71921)
val NDim = Color(0xFF8A8A8A)
// Для настоящего точечного шрифта положите Ndot57.ttf в res/font
// и замените на FontFamily(Font(R.font.ndot57))
val NFont = FontFamily.Monospace

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CalcScreen() }
    }
}

@Composable
fun CalcScreen() {
    var display by remember { mutableStateOf("0") }
    var expr by remember { mutableStateOf("") }
    var acc by remember { mutableStateOf<Double?>(null) }
    var op by remember { mutableStateOf<String?>(null) }
    var fresh by remember { mutableStateOf(true) }

    fun fmt(d: Double): String =
        if (d.isNaN() || d.isInfinite()) "Error"
        else if (d == d.toLong().toDouble() && kotlin.math.abs(d) < 1e15) d.toLong().toString()
        else "%.8f".format(d).trimEnd('0').trimEnd('.')

    fun apply(a: Double, b: Double, o: String) = when (o) {
        "+" -> a + b
        "−" -> a - b
        "×" -> a * b
        "÷" -> if (b == 0.0) Double.NaN else a / b
        else -> b
    }

    fun onKey(k: String) {
        when (k) {
            "AC" -> { display = "0"; expr = ""; acc = null; op = null; fresh = true }
            "⌫" -> if (!fresh) {
                display = display.dropLast(1).ifEmpty { "0" }.let { if (it == "-") "0" else it }
            }
            "±" -> if (display != "0" && display != "Error")
                display = if (display.startsWith("-")) display.drop(1) else "-$display"
            "%" -> display.toDoubleOrNull()?.let { display = fmt(it / 100); fresh = true }
            "+", "−", "×", "÷" -> {
                val cur = display.toDoubleOrNull() ?: return
                if (acc != null && op != null && !fresh) {
                    val r = apply(acc!!, cur, op!!)
                    acc = r; display = fmt(r)
                } else acc = cur
                op = k; fresh = true
                expr = "${fmt(acc!!)} $k"
            }
            "=" -> {
                val cur = display.toDoubleOrNull() ?: return
                if (acc != null && op != null) {
                    val r = apply(acc!!, cur, op!!)
                    expr = "${fmt(acc!!)} $op ${fmt(cur)} ="
                    display = fmt(r)
                    acc = null; op = null; fresh = true
                }
            }
            "." -> {
                if (fresh) { display = "0."; fresh = false }
                else if (!display.contains(".")) display += "."
            }
            else -> {
                if (fresh || display == "0") display = k else if (display.length < 14) display += k
                fresh = false
            }
        }
    }

    val rows = listOf(
        listOf("AC", "±", "%", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"),
        listOf("⌫", "0", ".", "=")
    )

    Column(
        Modifier.fillMaxSize().background(NBlack).padding(20.dp).systemBarsPadding(),
        verticalArrangement = Arrangement.Bottom
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(NRed))
            Spacer(Modifier.width(8.dp))
            Text("CALCULATOR", color = NDim, fontFamily = NFont, fontSize = 12.sp, letterSpacing = 3.sp)
        }
        Spacer(Modifier.weight(1f))
        Text(expr, color = NDim, fontFamily = NFont, fontSize = 18.sp,
            modifier = Modifier.fillMaxWidth(), maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Text(
            display, color = NWhite, fontFamily = NFont, fontWeight = FontWeight.Bold,
            fontSize = if (display.length > 9) 44.sp else 68.sp, maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { k -> CalcButton(k, Modifier.weight(1f)) { onKey(k) } }
            }
        }
    }
}

@Composable
fun CalcButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val isOp = label in listOf("+", "−", "×", "÷")
    val isEq = label == "="
    val bg = when { isEq -> NRed; else -> NGray }
    val fg = when { isOp -> NRed; label == "AC" -> NRed; else -> NWhite }
    Box(modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.aspectRatio(1f).fillMaxWidth()
                .clip(CircleShape).background(bg)
                .then(if (isOp) Modifier.border(1.dp, NRed, CircleShape) else Modifier)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = if (isEq) NWhite else fg, fontFamily = NFont, fontSize = 26.sp)
        }
    }
}

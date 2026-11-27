package app.orbit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Rechenausdruck auswerten: + − × ÷ ^ ! %, Klammern, sin cos tan, asin acos atan, ln log √, π, e. */
class CalcParser(src: String, private val deg: Boolean) {
    private val s = src.replace('×', '*').replace('÷', '/').replace('−', '-').replace(',', '.').replace(" ", "")
    private var i = 0

    fun parse(): Double {
        val v = expr()
        if (i < s.length) throw IllegalArgumentException("Zeichen")
        return v
    }

    private fun peek() = if (i < s.length) s[i] else '\u0000'

    private fun expr(): Double {
        var v = term()
        while (true) {
            v = when (peek()) {
                '+' -> { i++; v + term() }
                '-' -> { i++; v - term() }
                else -> return v
            }
        }
    }

    private fun term(): Double {
        var v = unary()
        while (true) {
            v = when (peek()) {
                '*' -> { i++; v * unary() }
                '/' -> { i++; v / unary() }
                else -> return v
            }
        }
    }

    private fun unary(): Double = when (peek()) {
        '-' -> { i++; -unary() }
        '+' -> { i++; unary() }
        else -> power()
    }

    private fun power(): Double {
        val b = postfix()
        if (peek() == '^') {
            i++
            return b.pow(unary())
        }
        return b
    }

    private fun postfix(): Double {
        var v = primary()
        while (true) {
            when (peek()) {
                '!' -> { i++; v = fact(v) }
                '%' -> { i++; v /= 100.0 }
                else -> return v
            }
        }
    }

    private fun fact(v: Double): Double {
        if (v < 0 || v != Math.floor(v) || v > 170) throw IllegalArgumentException("Fakultät")
        var r = 1.0
        for (k in 2..v.toInt()) r *= k
        return r
    }

    private fun group(): Double {
        if (peek() != '(') throw IllegalArgumentException("Klammer")
        i++
        val v = expr()
        if (peek() == ')') i++
        return v
    }

    private fun primary(): Double {
        val c = peek()
        if (c == '(') return group()
        if (c.isDigit() || c == '.') {
            val st = i
            while (peek().isDigit() || peek() == '.') i++
            if ((peek() == 'E' || peek() == 'e') && i + 1 < s.length && (s[i + 1].isDigit() || s[i + 1] == '-' || s[i + 1] == '+')) {
                i += 2
                while (peek().isDigit()) i++
            }
            return s.substring(st, i).toDouble()
        }
        if (c == 'π') { i++; return Math.PI }
        if (c == '√') { i++; return sqrt(if (peek() == '(') group() else primary()) }
        for (name in listOf("asin", "acos", "atan", "sin", "cos", "tan", "ln", "log")) {
            if (s.startsWith(name, i)) {
                i += name.length
                val x = group()
                val r = if (deg) Math.toRadians(x) else x
                return when (name) {
                    "sin" -> sin(r)
                    "cos" -> cos(r)
                    "tan" -> tan(r)
                    "asin" -> asin(x).let { if (deg) Math.toDegrees(it) else it }
                    "acos" -> acos(x).let { if (deg) Math.toDegrees(it) else it }
                    "atan" -> atan(x).let { if (deg) Math.toDegrees(it) else it }
                    "ln" -> ln(x)
                    else -> log10(x)
                }
            }
        }
        if (c == 'e') { i++; return Math.E }
        throw IllegalArgumentException("Zeichen")
    }
}

/** Zahl im deutschen Format, höchstens 12 gültige Stellen. */
fun fmtDe(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return "Fehler"
    if (v == 0.0) return "0"
    if (abs(v) >= 1e12 || abs(v) < 1e-9) return String.format(Locale.GERMAN, "%.6e", v)
    val r = BigDecimal(v).round(MathContext(12)).stripTrailingZeros().toPlainString()
    return r.replace('.', ',')
}

fun calc(expr: String, deg: Boolean): String? =
    if (expr.isBlank()) null else runCatching { fmtDe(CalcParser(expr, deg).parse()) }.getOrNull()

private val KEYS = listOf(
    listOf("C", "(", ")", "⌫"),
    listOf("7", "8", "9", "÷"),
    listOf("4", "5", "6", "×"),
    listOf("1", "2", "3", "−"),
    listOf("0", ",", "=", "+"),
    listOf("sin", "cos", "tan", "√"),
    listOf("asin", "acos", "atan", "^"),
    listOf("ln", "log", "π", "e"),
    listOf("!", "%", "x²", "DEG"),
)

@Composable
fun CalcScreen() {
    val ctx = LocalContext.current
    var ex by remember { mutableStateOf("") }
    var deg by remember { mutableStateOf(true) }
    var last by remember { mutableStateOf("") }
    val preview = calc(ex, deg)

    fun press(k: String) {
        ctx.buzz(8)
        when (k) {
            "C" -> { ex = ""; last = "" }
            "⌫" -> ex = if (ex.endsWith("asin(") || ex.endsWith("acos(") || ex.endsWith("atan(")) ex.dropLast(5)
            else if (ex.endsWith("sin(") || ex.endsWith("cos(") || ex.endsWith("tan(") || ex.endsWith("log(")) ex.dropLast(4)
            else if (ex.endsWith("ln(")) ex.dropLast(3) else ex.dropLast(1)
            "=" -> {
                val r = calc(ex, deg)
                if (r != null && r != "Fehler") { last = ex; ex = r } else last = "Fehler"
            }
            "DEG" -> deg = !deg
            "x²" -> ex += "^2"
            "sin", "cos", "tan", "asin", "acos", "atan", "ln", "log" -> ex += "$k("
            "√" -> ex += "√("
            else -> ex += k
        }
    }

    ListScreen("Rechner") {
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(OC.Bubble).padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    if (last.isNotEmpty()) last else if (deg) "Grad" else "Bogenmaß",
                    color = OC.Dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    ex.ifEmpty { "0" }, color = Color.White, fontSize = if (ex.length > 12) 15.sp else 20.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.End,
                )
                if (preview != null && preview != ex) Text("= $preview", color = OC.Lav, fontSize = 13.sp, maxLines = 1)
            }
        }
        KEYS.forEach { row ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { k ->
                        val op = k in listOf("÷", "×", "−", "+", "^")
                        val eq = k == "="
                        val fn = k.length > 1 && k != "x²" || k == "√" || k == "π" || k == "e" || k == "!" || k == "%"
                        Box(
                            Modifier.size(38.dp).clip(CircleShape)
                                .background(
                                    when {
                                        eq -> OC.Lav
                                        op -> OC.Pill
                                        k == "C" -> Color(0xFF4A2E35)
                                        k == "DEG" && deg -> OC.Pill
                                        fn -> Color(0xFF1E1B27)
                                        else -> OC.Bubble
                                    },
                                )
                                .clickable { press(k) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (k == "DEG") (if (deg) "DEG" else "RAD") else k,
                                color = when { eq -> OC.OnLav; op -> OC.Lav; k == "C" -> OC.Crit; else -> Color.White },
                                fontSize = if (k.length > 2) 10.sp else if (k.length == 2) 12.sp else 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

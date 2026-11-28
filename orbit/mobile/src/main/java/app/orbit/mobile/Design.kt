package app.orbit.mobile

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/** Orbit-Instrumentenstil: Schwarz, feine Linien, eine Signalfarbe. */
object OD {
    val Black = Color(0xFF000000)
    val Card = Color(0xFF0C0C0C)
    val Card2 = Color(0xFF141414)
    val Line = Color(0xFF1F1F1F)
    val Line2 = Color(0xFF2C2C2C)
    val Text = Color(0xFFF2F2F2)
    val Dim = Color(0xFF8A8A8A)
    val Faint = Color(0xFF4A4A4A)
    val Signal = Color(0xFFFF5A1F)
    val Ok = Color(0xFF9BE15D)
    val Warn = Color(0xFFFFC24A)
}

private val GLYPHS: Map<Char, List<String>> = mapOf(
    '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
    '3' to listOf("11111", "00010", "00100", "00010", "00001", "10001", "01110"),
    '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    '%' to listOf("11001", "11010", "00010", "00100", "01000", "01011", "10011"),
    ':' to listOf("00000", "01100", "01100", "00000", "01100", "01100", "00000"),
    '-' to listOf("00000", "00000", "00000", "11111", "00000", "00000", "00000"),
    '.' to listOf("00000", "00000", "00000", "00000", "00000", "01100", "01100"),
    'O' to listOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    'R' to listOf("11110", "10001", "10001", "11110", "10100", "10010", "10001"),
    'B' to listOf("11110", "10001", "10001", "11110", "10001", "10001", "11110"),
    'I' to listOf("01110", "00100", "00100", "00100", "00100", "00100", "01110"),
    'T' to listOf("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
    'K' to listOf("10001", "10010", "10100", "11000", "10100", "10010", "10001"),
)

/** Text in Punktmatrix-Schrift (5×7). Nicht gesetzte Punkte schimmern leicht durch. */
@Composable
fun DotText(text: String, dot: Dp, color: Color = OD.Text, ghost: Boolean = true) {
    val chars = text.uppercase()
    val cols = chars.length * 6 - 1
    Canvas(Modifier.size(dot * cols.coerceAtLeast(1), dot * 7)) {
        val p = size.height / 7f
        val r = p * 0.4f
        chars.forEachIndexed { ci, ch ->
            val g = GLYPHS[ch]
            for (row in 0 until 7) for (col in 0 until 5) {
                val on = g?.get(row)?.get(col) == '1'
                if (!on && !ghost) continue
                val c = Offset((ci * 6 + col) * p + p / 2f, row * p + p / 2f)
                drawCircle(if (on) color else color.copy(alpha = 0.07f), r, c)
            }
        }
    }
}

@Composable
fun Mono(text: String, color: Color = OD.Dim, size: TextUnit = 10.sp, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), color = color, fontSize = size, fontFamily = FontFamily.Monospace,
        letterSpacing = 1.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier,
    )
}

/**
 * Herzstück der Startseite: Handy-Akku als innere, Uhr-Akku als äußere Umlaufbahn.
 * Der Satellit sitzt am Ende des Bogens, ganz außen kreist ein Punkt als Lebenszeichen.
 */
@Composable
fun OrbitDiagram(phone: Int, watch: Int, phoneCharging: Boolean, modifier: Modifier) {
    val pa by animateFloatAsState((phone.coerceIn(0, 100)) / 100f, tween(900), label = "p")
    val wa by animateFloatAsState((watch.coerceIn(0, 100)) / 100f, tween(900), label = "w")
    val t = rememberInfiniteTransition(label = "orbit")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "spin")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "pulse")
    Canvas(modifier) {
        val c = center
        val base = size.minDimension / 2f
        val rP = base * 0.62f
        val rW = base * 0.82f
        val rO = base * 0.97f
        // Ringe
        drawCircle(OD.Line, rP, c, style = Stroke(1.5f))
        drawCircle(OD.Line, rW, c, style = Stroke(1.5f))
        drawCircle(OD.Line2, rO, c, style = Stroke(1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 10f))))
        // Skala alle 10 %
        for (i in 0 until 40) {
            val a = Math.toRadians(i * 9.0 - 90)
            val long = i % 4 == 0
            val r1 = rW + 10f
            val r2 = rW + if (long) 22f else 15f
            drawLine(
                if (long) OD.Faint else OD.Line2,
                Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                Offset(c.x + r2 * cos(a).toFloat(), c.y + r2 * sin(a).toFloat()),
                strokeWidth = if (long) 2f else 1.2f,
            )
        }
        // Bögen
        fun arc(r: Float, p: Float, col: Color, w: Float) {
            drawArc(col, -90f, 360f * p, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
        }
        if (watch >= 0) arc(rW, wa, OD.Text, 3f)
        arc(rP, pa, if (phone in 0..20) OD.Warn else OD.Signal, 6f)
        // Satelliten
        fun sat(r: Float, p: Float, col: Color, s: Float) {
            val a = Math.toRadians(360.0 * p - 90)
            val o = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
            drawCircle(col.copy(alpha = 0.18f * (1f - pulse)), s * (1.6f + pulse * 1.8f), o)
            drawCircle(OD.Black, s * 1.35f, o)
            drawCircle(col, s, o)
        }
        if (watch >= 0) sat(rW, wa, OD.Text, 6f)
        sat(rP, pa, OD.Signal, 9f)
        // Umlaufender Punkt außen
        val a = Math.toRadians(spin.toDouble() - 90)
        drawCircle(OD.Dim, 3.5f, Offset(c.x + rO * cos(a).toFloat(), c.y + rO * sin(a).toFloat()))
        if (phoneCharging) {
            drawCircle(OD.Signal.copy(alpha = 0.10f + 0.10f * pulse), rP - 14f, c)
        }
    }
}

/** Großer Schalter im Instrumentenstil. */
@Composable
fun InstrumentButton(label: String, state: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.height(92.dp).clip(shape)
            .background(if (on) OD.Signal else OD.Card)
            .border(1.dp, if (on) OD.Signal else OD.Line, shape)
            .clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, contentDescription = label, tint = if (on) OD.Black else OD.Text, modifier = Modifier.size(22.dp))
        Column {
            Text(label, color = if (on) OD.Black else OD.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Mono(state, if (on) OD.Black.copy(alpha = 0.65f) else OD.Dim, 9.sp)
        }
    }
}

/** Zeile der Modul-Liste: Nummer, Titel, Zustand rechts. */
@Composable
fun ModuleRow(
    index: Int,
    title: String,
    status: String,
    statusColor: Color = OD.Dim,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Mono("%02d".format(index), OD.Faint, 11.sp, Modifier.width(34.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = OD.Text, fontSize = 19.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp)
                if (status.isNotEmpty()) Mono(status, statusColor, 10.sp, Modifier.padding(top = 3.dp))
            }
            if (trailing != null) trailing() else if (onClick != null) Text("→", color = OD.Faint, fontSize = 18.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(OD.Line))
    }
}

@Composable
fun RoundIcon(icon: ImageVector, desc: String, accent: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(if (accent) OD.Signal else OD.Card2)
            .border(1.dp, if (accent) OD.Signal else OD.Line2, RoundedCornerShape(50)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = if (accent) OD.Black else OD.Text, modifier = Modifier.size(19.dp)) }
}

@Composable
fun SectionHead(text: String) {
    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Mono(text, OD.Dim, 10.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(OD.Line))
    }
}

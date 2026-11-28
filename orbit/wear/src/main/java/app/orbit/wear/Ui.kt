package app.orbit.wear

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.CurvedLayout

import androidx.wear.compose.material3.curvedText
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun rememberNow(): LocalTime {
    var t by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            t = LocalTime.now()
            delay(1000)
        }
    }
    return t
}

/** Uhrzeit oben am Rand entlang gebogen, wie bei Wear OS. */
@Composable
fun CurvedTime() {
    val t = rememberNow()
    CurvedLayout(modifier = Modifier.fillMaxSize().padding(top = 3.dp), anchor = 270f) {
        curvedText(text = t.format(HHMM))
    }
}

/** Krone: jedes Rasten ergibt +1 oder -1. */
@Composable
fun Modifier.rotary(onStep: (Int) -> Unit): Modifier {
    val fr = remember { FocusRequester() }
    var acc by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    return this
        .onRotaryScrollEvent { e ->
            acc += e.verticalScrollPixels
            if (abs(acc) >= 60f) {
                onStep(if (acc > 0) 1 else -1)
                acc = 0f
            }
            true
        }
        .focusRequester(fr)
        .focusable()
}

/** Rahmen jeder Funktion: gebogene Zeit, Titel, Inhalt, Randknopf unten. */
@Composable
fun Screen(
    title: String,
    edge: String? = null,
    onEdge: () -> Unit = {},
    onRotary: ((Int) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = Modifier
        .fillMaxSize()
        .background(Color.Black)
        .background(Brush.verticalGradient(listOf(OC.Glow, Color.Transparent), startY = 0f, endY = 260f))
    Box(if (onRotary != null) base.rotary(onRotary) else base) {
        CurvedTime()
        Text(
            title.uppercase(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 26.dp),
            color = OC.Lav, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 42.dp, bottom = if (edge != null) 50.dp else 20.dp, start = 22.dp, end = 22.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        if (edge != null) EdgeBtn(edge, onEdge, Modifier.align(Alignment.BottomCenter))
    }
}

/** Breiter Knopf unten, folgt der Rundung des Displays. */
@Composable
fun EdgeBtn(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth(0.64f)
            .height(46.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 60.dp, bottomEnd = 60.dp))
            .background(OC.Lav)
            .clickable(onClick = onClick)
            .padding(bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = OC.OnLav, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Pill(label: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) OC.Lav else OC.Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(label, color = if (active) OC.OnLav else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Offener Bogen mit Punkt am Ende, wie die Anzeigen auf dem Pixel-Zifferblatt. */
@Composable
fun ArcGauge(
    modifier: Modifier,
    progress: Float,
    value: String,
    icon: ImageVector?,
    valueSize: TextUnit,
    stroke: Dp = 7.dp,
    color: Color = OC.Lav,
    onClick: (() -> Unit)? = null,
) {
    Box(modifier.then(if (onClick != null) Modifier.clip(CircleShape).clickable(onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val inset = sw / 2f + 2f
            val arc = Size(size.width - inset * 2, size.height - inset * 2)
            val tl = Offset(inset, inset)
            drawArc(OC.Track, 135f, 270f, false, topLeft = tl, size = arc, style = Stroke(sw, cap = StrokeCap.Round))
            val sweep = 270f * progress.coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                drawArc(color, 135f, sweep, false, topLeft = tl, size = arc, style = Stroke(sw, cap = StrokeCap.Round))
            }
            val a = Math.toRadians((135f + sweep).toDouble())
            val r = arc.width / 2f
            val p = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
            drawCircle(Color.Black, sw * 0.95f, p)
            drawCircle(color, sw * 0.6f, p)
        }
        Text(value, color = color, fontSize = valueSize, fontWeight = FontWeight.ExtraBold)
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = OC.Dim, modifier = Modifier.align(Alignment.BottomCenter).size(valueSize.value.dp * 0.9f))
        }
    }
}

/** Geschlossener Ring für Timer. */
@Composable
fun Ring(modifier: Modifier, progress: Float, color: Color, stroke: Dp = 8.dp) {
    Canvas(modifier) {
        val sw = stroke.toPx()
        val inset = sw / 2f
        val arc = Size(size.width - sw, size.height - sw)
        drawArc(OC.Track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arc, style = Stroke(sw))
        drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft = Offset(inset, inset), size = arc, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

@Composable
fun ListScreen(title: String, content: ScalingLazyListScope.() -> Unit) {
    val st = rememberScalingLazyListState()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = st,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Text(
                    title.uppercase(), color = OC.Lav, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, letterSpacing = 2.sp, modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            content()
        }
        TopScrim()
        CurvedTime()
    }
}

/** Schwarzer Verlauf oben, damit Listeninhalt nicht unter der Uhrzeit durchscheint. */
@Composable
fun TopScrim() {
    Box(
        Modifier.fillMaxWidth().height(34.dp)
            .background(Brush.verticalGradient(listOf(Color.Black, Color.Black, Color.Transparent))),
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(), color = OC.Dim, fontSize = 9.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.8.sp,
        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
    )
}

/** Listeneintrag mit Symbol im Lavendel-Kreis. */
@Composable
fun AppChip(name: String, sub: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(OC.Bubble)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFFF4F3EF)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color(0xFF121212), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (sub.isNotEmpty()) Text(sub, color = OC.Dim, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
fun InfoRow(left: String, right: String, done: Boolean? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(if (done == true) OC.Pill else OC.Bubble)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(left, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (done != null) {
            Box(
                Modifier.size(20.dp).clip(CircleShape).background(if (done) OC.Lav else OC.Track),
                contentAlignment = Alignment.Center,
            ) { if (done) Text("✓", color = OC.OnLav, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        } else {
            Text(right, color = OC.Dim, fontSize = 12.sp)
        }
    }
}

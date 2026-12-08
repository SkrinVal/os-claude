package app.orbit.wear

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Stundenplan von WebUntis, über das Galaxy geholt und auf der Uhr gespeichert. */
object TT {
    var json by mutableStateOf<String?>(null)
    var err by mutableStateOf("")

    fun load(ctx: Context) {
        if (json == null) json = ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE).getString("tt", null)
    }

    fun onPlan(ctx: Context, s: String) {
        json = s
        err = ""
        ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE).edit().putString("tt", s).apply()
    }
}

private val SUBJ = listOf(
    Color(0xFFA8C7FF), Color(0xFFFFD98A), Color(0xFF8EE3C8), Color(0xFFFFA8D9), Color(0xFFC8BFFF),
    Color(0xFFFFB38A), Color(0xFF9FD8FF), Color(0xFFC7E67A), Color(0xFFE3A6FF), Color(0xFFFF9B8A),
)

fun subjColor(s: String) = SUBJ[(s.hashCode() and 0x7fffffff) % SUBJ.size]

private fun ttStatusColor(st: String) = when (st) {
    "entfall" -> OC.Crit
    "vertretung" -> Color(0xFFFFB870)
    "raum" -> Color(0xFF7FC8FF)
    else -> OC.Dim
}

private fun ttStatusText(st: String) = when (st) {
    "entfall" -> "Entfall"
    "vertretung" -> "Vertretung"
    "raum" -> "Raumänderung"
    else -> ""
}

private fun mins(v: Int) = v / 100 * 60 + v % 100
private fun hm(v: Int) = "%02d:%02d".format(v / 100, v % 100)

/** Eine Stunde aus dem Plan. */
class Lesson(val s: Int, val e: Int, val n: String, val su: String, val ro: String, val st: String, val info: String)

fun lessonsOf(d: JSONObject): List<Lesson> {
    val ls = d.getJSONArray("l")
    return (0 until ls.length()).map { k ->
        val l = ls.getJSONObject(k)
        Lesson(mins(l.getInt("s")), mins(l.getInt("e")), l.optString("n"), l.optString("sl").ifEmpty { l.getString("su") }, l.optString("ro"), l.getString("st"), l.optString("info"))
    }
}

private fun mm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

private fun chip(st: String, ro: String): Pair<String, Color>? = when (st) {
    "entfall" -> "Entfall" to Orb.Coral
    "vertretung" -> "Vertretung" to Orb.Gold
    "raum" -> "→ $ro" to Orb.Blue
    else -> null
}

@Composable
private fun StatusChip(text: String, c: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(11.dp)).background(c.copy(alpha = 0.16f)).border(1.dp, c.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) { Text(text, color = c, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1) }
}

/** Stundenplan: Tagesleiste, Zeitachse, laufende Stunde als leuchtende Glas-Karte. */
@Composable
fun TimetableScreen() {
    val ctx = LocalContext.current
    TT.load(ctx)
    val now = rememberNow()
    val scope = rememberCoroutineScope()
    var dayIdx by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) {
        if (!PhoneLink.send(ctx, "/orbit/tt/get")) TT.err = PhoneLink.OFFLINE
    }
    val days = TT.json?.let { runCatching { JSONObject(it).getJSONArray("days") }.getOrNull() }
    val at = TT.json?.let { runCatching { JSONObject(it).optString("at") }.getOrNull() }.orEmpty()
    val today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
    val count = days?.length() ?: 0
    LaunchedEffect(count) {
        if (dayIdx < 0 && days != null && count > 0) {
            dayIdx = (0 until count).firstOrNull { days.getJSONObject(it).getInt("d") >= today } ?: (count - 1)
        }
    }
    val nowMin = now.hour * 60 + now.minute

    ListScreen("Stundenplan") {
        if (days == null || count == 0) {
            item { Text(TT.err.ifEmpty { "Lade vom Galaxy …" }, color = OC.Dim, fontSize = 12.sp, textAlign = TextAlign.Center) }
            return@ListScreen
        }
        val di = dayIdx.coerceIn(0, count - 1)
        val d = days.getJSONObject(di)
        val isToday = d.getInt("d") == today
        // Tagesleiste: bis zu 5 Tage ab der aktuellen Woche, Punkt bei Ausfall
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val from = (di - 2).coerceAtLeast(0).coerceAtMost((count - 5).coerceAtLeast(0))
                for (k in from until minOf(count, from + 5)) {
                    val dd = days.getJSONObject(k)
                    val date = LocalDate.parse(dd.getInt("d").toString(), DateTimeFormatter.BASIC_ISO_DATE)
                    val sel = k == di
                    val hasOff = lessonsOf(dd).any { it.st != "ok" }
                    Box(
                        Modifier.size(30.dp).clip(CircleShape)
                            .background(if (sel) Brush.radialGradient(listOf(Orb.Sky.c0, Orb.Sky.c1, Orb.Sky.c2)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                            .clickable { dayIdx = k },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            date.format(DateTimeFormatter.ofPattern("EE", Locale.GERMAN)).take(2),
                            color = if (sel) Orb.Sky.ink else OC.Dim, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                        )
                        if (hasOff && !sel) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(5.dp).clip(CircleShape).background(Orb.Coral))
                    }
                }
            }
        }
        item {
            val date = LocalDate.parse(d.getInt("d").toString(), DateTimeFormatter.BASIC_ISO_DATE)
            Text(
                (if (isToday) "Heute · " else "") + date.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)),
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
        }
        if (TT.err.isNotEmpty()) item { Text(TT.err, color = OC.Warn, fontSize = 10.sp, textAlign = TextAlign.Center) }
        val ls = lessonsOf(d)
        ls.forEach { l ->
            val current = isToday && nowMin in l.s until l.e
            val past = isToday && nowMin >= l.e
            item {
                if (current) {
                    val p = (nowMin - l.s).toFloat() / (l.e - l.s).coerceAtLeast(1)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(listOf(Color(0x6B3E8EF0), Color(0x528C6CF0))))
                            .border(1.dp, Orb.Blue.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(l.n.ifEmpty { "•" }, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(18.dp))
                        Column(Modifier.weight(1f).padding(start = 6.dp)) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(l.su, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f))
                                Text("${l.e - nowMin}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                Text(" min", color = Color(0xFFB7DEFF), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 3.dp))
                            }
                            Box(Modifier.padding(vertical = 5.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x26FFFFFF))) {
                                Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Brush.horizontalGradient(listOf(Orb.Blue, Color.White))))
                            }
                            Text(listOf(l.ro, mm(l.s) + " – " + mm(l.e)).filter { it.isNotBlank() }.joinToString(" · "), color = Color(0xFFB7DEFF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val c = chip(l.st, l.ro)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(l.n, color = OC.Dim, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(18.dp))
                        Box(
                            Modifier.padding(horizontal = 6.dp).size(8.dp).clip(CircleShape)
                                .background(
                                    when (l.st) {
                                        "entfall" -> Orb.Coral
                                        "vertretung" -> Orb.Gold
                                        "raum" -> Orb.Blue
                                        else -> if (past) Color(0xFF3A4658) else subjColor(l.su)
                                    },
                                ),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                l.su, color = if (l.st == "entfall" || past) OC.Dim else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                textDecoration = if (l.st == "entfall") TextDecoration.LineThrough else null,
                            )
                            Text(mm(l.s) + if (l.ro.isNotEmpty() && l.st != "raum") " · ${l.ro}" else "", color = OC.Dim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (c != null) StatusChip(c.first, c.second)
                    }
                }
            }
        }
        if (ls.isEmpty()) item { Text("Kein Unterricht", color = OC.Dim, fontSize = 12.sp) }
        item { Spacer(Modifier.height(4.dp)) }
        item { Text("WebUntis · Stand $at", color = Color(0xFF3A4658), fontSize = 9.sp) }
        item { Pill("Neu laden", false) { TT.err = ""; scope.launch { PhoneLink.send(ctx, "/orbit/tt/get", "force") } } }
    }
}

/** Aktuelle Stunde, sonst die nächste. Rückgabe: Stunde, Folgestunde, läuft gerade. */
fun currentLesson(json: String?, nowMin: Int): Triple<Lesson, Lesson?, Boolean>? {
    val days = json?.let { runCatching { JSONObject(it).getJSONArray("days") }.getOrNull() } ?: return null
    val today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
    for (i in 0 until days.length()) {
        val d = days.getJSONObject(i)
        if (d.getInt("d") != today) continue
        val ls = lessonsOf(d).filter { it.st != "entfall" }
        val cur = ls.indexOfFirst { nowMin in it.s until it.e }
        if (cur >= 0) return Triple(ls[cur], ls.getOrNull(cur + 1), true)
        val next = ls.indexOfFirst { it.s > nowMin }
        if (next >= 0) return Triple(ls[next], ls.getOrNull(next + 1), false)
    }
    return null
}

/** „Jetzt“: großer Leuchtring für die laufende Stunde, Restminuten groß, danach die nächste Stunde. */
@Composable
fun NowScreen() {
    val ctx = LocalContext.current
    TT.load(ctx)
    val now = rememberNow()
    LaunchedEffect(Unit) { PhoneLink.send(ctx, "/orbit/tt/get") }
    val nowMin = now.hour * 60 + now.minute
    val info = currentLesson(TT.json, nowMin)
    val pulse by rememberInfiniteTransition(label = "puls").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "p")
    OrbitSpace(glowTop = false) {
        val p = info?.let { (l, _, running) -> if (running) (nowMin - l.s).toFloat() / (l.e - l.s).coerceAtLeast(1) else 0f } ?: 0f
        Canvas(Modifier.fillMaxSize()) {
            val sw = 16.dp.toPx()
            val r = size.minDimension / 2f - sw / 2f - 6.dp.toPx()
            val tl = Offset(center.x - r, center.y - r)
            val sz = Size(r * 2, r * 2)
            drawArc(Color(0xFF0F1624), 0f, 360f, false, tl, sz, style = Stroke(sw))
            if (p > 0f) {
                rotate(-90f) {
                    drawArc(Brush.sweepGradient(listOf(Orb.Blue, Orb.Violet, Orb.Pink, Orb.Blue), center), 0f, 360f * p, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                }
                val a = Math.toRadians(360.0 * p - 90)
                val o = Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
                drawCircle(Color.White.copy(alpha = 0.6f * (1f - pulse)), 7.dp.toPx() * (1f + pulse * 2f), o)
                drawCircle(Orb.Violet.copy(alpha = 0.5f), 12.dp.toPx(), o)
                drawCircle(Color.White, 6.dp.toPx(), o)
            }
            for (i in 0 until 9) {
                val t = Math.toRadians(i * 40.0 - 90)
                val r1 = r - sw / 2f - 8.dp.toPx()
                val r2 = r1 - 4.dp.toPx()
                drawLine(Color(0xFF2A3448), Offset(center.x + r1 * cos(t).toFloat(), center.y + r1 * sin(t).toFloat()), Offset(center.x + r2 * cos(t).toFloat(), center.y + r2 * sin(t).toFloat()), 2f)
            }
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            if (info == null) {
                Text(if (TT.json == null) "Lade vom Galaxy …" else "Heute kein\nUnterricht mehr", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            } else {
                val (l, next, running) = info
                Text(
                    ((if (l.n.isNotEmpty()) "${l.n}. STUNDE" else if (running) "JETZT" else "ALS NÄCHSTES") + if (l.ro.isNotEmpty()) " · ${l.ro}" else "").uppercase(),
                    color = OC.Dim, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp,
                )
                Text(l.su, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                val minutes = if (running) l.e - nowMin else l.s - nowMin
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        "$minutes",
                        style = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, Orb.Blue)), fontSize = 64.sp, fontWeight = FontWeight.Black, letterSpacing = (-3).sp),
                    )
                    Text("min", color = Orb.Blue, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp, start = 3.dp))
                }
                Text(if (running) "bis ${mm(l.e)}" else "ab ${mm(l.s)}", color = OC.Dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (next != null) {
                    Row(
                        Modifier.padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x14FFFFFF))
                            .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(16.dp)).padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Brush.radialGradient(listOf(Color.White, Cream, Orb.Pearl.c2))).padding(horizontal = 7.dp, vertical = 3.dp)) {
                            Text("DANACH", color = Color(0xFF141414), fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                        }
                        Text(" ${next.su}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (next.ro.isNotEmpty()) Text(" ${next.ro}", color = Orb.Blue, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

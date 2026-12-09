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
        runCatching { androidx.wear.tiles.TileService.getUpdater(ctx).requestUpdate(TimetableTile::class.java) }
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

private fun stColor(l: Lesson, past: Boolean) = when (l.st) {
    "entfall" -> Orb.Coral
    "vertretung" -> Orb.Gold
    "raum" -> Orb.Blue
    else -> if (past) Color(0xFF3A4658) else subjColor(l.su)
}

/** Kurzname fürs Wochenraster: erste Buchstaben, höchstens 3. */
private fun short(su: String): String {
    val w = su.split(' ', '-', '_').filter { it.isNotBlank() }
    return if (w.size >= 2) (w[0].take(1) + w[1].take(1)).uppercase() else su.take(3)
}

@Composable
private fun ModeTabs(mode: Int, onMode: (Int) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0x14FFFFFF)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        listOf("Tag", "Woche", "Zahlen").forEachIndexed { i, t ->
            val on = mode == i
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (on) Brush.radialGradient(listOf(Orb.Sky.c0, Orb.Sky.c1, Orb.Sky.c2)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { onMode(i) }.padding(horizontal = 10.dp, vertical = 4.dp),
            ) { Text(t, color = if (on) Orb.Sky.ink else OC.Dim, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold) }
        }
    }
}

/** Stundenplan: Tag (mit Infotexten), Woche (Raster), Zahlen (Statistik). */
@Composable
fun TimetableScreen() {
    val ctx = LocalContext.current
    TT.load(ctx)
    val now = rememberNow()
    val scope = rememberCoroutineScope()
    var dayIdx by remember { mutableIntStateOf(-1) }
    var mode by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        if (!PhoneLink.send(ctx, "/orbit/tt/get")) TT.err = PhoneLink.OFFLINE
    }
    val root = TT.json?.let { runCatching { JSONObject(it) }.getOrNull() }
    val days = root?.optJSONArray("days")
    val stats = root?.optJSONObject("stats")?.takeIf { it.has("year") }
    val at = root?.optString("at").orEmpty()
    val today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
    val count = days?.length() ?: 0
    LaunchedEffect(count) {
        if (dayIdx < 0 && days != null && count > 0) {
            dayIdx = (0 until count).firstOrNull { days.getJSONObject(it).getInt("d") >= today } ?: (count - 1)
        }
    }
    val nowMin = now.hour * 60 + now.minute

    ListScreen("Stundenplan") {
        item { ModeTabs(mode) { mode = it } }
        if (days == null || count == 0) {
            item { Text(TT.err.ifEmpty { "Lade vom Galaxy …" }, color = OC.Dim, fontSize = 12.sp, textAlign = TextAlign.Center) }
            return@ListScreen
        }
        if (TT.err.isNotEmpty()) item { Text(TT.err, color = OC.Warn, fontSize = 10.sp, textAlign = TextAlign.Center) }
        val di = dayIdx.coerceIn(0, count - 1)
        val d = days.getJSONObject(di)
        val date = LocalDate.parse(d.getInt("d").toString(), DateTimeFormatter.BASIC_ISO_DATE)

        when (mode) {
            0 -> {
                val isToday = d.getInt("d") == today
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0x14FFFFFF)).clickable { if (dayIdx > 0) dayIdx-- }, contentAlignment = Alignment.Center) {
                            Text("‹", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (isToday) "Heute" else date.format(DateTimeFormatter.ofPattern("EEEE", Locale.GERMAN)), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text(date.format(DateTimeFormatter.ofPattern("d. MMMM", Locale.GERMAN)), color = OC.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0x14FFFFFF)).clickable { if (dayIdx < count - 1) dayIdx++ }, contentAlignment = Alignment.Center) {
                            Text("›", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                val ls = lessonsOf(d)
                val off = ls.count { it.st == "entfall" }
                val sub = ls.count { it.st == "vertretung" }
                if (off + sub > 0) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (off > 0) StatusChip("$off Entfall", Orb.Coral)
                            if (sub > 0) StatusChip("$sub Vertretung", Orb.Gold)
                        }
                    }
                }
                ls.forEachIndexed { k, l ->
                    val current = isToday && nowMin in l.s until l.e
                    val past = isToday && nowMin >= l.e
                    val key = "${d.getInt("d")}-$k"
                    val expanded = open == key
                    item {
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                                .background(
                                    if (current) Brush.linearGradient(listOf(Color(0x6B3E8EF0), Color(0x528C6CF0)))
                                    else Brush.verticalGradient(listOf(Color(0x12FFFFFF), Color(0x05FFFFFF))),
                                )
                                .border(1.dp, if (current) Orb.Blue.copy(alpha = 0.6f) else Color(0x10FFFFFF), RoundedCornerShape(22.dp))
                                .clickable(enabled = l.info.isNotBlank()) { open = if (expanded) "" else key }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(l.n.ifEmpty { "–" }, color = if (current) Color.White else OC.Dim, fontSize = 14.sp, fontWeight = FontWeight.Black)
                                    Text(mm(l.s), color = if (current) Color(0xFFB7DEFF) else Color(0xFF55627A), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(Modifier.padding(end = 8.dp).size(4.dp, 28.dp).clip(RoundedCornerShape(2.dp)).background(stColor(l, past && !current)))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        l.su, color = if (l.st == "entfall" || (past && !current)) OC.Dim else Color.White,
                                        fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                                        textDecoration = if (l.st == "entfall") TextDecoration.LineThrough else null,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (l.ro.isNotEmpty()) Text(l.ro, color = if (l.st == "raum") Orb.Blue else OC.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        if (current) Text("  noch ${l.e - nowMin} min", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                                chip(l.st, l.ro)?.let { (t, c) -> if (l.st != "raum") StatusChip(t, c) }
                                if (l.info.isNotBlank()) {
                                    Box(
                                        Modifier.padding(start = 4.dp).size(18.dp).clip(CircleShape).background(if (expanded) Orb.Blue else Color(0x268CCBFF)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("i", color = if (expanded) Orb.Sky.ink else Orb.Blue, fontSize = 11.sp, fontWeight = FontWeight.Black) }
                                }
                            }
                            if (current) {
                                val p = (nowMin - l.s).toFloat() / (l.e - l.s).coerceAtLeast(1)
                                Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x26FFFFFF))) {
                                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Brush.horizontalGradient(listOf(Orb.Blue, Color.White))))
                                }
                            }
                            if (expanded) {
                                Text(l.info, color = Color(0xFFDDE6F3), fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
                if (ls.isEmpty()) item { Text("Kein Unterricht", color = OC.Dim, fontSize = 12.sp) }
                if (ls.any { it.info.isNotBlank() }) item { Text("Stunden mit i antippen für den Infotext", color = Color(0xFF55627A), fontSize = 9.sp, textAlign = TextAlign.Center) }
            }
            1 -> {
                // Woche Mo–Fr der gewählten Woche, Stunden als Farbfelder
                val monday = date.with(java.time.DayOfWeek.MONDAY)
                val week = (0 until 5).map { k ->
                    val dd = monday.plusDays(k.toLong())
                    val key = dd.format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
                    dd to ((0 until count).firstOrNull { days.getJSONObject(it).getInt("d") == key }?.let { lessonsOf(days.getJSONObject(it)) } ?: emptyList())
                }
                val slots = week.flatMap { w -> w.second.map { it.s } }.distinct().sorted()
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0x14FFFFFF)).clickable {
                            val target = monday.minusDays(7).format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
                            (0 until count).firstOrNull { days.getJSONObject(it).getInt("d") >= target }?.let { dayIdx = it }
                        }, contentAlignment = Alignment.Center) { Text("‹", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                        Text(
                            "KW " + monday.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR) + " · " + monday.format(DateTimeFormatter.ofPattern("d.M.")),
                            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0x14FFFFFF)).clickable {
                            val target = monday.plusDays(7).format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
                            (0 until count).firstOrNull { days.getJSONObject(it).getInt("d") >= target }?.let { dayIdx = it }
                        }, contentAlignment = Alignment.Center) { Text("›", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            week.forEach { (dd, _) ->
                                val isT = dd.format(DateTimeFormatter.BASIC_ISO_DATE).toInt() == today
                                Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                                    Text(dd.format(DateTimeFormatter.ofPattern("EE", Locale.GERMAN)).take(2), color = if (isT) Orb.Blue else OC.Dim, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                        slots.forEach { start ->
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                week.forEachIndexed { wi, (dd, ls) ->
                                    val l = ls.firstOrNull { it.s == start }
                                    val isT = dd.format(DateTimeFormatter.BASIC_ISO_DATE).toInt() == today
                                    val cur = isT && l != null && nowMin in l.s until l.e
                                    Box(
                                        Modifier.size(30.dp, 18.dp).clip(RoundedCornerShape(5.dp))
                                            .background(if (l == null) Color(0x08FFFFFF) else stColor(l, false).copy(alpha = if (l.st == "ok") 0.32f else 0.55f))
                                            .then(if (cur) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(5.dp)) else Modifier)
                                            .clickable(enabled = l != null) {
                                                val key = dd.format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
                                                (0 until count).firstOrNull { days.getJSONObject(it).getInt("d") == key }?.let { dayIdx = it; mode = 0 }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (l != null) {
                                            Text(
                                                short(l.su), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                                                textDecoration = if (l.st == "entfall") TextDecoration.LineThrough else null,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusChip("Entfall", Orb.Coral)
                        StatusChip("Vertr.", Orb.Gold)
                        StatusChip("Raum", Orb.Blue)
                    }
                }
            }
            else -> {
                if (stats == null) {
                    item { Text("Statistik wird auf dem Galaxy berechnet. Einmal „Neu laden“ antippen.", color = OC.Dim, fontSize = 11.sp, textAlign = TextAlign.Center) }
                } else {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("week" to "Woche", "month" to "Monat", "year" to "Jahr").forEach { (k, label) ->
                                val o = stats.optJSONObject(k) ?: JSONObject()
                                Column(
                                    Modifier.width(54.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x12FFFFFF))
                                        .border(1.dp, Color(0x10FFFFFF), RoundedCornerShape(16.dp)).padding(vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(label.uppercase(), color = OC.Dim, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                    Text("${o.optInt("entfall")}", color = Orb.Coral, fontSize = 20.sp, fontWeight = FontWeight.Black)
                                    Text("${o.optInt("vertretung")}", color = Orb.Gold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${o.optInt("raum")}", color = Orb.Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("● Entfall", color = Orb.Coral, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            Text("● Vertretung", color = Orb.Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            Text("● Raum", color = Orb.Blue, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    val y = stats.optJSONObject("year")
                    if (y != null && y.optInt("total") > 0) {
                        item {
                            val ok = y.optInt("total") - y.optInt("entfall")
                            Text(
                                "Schuljahr: $ok von ${y.optInt("total")} Stunden fanden statt",
                                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                            )
                        }
                    }
                    item { SectionLabel("Wie oft du welches Fach hattest") }
                    val subs = stats.optJSONArray("subjects")
                    if (subs != null) {
                        val max = (0 until subs.length()).maxOfOrNull { subs.getJSONObject(it).optInt("planned") } ?: 1
                        for (i in 0 until subs.length()) {
                            val o = subs.getJSONObject(i)
                            item {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(o.optString("su"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                                        Text("${o.optInt("had")}×", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                    }
                                    Box(Modifier.padding(vertical = 3.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x14FFFFFF))) {
                                        Box(Modifier.fillMaxWidth(o.optInt("planned").toFloat() / max.coerceAtLeast(1)).height(4.dp).clip(RoundedCornerShape(2.dp)).background(subjColor(o.optString("su"))))
                                    }
                                    val extra = listOfNotNull(
                                        o.optInt("entfall").takeIf { it > 0 }?.let { "$it Entfall" },
                                        o.optInt("vertretung").takeIf { it > 0 }?.let { "$it Vertretung" },
                                    ).joinToString(" · ")
                                    if (extra.isNotEmpty()) Text(extra, color = OC.Dim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    item { Text("Seit ${stats.optString("from")} · Stand ${stats.optString("at")}", color = Color(0xFF55627A), fontSize = 9.sp, textAlign = TextAlign.Center) }
                }
            }
        }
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

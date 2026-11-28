package app.orbit.wear

import android.content.Context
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
    if (dayIdx < 0 && days != null) {
        dayIdx = (0 until count).firstOrNull { days.getJSONObject(it).getInt("d") >= today } ?: (count - 1).coerceAtLeast(0)
    }

    ListScreen("Stundenplan") {
        if (days == null || count == 0) {
            item {
                Text(
                    TT.err.ifEmpty { "Lade vom Galaxy …" }, color = OC.Dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                )
            }
            return@ListScreen
        }
        val d = days.getJSONObject(dayIdx.coerceIn(0, count - 1))
        val date = LocalDate.parse(d.getInt("d").toString(), DateTimeFormatter.BASIC_ISO_DATE)
        val isToday = d.getInt("d") == today
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("‹", false) { if (dayIdx > 0) dayIdx-- }
                Text(
                    if (isToday) "Heute" else date.format(DateTimeFormatter.ofPattern("EE dd.MM.", Locale.GERMAN)),
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                Pill("›", false) { if (dayIdx < count - 1) dayIdx++ }
            }
        }
        if (TT.err.isNotEmpty()) item { Text(TT.err, color = OC.Warn, fontSize = 10.sp, textAlign = TextAlign.Center) }
        val ls = d.getJSONArray("l")
        val nowMin = now.hour * 60 + now.minute
        for (k in 0 until ls.length()) {
            val l = ls.getJSONObject(k)
            val st = l.getString("st")
            val su = l.optString("sl").ifEmpty { l.getString("su") }
            val s = mins(l.getInt("s"))
            val e = mins(l.getInt("e"))
            val current = isToday && nowMin in s until e
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                        .background(if (current) OC.Pill else OC.Bubble).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(5.dp, 30.dp).clip(RoundedCornerShape(3.dp)).background(if (st == "ok") subjColor(l.getString("su")) else ttStatusColor(st)))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            su, color = if (st == "entfall") OC.Dim else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            textDecoration = if (st == "entfall") TextDecoration.LineThrough else null,
                        )
                        val sub = listOf(
                            l.optString("n").let { if (it.isNotEmpty()) "$it. Std" else "" },
                            hm(l.getInt("s")),
                            l.optString("ro"),
                            ttStatusText(st),
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                        Text(sub, color = if (st == "ok") OC.Dim else ttStatusColor(st), fontSize = 10.sp, maxLines = 1)
                        if (current) Text("noch ${e - nowMin} min", color = OC.Lav, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        val info = l.optString("info")
                        if (info.isNotBlank() && st != "ok") Text(info, color = OC.Dim, fontSize = 9.sp, maxLines = 2)
                    }
                }
            }
        }
        if (ls.length() == 0) item { Text("Kein Unterricht", color = OC.Dim, fontSize = 12.sp) }
        item { Spacer(Modifier.height(4.dp)) }
        item { Text("WebUntis · Stand $at", color = OC.Track, fontSize = 9.sp) }
        item { Pill("Neu laden", false) { TT.err = ""; scope.launch { PhoneLink.send(ctx, "/orbit/tt/get", "force") } } }
    }
}

package app.orbit.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val UGold = Color(0xFF6CB8FF)

fun statusColor(st: String) = when (st) {
    "entfall" -> Color(0xFFFF8A80)
    "vertretung" -> Color(0xFFFFB870)
    "raum" -> Color(0xFF7FC8FF)
    else -> Color(0xFF6BE3A0)
}

fun statusText(st: String) = when (st) {
    "entfall" -> "Entfall"
    "vertretung" -> "Vertretung"
    "raum" -> "Raumänderung"
    else -> ""
}

fun hhmm(v: Int) = "%02d:%02d".format(v / 100, v % 100)

@Composable
private fun UBtn(label: String, modifier: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(14.dp)).background(if (strong) UGold else Color(0xFF181818)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (strong) Color(0xFF000000) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun UntisSheet() {
    val ctx = LocalContext.current
    Untis.load(ctx)
    var link by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(Untis.server(ctx).ifEmpty { "" }) }
    var school by remember { mutableStateOf(Untis.school(ctx)) }
    var user by remember { mutableStateOf(Untis.user(ctx)) }
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showPw by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = UGold, unfocusedBorderColor = Color(0xFF2C2C2C), focusedTextColor = Color.White, unfocusedTextColor = Color.White)

    fun fetch() {
        busy = true
        Thread {
            val err = Untis.fetch(ctx)
            msg = err ?: "Stundenplan geladen"
            busy = false
        }.start()
    }

    Text("Stundenplan", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Text(Untis.status, color = if (Untis.status.startsWith("Fehler")) Color(0xFFFF8A80) else Color(0xFF8A8A8A), fontSize = 13.sp)

    if (!Untis.configured(ctx)) {
        Text(
            "Am einfachsten: In WebUntis unter Profil → Freigaben → „Zugriff über Untis Mobile“ den QR-Code anzeigen. " +
                "Mit der Samsung-Kamera scannen und den Link mit Orbit öffnen. Der Schlüssel bleibt nur auf diesem Handy.",
            color = Color(0xFF8A8A8A), fontSize = 12.sp,
        )
        OutlinedTextField(link, { link = it }, label = { Text("Oder Link aus dem QR-Code einfügen") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
        UBtn("Link übernehmen", Modifier.fillMaxWidth(), strong = true) {
            msg = if (Untis.fromLink(ctx, link)) { link = ""; "Eingerichtet" } else "Das ist kein Untis-Link (beginnt mit untis://)"
            if (Untis.configured(ctx)) fetch()
        }
        Text(
            if (showPw) "Anmeldung mit Passwort" else "Lieber mit Benutzername und Passwort",
            color = UGold, fontSize = 13.sp, modifier = Modifier.clickable { showPw = !showPw }.padding(vertical = 4.dp),
        )
        if (showPw) {
            OutlinedTextField(server, { server = it }, label = { Text("Server, z. B. gym-hksb.webuntis.com") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(school, { school = it }, label = { Text("Schule, z. B. gym-hksb") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(user, { user = it }, label = { Text("Benutzername") }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                pw, { pw = it }, label = { Text("Passwort") }, singleLine = true, colors = colors, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
            )
            Text("Mit Zwei-Faktor-Anmeldung klappt nur der QR-Weg.", color = Color(0xFF8A8A8A), fontSize = 11.sp)
            UBtn("Anmelden", Modifier.fillMaxWidth(), strong = true) {
                Untis.setPassword(ctx, server, school, user, pw)
                pw = ""
                fetch()
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UBtn(if (busy) "Lädt …" else "Jetzt abrufen", Modifier.weight(1f), strong = true) { if (!busy) fetch() }
            UBtn("Abmelden", Modifier.weight(1f)) { Untis.forget(ctx); msg = "Zugang gelöscht" }
        }
        UBtn("Zeiten in den Schulmodus übernehmen", Modifier.fillMaxWidth()) {
            val w = Untis.schoolWindows()
            if (w.isEmpty()) {
                msg = "Keine Stunden in dieser Woche gefunden"
            } else {
                for (d in 1..7) School.setWindow(ctx, d, w[d]?.first, w[d]?.second)
                School.setAuto(ctx, true)
                msg = "Schulmodus folgt jetzt dieser Woche: " + w.toSortedMap().entries.joinToString(", ") { (d, v) ->
                    listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")[d - 1] + " " + "%02d:%02d".format(v.first / 60, v.first % 60) + "–" + "%02d:%02d".format(v.second / 60, v.second % 60)
                }
            }
        }
    }
    if (msg.isNotEmpty()) Text(msg, color = Color(0xFF8A8A8A), fontSize = 12.sp)

    Untis.stats()?.let { st ->
        Text("STATISTIK SEIT " + st.optString("from"), color = Color(0xFF8A8A8A), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("week" to "Woche", "month" to "Monat", "year" to "Schuljahr").forEach { (k, label) ->
                val o = st.optJSONObject(k) ?: JSONObject()
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF141414)).padding(10.dp)) {
                    Text(label, color = Color(0xFF8A8A8A), fontSize = 11.sp)
                    Text("${o.optInt("entfall")}", color = statusColor("entfall"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Entfall", color = Color(0xFF8A8A8A), fontSize = 10.sp)
                    Text("${o.optInt("vertretung")}", color = statusColor("vertretung"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Vertretung", color = Color(0xFF8A8A8A), fontSize = 10.sp)
                }
            }
        }
        val subs = st.optJSONArray("subjects")
        if (subs != null) {
            for (i in 0 until minOf(subs.length(), 14)) {
                val o = subs.getJSONObject(i)
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(o.optString("su"), color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("${o.optInt("had")}×", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("  ${o.optInt("entfall")} Entfall", color = Color(0xFF8A8A8A), fontSize = 12.sp)
                }
            }
        }
    }

    val plan = Untis.plan
    if (plan != null) {
        val days = JSONObject(plan).getJSONArray("days")
        val today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
        var idx = (0 until days.length()).firstOrNull { days.getJSONObject(it).getInt("d") >= today } ?: -1
        if (idx >= 0) {
            val d = days.getJSONObject(idx)
            val date = LocalDate.parse(d.getInt("d").toString(), DateTimeFormatter.BASIC_ISO_DATE)
            Text(
                (if (d.getInt("d") == today) "HEUTE" else date.format(DateTimeFormatter.ofPattern("EEEE, dd.MM.", java.util.Locale.GERMAN)).uppercase()),
                color = Color(0xFF8A8A8A), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp),
            )
            val ls = d.getJSONArray("l")
            for (k in 0 until ls.length()) {
                val l = ls.getJSONObject(k)
                val st = l.getString("st")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF141414)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(4.dp, 34.dp).clip(RoundedCornerShape(2.dp)).background(statusColor(st)))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.width(52.dp)) {
                        Text(hhmm(l.getInt("s")), color = Color.White, fontSize = 13.sp)
                        Text(hhmm(l.getInt("e")), color = Color(0xFF4A4A4A), fontSize = 11.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            l.optString("sl").ifEmpty { l.getString("su") }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            textDecoration = if (st == "entfall") TextDecoration.LineThrough else null,
                        )
                        val sub = listOf(l.optString("ro"), l.optString("te"), statusText(st), l.optString("info")).filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = if (st == "ok") Color(0xFF8A8A8A) else statusColor(st), fontSize = 12.sp)
                    }
                }
            }
            if (ls.length() == 0) Text("Kein Unterricht", color = Color(0xFF8A8A8A), fontSize = 13.sp)
        }
    }
}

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
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Text
import java.util.Locale

/* ---------------- Einheiten ---------------- */

private fun convTemp(v: Double, from: Int, to: Int): Double {
    val k = when (from) { 0 -> v + 273.15; 1 -> v; else -> (v - 32) * 5 / 9 + 273.15 }
    return when (to) { 0 -> k - 273.15; 1 -> k; else -> (k - 273.15) * 9 / 5 + 32 }
}

@Composable
fun UnitsScreen() {
    val ctx = LocalContext.current
    val units = remember { LD.get(ctx).getJSONObject("UNITS") }
    val cats = remember { units.keys().asSequence().toList() }
    var c by remember { mutableIntStateOf(0) }
    var from by remember { mutableIntStateOf(0) }
    var to by remember { mutableIntStateOf(1) }
    var v by remember { mutableDoubleStateOf(1.0) }
    val arr = units.getJSONArray(cats[c])
    val names = (0 until arr.length()).map { arr.getJSONArray(it).getString(0) }
    val f = from.coerceIn(0, names.size - 1)
    val t = to.coerceIn(0, names.size - 1)
    val res = if (cats[c] == "Temperatur") convTemp(v, f, t) else v * arr.getJSONArray(f).getDouble(1) / arr.getJSONArray(t).getDouble(1)
    ListScreen("Einheiten") {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("‹") { c = (c + cats.size - 1) % cats.size; from = 0; to = 1 }
                Text(cats[c], color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Pill("›") { c = (c + 1) % cats.size; from = 0; to = 1 }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(OC.Bubble).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("${fmtDe(v)} ${names[f]}", color = Color.White, fontSize = 15.sp)
                Text("= ${fmtDe(res)} ${names[t]}", color = OC.Lav, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Pill("−1") { v -= 1 }
                Pill("+1") { v += 1 }
                Pill("×10") { v *= 10 }
                Pill("÷10") { v /= 10 }
            }
        }
        item { SectionLabel("Von") }
        item { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { names.take(4).forEachIndexed { i, n -> Pill(n, f == i) { from = i } } } }
        if (names.size > 4) item { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { names.drop(4).forEachIndexed { i, n -> Pill(n, f == i + 4) { from = i + 4 } } } }
        item { SectionLabel("Nach") }
        item { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { names.take(4).forEachIndexed { i, n -> Pill(n, t == i) { to = i } } } }
        if (names.size > 4) item { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { names.drop(4).forEachIndexed { i, n -> Pill(n, t == i + 4) { to = i + 4 } } } }
    }
}

/* ---------------- Molmasse ---------------- */

/** Summenformel wie H2SO4, Ca(OH)2 oder CuSO4·5H2O in Atome zerlegen. */
fun parseFormula(f: String, known: Set<String>): Map<String, Int> {
    val total = mutableMapOf<String, Int>()
    for (part in f.replace("*", "·").replace(".", "·").split("·")) {
        var s = part.trim()
        var mult = 1
        val lead = Regex("^(\\d+)").find(s)
        if (lead != null) {
            mult = lead.value.toInt()
            s = s.substring(lead.value.length)
        }
        var i = 0
        fun num(): Int {
            val st = i
            while (i < s.length && s[i].isDigit()) i++
            return if (i > st) s.substring(st, i).toInt() else 1
        }
        fun group(): MutableMap<String, Int> {
            val m = mutableMapOf<String, Int>()
            while (i < s.length && s[i] != ')') {
                if (s[i] == '(') {
                    i++
                    val inner = group()
                    if (i < s.length && s[i] == ')') i++ else error("Klammer fehlt")
                    val n = num()
                    inner.forEach { (k, v) -> m[k] = (m[k] ?: 0) + v * n }
                } else if (s[i].isUpperCase()) {
                    var sym = s[i].toString()
                    i++
                    if (i < s.length && s[i].isLowerCase()) { sym += s[i]; i++ }
                    if (sym !in known) error("Unbekannt: $sym")
                    val n = num()
                    m[sym] = (m[sym] ?: 0) + n
                } else {
                    error("Zeichen „${s[i]}“")
                }
            }
            return m
        }
        val g = group()
        if (i < s.length) error("Klammer zu viel")
        g.forEach { (k, v) -> total[k] = (total[k] ?: 0) + v * mult }
    }
    return total
}

private val MOLKEYS = listOf("H", "C", "N", "O", "S", "P", "Cl", "Na", "K", "Ca", "Mg", "Fe", "Cu", "Zn", "Al", "F", "Br", "I", "Si", "Ag")

@Composable
fun MolarScreen() {
    val ctx = LocalContext.current
    val d = remember { LD.get(ctx) }
    val mass = remember {
        val p = d.getJSONArray("PSE")
        (0 until p.length()).associate { p.getJSONArray(it).getString(1) to p.getJSONArray(it).getDouble(3) }
    }
    val presets = remember { d.getJSONArray("PRESETS").strs() }
    var f by remember { mutableStateOf("H2SO4") }
    val res = runCatching { parseFormula(f, mass.keys) }
    ListScreen("Molmasse") {
        item {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(OC.Bubble).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(f.ifEmpty { "Formel" }, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                val r = res.getOrNull()
                if (r != null && r.isNotEmpty()) {
                    val m = r.entries.sumOf { (k, v) -> mass.getValue(k) * v }
                    Text(String.format(Locale.GERMAN, "%.3f g/mol", m), color = OC.Lav, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        r.entries.joinToString(" · ") { (k, v) -> k + ": " + String.format(Locale.GERMAN, "%.1f %%", mass.getValue(k) * v / m * 100) },
                        color = OC.Dim, fontSize = 10.sp, textAlign = TextAlign.Center,
                    )
                } else if (f.isNotEmpty()) {
                    Text(res.exceptionOrNull()?.message ?: "", color = OC.Warn, fontSize = 11.sp)
                }
            }
        }
        MOLKEYS.chunked(5).forEach { row ->
            item { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { row.forEach { k -> KeyDot(k) { f += k } } } }
        }
        item { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { listOf("2", "3", "4", "5", "6").forEach { k -> KeyDot(k) { f += k } } } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { listOf("(", ")", "·", "⌫", "C").forEach { k -> KeyDot(k) { f = when (k) { "⌫" -> f.dropLast(1); "C" -> ""; else -> f + k } } } } }
        item { SectionLabel("Beispiele") }
        items(presets) { p -> InfoRow(p, "›") { f = p } }
    }
}

@Composable
private fun KeyDot(k: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(if (k.first().isLetter()) OC.Pill else OC.Bubble).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(k, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

/* ---------------- Periodensystem ---------------- */

private val ART_COL = mapOf(
    "Nichtmetall" to Color(0xFF8EE3C8), "Edelgas" to Color(0xFFC8BFFF), "Alkalimetall" to Color(0xFFFF9B8A),
    "Erdalkalimetall" to Color(0xFFFFB38A), "Übergangsmetall" to Color(0xFFA8C7FF), "Halbmetall" to Color(0xFFC7E67A),
    "Halogen" to Color(0xFFFFD98A), "Metall" to Color(0xFF9FC2E8), "Lanthanoid" to Color(0xFFFFA8D9), "Actinoid" to Color(0xFFE3A6FF),
)

@Composable
fun PseScreen() {
    val ctx = LocalContext.current
    val list = remember {
        val p = LD.get(ctx).getJSONArray("PSE")
        (0 until p.length()).map { p.getJSONArray(it) }
    }
    var open by remember { mutableIntStateOf(-1) }
    ListScreen("Periodensystem") {
        items(list.size) { i ->
            val e = list[i]
            val col = ART_COL[e.getString(4)] ?: OC.Lav
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (open == i) OC.Pill else OC.Bubble)
                    .clickable { open = if (open == i) -1 else i }.padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(col), contentAlignment = Alignment.Center) {
                        Text(e.getString(1), color = OC.OnLav, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(e.getString(2), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Nr. ${e.getInt(0)} · ${fmtDe(e.getDouble(3))} u", color = OC.Dim, fontSize = 10.sp)
                    }
                }
                if (open == i) {
                    Text(
                        "${e.getString(4)} · Periode ${e.get(5)} · Gruppe ${e.get(6)}",
                        color = col, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}


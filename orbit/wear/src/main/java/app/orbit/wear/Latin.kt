package app.orbit.wear

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import org.json.JSONArray
import org.json.JSONObject

/** Lern- und Rechendaten aus assets/orbit-data.json. */
object LD {
    private var j: JSONObject? = null
    fun get(ctx: Context): JSONObject = j ?: JSONObject(ctx.assets.open("orbit-data.json").bufferedReader().readText()).also { j = it }
}

fun JSONArray.strs(): List<String> = (0 until length()).map { getString(it) }
fun JSONObject.strs(k: String): List<String> = getJSONArray(k).strs()

private val ENDC = Color(0xFFFFB38A)
val PERS = listOf("ich", "du", "er, sie, es", "wir", "ihr", "sie")
val TENSES = listOf("Präsens", "Imperfekt", "Futur I", "Perfekt", "Plusquamperfekt", "Futur II")
private val MODES = listOf("Aktiv", "Konjunktiv", "Passiv")
private val CAS = listOf("Nom.", "Gen.", "Dat.", "Akk.", "Abl.")

/** Konjugation: Liste aus (Stamm, Endung) für die 6 Personen, oder null wenn es die Form nicht gibt. */
fun conj(d: JSONObject, v: String, mode: Int, t: Int): List<Pair<String, String>>? {
    val V = d.getJSONObject("LV").getJSONObject(v)
    val PF = d.getJSONObject("PF")
    val END = d.getJSONObject("END")
    val ESSE = d.getJSONObject("ESSE")
    val pe6 = d.strs("PE6")
    val pp6 = d.strs("PP6")
    fun pf(arr: List<String>, st: String) = arr.map { st to it }
    fun bare(arr: List<String>) = arr.map { "" to it }
    if (V.has("irr")) {
        val r = d.getJSONObject("IRR").getJSONObject(v)
        val stem = r.getString("pf")
        if (mode == 2) return null
        if (mode == 0) {
            return when (t) {
                0 -> bare(r.strs("pres"))
                1 -> bare(r.strs("impf"))
                2 -> bare(r.strs("fut"))
                3 -> if (r.has("perf")) bare(r.strs("perf")) else pf(PF.strs("perf"), stem)
                4 -> pf(PF.strs("plq"), stem)
                else -> pf(PF.strs("fut2"), stem)
            }
        }
        return when (t) {
            0 -> bare(r.strs("kpres"))
            1 -> bare(r.strs("kimpf"))
            3 -> pf(PF.strs("kperf"), stem)
            4 -> if (r.has("kplq")) bare(r.strs("kplq")) else pf(PF.strs("kplq"), stem)
            else -> null
        }
    }
    val k = V.getString("k")
    val p = V.getString("p")
    val impf = END.getJSONObject("impf").getString(k)
    if (mode == 0) {
        return when (t) {
            0 -> END.getJSONObject("pres").getJSONArray(k).strs().map { p to it }
            1 -> pe6.map { p to impf + it }
            2 -> END.getJSONObject("fut").getJSONArray(k).strs().map { p to it }
            3 -> pf(PF.strs("perf"), V.getString("pf"))
            4 -> pf(PF.strs("plq"), V.getString("pf"))
            else -> pf(PF.strs("fut2"), V.getString("pf"))
        }
    }
    if (mode == 1) {
        return when (t) {
            0 -> END.getJSONObject("kpres").getJSONArray(k).strs().map { p to it }
            1 -> pe6.map { V.getString("inf") to it }
            3 -> pf(PF.strs("kperf"), V.getString("pf"))
            4 -> pf(PF.strs("kplq"), V.getString("pf"))
            else -> null
        }
    }
    return when (t) {
        0 -> END.getJSONObject("ppres").getJSONArray(k).strs().map { p to it }
        1 -> pp6.map { p to impf + it }
        2 -> END.getJSONObject("pfut").getJSONArray(k).strs().map { p to it }
        else -> {
            val aux = ESSE.strs(if (t == 3) "pres" else if (t == 4) "impf" else "fut")
            aux.mapIndexed { i, a -> V.getString("ppp") to (if (i < 3) "us " else "i ") + a }
        }
    }
}

@Composable
fun FormRow(left: String, stem: String, end: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(OC.Bubble).padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(left, color = OC.Dim, fontSize = 11.sp, modifier = Modifier.width(62.dp))
        Text(
            buildAnnotatedString {
                append(stem)
                withStyle(SpanStyle(color = ENDC, fontWeight = FontWeight.Bold)) { append(end) }
            },
            color = Color.White, fontSize = 14.sp,
        )
    }
}

@Composable
fun PillRow(items: List<String>, sel: Int, onSel: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        items.forEachIndexed { i, s -> Pill(s, sel == i) { onSel(i) } }
    }
}

@Composable
fun LatinConjScreen() {
    val ctx = LocalContext.current
    val d = remember { LD.get(ctx) }
    val verbs = remember { d.getJSONObject("LV").keys().asSequence().toList() }
    var v by remember { mutableIntStateOf(0) }
    var m by remember { mutableIntStateOf(0) }
    var t by remember { mutableIntStateOf(0) }
    val forms = conj(d, verbs[v], m, t)
    ListScreen("Konjugation") {
        item { PillRow(verbs.take(4), if (v < 4) v else -1) { v = it } }
        item { PillRow(verbs.drop(4), if (v >= 4) v - 4 else -1) { v = it + 4 } }
        item { Text(d.getJSONObject("LV").getJSONObject(verbs[v]).getString("de"), color = OC.Dim, fontSize = 11.sp) }
        item { PillRow(MODES, m) { m = it } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("‹") { t = (t + 5) % 6 }
                Text(TENSES[t], color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Pill("›") { t = (t + 1) % 6 }
            }
        }
        if (forms == null) {
            item { Text("Diese Form gibt es so nicht.", color = OC.Dim, fontSize = 12.sp) }
        } else {
            forms.forEachIndexed { i, (st, e) -> item { FormRow(PERS[i], st, e) } }
        }
    }
}

@Composable
fun LatinDeclScreen() {
    val ctx = LocalContext.current
    val d = remember { LD.get(ctx) }
    val decl = remember { d.getJSONArray("DECL") }
    var i by remember { mutableIntStateOf(0) }
    var pl by remember { mutableStateOf(false) }
    val D = decl.getJSONArray(i)
    val name = D.getString(0)
    fun special(c: Int): String? = when {
        name == "3. Dekl. n" && (c == 0 || c == 3) && !pl -> "nomen"
        name == "o-Dekl. -er" && c == 0 && !pl -> "puer"
        name == "3. Dekl. kons." && c == 0 && !pl -> "mercator"
        else -> null
    }
    ListScreen("Deklination") {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("‹") { i = (i + decl.length() - 1) % decl.length() }
                Text(name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Pill("›") { i = (i + 1) % decl.length() }
            }
        }
        item { Text(D.getString(1) + " · " + D.getString(2), color = OC.Dim, fontSize = 11.sp, textAlign = TextAlign.Center) }
        item { PillRow(listOf("Singular", "Plural"), if (pl) 1 else 0) { pl = it == 1 } }
        val ends = D.getJSONArray(if (pl) 5 else 4).strs()
        CAS.forEachIndexed { c, cas ->
            item {
                val sp = special(c)
                if (sp != null) FormRow(cas, sp, "") else FormRow(cas, D.getString(3), ends[c])
            }
        }
        if (D.length() > 6) item { Text(D.getString(6), color = OC.Dim, fontSize = 10.sp, textAlign = TextAlign.Center) }
    }
}

@Composable
fun LatinPronScreen() {
    val ctx = LocalContext.current
    val d = remember { LD.get(ctx) }
    val pron = remember { d.getJSONObject("PRON") }
    val keys = remember { pron.keys().asSequence().toList() }
    var k by remember { mutableIntStateOf(0) }
    var pl by remember { mutableStateOf(false) }
    val P = pron.getJSONArray(keys[k])
    ListScreen("Pronomen") {
        item { PillRow(keys.map { it.substringBefore(',') }, k) { k = it } }
        item { PillRow(listOf("Singular", "Plural"), if (pl) 1 else 0) { pl = it == 1 } }
        item { Text("m · f · n", color = OC.Dim, fontSize = 11.sp) }
        CAS.forEachIndexed { c, cas ->
            val row = P.getJSONArray(c).strs().let { if (pl) it.subList(3, 6) else it.subList(0, 3) }
            item { FormRow(cas, row.joinToString(" · "), "") }
        }
    }
}

@Composable
fun LatinGramScreen() {
    val ctx = LocalContext.current
    val d = remember { LD.get(ctx) }
    val g = remember { d.getJSONObject("LGRAM") }
    val keys = remember { g.keys().asSequence().toList() }
    var k by remember { mutableIntStateOf(-1) }
    ListScreen(if (k < 0) "Grammatik" else keys[k]) {
        if (k < 0) {
            keys.forEachIndexed { i, s -> item { InfoRow(s, "›") { k = i } } }
        } else {
            item { Pill("‹ Übersicht") { k = -1 } }
            val arr = g.getJSONArray(keys[k])
            for (i in 0 until arr.length()) {
                val e = arr.getJSONArray(i).strs()
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OC.Bubble).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(e[0], color = OC.Lav, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(e[1], color = Color.White, fontSize = 12.sp)
                        if (e.size > 2 && e[2].isNotBlank()) Text(e[2], color = ENDC, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/** Stammformen-Quiz: Perfekt oder PPP zur Grundform. */
@Composable
fun StammQuizScreen() {
    val ctx = LocalContext.current
    val d = remember { LD.get(ctx) }
    val list = remember {
        val a = d.getJSONArray("STAMM")
        (0 until a.length()).map { a.getJSONArray(it).strs() }
    }
    QuizScreen("Stammformen") {
        val e = list.random()
        val parts = e[1].split("·").map { it.trim() }
        val askPpp = parts.size > 2 && parts[2] != "–" && Math.random() < 0.4
        val idx = if (askPpp) 2 else 1
        val right = parts.getOrElse(idx) { "–" }
        val others = list.filter { it != e }.mapNotNull { o -> o[1].split("·").map { it.trim() }.getOrNull(idx) }
            .filter { it != right && it != "–" }.distinct().shuffled().take(3)
        val all = (others + right).shuffled()
        Question(e[0] + ": " + (if (askPpp) "PPP?" else "Perfekt?"), all, all.indexOf(right))
    }
}

/** Vokabel-Karten aus dem Grundwortschatz: tippen dreht um. */
@Composable
fun LatinVocabScreen() {
    val ctx = LocalContext.current
    val d = remember { LD.get(ctx) }
    val list = remember { val a = d.getJSONArray("GWS"); (0 until a.length()).map { a.getJSONArray(it).strs() }.shuffled() }
    var i by remember { mutableIntStateOf(0) }
    var flip by remember { mutableStateOf(false) }
    var known by remember { mutableIntStateOf(0) }
    val e = list[i % list.size]
    Screen("Vokabeln", edge = "Weiter", onEdge = { i++; flip = false }) {
        Text("${i % list.size + 1} / ${list.size} · gewusst $known", color = OC.Dim, fontSize = 10.sp)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (flip) OC.Pill else OC.Bubble)
                .clickable { flip = !flip }.padding(14.dp),
        ) {
            Text(
                if (flip) e[1] else e[0], color = if (flip) OC.Lav else Color.White, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Pill("Gewusst", false) { known++; i++; flip = false }
            Pill("Umdrehen", flip) { flip = !flip }
        }
    }
}

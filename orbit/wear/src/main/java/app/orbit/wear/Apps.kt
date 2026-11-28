package app.orbit.wear

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhonelinkRing
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import kotlin.math.roundToInt
import kotlin.math.sqrt

val CATS = listOf("Galaxy & PC", "Schule & Rechnen", "Lernen", "Am Handgelenk", "Messen & Sport", "Latein")

data class Feature(
    val route: String,
    val name: String,
    val icon: ImageVector,
    val cat: Int,
    val col: Color,
    val keys: String = "",
)

val FEATURES = listOf(
    Feature("camera", "Kamera", Icons.Filled.PhotoCamera, 0, Color(0xFFA8C7FF), "foto bild zoom auslöser selfie fernauslöser"),
    Feature("control", "Galaxy steuern", Icons.Filled.Tune, 0, Color(0xFFB9AEFF), "taschenlampe licht lautlos nicht stören musik lautstärke klingelton schulmodus"),
    Feature("battery", "Handy-Akku", Icons.Filled.BatteryFull, 0, Color(0xFF6BE3A0), "akku laden prozent batterie"),
    Feature("findphone", "Handy finden", Icons.Filled.PhonelinkRing, 0, Color(0xFFFFC069), "suchen klingeln verloren"),
    Feature("mirror", "Handy-Bildschirm", Icons.Filled.Smartphone, 0, Color(0xFF9FC2E8), "bildschirm spiegeln handy bedienen fernsteuern display"),
    Feature("pc", "PC-Steuerung", Icons.Filled.Computer, 0, Color(0xFFB5C4E8), "pc computer maus touchpad tastatur folien präsentation herunterfahren"),
    Feature("plan", "Stundenplan", Icons.Filled.CalendarMonth, 1, Color(0xFFFFD98A), "stundenplan webuntis untis schule stunde entfall vertretung raum"),
    Feature("calc", "Rechner", Icons.Filled.Calculate, 1, Color(0xFF9FC2E8), "rechnen taschenrechner sinus wurzel"),
    Feature("formulas", "Formeln", Icons.Filled.Functions, 1, Color(0xFFC8BFFF), "formel formelsammlung mathe physik chemie"),
    Feature("units", "Einheiten", Icons.Filled.SwapHoriz, 1, Color(0xFF8FE3D0), "einheiten umrechnen länge masse temperatur"),
    Feature("molar", "Molmasse", Icons.Filled.Science, 1, Color(0xFFC7E67A), "molmasse chemie formel g/mol"),
    Feature("pse", "Periodensystem", Icons.Filled.GridOn, 1, Color(0xFFFF9B8A), "periodensystem elemente chemie atommasse"),
    Feature("talk", "Referat-Timer", Icons.Filled.RecordVoiceOver, 1, Color(0xFFFFB38A), "vortrag präsentation redezeit referat"),
    Feature("teams", "Gruppen auslosen", Icons.Filled.Groups, 1, Color(0xFF8FE3D0), "gruppen zufall klasse auslosen"),
    Feature("mathq", "Kopfrechnen", Icons.Filled.Quiz, 2, Color(0xFFFFD27A), "quiz rechnen üben kopfrechnen"),
    Feature("capitals", "Hauptstädte", Icons.Filled.Flag, 2, Color(0xFF7FC8FF), "quiz länder erdkunde hauptstadt"),
    Feature("lconj", "Konjugation", Icons.Filled.Translate, 5, Color(0xFFFFB38A), "latein konjugation verb zeit"),
    Feature("ldecl", "Deklination", Icons.Filled.TableRows, 5, Color(0xFFFFD98A), "latein deklination nomen fall"),
    Feature("lpron", "Pronomen", Icons.Filled.Person, 5, Color(0xFFA8C7FF), "latein pronomen is hic ille qui"),
    Feature("lgram", "Latein-Grammatik", Icons.Filled.MenuBook, 5, Color(0xFFC8BFFF), "latein grammatik aci partizip ablativ"),
    Feature("lstamm", "Stammformen-Quiz", Icons.Filled.Quiz, 5, Color(0xFF8EE3C8), "latein stammformen perfekt ppp quiz"),
    Feature("lvok", "Latein-Vokabeln", Icons.Filled.Style, 5, Color(0xFFFFA8D9), "latein vokabeln karteikarten wortschatz"),
    Feature("stopwatch", "Stoppuhr", Icons.Filled.Timer, 3, Color(0xFF9FD8FF), "zeit runden stoppen"),
    Feature("timer", "Timer", Icons.Filled.HourglassBottom, 3, Color(0xFFFFB38A), "countdown küche wecker minuten"),
    Feature("focus", "Fokus", Icons.Filled.SelfImprovement, 3, Color(0xFFFF8F7A), "pomodoro lernen konzentration"),
    Feature("breathe", "Atmen", Icons.Filled.Spa, 3, Color(0xFF8EE3C8), "entspannen ruhe atmung"),
    Feature("water", "Trinken", Icons.Filled.WaterDrop, 3, Color(0xFF6FB8FF), "wasser gläser trinken"),
    Feature("habits", "Gewohnheiten", Icons.Filled.TaskAlt, 3, Color(0xFFC7E67A), "haken täglich gewohnheit"),
    Feature("counter", "Zähler", Icons.Filled.AddCircle, 3, Color(0xFFFFA8D9), "zählen zähler"),
    Feature("decide", "Entscheider", Icons.Filled.Casino, 3, Color(0xFFD1B3FF), "würfel münze zufall ja nein"),
    Feature("split", "Rechnung teilen", Icons.Filled.Receipt, 3, Color(0xFFFFD27A), "geld trinkgeld bezahlen rechnung"),
    Feature("world", "Weltzeit", Icons.Filled.Public, 3, Color(0xFF9FC2E8), "uhrzeit städte zeitzone"),
    Feature("light", "Uhr-Licht", Icons.Filled.FlashlightOn, 3, Color(0xFFFFF1B8), "lampe hell licht"),
    Feature("compass", "Kompass", Icons.Filled.Explore, 4, Color(0xFFFF9B8A), "norden richtung kompass"),
    Feature("level", "Wasserwaage", Icons.Filled.Straighten, 4, Color(0xFFA9E58B), "neigung gerade wasserwaage"),
    Feature("noise", "Lärm-Messer", Icons.Filled.GraphicEq, 4, Color(0xFFFFBF70), "laut lärm dezibel db"),
    Feature("metro", "Metronom", Icons.Filled.Speed, 4, Color(0xFFE3A6FF), "takt bpm musik metronom"),
    Feature("hiit", "Intervalltraining", Icons.Filled.FitnessCenter, 4, Color(0xFFFF7B6E), "sport training workout intervall"),
)

fun subFor(route: String): String = when (route) {
    "stopwatch" -> if (SW.running) "läuft" else "bereit"
    "focus" -> if (Focus.running) "${Focus.phase} läuft" else "${Data.focusDone} Runden heute"
    "breathe" -> "${Data.breaths} Atemzüge heute"
    "water" -> "${Data.water} von ${Data.waterGoal} Gläsern"
    "habits" -> "${Data.habits.count { it }} von ${Data.HABITS.size} erledigt"
    "counter" -> "${Data.counter}"
    "decide" -> "Würfel, Münze, Ja/Nein"
    "world" -> "6 Städte"
    "light" -> "Weiß oder Rot"
    "battery" -> if (PhoneLink.pct < 0) "Galaxy" else "${PhoneLink.pct} %"
    "camera" -> "Vorschau, Zoom, Auslösen"
    "control" -> if (PhoneLink.school) "Schulmodus an" else "Licht, Ruhe, Musik"
    "calc" -> "wissenschaftlich"
    "formulas" -> "Mathe, Physik, Chemie"
    "findphone" -> if (PhoneLink.ringing) "klingelt" else "klingeln lassen"
    "timer" -> if (TimerState.running) "läuft" else "Krone stellt Minuten"
    "talk" -> "Vibration zur Hälfte und am Ende"
    "teams" -> "Zufällige Gruppen"
    "mathq" -> "Plus, Minus, Mal, Geteilt"
    "capitals" -> "${CAPITALS.size} Länder"
    "split" -> "Pro Person mit Trinkgeld"
    "compass" -> "Himmelsrichtung"
    "pc" -> "Touchpad, Tastatur, Folien"
    "mirror" -> "Sehen und antippen"
    "plan" -> "WebUntis mit Entfall und Vertretung"
    "units" -> "Länge, Masse, Temperatur …"
    "molar" -> "Summenformel in g/mol"
    "pse" -> "Elemente mit Atommasse"
    "lconj" -> "Alle Zeiten, Aktiv, Konjunktiv, Passiv"
    "ldecl" -> "a-, o-, 3., u-, e-Deklination"
    "lpron" -> "is, hic, ille, qui"
    "lgram" -> "AcI, Partizipien, Konjunktiv …"
    "lstamm" -> "Perfekt und PPP"
    "lvok" -> "Grundwortschatz als Karten"
    "level" -> "Neigung in Grad"
    "noise" -> "ungefähre Lautstärke"
    "metro" -> "Takt per Vibration"
    "hiit" -> "30 s / 15 s, 8 Runden"
    else -> ""
}

/* ---------------- Bausteine ---------------- */

/** Farbiger Kreis mit Symbol, wie die App-Symbole der Pixel Watch. */
@Composable
fun AppBubble(f: Feature, modifier: Modifier) {
    Box(
        modifier.clip(CircleShape)
            .background(Brush.linearGradient(listOf(lerp(f.col, Color.White, 0.35f), f.col))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(f.icon, contentDescription = f.name, tint = Color(0xFF15121F), modifier = Modifier.fillMaxSize(0.5f))
    }
}

/** Suchfeld mit wanderndem Farbverlauf. */
@Composable
fun SearchPill(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "pill")
    val shift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Reverse), label = "shift")
    val shape = RoundedCornerShape(50)
    Row(
        modifier.clip(shape)
            .background(Color(0xFF1C1A24))
            .border(
                1.5.dp,
                Brush.linearGradient(
                    listOf(GEM[0], GEM[1], GEM[2], GEM[3]),
                    start = androidx.compose.ui.geometry.Offset(-200f + 400f * shift, 0f),
                    end = androidx.compose.ui.geometry.Offset(200f + 400f * shift, 0f),
                ),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Mic, contentDescription = null, tint = GEM[0], modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Suchen", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** Umschalter unten: Waben oder Liste. */
@Composable
fun ViewToggle(modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color(0xE6222029)).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(true to Icons.Filled.GridView, false to Icons.AutoMirrored.Filled.List).forEach { (g, ic) ->
            val on = Data.gridView == g
            Box(
                Modifier.size(30.dp, 24.dp).clip(RoundedCornerShape(50)).background(if (on) OC.Lav else Color.Transparent)
                    .clickable {
                        Data.gridView = g
                        Data.save()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(ic, contentDescription = if (g) "Waben" else "Liste", tint = if (on) OC.OnLav else OC.Dim, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
fun Apps(open: (String) -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Crossfade(Data.gridView, label = "ansicht") { g -> if (g) HoneyGrid(open) else AppList(open) }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(44.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))),
        )
        ViewToggle(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
    }
}

@Composable
private fun AppList(open: (String) -> Unit) {
    ListScreen("Orbit") {
        item { SearchPill(Modifier.padding(bottom = 4.dp)) { open("voice") } }
        CATS.forEachIndexed { ci, cat ->
            item { SectionLabel(cat) }
            items(FEATURES.filter { it.cat == ci }) { f -> AppChip(f.name, subFor(f.route), f.icon) { open(f.route) } }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

/* ---------------- Waben-Ansicht ---------------- */

private class Slot(val f: Feature?, val label: String?, val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * Symbole in Wabenreihen (3 und 4 abwechselnd), nach Kategorie gruppiert.
 * Zum Rand hin werden sie kleiner und rücken zur Mitte, wie beim Launcher der Pixel Watch.
 */
@Composable
private fun HoneyGrid(open: (String) -> Unit) {
    val scroll = rememberScrollState()
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    val density = LocalDensity.current
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .rotaryScrollable(RotaryScrollableDefaults.behavior(scroll), fr),
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val icon = w * 0.2f
        val step = icon + w * 0.04f
        val rowStep = step * 0.88f
        val slots = remember(w, h) {
            val list = mutableListOf<Slot>()
            var y = h * 0.16f
            list += Slot(null, "search", w * 0.25f, y, w * 0.5f, icon * 0.75f)
            y += icon * 1.0f
            CATS.forEachIndexed { ci, cat ->
                list += Slot(null, cat, w * 0.1f, y, w * 0.8f, icon * 0.4f)
                y += icon * 0.5f
                val fs = FEATURES.filter { it.cat == ci }
                var i = 0
                var row = 0
                while (i < fs.size) {
                    val n = if (row % 2 == 0) 3 else 4
                    val take = minOf(n, fs.size - i)
                    val cx = w / 2f
                    for (k in 0 until take) {
                        val off = (k - (take - 1) / 2f) * step
                        list += Slot(fs[i + k], null, cx + off - icon / 2f, y, icon, icon)
                    }
                    i += take
                    row++
                    y += rowStep
                }
                y += icon * 0.25f
            }
            list += Slot(null, "end", 0f, y + h * 0.45f, 1f, 1f)
            list
        }
        val total = slots.last().y
        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(with(density) { total.toDp() })) {
                slots.forEach { s ->
                    if (s.label == "end") return@forEach
                    val m = Modifier
                        .offset { IntOffset(s.x.roundToInt(), s.y.roundToInt()) }
                        .size(with(density) { s.w.toDp() }, with(density) { s.h.toDp() })
                        .graphicsLayer {
                            val cy = s.y + s.h / 2f - scroll.value
                            val dy = (cy - h / 2f) / (h / 2f)
                            val dx = (s.x + s.w / 2f - w / 2f) / (w / 2f)
                            val r = sqrt(dx * dx * 0.55f + dy * dy)
                            val sc = if (r < 0.6f) 1f else (1f - (r - 0.6f) / 0.48f).coerceIn(0f, 1f)
                            scaleX = sc
                            scaleY = sc
                            alpha = (sc * 1.4f).coerceIn(0f, 1f)
                            translationX = -(s.x + s.w / 2f - w / 2f) * (1f - sc) * 0.3f
                            translationY = -(cy - h / 2f) * (1f - sc) * 0.35f
                        }
                    when {
                        s.f != null -> AppBubble(s.f, m.clickable { open(s.f.route) })
                        s.label == "search" -> Box(m, contentAlignment = Alignment.Center) { SearchPill { open("voice") } }
                        else -> Box(m, contentAlignment = Alignment.Center) {
                            Text(
                                s.label!!.uppercase(), color = OC.Dim, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp, textAlign = TextAlign.Center, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        TopScrim()
        CurvedTime()
    }
}


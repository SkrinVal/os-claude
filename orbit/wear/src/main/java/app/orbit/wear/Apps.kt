package app.orbit.wear

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import kotlin.math.sqrt

val Cream = Color(0xFFF4F3EF)

/** Für Rekorde in den Untertiteln. */
var appCtx: android.content.Context? = null

val CATS = listOf("Galaxy & PC", "Schule & Rechnen", "Lernen", "Am Handgelenk", "Messen & Sport", "Latein", "Spiele")

data class Feature(
    val route: String,
    val name: String,
    val icon: ImageVector,
    val cat: Int,
    val col: Color,
    val keys: String = "",
)

val FEATURES = listOf(
    Feature("claude", "Claude", Icons.Filled.Forum, 0, Color(0xFFEDEBE6), "claude ki chat fragen code claude code sitzung programmieren"),
    Feature("tiktok", "TikTok", Icons.Filled.Slideshow, 0, Color(0xFFEDEBE6), "tiktok videos kurzvideos feed scrollen"),
    Feature("camera", "Kamera", Icons.Filled.PhotoCamera, 0, Color(0xFFFF5A1F), "foto bild zoom auslöser selfie fernauslöser"),
    Feature("control", "Galaxy steuern", Icons.Filled.Tune, 0, Color(0xFFFF5A1F), "taschenlampe licht lautlos nicht stören musik lautstärke klingelton schulmodus"),
    Feature("battery", "Handy-Akku", Icons.Filled.BatteryFull, 0, Color(0xFFFF5A1F), "akku laden prozent batterie"),
    Feature("findphone", "Handy finden", Icons.Filled.PhonelinkRing, 0, Color(0xFFFF5A1F), "suchen klingeln verloren"),
    Feature("mirror", "Handy-Bildschirm", Icons.Filled.Smartphone, 0, Color(0xFFFF5A1F), "bildschirm spiegeln handy bedienen fernsteuern display"),
    Feature("pc", "PC-Steuerung", Icons.Filled.Computer, 0, Color(0xFFFF5A1F), "pc computer maus touchpad tastatur folien präsentation herunterfahren"),
    Feature("now", "Jetzt", Icons.Filled.Schedule, 1, Color(0xFF8CCBFF), "jetzt stunde restzeit wie lange noch pause nächste"),
    Feature("plan", "Stundenplan", Icons.Filled.CalendarMonth, 1, Color(0xFFFFC24A), "stundenplan webuntis untis schule stunde entfall vertretung raum"),
    Feature("calc", "Rechner", Icons.Filled.Calculate, 1, Color(0xFFFFC24A), "rechnen taschenrechner sinus wurzel"),
    Feature("formulas", "Formeln", Icons.Filled.Functions, 1, Color(0xFFFFC24A), "formel formelsammlung mathe physik chemie"),
    Feature("units", "Einheiten", Icons.Filled.SwapHoriz, 1, Color(0xFFFFC24A), "einheiten umrechnen länge masse temperatur"),
    Feature("molar", "Molmasse", Icons.Filled.Science, 1, Color(0xFFFFC24A), "molmasse chemie formel g/mol"),
    Feature("pse", "Periodensystem", Icons.Filled.GridOn, 1, Color(0xFFFFC24A), "periodensystem elemente chemie atommasse"),
    Feature("talk", "Referat-Timer", Icons.Filled.RecordVoiceOver, 1, Color(0xFFFFC24A), "vortrag präsentation redezeit referat"),
    Feature("teams", "Gruppen auslosen", Icons.Filled.Groups, 1, Color(0xFFFFC24A), "gruppen zufall klasse auslosen"),
    Feature("mathq", "Kopfrechnen", Icons.Filled.Quiz, 2, Color(0xFF9BE15D), "quiz rechnen üben kopfrechnen"),
    Feature("capitals", "Hauptstädte", Icons.Filled.Flag, 2, Color(0xFF9BE15D), "quiz länder erdkunde hauptstadt"),
    Feature("redox", "Redox", Icons.Filled.ElectricBolt, 2, Color(0xFF9BE15D), "redox chemie oxidation reduktion elektrolyse lernkarten karten redoxreihe"),
    Feature("lconj", "Konjugation", Icons.Filled.Translate, 5, Color(0xFFFF9B7A), "latein konjugation verb zeit"),
    Feature("ldecl", "Deklination", Icons.Filled.TableRows, 5, Color(0xFFFF9B7A), "latein deklination nomen fall"),
    Feature("lpron", "Pronomen", Icons.Filled.Person, 5, Color(0xFFFF9B7A), "latein pronomen is hic ille qui"),
    Feature("lgram", "Latein-Grammatik", Icons.Filled.MenuBook, 5, Color(0xFFFF9B7A), "latein grammatik aci partizip ablativ"),
    Feature("lstamm", "Stammformen-Quiz", Icons.Filled.Quiz, 5, Color(0xFFFF9B7A), "latein stammformen perfekt ppp quiz"),
    Feature("lvok", "Latein-Vokabeln", Icons.Filled.Style, 5, Color(0xFFFF9B7A), "latein vokabeln karteikarten wortschatz"),
    Feature("vibe", "Vibration", Icons.Filled.Vibration, 3, Color(0xFFC9B4FF), "vibration vibrieren dauer massage stufen puls"),
    Feature("stopwatch", "Stoppuhr", Icons.Filled.Timer, 3, Color(0xFFF2F2F2), "zeit runden stoppen"),
    Feature("timer", "Timer", Icons.Filled.HourglassBottom, 3, Color(0xFFF2F2F2), "countdown küche wecker minuten"),
    Feature("focus", "Fokus", Icons.Filled.SelfImprovement, 3, Color(0xFFF2F2F2), "pomodoro lernen konzentration"),
    Feature("breathe", "Atmen", Icons.Filled.Spa, 3, Color(0xFFF2F2F2), "entspannen ruhe atmung"),
    Feature("water", "Trinken", Icons.Filled.WaterDrop, 3, Color(0xFFF2F2F2), "wasser gläser trinken"),
    Feature("habits", "Gewohnheiten", Icons.Filled.TaskAlt, 3, Color(0xFFF2F2F2), "haken täglich gewohnheit"),
    Feature("counter", "Zähler", Icons.Filled.AddCircle, 3, Color(0xFFF2F2F2), "zählen zähler"),
    Feature("decide", "Entscheider", Icons.Filled.Casino, 3, Color(0xFFF2F2F2), "würfel münze zufall ja nein"),
    Feature("split", "Rechnung teilen", Icons.Filled.Receipt, 3, Color(0xFFF2F2F2), "geld trinkgeld bezahlen rechnung"),
    Feature("world", "Weltzeit", Icons.Filled.Public, 3, Color(0xFFF2F2F2), "uhrzeit städte zeitzone"),
    Feature("light", "Uhr-Licht", Icons.Filled.FlashlightOn, 3, Color(0xFFF2F2F2), "lampe hell licht"),
    Feature("g_orbit", "Orbit", Icons.Filled.RocketLaunch, 6, Color(0xFF7BEFC1), "spiel orbit asteroiden ausweichen"),
    Feature("g_shield", "Schutzschild", Icons.Filled.Shield, 6, Color(0xFF7BEFC1), "spiel meteore abschießen kanone"),
    Feature("g_hop", "Sprung", Icons.Filled.Animation, 6, Color(0xFF7BEFC1), "spiel bahn springen sterne"),
    Feature("g_tilt", "Neigen", Icons.Filled.ScreenRotation, 6, Color(0xFF7BEFC1), "spiel kippen kugel rollen"),
    Feature("g_wheel", "Farbrad", Icons.Filled.Palette, 6, Color(0xFF7BEFC1), "spiel farbe rad"),
    Feature("compass", "Kompass", Icons.Filled.Explore, 4, Color(0xFF7FD6FF), "norden richtung kompass"),
    Feature("level", "Wasserwaage", Icons.Filled.Straighten, 4, Color(0xFF7FD6FF), "neigung gerade wasserwaage"),
    Feature("noise", "Lärm-Messer", Icons.Filled.GraphicEq, 4, Color(0xFF7FD6FF), "laut lärm dezibel db"),
    Feature("metro", "Metronom", Icons.Filled.Speed, 4, Color(0xFF7FD6FF), "takt bpm musik metronom"),
    Feature("hiit", "Intervalltraining", Icons.Filled.FitnessCenter, 4, Color(0xFF7FD6FF), "sport training workout intervall"),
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
    "now" -> "Laufende Stunde, Restminuten"
    "redox" -> "7 Lernkarten zum Wischen"
    "claude" -> "Chat und Code über claude.ai"
    "tiktok" -> "Videos, Krone für nächstes"
    "vibe" -> "Dauerhaft, 10 Stufen, 4 Muster"
    "g_orbit", "g_shield", "g_hop", "g_tilt", "g_wheel" -> (appCtx?.let { Scores.best(it, route.removePrefix("g_")) } ?: 0).let { if (it > 0) "Rekord $it" else "Neues Spiel" }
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

/** Suchfeld: Glas, Rand im Farbverlauf, Mikrofon-Kugel, bewegte Sprach-Welle. */
@Composable
fun SearchPill(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val t by rememberInfiniteTransition(label = "welle").animateFloat(0f, 6.283f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "t")
    Row(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF1A2233), Color(0xFF0C111C))))
            .border(1.5.dp, Brush.sweepGradient(listOf(Orb.Blue, Orb.Violet, Orb.Pink, Orb.Blue)), shape)
            .clickable(onClick = onClick).padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OrbIcon(Orb.Sky, Icons.Filled.Mic, 32.dp, glow = false)
        Spacer(Modifier.width(9.dp))
        Text("Suchen", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        listOf(Orb.Blue, Orb.Violet, Orb.Pink, Orb.Blue).forEachIndexed { i, c ->
            val hh = 6f + 11f * ((sin(t + i * 0.9f) + 1f) / 2f)
            Box(Modifier.padding(horizontal = 1.dp).size(3.dp, hh.dp).clip(RoundedCornerShape(2.dp)).background(c))
        }
    }
}

/** Umschalter unten: Waben oder Liste. */
@Composable
fun ViewToggle(modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Color(0xD9141A26))
            .border(1.dp, Orb.Blue.copy(alpha = 0.18f), RoundedCornerShape(50)).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(true to Icons.Filled.BubbleChart, false to Icons.AutoMirrored.Filled.List).forEach { (g, ic) ->
            val on = Data.gridView == g
            Box(
                Modifier.size(32.dp, 24.dp).clip(RoundedCornerShape(50))
                    .background(if (on) Brush.radialGradient(listOf(Orb.Sky.c0, Orb.Sky.c1, Orb.Sky.c2)) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable {
                        Data.gridView = g
                        Data.save()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(ic, contentDescription = if (g) "Waben" else "Liste", tint = if (on) Orb.Sky.ink else Orb.Mist, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun Apps(open: (String) -> Unit) {
    OrbitSpace {
        Crossfade(Data.gridView, label = "ansicht") { g -> if (g) HoneyGrid(open) else AppList(open) }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black))),
        )
        ViewToggle(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
    }
}

@Composable
private fun AppList(open: (String) -> Unit) {
    ListScreen("Orbit", space = false) {
        item { SearchPill(Modifier.padding(bottom = 4.dp)) { open("voice") } }
        CATS.forEachIndexed { ci, cat ->
            item { SectionLabel(cat) }
            items(FEATURES.filter { it.cat == ci }) { f -> AppChip(f.name, subFor(f.route), f.icon, Orb.forCat(f.cat)) { open(f.route) } }
        }
        item { Spacer(Modifier.height(30.dp)) }
    }
}

/* ---------------- Waben-Ansicht ---------------- */

private class Slot(val f: Feature?, val label: String?, val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * Glas-Kugeln in Wabenreihen (3 und 4 abwechselnd), nach Kategorie gruppiert.
 * Die Kugeln sind vorgezeichnet; Scrollen setzt nur Bilder ein. Zum Rand hin kleiner, wie beim Pixel-Launcher.
 */
@Composable
private fun HoneyGrid(open: (String) -> Unit) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    val painters = FEATURES.map { rememberVectorPainter(it.icon) }
    val micPainter = rememberVectorPainter(Icons.Filled.Mic)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val catStyle = TextStyle(color = Orb.Mist, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
    val searchStyle = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    val catLayouts = remember { CATS.map { measurer.measure(it.uppercase(), catStyle) } }
    val searchLayout = remember { measurer.measure("Suchen", searchStyle) }
    val palIdx = remember { FEATURES.map { Orb.all.indexOf(Orb.forCat(it.cat)).coerceAtLeast(1) } }
    val inks = remember { Orb.all.map { ColorFilter.tint(it.ink) } }
    val t by rememberInfiniteTransition(label = "welle").animateFloat(0f, 6.283f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "t")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val icon = w * 0.19f
        val step = icon + w * 0.05f
        val rowStep = step * 0.87f
        val orbs = remember(icon) { Orb.all.map { orbBitmap(it, icon.roundToInt(), density) } }
        val micOrb = remember(icon) { orbBitmap(Orb.Sky, (icon * 0.42f).roundToInt(), density) }
        val slots = remember(w, h) {
            val list = mutableListOf<Slot>()
            var y = h * 0.15f
            list += Slot(null, "search", w * 0.21f, y, w * 0.58f, icon * 0.6f)
            y += icon * 1.08f
            CATS.forEachIndexed { ci, cat ->
                list += Slot(null, cat, w * 0.1f, y, w * 0.8f, icon * 0.3f)
                y += icon * 0.42f
                val fs = FEATURES.filter { it.cat == ci }
                var i = 0
                var row = 0
                while (i < fs.size) {
                    val n = if (row % 2 == 0) 3 else 4
                    val take = minOf(n, fs.size - i)
                    for (k in 0 until take) {
                        val off = (k - (take - 1) / 2f) * step
                        list += Slot(fs[i + k], null, w / 2f + off - icon / 2f, y, icon, icon)
                    }
                    i += take
                    row++
                    y += rowStep
                }
                y += icon * 0.22f
            }
            list += Slot(null, "end", 0f, y + h * 0.1f, 1f, 1f)
            list
        }
        val maxScroll = (slots.last().y - h * 0.55f).coerceAtLeast(0f)
        var off by remember { mutableFloatStateOf(0f) }
        val state = rememberScrollableState { delta ->
            val old = off
            off = (off - delta).coerceIn(0f, maxScroll)
            old - off
        }
        val featIndex = remember { FEATURES.withIndex().associate { it.value.route to it.index } }

        /** Lage und Größe nach dem Fischauge. */
        fun place(s: Slot, o: Float): FloatArray {
            val cy = s.y + s.h / 2f - o
            val cx = s.x + s.w / 2f
            val dy = (cy - h / 2f) / (h / 2f)
            val dx = (cx - w / 2f) / (w / 2f)
            val r = sqrt(dx * dx * 0.55f + dy * dy)
            val sc = if (r < 0.58f) 1f else (1f - (r - 0.58f) / 0.46f).coerceIn(0f, 1f)
            val px = cx - (cx - w / 2f) * (1f - sc) * 0.32f
            val py = cy - (cy - h / 2f) * (1f - sc) * 0.36f
            return floatArrayOf(px, py, sc)
        }

        Canvas(
            Modifier.fillMaxSize()
                .scrollable(state, Orientation.Vertical)
                .rotaryScrollable(RotaryScrollableDefaults.behavior(state), fr)
                .pointerInput(slots) {
                    detectTapGestures { p ->
                        for (s in slots) {
                            if (s.label == "end" || (s.f == null && s.label != "search")) continue
                            val (px, py, sc) = place(s, off)
                            if (sc < 0.35f) continue
                            val hw = s.w / 2f * sc
                            val hh = s.h / 2f * sc
                            if (p.x in px - hw..px + hw && p.y in py - hh..py + hh) {
                                open(s.f?.route ?: "voice")
                                return@detectTapGestures
                            }
                        }
                    }
                },
        ) {
            val o = off
            for (s in slots) {
                if (s.label == "end") continue
                if (s.y - o > h + icon || s.y + s.h - o < -icon) continue
                val (px, py, sc) = place(s, o)
                if (sc <= 0.02f) continue
                val a = (sc * 1.5f).coerceIn(0f, 1f)
                val f = s.f
                when {
                    f != null -> {
                        val fi = featIndex.getValue(f.route)
                        val pi = palIdx[fi]
                        placeOrb(orbs[pi], px, py, sc, a)
                        val isz = s.w / 2f * sc * 0.84f
                        translate(px - isz / 2f, py - isz / 2f) {
                            with(painters[fi]) { draw(Size(isz, isz), alpha = a, colorFilter = inks[pi]) }
                        }
                    }
                    s.label == "search" -> {
                        // Glasfeld mit Rand im Farbverlauf, Mikrofon-Kugel, bewegte Sprach-Welle.
                        scale(sc, Offset(px, py)) {
                            val ww = s.w
                            val hh = s.h
                            val l = px - ww / 2f
                            val tp = py - hh / 2f
                            drawRoundRect(Orb.Violet, Offset(l - 6f, tp - 6f), Size(ww + 12f, hh + 12f), CornerRadius(hh), alpha = a * 0.10f)
                            drawRoundRect(
                                Brush.verticalGradient(listOf(Color(0xFF1A2233), Color(0xFF0C111C)), tp, tp + hh),
                                Offset(l, tp), Size(ww, hh), CornerRadius(hh / 2f), alpha = a,
                            )
                            drawRoundRect(
                                Brush.sweepGradient(listOf(Orb.Blue, Orb.Violet, Orb.Pink, Orb.Blue), Offset(px, py)),
                                Offset(l, tp), Size(ww, hh), CornerRadius(hh / 2f), alpha = a, style = Stroke(3f),
                            )
                            val mr = hh * 0.37f
                            val mc = Offset(l + hh / 2f, py)
                            placeOrb(micOrb, mc.x, mc.y, 1f, a)
                            val isz = mr * 1.1f
                            translate(mc.x - isz / 2f, mc.y - isz / 2f) {
                                with(micPainter) { draw(Size(isz, isz), alpha = a, colorFilter = inks[0]) }
                            }
                            drawText(searchLayout, topLeft = Offset(mc.x + mr + 14f, py - searchLayout.size.height / 2f), alpha = a)
                            Orb.Ring.plus(Orb.Blue).forEachIndexed { i, c ->
                                val bh = hh * 0.4f * (0.35f + 0.65f * ((sin(t + i * 0.9f) + 1f) / 2f))
                                val bx = l + ww - hh * 0.5f - (3 - i) * 10f
                                drawRoundRect(c, Offset(bx, py - bh / 2f), Size(5f, bh), CornerRadius(3f), alpha = a)
                            }
                        }
                    }
                    else -> {
                        val tl = catLayouts[CATS.indexOf(s.label)]
                        scale(sc, Offset(px, py)) {
                            val half = tl.size.width / 2f
                            drawText(tl, topLeft = Offset(px - half, py - tl.size.height / 2f), alpha = a)
                            val lw = 22f * density.density
                            drawLine(
                                Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF3B5576)), px - half - 10f - lw, px - half - 10f),
                                Offset(px - half - 10f - lw, py), Offset(px - half - 10f, py), 2f, alpha = a,
                            )
                            drawLine(
                                Brush.horizontalGradient(listOf(Color(0xFF3B5576), Color.Transparent), px + half + 10f, px + half + 10f + lw),
                                Offset(px + half + 10f, py), Offset(px + half + 10f + lw, py), 2f, alpha = a,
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

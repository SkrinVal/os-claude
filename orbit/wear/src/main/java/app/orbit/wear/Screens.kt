package app.orbit.wear

import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhonelinkRing
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.sin

fun mmss(ms: Long): String {
    val s = ((ms + 999) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

/* ---------------- Stoppuhr ---------------- */
object SW {
    var running by mutableStateOf(false)
    var startedAt = 0L
    var acc by mutableLongStateOf(0L)
    val laps = mutableStateListOf<Long>()
    fun elapsed() = acc + if (running) SystemClock.elapsedRealtime() - startedAt else 0L
}

fun fmtSw(ms: Long): String = "%02d:%02d,%02d".format(ms / 60000, (ms / 1000) % 60, (ms / 10) % 100)

@Composable
fun StopwatchScreen() {
    val ctx = LocalContext.current
    var shown by remember { mutableLongStateOf(SW.elapsed()) }
    LaunchedEffect(SW.running) {
        while (SW.running) { shown = SW.elapsed(); delay(31) }
        shown = SW.elapsed()
    }
    Screen("Stoppuhr", edge = if (SW.running) "Stopp" else "Start", onEdge = {
        if (SW.running) { SW.acc = SW.elapsed(); SW.running = false } else { SW.startedAt = SystemClock.elapsedRealtime(); SW.running = true }
        ctx.buzz(30)
    }) {
        Text(fmtSw(shown), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Medium)
        Pill(if (SW.running) "Runde" else "Zurücksetzen") {
            if (SW.running) { SW.laps.add(0, SW.elapsed()); ctx.buzz(20) } else { SW.acc = 0L; SW.laps.clear(); shown = 0L }
        }
        SW.laps.take(2).forEachIndexed { i, l ->
            Text("Runde ${SW.laps.size - i}   ${fmtSw(l)}", color = OC.Dim, fontSize = 11.sp)
        }
    }
}

/* ---------------- Fokus ---------------- */
object Focus {
    var lenMin by mutableIntStateOf(25)
    const val BREAK_MIN = 5
    var phase by mutableStateOf("Fokus")
    var running by mutableStateOf(false)
    var endsAt = 0L
    var leftMs by mutableLongStateOf(25 * 60_000L)
    fun total() = (if (phase == "Fokus") lenMin else BREAK_MIN) * 60_000L
}

@Composable
fun FocusScreen() {
    val ctx = LocalContext.current
    LaunchedEffect(Focus.running) {
        while (Focus.running) {
            val l = Focus.endsAt - SystemClock.elapsedRealtime()
            if (l <= 0) {
                ctx.buzz(300, 150, 300, 150, 500)
                if (Focus.phase == "Fokus") {
                    Data.focusDone += 1; Data.save()
                    Focus.phase = "Pause"; Focus.leftMs = Focus.total()
                    Focus.endsAt = SystemClock.elapsedRealtime() + Focus.leftMs
                } else {
                    Focus.phase = "Fokus"; Focus.running = false; Focus.leftMs = Focus.total()
                }
            } else {
                Focus.leftMs = l
            }
            delay(250)
        }
    }
    Screen(
        "Fokus",
        edge = if (Focus.running) "Pause" else "Start",
        onEdge = {
            if (Focus.running) {
                Focus.leftMs = Focus.endsAt - SystemClock.elapsedRealtime(); Focus.running = false
            } else {
                Focus.endsAt = SystemClock.elapsedRealtime() + Focus.leftMs; Focus.running = true
            }
            ctx.buzz(30)
        },
        onRotary = { d ->
            if (!Focus.running && Focus.phase == "Fokus") {
                Focus.lenMin = (Focus.lenMin + d * 5).coerceIn(5, 90); Focus.leftMs = Focus.total()
            }
        },
    ) {
        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Ring(Modifier.fillMaxSize(), Focus.leftMs.toFloat() / Focus.total(), if (Focus.phase == "Fokus") OC.Lav else OC.Ok, 8.dp)
            androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(mmss(Focus.leftMs), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                Text("${Focus.phase} · ${Data.focusDone} heute", color = OC.Dim, fontSize = 10.sp)
            }
        }
        if (!Focus.running && Focus.phase == "Fokus") Text("Krone: Dauer ${Focus.lenMin} min", color = OC.Dim, fontSize = 10.sp)
    }
}

/* ---------------- Atmen ---------------- */
@Composable
fun BreatheScreen() {
    val ctx = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Bereit") }
    val scale = remember { Animatable(0.5f) }
    LaunchedEffect(running) {
        while (running) {
            phase = "Einatmen"; ctx.buzz(25); scale.animateTo(1f, tween(4000))
            phase = "Ausatmen"; ctx.buzz(25); scale.animateTo(0.5f, tween(4000))
            Data.breaths += 1; Data.save()
        }
        phase = "Bereit"; scale.animateTo(0.5f, tween(600))
    }
    Screen("Atmen", edge = if (running) "Beenden" else "Start", onEdge = { running = !running }) {
        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize().scale(scale.value).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFEDE7FF), OC.Lav, OC.LavDeep))),
            )
        }
        Text(phase, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text("${Data.breaths} Atemzüge heute", color = OC.Dim, fontSize = 10.sp)
    }
}

/* ---------------- Trinken ---------------- */
@Composable
fun WaterScreen() {
    val ctx = LocalContext.current
    val frac by animateFloatAsState((Data.water / Data.waterGoal.toFloat()).coerceIn(0f, 1f), tween(600), label = "w")
    Screen(
        "Trinken",
        edge = "+ 1 Glas",
        onEdge = {
            Data.water += 1; Data.save(); ctx.buzz(25)
            if (Data.water == Data.waterGoal) ctx.buzz(100, 80, 100)
        },
        onRotary = { Data.water = (Data.water + it).coerceAtLeast(0); Data.save() },
    ) {
        Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(OC.Bubble), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val top = size.height * (1f - frac)
                val p = Path().apply {
                    moveTo(0f, top)
                    var x = 0f
                    while (x <= size.width) {
                        lineTo(x, top + sin(x / size.width * 2 * PI).toFloat() * size.height * 0.03f)
                        x += 4f
                    }
                    lineTo(size.width, size.height); lineTo(0f, size.height); close()
                }
                drawPath(p, Brush.verticalGradient(listOf(OC.Lav, OC.LavDeep), startY = top, endY = size.height))
            }
            Text("${Data.water}/${Data.waterGoal}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(
            if (Data.water >= Data.waterGoal) "Tagesziel erreicht" else "Noch ${Data.waterGoal - Data.water} Gläser · Krone korrigiert",
            color = OC.Dim, fontSize = 10.sp, textAlign = TextAlign.Center,
        )
    }
}

/* ---------------- Gewohnheiten ---------------- */
@Composable
fun HabitsScreen() {
    val ctx = LocalContext.current
    ListScreen("Gewohnheiten") {
        items(Data.HABITS.indices.toList()) { i ->
            InfoRow(Data.HABITS[i], "", done = Data.habits[i]) {
                Data.habits[i] = !Data.habits[i]; Data.save()
                if (Data.habits[i]) ctx.buzz(25)
            }
        }
        item { Text("${Data.habits.count { it }} von ${Data.HABITS.size} heute", color = OC.Dim, fontSize = 11.sp) }
    }
}

/* ---------------- Zähler ---------------- */
@Composable
fun CounterScreen() {
    val ctx = LocalContext.current
    Screen(
        "Zähler",
        edge = "− 1",
        onEdge = { Data.counter = (Data.counter - 1).coerceAtLeast(0); Data.save() },
        onRotary = { Data.counter = (Data.counter + it).coerceAtLeast(0); Data.save() },
    ) {
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .clickable { Data.counter += 1; Data.save(); ctx.buzz(15) },
            contentAlignment = Alignment.Center,
        ) {
            Text("${Data.counter}", color = OC.Lav, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold)
        }
        Pill("Auf 0") { Data.counter = 0; Data.save() }
    }
}

/* ---------------- Entscheider ---------------- */
@Composable
fun DecideScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val modes = listOf("Würfel", "Münze", "Ja/Nein")
    var mode by remember { mutableStateOf("Würfel") }
    var result by remember { mutableStateOf("?") }
    var rolling by remember { mutableStateOf(false) }
    fun pick() = when (mode) {
        "Würfel" -> "${(1..6).random()}"
        "Münze" -> listOf("Kopf", "Zahl").random()
        else -> listOf("Ja", "Nein").random()
    }
    Screen("Entscheider", edge = "Los", onEdge = {
        if (!rolling) scope.launch {
            rolling = true
            repeat(9) { result = pick(); delay(70) }
            rolling = false; ctx.buzz(40)
        }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            modes.forEach { m -> Pill(m, active = m == mode) { mode = m; result = "?" } }
        }
        Box(
            Modifier.weight(1f).aspectRatio(1f).clip(if (mode == "Würfel") RoundedCornerShape(26.dp) else CircleShape).background(OC.Lav),
            contentAlignment = Alignment.Center,
        ) {
            Text(result, color = OC.OnLav, fontSize = if (result.length > 2) 20.sp else 36.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/* ---------------- Weltzeit ---------------- */
private val CITIES = listOf(
    "Berlin" to "Europe/Berlin", "London" to "Europe/London", "New York" to "America/New_York",
    "Dubai" to "Asia/Dubai", "Tokio" to "Asia/Tokyo", "Sydney" to "Australia/Sydney",
)

@Composable
fun WorldScreen() {
    rememberNow()
    val here = ZonedDateTime.now(ZoneId.of("Europe/Berlin"))
    ListScreen("Weltzeit") {
        items(CITIES) { (name, zone) ->
            val t = ZonedDateTime.now(ZoneId.of(zone))
            val diff = (t.offset.totalSeconds - here.offset.totalSeconds) / 3600f
            val d = if (diff == 0f) "hier" else (if (diff > 0) "+" else "") + (if (diff % 1f == 0f) "${diff.toInt()}" else "$diff") + " h"
            InfoRow(name, "${t.format(HHMM)} · $d")
        }
    }
}

/* ---------------- Uhr-Licht ---------------- */
@Composable
fun LightScreen() {
    val ctx = LocalContext.current
    var red by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val w = ctx.findActivity()?.window
        val old = w?.attributes?.screenBrightness
        w?.let {
            val lp = it.attributes; lp.screenBrightness = 1f; it.attributes = lp
            it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            w?.let {
                val lp = it.attributes; lp.screenBrightness = old ?: -1f; it.attributes = lp
                it.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    Box(
        Modifier.fillMaxSize().background(if (red) Color(0xFFFF2A1A) else Color.White).clickable { red = !red },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (red) "Tippen: Weißlicht" else "Tippen: Rotlicht",
            color = Color.Black.copy(alpha = 0.45f), fontSize = 11.sp,
        )
    }
}

/* ---------------- Handy-Akku ---------------- */
@Composable
fun BatteryScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) { PhoneLink.requestBattery(ctx); delay(30_000) }
    }
    val pct = PhoneLink.pct
    Screen("Handy-Akku", edge = "Aktualisieren", onEdge = { scope.launch { PhoneLink.requestBattery(ctx) } }) {
        ArcGauge(
            Modifier.weight(1f).aspectRatio(1f),
            progress = if (pct < 0) 0f else pct / 100f,
            value = if (pct < 0) "–" else "$pct %",
            icon = if (PhoneLink.charging) Icons.Filled.BatteryChargingFull else Icons.Filled.PhoneAndroid,
            valueSize = 22.sp,
            stroke = 9.dp,
            color = if (pct in 0..20) OC.Crit else OC.Lav,
        )
        Text(
            when {
                PhoneLink.status.isNotEmpty() -> PhoneLink.status
                pct < 0 -> "Frage das Galaxy …"
                PhoneLink.charging -> "Galaxy lädt"
                else -> "Galaxy entlädt"
            },
            color = OC.Dim, fontSize = 10.sp, textAlign = TextAlign.Center,
        )
    }
}

/* ---------------- Handy finden ---------------- */
@Composable
fun FindPhoneScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf("Galaxy klingelt laut, auch auf lautlos") }
    LaunchedEffect(PhoneLink.toast) { if (PhoneLink.toast.isNotEmpty()) PhoneLink.ringing = false }
    Screen("Handy finden", edge = if (PhoneLink.ringing) "Stopp" else "Klingeln lassen", onEdge = {
        scope.launch {
            val start = !PhoneLink.ringing
            PhoneLink.toast = ""
            val ok = PhoneLink.send(ctx, "/orbit/find_phone", if (start) "start" else "stop")
            if (ok) { PhoneLink.ringing = start; info = if (start) "Galaxy klingelt" else "Beendet" }
            else info = "Galaxy nicht erreichbar"
            ctx.buzz(30)
        }
    }) {
        Box(
            Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(if (PhoneLink.ringing) OC.Lav else OC.Bubble),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PhonelinkRing, contentDescription = null, tint = if (PhoneLink.ringing) OC.OnLav else OC.Lav, modifier = Modifier.size(40.dp))
        }
        Text(PhoneLink.toast.ifEmpty { info }, color = if (PhoneLink.toast.isNotEmpty()) OC.Warn else OC.Dim, fontSize = 10.sp, textAlign = TextAlign.Center)
    }
}

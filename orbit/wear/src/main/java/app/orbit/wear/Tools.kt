package app.orbit.wear

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun KeepScreenOn(on: Boolean = true) {
    val ctx = LocalContext.current
    DisposableEffect(on) {
        val w = ctx.findActivity()?.window
        if (on) w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@Composable
fun Big(text: String, color: Color = Color.White, size: Int = 34) {
    Text(text, color = color, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
}

@Composable
fun Hint(text: String) {
    Text(text, color = OC.Dim, fontSize = 11.sp, textAlign = TextAlign.Center)
}

/* ---------------- Timer: klingelt auch, wenn Orbit zu ist ---------------- */

object TimerState {
    var running by mutableStateOf(false)
    var endAt by mutableLongStateOf(0L)
    var minutes by mutableIntStateOf(5)
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TimerState.running = false
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        val eff = VibrationEffect.createWaveform(longArrayOf(0, 600, 300, 600, 300, 600, 300, 600, 300, 600), -1)
        if (Build.VERSION.SDK_INT >= 33) {
            v?.vibrate(eff, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            v?.vibrate(eff)
        }
    }
}

private fun timerPi(ctx: Context) = PendingIntent.getBroadcast(
    ctx, 21, Intent(ctx, TimerReceiver::class.java),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

@Composable
fun TimerScreen() {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(TimerState.running) {
        while (TimerState.running) {
            now = System.currentTimeMillis()
            if (now >= TimerState.endAt) TimerState.running = false
            delay(250)
        }
    }
    val left = (TimerState.endAt - now).coerceAtLeast(0)
    Screen(
        "Timer",
        edge = if (TimerState.running) "Stopp" else "Start",
        onEdge = {
            val am = ctx.getSystemService(AlarmManager::class.java)
            if (TimerState.running) {
                am?.cancel(timerPi(ctx))
                TimerState.running = false
            } else {
                TimerState.endAt = System.currentTimeMillis() + TimerState.minutes * 60_000L
                val t = TimerState.endAt
                runCatching { am?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, timerPi(ctx)) }
                    .onFailure { am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, timerPi(ctx)) }
                TimerState.running = true
            }
            ctx.buzz(30)
        },
        onRotary = { s -> if (!TimerState.running) TimerState.minutes = (TimerState.minutes + s).coerceIn(1, 180) },
    ) {
        val prog = if (TimerState.running) left / (TimerState.minutes * 60_000f) else 1f
        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Ring(Modifier.fillMaxSize(), prog, Color(0xFFFFB38A))
            Big(if (TimerState.running) mmss(left) else "${TimerState.minutes} min", size = 26)
        }
        Hint(if (TimerState.running) "Vibriert auch, wenn Orbit zu ist" else "Krone drehen stellt die Minuten")
    }
}

/* ---------------- Referat-Timer ---------------- */

@Composable
fun TalkScreen() {
    val ctx = LocalContext.current
    var minutes by remember { mutableIntStateOf(10) }
    var running by remember { mutableStateOf(false) }
    var startAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(0L) }
    KeepScreenOn(running)
    LaunchedEffect(running) {
        val total = minutes * 60_000L
        var half = false
        var one = false
        while (running && isActive) {
            now = SystemClock.elapsedRealtime()
            val el = now - startAt
            if (!half && el >= total / 2) { half = true; ctx.buzz(300) }
            if (!one && total > 60_000 && el >= total - 60_000) { one = true; ctx.buzz(200, 150, 200) }
            if (el >= total) {
                ctx.buzz(700, 250, 700, 250, 700)
                running = false
            }
            delay(200)
        }
    }
    val total = minutes * 60_000L
    val left = if (running) (total - (now - startAt)).coerceAtLeast(0) else total
    Screen(
        "Referat",
        edge = if (running) "Stopp" else "Start",
        onEdge = {
            if (!running) { startAt = SystemClock.elapsedRealtime(); now = startAt }
            running = !running
        },
        onRotary = { s -> if (!running) minutes = (minutes + s).coerceIn(1, 60) },
    ) {
        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Ring(Modifier.fillMaxSize(), left / total.toFloat(), if (left < 60_000) OC.Crit else OC.Lav)
            Big(mmss(left), size = 26)
        }
        Hint("Vibriert zur Hälfte, 1 Minute vorher und am Ende")
    }
}

/* ---------------- Gruppen auslosen ---------------- */

@Composable
fun TeamsScreen() {
    val ctx = LocalContext.current
    var people by remember { mutableIntStateOf(24) }
    var groups by remember { mutableIntStateOf(4) }
    val result = remember { mutableStateListOf<List<Int>>() }
    ListScreen("Gruppen") {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("−") { people = (people - 1).coerceAtLeast(2) }
                Text("$people Personen", color = Color.White, fontSize = 13.sp)
                Pill("+") { people = (people + 1).coerceAtMost(60) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("−") { groups = (groups - 1).coerceAtLeast(2) }
                Text("$groups Gruppen", color = Color.White, fontSize = 13.sp)
                Pill("+") { groups = (groups + 1).coerceAtMost(people) }
            }
        }
        item {
            Pill("Auslosen", true) {
                val nums = (1..people).shuffled()
                result.clear()
                for (g in 0 until groups) result += nums.filterIndexed { i, _ -> i % groups == g }.sorted()
                ctx.buzz(40)
            }
        }
        result.forEachIndexed { i, g ->
            item { InfoRow("Gruppe ${i + 1}", g.joinToString(", ")) }
        }
        if (result.isNotEmpty()) item { Hint("Nummern nach Klassenliste") }
    }
}

/* ---------------- Rechnung teilen ---------------- */

@Composable
fun SplitScreen() {
    var euros by remember { mutableIntStateOf(40) }
    var people by remember { mutableIntStateOf(2) }
    var tip by remember { mutableIntStateOf(10) }
    val per = euros * (1 + tip / 100.0) / people
    Screen("Rechnung teilen", onRotary = { s -> euros = (euros + s).coerceIn(1, 2000) }) {
        Text("$euros € · $tip % Trinkgeld", color = OC.Dim, fontSize = 12.sp)
        Big(String.format(Locale.GERMAN, "%.2f €", per), OC.Lav, 30)
        Text("pro Person", color = OC.Dim, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill("−") { people = (people - 1).coerceAtLeast(1) }
            Text("$people", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Pill("+") { people = (people + 1).coerceAtMost(30) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(0, 5, 10, 15).forEach { t -> Pill("$t %", tip == t) { tip = t } }
        }
        Hint("Krone: Betrag")
    }
}

/* ---------------- Sensoren ---------------- */

@Composable
fun rememberSensor(type: Int, onValues: (FloatArray) -> Unit): Boolean {
    val ctx = LocalContext.current
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensor = remember { sm?.getDefaultSensor(type) }
    DisposableEffect(sensor) {
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) = onValues(e.values)
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm?.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }
    return sensor != null
}

private val DIRS = listOf("N", "NO", "O", "SO", "S", "SW", "W", "NW")

@Composable
fun CompassScreen() {
    var az by remember { mutableFloatStateOf(0f) }
    val ok = rememberSensor(Sensor.TYPE_ROTATION_VECTOR) { v ->
        val m = FloatArray(9)
        val o = FloatArray(3)
        SensorManager.getRotationMatrixFromVector(m, v)
        SensorManager.getOrientation(m, o)
        val d = ((Math.toDegrees(o[0].toDouble()) + 360) % 360).toFloat()
        az = az + (((d - az + 540) % 360) - 180) * 0.25f
    }
    KeepScreenOn()
    val deg = ((az % 360 + 360) % 360).roundToInt() % 360
    Screen("Kompass") {
        if (!ok) { Hint("Kein Kompass-Sensor gefunden."); return@Screen }
        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(OC.Track, r - 4f, style = Stroke(5f))
                rotate(-az) {
                    for (i in 0 until 36) {
                        rotate(i * 10f) {
                            val long = i % 9 == 0
                            drawLine(if (long) Color.White else OC.Dim, Offset(center.x, center.y - r + 8f), Offset(center.x, center.y - r + if (long) 26f else 16f), if (long) 4f else 2f)
                        }
                    }
                    drawCircle(OC.Crit, 9f, Offset(center.x, center.y - r + 40f))
                }
                drawLine(OC.Lav, Offset(center.x, center.y - r * 0.5f), Offset(center.x, center.y - r * 0.15f), 6f)
            }
            Big("$deg° ${DIRS[((deg + 22) % 360) / 45]}", size = 22)
        }
        Hint("Uhr flach halten. Roter Punkt = Norden")
    }
}

@Composable
fun LevelScreen() {
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    val ok = rememberSensor(Sensor.TYPE_ACCELEROMETER) { v ->
        x = x * 0.8f + v[0] * 0.2f
        y = y * 0.8f + v[1] * 0.2f
    }
    KeepScreenOn()
    val ax = Math.toDegrees(atan2(x.toDouble(), 9.81)).roundToInt()
    val ay = Math.toDegrees(atan2(y.toDouble(), 9.81)).roundToInt()
    val flat = kotlin.math.abs(ax) <= 1 && kotlin.math.abs(ay) <= 1
    Screen("Wasserwaage") {
        if (!ok) { Hint("Kein Lagesensor gefunden."); return@Screen }
        Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(OC.Bubble), contentAlignment = Alignment.Center) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(OC.Track))
            Box(
                Modifier.offset((-x / 9.81f * 50f).dp, (y / 9.81f * 50f).dp).size(26.dp).clip(CircleShape)
                    .background(if (flat) OC.Ok else OC.Lav),
            )
        }
        Text(if (flat) "Waagerecht" else "$ax° · $ay°", color = if (flat) OC.Ok else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@SuppressLint("MissingPermission")
@Composable
fun NoiseScreen() {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val permL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var db by remember { mutableFloatStateOf(0f) }
    var peak by remember { mutableFloatStateOf(0f) }
    KeepScreenOn()
    LaunchedEffect(granted) {
        if (!granted) { permL.launch(Manifest.permission.RECORD_AUDIO); return@LaunchedEffect }
        withContext(Dispatchers.IO) {
            val rate = 16000
            val size = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(2048)
            val rec = runCatching { AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size) }.getOrNull()
                ?: return@withContext
            val buf = ShortArray(size / 2)
            try {
                rec.startRecording()
                while (isActive) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) {
                        var sum = 0.0
                        for (i in 0 until n) sum += buf[i] * buf[i].toDouble()
                        val rms = sqrt(sum / n).coerceAtLeast(1.0)
                        // Grobe Umrechnung: nicht geeicht, nur zum Vergleichen.
                        val v = (20 * log10(rms) + 20).toFloat().coerceIn(20f, 120f)
                        db = db * 0.7f + v * 0.3f
                        if (db > peak) peak = db
                    }
                }
            } finally {
                runCatching { rec.stop() }
                rec.release()
            }
        }
    }
    Screen("Lärm-Messer", edge = "Spitze zurück", onEdge = { peak = 0f }) {
        if (!granted) { Hint("Mikrofon erlauben, um zu messen."); return@Screen }
        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            ArcGauge(Modifier.fillMaxSize(), (db - 20f) / 100f, "${db.roundToInt()}", null, 30.sp, color = if (db >= 85) OC.Crit else if (db >= 70) OC.Warn else OC.Ok)
        }
        Text("ca. dB · Spitze ${peak.roundToInt()}", color = OC.Dim, fontSize = 11.sp)
        Hint("Nicht geeicht, nur zum Vergleichen")
    }
}

/* ---------------- Metronom ---------------- */

@Composable
fun MetronomeScreen() {
    val ctx = LocalContext.current
    var bpm by remember { mutableIntStateOf(90) }
    var running by remember { mutableStateOf(false) }
    var beat by remember { mutableIntStateOf(0) }
    KeepScreenOn(running)
    LaunchedEffect(running, bpm) {
        var next = SystemClock.elapsedRealtime()
        while (running && isActive) {
            beat = (beat + 1) % 4
            ctx.buzz(if (beat == 0) 70L else 30L)
            next += 60_000L / bpm
            delay((next - SystemClock.elapsedRealtime()).coerceAtLeast(1))
        }
    }
    Screen("Metronom", edge = if (running) "Stopp" else "Start", onEdge = { running = !running }, onRotary = { s -> bpm = (bpm + s).coerceIn(30, 240) }) {
        Big("$bpm", OC.Lav, 40)
        Text("Schläge pro Minute", color = OC.Dim, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until 4) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(if (running && beat == i) (if (i == 0) OC.Lav else Color.White) else OC.Track))
            }
        }
        Hint("Krone: Tempo")
    }
}

/* ---------------- Intervalltraining ---------------- */

@Composable
fun HiitScreen() {
    val ctx = LocalContext.current
    val work = 30
    val rest = 15
    val rounds = 8
    var running by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(1) }
    var isWork by remember { mutableStateOf(true) }
    var left by remember { mutableIntStateOf(work) }
    KeepScreenOn(running)
    LaunchedEffect(running) {
        while (running && isActive) {
            delay(1000)
            left--
            if (left in 1..3) ctx.buzz(40)
            if (left <= 0) {
                if (isWork) {
                    if (round >= rounds) {
                        ctx.buzz(700, 250, 700)
                        running = false
                        round = 1
                        isWork = true
                        left = work
                        break
                    }
                    isWork = false
                    left = rest
                    ctx.buzz(400)
                } else {
                    round++
                    isWork = true
                    left = work
                    ctx.buzz(200, 120, 200)
                }
            }
        }
    }
    Screen("Intervall", edge = if (running) "Pause" else "Start", onEdge = { running = !running }) {
        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Ring(Modifier.fillMaxSize(), left / (if (isWork) work else rest).toFloat(), if (isWork) Color(0xFFFF7B6E) else OC.Ok)
            Big("$left", size = 34)
        }
        Text((if (isWork) "Belastung" else "Pause") + " · Runde $round/$rounds", color = OC.Dim, fontSize = 11.sp)
    }
}


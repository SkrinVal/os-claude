package app.orbit.wear

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import java.time.LocalTime
import kotlin.math.sin

/** Farben der Sprach-Animation: Blau, Violett, Rosa, Hellblau. */
val GEM = listOf(Color(0xFF4796E3), Color(0xFF9177C7), Color(0xFFCA6673), Color(0xFF7FC8FF))

private val STOP = setOf(
    "der", "die", "das", "ein", "eine", "und", "oder", "mit", "von", "für", "auf", "ist", "was", "wie", "wo",
    "mir", "mich", "ich", "bitte", "öffne", "öffnen", "starte", "starten", "zeig", "zeige", "mach", "mache", "app",
)

/** Funktionen nach Name und Stichwörtern sortieren. */
fun searchFeatures(q: String): List<Feature> {
    val toks = q.lowercase().split(Regex("[^\\p{L}0-9]+")).filter { it.length >= 3 && it !in STOP }
    if (toks.isEmpty()) return emptyList()
    return FEATURES.map { f ->
        val name = f.name.lowercase()
        var sc = 0
        toks.forEach { t ->
            if (name.contains(t) || t.contains(name)) sc += 5
            else if (f.keys.split(' ').any { k -> k.startsWith(t) || t.startsWith(k) && k.length >= 4 }) sc += 2
        }
        f to sc
    }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(4)
}

/** Kurze Antworten ohne Internet: Rechenaufgaben und Uhrzeit. */
fun quickAnswer(q: String): String? {
    val l = q.lowercase()
    if (l.contains("wie spät") || l.contains("uhrzeit")) return "Es ist " + LocalTime.now().format(HHMM) + " Uhr"
    var e = " $l "
    listOf("was ist", "wie viel ist", "wieviel ist", "rechne", "berechne", "?", "gleich").forEach { e = e.replace(it, " ") }
    e = e.replace("geteilt durch", "÷").replace(" durch ", "÷").replace(" mal ", "×").replace(" x ", "×")
        .replace(" plus ", "+").replace(" minus ", "−").replace(" hoch ", "^").replace("wurzel aus", "√")
        .replace("quadrat", "^2").replace("prozent von", "%×").trim()
    if (!e.any { it.isDigit() } || !e.any { it in "+−×÷^√%" }) return null
    val r = calc(e, true) ?: return null
    return if (r == "Fehler") null else "$e = $r"
}

/** Leuchtender Ring, der sich dreht und mit der Lautstärke atmet. */
@Composable
fun GlowRing(level: Float, thinking: Boolean, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "ring")
    val rot by t.animateFloat(0f, 360f, infiniteRepeatable(tween(if (thinking) 1200 else 3600, easing = LinearEasing)), label = "rot")
    val wave by t.animateFloat(0f, 6.283f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "wave")
    val lv by animateFloatAsState(level, tween(120), label = "lv")
    Canvas(modifier) {
        val base = size.minDimension * 0.36f
        val r = base * (1f + lv * 0.12f + 0.02f * sin(wave))
        val brush = Brush.sweepGradient(GEM + GEM[0], center)
        rotate(rot) {
            for (k in 3 downTo 1) {
                drawCircle(brush, r + k * 6f * (1f + lv), center, alpha = 0.10f * (4 - k) * (0.6f + lv), style = Stroke(10f * k))
            }
            drawCircle(brush, r, center, style = Stroke(7f + lv * 12f))
        }
    }
}

@Composable
fun VoiceScreen(open: (String) -> Unit) {
    val ctx = LocalContext.current
    var phase by remember { mutableStateOf("start") }
    var text by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    val recognizer = remember { if (SpeechRecognizer.isRecognitionAvailable(ctx)) SpeechRecognizer.createSpeechRecognizer(ctx) else null }

    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    }
    val sysLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (t != null) {
            text = t
            phase = "done"
        } else {
            phase = "idle"
        }
    }
    val permL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        phase = if (ok) "go" else "noperm"
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { phase = "listening" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { phase = "thinking"; level = 0f }
            override fun onError(error: Int) {
                level = 0f
                phase = if (text.isNotBlank()) "done" else "error"
            }
            override fun onResults(results: Bundle?) {
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { text = it }
                phase = if (text.isNotBlank()) "done" else "error"
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { if (it.isNotBlank()) text = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose { recognizer?.destroy() }
    }

    LaunchedEffect(Unit) {
        phase = "go"
    }
    LaunchedEffect(phase) {
        if (phase == "go") {
            if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                phase = "asking"
                permL.launch(Manifest.permission.RECORD_AUDIO)
                return@LaunchedEffect
            }
            text = ""
            if (recognizer != null) {
                phase = "listening"
                recognizer.cancel()
                recognizer.startListening(intent)
            } else {
                phase = "thinking"
                runCatching { sysLauncher.launch(intent) }.onFailure { phase = "unavailable" }
            }
        }
    }

    if (phase == "done") {
        val answer = remember(text) { quickAnswer(text) }
        val hits = remember(text) { searchFeatures(text) }
        ListScreen("Suche") {
            item { Text("„$text“", color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center) }
            if (answer != null) {
                item {
                    Text(
                        answer, color = OC.OnLav, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(OC.Lav).padding(10.dp),
                    )
                }
            }
            if (hits.isEmpty() && answer == null) {
                item { Text("Keine passende Funktion gefunden.", color = OC.Dim, fontSize = 12.sp, textAlign = TextAlign.Center) }
            }
            items(hits) { f -> AppChip(f.name, subFor(f.route), f.icon) { open(f.route) } }
            item { Pill("Nochmal sprechen", true) { phase = "go" } }
        }
        return
    }

    val tr = rememberInfiniteTransition(label = "suche")
    val spin by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(if (phase == "thinking") 1500 else 6000, easing = LinearEasing)), label = "spin")
    val wave by tr.animateFloat(0f, 6.283f, infiniteRepeatable(tween(800, easing = LinearEasing)), label = "wave")
    val breathe by tr.animateFloat(0f, 6.283f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "atem")
    val lv by animateFloatAsState(level, tween(120), label = "lv")
    val barCols = listOf(Color(0xFF6CB8FF), Color(0xFF8CA6FF), Color(0xFFB794FF), Color(0xFFD890D9), Color(0xFFFF8FB3), Color(0xFFFFB08F), Color(0xFFFFC27A))
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        // Farbnebel, dreht sich; dazu atmender schwarzer Kern und leuchtender Ring
        Canvas(Modifier.fillMaxSize().blur(30.dp)) {
            rotate(spin) {
                drawCircle(
                    Brush.sweepGradient(listOf(Color(0xFF6CB8FF), Color(0xFFB794FF), Color(0xFFFF8FB3), Color(0xFFFFC27A), Color(0xFF6CB8FF)), center),
                    size.minDimension * 0.42f, center, alpha = 0.6f + 0.25f * lv,
                )
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * (0.32f + 0.012f * sin(breathe) + 0.03f * lv)
            drawCircle(Color.Black, r, center)
            rotate(spin * 2f) {
                drawCircle(
                    Brush.sweepGradient(listOf(Color(0xFF6CB8FF), Color(0xFFB794FF), Color(0xFFFF8FB3), Color(0xFF6CB8FF)), center),
                    r + 2.dp.toPx(), center, style = Stroke(3.dp.toPx()),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { phase = "go" }) {
            Row(Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                barCols.forEachIndexed { i, c ->
                    val active = phase == "listening" || phase == "thinking"
                    val k = if (active) (0.3f + 0.7f * ((sin(wave + i * 0.7f) + 1f) / 2f)) * (0.55f + 0.45f * lv.coerceAtLeast(0.3f)) else 0.18f
                    Box(Modifier.padding(horizontal = 2.5.dp).size(5.dp, (44f * k).coerceAtLeast(5f).dp).clip(RoundedCornerShape(3.dp)).background(c))
                }
            }
            Text(
                when (phase) {
                    "listening" -> text.ifEmpty { "Sprich jetzt" }.let { if (text.isNotEmpty()) "„$it“" else it }
                    "thinking" -> text.ifEmpty { "Einen Moment" }.let { if (text.isNotEmpty()) "„$it“" else it }
                    "noperm" -> "Mikrofon nicht erlaubt. Tippen zum erneut Fragen."
                    "unavailable" -> "Spracherkennung auf der Uhr nicht verfügbar."
                    "error" -> "Nichts verstanden. Tippen zum Sprechen."
                    else -> "Tippen zum Sprechen"
                },
                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 3,
                modifier = Modifier.padding(top = 14.dp, start = 44.dp, end = 44.dp),
            )
            Text(
                if (phase == "thinking") "SUCHE" else "ICH HÖRE ZU",
                color = Color(0xFF7F93AD), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.4.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

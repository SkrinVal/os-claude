package app.orbit.wear

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import kotlin.math.sin

private val PATTERNS = listOf("Dauer", "Puls", "Herz", "Welle")
private val AUTO_OFF = listOf(1, 5, 15, 0) // Minuten, 0 = ohne

private fun vibrator(ctx: Context): Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
    ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
} else {
    @Suppress("DEPRECATION")
    ctx.getSystemService(Vibrator::class.java)
}

/** Baut die Dauer-Vibration für Stufe 1–10 und Muster. Ohne Stärkeregelung über das Verhältnis an/aus. */
private fun effect(v: Vibrator, level: Int, pattern: Int): VibrationEffect {
    val amp = (level * 25).coerceIn(1, 255)
    val canAmp = v.hasAmplitudeControl()
    return when (pattern) {
        0 -> if (canAmp) {
            VibrationEffect.createWaveform(longArrayOf(1000), intArrayOf(amp), 0)
        } else {
            val on = (level * 10L).coerceIn(10, 100)
            VibrationEffect.createWaveform(longArrayOf(0, on, 100 - on + 1), 1)
        }
        1 -> if (canAmp) {
            VibrationEffect.createWaveform(longArrayOf(300, 220), intArrayOf(amp, 0), 0)
        } else {
            VibrationEffect.createWaveform(longArrayOf(0, 100L + level * 25, 220), 1)
        }
        2 -> if (canAmp) {
            VibrationEffect.createWaveform(longArrayOf(90, 110, 90, 650), intArrayOf(amp, 0, (amp * 0.7f).toInt().coerceAtLeast(1), 0), 0)
        } else {
            VibrationEffect.createWaveform(longArrayOf(0, 90, 110, 70, 650), 1)
        }
        else -> if (canAmp) {
            val steps = 12
            val t = LongArray(steps * 2) { 70 }
            val a = IntArray(steps * 2) { i ->
                val k = if (i < steps) i + 1 else steps * 2 - i
                (amp * k / steps).coerceIn(1, 255)
            }
            VibrationEffect.createWaveform(t, a, 0)
        } else {
            VibrationEffect.createWaveform(longArrayOf(0, 60, 140, 120, 100, 200, 60, 300, 40), 1)
        }
    }
}

/** Vibration: dauerhaft, 10 Stufen über die Krone, vier Muster, Abschaltautomatik. */
@Composable
fun VibeScreen() {
    val ctx = LocalContext.current
    val vib = remember { vibrator(ctx) }
    var on by remember { mutableStateOf(false) }
    var level by remember { mutableIntStateOf(5) }
    var pattern by remember { mutableIntStateOf(0) }
    var auto by remember { mutableIntStateOf(1) }
    var left by remember { mutableIntStateOf(0) }
    KeepScreenOn(on)

    LaunchedEffect(on, level, pattern) {
        if (vib == null) return@LaunchedEffect
        vib.cancel()
        if (on) vib.vibrate(effect(vib, level, pattern))
    }
    LaunchedEffect(on, auto) {
        if (!on || AUTO_OFF[auto] == 0) { left = 0; return@LaunchedEffect }
        left = AUTO_OFF[auto] * 60
        while (left > 0) {
            delay(1000)
            left--
        }
        on = false
    }
    DisposableEffect(Unit) { onDispose { vib?.cancel() } }

    val tr = rememberInfiniteTransition(label = "vibe")
    val ph by tr.animateFloat(0f, 6.283f, infiniteRepeatable(tween(if (on) (700 - level * 45) else 3000, easing = LinearEasing)), label = "ph")
    val spin by tr.animateFloat(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "spin")

    OrbitSpace(Modifier.rotary { s -> level = (level + s).coerceIn(1, 10) }, glowTop = false) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f - 10.dp.toPx()
            val tl = Offset(center.x - r, center.y - r)
            val sz = Size(r * 2, r * 2)
            // Stufen-Ring: 10 Segmente
            for (i in 0 until 10) {
                val start = -90f + i * 36f + 3f
                val active = i < level
                drawArc(
                    if (active) Orb.Ring[(i * 3 / 10).coerceIn(0, 2)] else Color(0xFF1B2433),
                    start, 30f, false, tl, sz, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round), alpha = if (active) 1f else 0.8f,
                )
            }
            // Kugel, die mit der Stärke zittert und leuchtet
            val shake = if (on) sin(ph * 6f) * level * 0.25f else 0f
            val br = size.minDimension * (0.17f + if (on) 0.015f * sin(ph) * level / 5f else 0f)
            val c = Offset(center.x + shake.dp.toPx(), center.y - 14.dp.toPx())
            if (on) {
                rotate(spin, c) {
                    drawCircle(
                        Brush.sweepGradient(listOf(Orb.Blue, Orb.Violet, Orb.Pink, Orb.Blue), c),
                        br * 1.55f, c, alpha = 0.18f + 0.04f * level,
                    )
                }
                for (k in 1..3) drawCircle(Orb.Violet.copy(alpha = 0.25f / k), br * (1f + k * 0.18f + 0.06f * sin(ph + k)), c, style = Stroke(2.dp.toPx()))
            }
            drawOrb(if (on) Orb.Iris else Orb.Glass, c, br, glow = on)
        }
        Column(Modifier.align(Alignment.Center).padding(bottom = 28.dp).clip(CircleShape).clickable { on = !on; if (!on) vib?.cancel() }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$level",
                style = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, if (on) Color(0xFFE6DCFF) else OC.Dim)), fontSize = 40.sp, fontWeight = FontWeight.Black),
            )
            Text(if (on) "STOPP" else "START", color = if (on) Color.White else Orb.Blue, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
        }
        Text(
            if (on && left > 0) "VIBRATION · aus in %d:%02d".format(left / 60, left % 60) else "VIBRATION",
            color = OC.Dim, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 34.dp),
        )
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier.clip(CircleShape).background(Color(0x1FFFFFFF)).clickable { pattern = (pattern + 1) % PATTERNS.size }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text("Muster: ${PATTERNS[pattern]}  ›", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.clip(CircleShape).clickable { auto = (auto + 1) % AUTO_OFF.size }.padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text(
                    if (AUTO_OFF[auto] == 0) "Aus nach: nie" else "Aus nach: ${AUTO_OFF[auto]} min",
                    color = OC.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        if (vib?.hasAmplitudeControl() == false) {
            Text("Stärke über Takt", color = OC.Warn, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp))
        }
        Box(Modifier.size(0.dp))
    }
}

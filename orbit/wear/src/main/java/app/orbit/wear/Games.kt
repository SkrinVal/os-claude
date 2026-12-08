package app.orbit.wear

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()

/** Kleinster Winkelabstand im Bogenmaß, -π..π. */
private fun angDiff(a: Float, b: Float): Float {
    var d = (a - b) % TAU
    if (d > PI) d -= TAU
    if (d < -PI) d += TAU
    return d
}

private fun norm(a: Float): Float = ((a % TAU) + TAU) % TAU

private val Rock = OrbPal(Color(0xFFE0D6CC), Color(0xFF9C8F83), Color(0xFF5E544B), Color(0xFF2A2420), Color(0x00000000), Color.Black)

/** Rekorde, gespeichert auf der Uhr. */
object Scores {
    private fun p(ctx: Context) = ctx.getSharedPreferences("games", Context.MODE_PRIVATE)
    fun best(ctx: Context, key: String) = p(ctx).getInt(key, 0)
    fun submit(ctx: Context, key: String, score: Int): Boolean {
        if (score <= best(ctx, key)) return false
        p(ctx).edit().putInt(key, score).apply()
        return true
    }
}

/** Grundgerüst eines Spiels. Maße sind Anteile des Radius R. */
abstract class Game {
    var over = false
    var score = 0
    var buzzReq = 0L
    open val usesDrag = false
    open val usesTilt = false
    open fun tilt(gx: Float, gy: Float) {}
    abstract fun reset()
    abstract fun step(dt: Float)
    abstract fun DrawScope.render()
    open fun crown(d: Float) {}
    open fun tap(p: Offset, sz: Size) {}
    open fun drag(p: Offset, sz: Size) {}
    open fun hud(): String = "$score"
    open fun big(): String? = null
    protected fun buzz(ms: Long) { if (ms > buzzReq) buzzReq = ms }
}

/** Krone stufenlos: liefert die Pixel der Drehung. */
fun Modifier.crownDelta(onDelta: (Float) -> Unit): Modifier = composed {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    this.onRotaryScrollEvent { onDelta(it.verticalScrollPixels); true }.focusRequester(fr).focusable()
}

/** Rahmen für alle Spiele: Start, Spiel, Ende mit Rekord. */
@Composable
fun GameScreen(key: String, title: String, hint: String, pal: OrbPal, make: () -> Game) {
    val ctx = LocalContext.current
    val game = remember { make() }
    var phase by remember { mutableStateOf("start") }
    var tick by remember { mutableLongStateOf(0L) }
    var best by remember { mutableIntStateOf(Scores.best(ctx, key)) }
    var record by remember { mutableStateOf(false) }
    KeepScreenOn(phase == "play")
    if (game.usesTilt) rememberSensor(android.hardware.Sensor.TYPE_ACCELEROMETER) { v -> game.tilt(v[0], v[1]) }
    fun flush() {
        if (game.buzzReq > 0) {
            ctx.buzz(game.buzzReq)
            game.buzzReq = 0
        }
    }
    LaunchedEffect(phase) {
        if (phase != "play") return@LaunchedEffect
        var last = 0L
        while (phase == "play") {
            withFrameNanos { t ->
                if (last != 0L) game.step(((t - last) / 1e9f).coerceAtMost(0.05f))
                last = t
                tick = t
            }
            flush()
            if (game.over) {
                ctx.buzz(350)
                record = Scores.submit(ctx, key, game.score)
                best = Scores.best(ctx, key)
                phase = "over"
            }
        }
    }
    OrbitSpace(
        Modifier
            .crownDelta { d -> if (phase == "play") { game.crown(d); flush() } }
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    if (phase == "play") {
                        game.tap(p, Size(size.width.toFloat(), size.height.toFloat()))
                        flush()
                    } else {
                        game.reset()
                        record = false
                        phase = "play"
                    }
                }
            }
            .then(
                if (phase == "play" && game.usesDrag) {
                    Modifier.pointerInput("drag") {
                        detectDragGestures { ch, _ ->
                            ch.consume()
                            game.drag(ch.position, Size(size.width.toFloat(), size.height.toFloat()))
                        }
                    }
                } else {
                    Modifier
                },
            ),
        glowTop = false,
    ) {
        if (phase != "start") {
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") tick
                with(game) { render() }
            }
        }
        when (phase) {
            "play" -> {
                Text(game.hud(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp))
                game.big()?.let { Text(it, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.Center)) }
            }
            "start" -> Column(Modifier.align(Alignment.Center).padding(horizontal = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp)) { Canvas(Modifier.fillMaxSize()) { drawOrb(pal, center, size.minDimension / 2f) } }
                Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 10.dp))
                Text(hint, color = OC.Dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                Text(if (best > 0) "Rekord $best" else "Noch kein Rekord", color = Orb.Gold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
                Text("TIPPEN ZUM STARTEN", color = Orb.Blue, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, modifier = Modifier.padding(top = 10.dp))
            }
            else -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("VORBEI", color = OC.Dim, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                Text(
                    "${game.score}",
                    style = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, Orb.Blue)), fontSize = 64.sp, fontWeight = FontWeight.Black),
                )
                Text(if (record) "Neuer Rekord" else "Rekord $best", color = if (record) Orb.Gold else OC.Dim, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text("TIPPEN FÜR NOCHMAL", color = Orb.Blue, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

/* ---------------- 1. Orbit: ausweichen ---------------- */

class OrbitGame : Game() {
    override val usesDrag = true
    private var ship = -PI.toFloat() / 2f
    private val rocks = mutableListOf<FloatArray>() // Winkel, Abstand, Tempo, Größe
    private val gems = mutableListOf<FloatArray>()
    private var spawn = 0.6f
    private var t = 0f
    private val ringR = 0.78f
    private val shipS = 0.065f

    override fun reset() {
        over = false; score = 0; ship = -PI.toFloat() / 2f; rocks.clear(); gems.clear(); spawn = 0.6f; t = 0f
    }

    override fun step(dt: Float) {
        t += dt
        spawn -= dt
        val diff = (t / 45f).coerceAtMost(1f)
        if (spawn <= 0f) {
            rocks += floatArrayOf(Random.nextFloat() * TAU, 0.1f, 0.3f + 0.45f * diff + Random.nextFloat() * 0.12f, 0.045f + Random.nextFloat() * 0.035f)
            if (Random.nextFloat() < 0.2f) gems += floatArrayOf(Random.nextFloat() * TAU, 0.1f, 0.35f, 0.03f)
            spawn = 0.9f - 0.55f * diff
        }
        val it1 = rocks.iterator()
        while (it1.hasNext()) {
            val r = it1.next()
            r[1] += r[2] * dt
            if (abs(r[1] - ringR) < r[3] + shipS && abs(angDiff(r[0], ship)) * ringR < r[3] + shipS) over = true
            if (r[1] > 1.1f) { it1.remove(); score++ }
        }
        val it2 = gems.iterator()
        while (it2.hasNext()) {
            val g = it2.next()
            g[1] += g[2] * dt
            if (abs(g[1] - ringR) < g[3] + shipS && abs(angDiff(g[0], ship)) * ringR < g[3] + shipS) { it2.remove(); score += 5; buzz(30) }
            else if (g[1] > 1.1f) it2.remove()
        }
    }

    override fun crown(d: Float) { ship += d * 0.0045f }
    override fun drag(p: Offset, sz: Size) { ship = atan2(p.y - sz.height / 2f, p.x - sz.width / 2f) }

    override fun DrawScope.render() {
        val R = size.minDimension / 2f * 0.96f
        val c = center
        fun at(a: Float, r: Float) = Offset(c.x + cos(a) * r * R, c.y + sin(a) * r * R)
        drawCircle(Orb.Blue.copy(alpha = 0.28f), ringR * R, c, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))))
        drawOrb(Orb.Iris, c, 0.13f * R)
        rocks.forEach { r -> drawOrb(Rock, at(r[0], r[1]), r[3] * R, glow = false) }
        gems.forEach { g -> drawOrb(Orb.Amber, at(g[0], g[1]), g[3] * R) }
        for (k in 1..4) drawCircle(Orb.Blue.copy(alpha = 0.25f / k), shipS * R * (1f - k * 0.15f), at(ship - k * 0.06f, ringR))
        drawOrb(Orb.Sky, at(ship, ringR), shipS * R)
    }
}

/* ---------------- 2. Schutzschild: Kanone dreht, Meteore abschießen ---------------- */

class ShieldGame : Game() {
    private var gun = -PI.toFloat() / 2f
    private val meteors = mutableListOf<FloatArray>() // Winkel, Abstand, Tempo, Größe
    private val shots = mutableListOf<FloatArray>() // Winkel, Abstand
    private val bursts = mutableListOf<FloatArray>() // x, y (Anteil), Restzeit
    private var spawn = 1f
    private var fire = 0f
    private var t = 0f
    private var lives = 3
    private var hurt = 0f

    override fun reset() {
        over = false; score = 0; gun = -PI.toFloat() / 2f; meteors.clear(); shots.clear(); bursts.clear()
        spawn = 1f; fire = 0f; t = 0f; lives = 3; hurt = 0f
    }

    override fun step(dt: Float) {
        t += dt
        hurt = (hurt - dt).coerceAtLeast(0f)
        val diff = (t / 60f).coerceAtMost(1f)
        spawn -= dt
        if (spawn <= 0f) {
            meteors += floatArrayOf(Random.nextFloat() * TAU, 1.05f, 0.16f + 0.24f * diff + Random.nextFloat() * 0.06f, 0.05f + Random.nextFloat() * 0.03f)
            spawn = 1.3f - 0.8f * diff
        }
        fire -= dt
        if (fire <= 0f) { shots += floatArrayOf(gun, 0.16f); fire = 0.28f }
        shots.forEach { it[1] += 1.3f * dt }
        shots.removeAll { it[1] > 1.1f }
        bursts.forEach { it[2] -= dt }
        bursts.removeAll { it[2] <= 0f }
        val it1 = meteors.iterator()
        while (it1.hasNext()) {
            val m = it1.next()
            m[1] -= m[2] * dt
            val hitShot = shots.firstOrNull { s -> abs(s[1] - m[1]) < m[3] + 0.03f && abs(angDiff(s[0], m[0])) * m[1] < m[3] + 0.02f }
            if (hitShot != null) {
                shots.remove(hitShot)
                bursts += floatArrayOf(cos(m[0]) * m[1], sin(m[0]) * m[1], 0.35f)
                it1.remove()
                score++
                buzz(15)
            } else if (m[1] < 0.17f) {
                it1.remove()
                lives--
                hurt = 0.5f
                buzz(200)
                if (lives <= 0) over = true
            }
        }
    }

    override fun crown(d: Float) { gun += d * 0.005f }
    override fun hud() = "$score  ·  " + "●".repeat(lives.coerceAtLeast(0))

    override fun DrawScope.render() {
        val R = size.minDimension / 2f * 0.96f
        val c = center
        fun at(a: Float, r: Float) = Offset(c.x + cos(a) * r * R, c.y + sin(a) * r * R)
        drawCircle(Orb.Blue.copy(alpha = 0.18f + 0.4f * hurt), 0.2f * R, c, style = Stroke(3f))
        drawOrb(if (hurt > 0f) Orb.Rose else Orb.Sky, c, 0.13f * R)
        val tip = at(gun, 0.2f)
        drawLine(Color.White, at(gun, 0.13f), tip, 9f, cap = StrokeCap.Round)
        drawLine(Orb.Blue.copy(alpha = 0.12f), tip, at(gun, 1f), 3f)
        shots.forEach { s -> drawLine(Brush.linearGradient(listOf(Color.Transparent, Orb.Blue), at(s[0], s[1] - 0.06f), at(s[0], s[1])), at(s[0], s[1] - 0.06f), at(s[0], s[1]), 6f, cap = StrokeCap.Round) }
        meteors.forEach { m -> drawOrb(Rock, at(m[0], m[1]), m[3] * R, glow = false) }
        bursts.forEach { b ->
            val o = Offset(c.x + b[0] * R, c.y + b[1] * R)
            drawCircle(Orb.Gold.copy(alpha = b[2] * 2f), (0.35f - b[2]) * R * 0.4f + 6f, o, style = Stroke(4f))
        }
    }
}

/* ---------------- 3. Sprung: Bahn wechseln, Sterne sammeln ---------------- */

class HopGame : Game() {
    private val rings = floatArrayOf(0.38f, 0.58f, 0.78f)
    private var lane = 1
    private var shown = 0.58f
    private var a = -PI.toFloat() / 2f
    private var speed = 1.3f
    private val items = mutableListOf<FloatArray>() // Bahn, Winkel, Art (0 Stern, 1 Komet), Tempo
    private var spawn = 0.8f
    private var t = 0f

    override fun reset() { over = false; score = 0; lane = 1; shown = rings[1]; a = -PI.toFloat() / 2f; speed = 1.3f; items.clear(); spawn = 0.8f; t = 0f }

    override fun step(dt: Float) {
        t += dt
        val diff = (t / 50f).coerceAtMost(1f)
        speed = 1.3f + 0.9f * diff
        a += speed * dt
        shown += (rings[lane] - shown) * (dt * 14f).coerceAtMost(1f)
        spawn -= dt
        if (spawn <= 0f) {
            val comet = Random.nextFloat() < 0.4f + 0.2f * diff
            items += floatArrayOf(Random.nextInt(3).toFloat(), a + PI.toFloat() + (Random.nextFloat() - 0.5f), if (comet) 1f else 0f, if (comet) -(0.5f + 0.6f * diff) else 0f)
            spawn = 0.9f - 0.4f * diff
        }
        val it1 = items.iterator()
        while (it1.hasNext()) {
            val i = it1.next()
            i[1] += i[3] * dt
            val r = rings[i[0].toInt()]
            if (abs(shown - r) < 0.05f && abs(angDiff(i[1], a)) * r < 0.08f) {
                it1.remove()
                if (i[2] == 0f) { score++; buzz(20) } else over = true
            } else if (angDiff(i[1], a) in -0.2f..0f && i[2] == 0f) {
                // verpasster Stern verschwindet nach einer Runde
            }
        }
        if (items.size > 14) items.removeAt(0)
    }

    override fun tap(p: Offset, sz: Size) { lane = (lane + 1) % 3; buzz(8) }

    override fun DrawScope.render() {
        val R = size.minDimension / 2f * 0.96f
        val c = center
        fun at(ang: Float, r: Float) = Offset(c.x + cos(ang) * r * R, c.y + sin(ang) * r * R)
        rings.forEachIndexed { k, r -> drawCircle(if (k == lane) Orb.Blue.copy(alpha = 0.45f) else Color(0xFF1B2433), r * R, c, style = Stroke(if (k == lane) 3f else 2f)) }
        drawOrb(Orb.Iris, c, 0.12f * R)
        items.forEach { i ->
            val o = at(i[1], rings[i[0].toInt()])
            if (i[2] == 0f) drawOrb(Orb.Amber, o, 0.035f * R) else {
                drawLine(Brush.linearGradient(listOf(Color.Transparent, Orb.Coral), at(i[1] + 0.25f, rings[i[0].toInt()]), o), at(i[1] + 0.25f, rings[i[0].toInt()]), o, 8f, cap = StrokeCap.Round)
                drawOrb(Orb.Rose, o, 0.04f * R)
            }
        }
        for (k in 1..4) drawCircle(Orb.Blue.copy(alpha = 0.22f / k), 0.05f * R * (1f - k * 0.12f), at(a - k * 0.07f, shown))
        drawOrb(Orb.Sky, at(a, shown), 0.055f * R)
    }
}

/* ---------------- 4. Neigen: Kugel rollen ---------------- */

class TiltGame : Game() {
    override val usesTilt = true
    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var ax = 0f
    private var ay = 0f
    private var tx = 0.4f
    private var ty = 0f
    private val holes = mutableListOf<FloatArray>() // x, y, Radius
    private var timeLeft = 30f

    private fun newTarget() {
        do {
            val a = Random.nextFloat() * TAU
            val r = 0.2f + Random.nextFloat() * 0.55f
            tx = cos(a) * r; ty = sin(a) * r
        } while (hypot(tx - x, ty - y) < 0.35f)
    }

    override fun reset() { over = false; score = 0; x = 0f; y = 0f; vx = 0f; vy = 0f; holes.clear(); timeLeft = 30f; newTarget() }

    override fun tilt(gx: Float, gy: Float) { ax = -gx; ay = gy }

    override fun step(dt: Float) {
        timeLeft -= dt
        if (timeLeft <= 0f) { over = true; return }
        vx = (vx + ax * 0.09f * dt) * 0.985f
        vy = (vy + ay * 0.09f * dt) * 0.985f
        x += vx * dt; y += vy * dt
        val d = hypot(x, y)
        if (d > 0.86f) {
            val nx = x / d; val ny = y / d
            x = nx * 0.86f; y = ny * 0.86f
            val dot = vx * nx + vy * ny
            if (dot > 0) { vx -= 1.6f * dot * nx; vy -= 1.6f * dot * ny }
        }
        if (hypot(tx - x, ty - y) < 0.1f) {
            score++
            timeLeft = (timeLeft + 3f).coerceAtMost(30f)
            buzz(25)
            if (score % 2 == 0) {
                var hx: Float
                var hy: Float
                do {
                    val a = Random.nextFloat() * TAU
                    val r = 0.2f + Random.nextFloat() * 0.6f
                    hx = cos(a) * r; hy = sin(a) * r
                } while (hypot(hx - x, hy - y) < 0.3f)
                holes += floatArrayOf(hx, hy, 0.05f)
            }
            newTarget()
        }
        holes.forEach { it[2] = (it[2] + dt * 0.004f).coerceAtMost(0.11f) }
        if (holes.any { hypot(it[0] - x, it[1] - y) < it[2] }) over = true
    }

    override fun hud() = "$score  ·  ${timeLeft.toInt().coerceAtLeast(0)} s"

    override fun DrawScope.render() {
        val R = size.minDimension / 2f * 0.96f
        val c = center
        fun at(px: Float, py: Float) = Offset(c.x + px * R, c.y + py * R)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF162236), Color(0xFF080C14)), c, 0.92f * R), 0.92f * R, c)
        drawCircle(Color(0xFF26324A), 0.92f * R, c, style = Stroke(3f))
        rotate(-90f) {
            drawArc(Orb.Gold, 0f, 360f * (timeLeft / 30f).coerceIn(0f, 1f), false, Offset(c.x - 0.97f * R, c.y - 0.97f * R), Size(1.94f * R, 1.94f * R), style = Stroke(5f, cap = StrokeCap.Round))
        }
        holes.forEach { h ->
            drawCircle(Brush.radialGradient(listOf(Color.Black, Color.Black, Orb.Violet.copy(alpha = 0.5f), Color.Transparent), at(h[0], h[1]), h[2] * R * 1.5f), h[2] * R * 1.5f, at(h[0], h[1]))
        }
        drawOrb(Orb.Amber, at(tx, ty), 0.05f * R)
        drawOrb(Orb.Pearl, at(x, y), 0.06f * R)
    }
}

/* ---------------- 5. Farbrad ---------------- */

class WheelGame : Game() {
    private val cols = listOf(Orb.Sky, Orb.Iris, Orb.Rose, Orb.Amber)
    private var w = 0f
    private var pos = 0f
    private var speed = 0.35f
    private var ball = 0

    override fun reset() { over = false; score = 0; w = 0f; pos = 0f; speed = 0.35f; ball = Random.nextInt(4) }

    private fun topSeg(): Int = (norm(-PI.toFloat() / 2f - w) / (TAU / 4f)).toInt().coerceIn(0, 3)

    override fun step(dt: Float) {
        pos += speed * dt
        if (pos >= 0.7f) {
            if (topSeg() == ball) {
                score++
                speed = (speed * 1.05f).coerceAtMost(1.3f)
                pos = 0f
                ball = Random.nextInt(4)
                buzz(18)
            } else {
                over = true
            }
        }
    }

    override fun crown(d: Float) { w += d * 0.006f }
    override fun tap(p: Offset, sz: Size) { w += TAU / 4f; buzz(8) }

    override fun DrawScope.render() {
        val R = size.minDimension / 2f
        val c = center
        val r = R * 0.84f
        val tl = Offset(c.x - r, c.y - r)
        val sz = Size(r * 2, r * 2)
        for (k in 0 until 4) {
            val start = Math.toDegrees((w + k * TAU / 4f).toDouble()).toFloat()
            drawArc(cols[k].glow.copy(alpha = 0.35f), start + 2f, 86f, false, tl, sz, style = Stroke(46f))
            drawArc(Brush.sweepGradient(listOf(cols[k].c1, cols[k].c2, cols[k].c1), c), start + 2f, 86f, false, tl, sz, style = Stroke(28f))
        }
        drawCircle(Color.White, 6f, Offset(c.x, c.y - r - 26f))
        drawOrb(cols[ball], Offset(c.x, c.y - pos * R), 0.075f * R)
        drawCircle(Color(0xFF1B2433), 0.09f * R, c, style = Stroke(3f))
    }
}

@Composable fun OrbitGameScreen() = GameScreen("orbit", "Orbit", "Krone oder Finger: ausweichen. Gold = 5 Punkte.", Orb.Sky) { OrbitGame() }
@Composable fun ShieldGameScreen() = GameScreen("shield", "Schutzschild", "Krone dreht die Kanone. Drei Leben.", Orb.Sky) { ShieldGame() }
@Composable fun HopGameScreen() = GameScreen("hop", "Sprung", "Tippen wechselt die Bahn. Gold sammeln, Kometen ausweichen.", Orb.Iris) { HopGame() }
@Composable fun TiltGameScreen() = GameScreen("tilt", "Neigen", "Uhr kippen, Kugel ins Gold rollen. Schwarze Löcher meiden.", Orb.Amber) { TiltGame() }
@Composable fun WheelGameScreen() = GameScreen("wheel", "Farbrad", "Krone dreht, Tippen springt eine Farbe weiter.", Orb.Rose) { WheelGame() }

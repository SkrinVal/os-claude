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

/* ---------------- 2. Ring-Pong ---------------- */

class PongGame : Game() {
    override val usesDrag = true
    private var pa = PI.toFloat() / 2f
    private var half = 0.5f
    private var bx = 0f
    private var by = 0f
    private var vx = 0f
    private var vy = 0f
    private val ballS = 0.05f
    private val trail = ArrayDeque<Offset>()

    override fun reset() {
        over = false; score = 0; pa = PI.toFloat() / 2f; half = 0.5f; bx = 0f; by = 0f; trail.clear()
        val a = PI.toFloat() / 2f + (Random.nextFloat() - 0.5f) * 1.2f
        vx = cos(a) * 0.5f; vy = sin(a) * 0.5f
    }

    override fun step(dt: Float) {
        bx += vx * dt; by += vy * dt
        trail.addFirst(Offset(bx, by)); if (trail.size > 8) trail.removeLast()
        val d = hypot(bx, by)
        val edge = 0.88f - ballS
        if (d >= edge) {
            val ang = atan2(by, bx)
            val diff = angDiff(ang, pa)
            if (abs(diff) < half + 0.06f) {
                val nx = bx / d; val ny = by / d
                val dot = vx * nx + vy * ny
                vx -= 2 * dot * nx; vy -= 2 * dot * ny
                val th = -diff * 0.8f
                val sp = (hypot(vx, vy) * 1.05f).coerceAtMost(1.7f)
                val ox = vx * cos(th) - vy * sin(th)
                val oy = vx * sin(th) + vy * cos(th)
                val l = hypot(ox, oy)
                vx = ox / l * sp; vy = oy / l * sp
                bx = nx * (edge - 0.01f); by = ny * (edge - 0.01f)
                score++
                half = (half * 0.985f).coerceAtLeast(0.26f)
                buzz(18)
            } else if (d > 1.0f) {
                over = true
            }
        }
    }

    override fun crown(d: Float) { pa += d * 0.005f }
    override fun drag(p: Offset, sz: Size) { pa = atan2(p.y - sz.height / 2f, p.x - sz.width / 2f) }

    override fun DrawScope.render() {
        val R = size.minDimension / 2f * 0.96f
        val c = center
        drawCircle(Color(0xFF1B2433), 0.92f * R, c, style = Stroke(2f))
        val deg = Math.toDegrees(pa.toDouble()).toFloat()
        val hd = Math.toDegrees(half.toDouble()).toFloat()
        val r2 = 0.92f * R
        drawArc(Orb.Blue.copy(alpha = 0.3f), deg - hd, hd * 2, false, Offset(c.x - r2, c.y - r2), Size(r2 * 2, r2 * 2), style = Stroke(22f, cap = StrokeCap.Round))
        drawArc(
            Brush.sweepGradient(listOf(Orb.Blue, Color.White, Orb.Blue), c), deg - hd, hd * 2, false,
            Offset(c.x - r2, c.y - r2), Size(r2 * 2, r2 * 2), style = Stroke(10f, cap = StrokeCap.Round),
        )
        trail.forEachIndexed { i, o -> drawCircle(Orb.Violet.copy(alpha = 0.3f * (1f - i / 8f)), ballS * R * (1f - i * 0.08f), Offset(c.x + o.x * R, c.y + o.y * R)) }
        drawOrb(Orb.Pearl, Offset(c.x + bx * R, c.y + by * R), ballS * R)
    }
}

/* ---------------- 3. Tresor: Kombination fühlen ---------------- */

class SafeGame : Game() {
    private var v = 0f
    private var code = IntArray(3)
    private var idx = 0
    private var timeLeft = 45f
    private var lastInt = 0
    private var level = 1
    private var flash = 0f

    private fun newCode() { code = IntArray(3) { Random.nextInt(0, 100) }; idx = 0 }

    override fun reset() { over = false; score = 0; v = 0f; lastInt = 0; level = 1; timeLeft = 45f; flash = 0f; newCode() }

    override fun step(dt: Float) {
        timeLeft -= dt
        flash = (flash - dt).coerceAtLeast(0f)
        if (timeLeft <= 0f) over = true
    }

    override fun crown(d: Float) {
        v = ((v + d * 0.035f) % 100f + 100f) % 100f
        val n = v.toInt()
        if (n != lastInt) {
            lastInt = n
            buzz(if (n == code[idx]) 55 else 5)
        }
    }

    override fun tap(p: Offset, sz: Size) {
        if (lastInt == code[idx]) {
            idx++
            flash = 0.5f
            buzz(120)
            if (idx == 3) {
                score += 1 + timeLeft.toInt()
                level++
                timeLeft = (timeLeft + 20f).coerceAtMost(60f)
                newCode()
            }
        } else {
            timeLeft -= 5f
            buzz(250)
        }
    }

    override fun hud() = "Stufe $level · ${timeLeft.toInt().coerceAtLeast(0)} s"
    override fun big() = "%02d".format(lastInt)

    override fun DrawScope.render() {
        val R = size.minDimension / 2f
        val c = center
        val r1 = R * 0.84f
        // Zeit als Ring
        rotate(-90f) {
            drawArc(Orb.Gold, 0f, 360f * (timeLeft / 60f).coerceIn(0f, 1f), false, Offset(c.x - R * 0.95f, c.y - R * 0.95f), Size(R * 1.9f, R * 1.9f), style = Stroke(5f, cap = StrokeCap.Round))
        }
        // Wählscheibe
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1C2638), Color(0xFF0A0F18)), c, r1), r1, c)
        rotate(-v * 3.6f, c) {
            for (i in 0 until 100) {
                val a = i * TAU / 100f - PI.toFloat() / 2f
                val long = i % 10 == 0
                val ra = r1 - 4f
                val rb = r1 - if (long) 22f else 12f
                drawLine(if (long) Color.White else Color(0xFF4A5A72), Offset(c.x + cos(a) * ra, c.y + sin(a) * ra), Offset(c.x + cos(a) * rb, c.y + sin(a) * rb), if (long) 3f else 1.5f)
            }
        }
        drawCircle(Orb.Blue, 7f, Offset(c.x, c.y - r1 - 10f))
        // Schlösser
        for (k in 0 until 3) {
            val o = Offset(c.x + (k - 1) * 30f * density, c.y + R * 0.42f)
            if (k < idx) drawOrb(Orb.Sky, o, 10f * density) else drawCircle(Color(0xFF2A3448), 9f * density, o, style = Stroke(3f))
        }
        if (flash > 0f) drawCircle(Orb.Blue.copy(alpha = flash * 0.5f), r1, c)
    }
}

/* ---------------- 4. Stopp genau ---------------- */

class StopGame : Game() {
    private var a = 0f
    private var speed = 2.2f
    private var dir = 1f
    private var tz = 1f
    private var tw = 0.7f
    private var hit = 0f

    override fun reset() { over = false; score = 0; a = -PI.toFloat() / 2f; speed = 2.2f; dir = 1f; tw = 0.7f; tz = Random.nextFloat() * TAU; hit = 0f }

    override fun step(dt: Float) {
        a += speed * dt * dir
        hit = (hit - dt).coerceAtLeast(0f)
    }

    override fun tap(p: Offset, sz: Size) {
        if (abs(angDiff(a, tz)) < tw / 2f) {
            score++
            tw = (tw * 0.9f).coerceAtLeast(0.14f)
            speed = (speed * 1.07f).coerceAtMost(7f)
            dir = -dir
            var n: Float
            do { n = Random.nextFloat() * TAU } while (abs(angDiff(n, a)) < 1.2f)
            tz = n
            hit = 0.3f
            buzz(25)
        } else {
            over = true
        }
    }

    override fun DrawScope.render() {
        val R = size.minDimension / 2f
        val c = center
        val r = R * 0.8f
        val tl = Offset(c.x - r, c.y - r)
        val sz = Size(r * 2, r * 2)
        drawCircle(Color(0xFF0F1624), r, c, style = Stroke(26f))
        val d0 = Math.toDegrees((tz - tw / 2f).toDouble()).toFloat()
        val dw = Math.toDegrees(tw.toDouble()).toFloat()
        drawArc(Orb.Gold.copy(alpha = 0.35f), d0, dw, false, tl, sz, style = Stroke(40f, cap = StrokeCap.Round))
        drawArc(Orb.Gold, d0, dw, false, tl, sz, style = Stroke(22f, cap = StrokeCap.Round))
        val tip = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
        drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White), c, tip), c, tip, 5f, cap = StrokeCap.Round)
        drawOrb(Orb.Sky, tip, 14f * density)
        drawOrb(Orb.Pearl, c, 16f * density, glow = false)
        if (hit > 0f) drawCircle(Orb.Gold.copy(alpha = hit), r + 20f, c, style = Stroke(6f))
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
@Composable fun PongGameScreen() = GameScreen("pong", "Ring-Pong", "Krone oder Finger: Ball im Kreis halten.", Orb.Pearl) { PongGame() }
@Composable fun SafeGameScreen() = GameScreen("safe", "Tresor", "Krone drehen, beim kräftigen Klick tippen. Drei Zahlen pro Schloss.", Orb.Amber) { SafeGame() }
@Composable fun StopGameScreen() = GameScreen("stop", "Stopp genau", "Tippen, wenn der Zeiger im goldenen Feld ist.", Orb.Iris) { StopGame() }
@Composable fun WheelGameScreen() = GameScreen("wheel", "Farbrad", "Krone dreht, Tippen springt eine Farbe weiter.", Orb.Rose) { WheelGame() }

package app.orbit.mobile

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import java.util.Locale
import java.time.LocalDate
import androidx.compose.foundation.layout.aspectRatio
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val Bg = Color(0xFF000000)
private val Ink = Color(0xFF000000)
private val Dim = Color(0xFF8A8A8A)
private val Lav = Color(0xFF6CB8FF)
private val Mint = Color(0xFF9BE15D)
private val Peach = Color(0xFFFFCFA8)
private val Gold = Color(0xFFFFD98A)
private val Rose = Color(0xFFFF9CC0)
private val Sky = Color(0xFFA8C7FF)
private val Lilac = Color(0xFFC8BFFF)
private val Crit = Color(0xFFFF8A80)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        Feed.load(this)
        PcLink.load(this)
        SchoolPlan.reschedule(this)
        Untis.load(this)
        Updater.load(this)
        Updater.schedule(this)
        Thread { Updater.check(this, notify = false) }.start()
        handleLink(intent)
        intent?.getStringExtra("sheet")?.let { OpenSheet.name = it }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Lav, onPrimary = Ink, background = Bg, surface = Bg)) {
                OrbitHome()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    /** QR-Link aus WebUntis: Zugang speichern und Plan laden. */
    private fun handleLink(i: Intent?) {
        val d = i?.data ?: return
        if (d.scheme != "untis") return
        if (Untis.fromLink(this, d.toString())) {
            android.widget.Toast.makeText(this, "WebUntis eingerichtet. Stundenplan wird geladen.", android.widget.Toast.LENGTH_LONG).show()
            OpenSheet.name = "untis"
            Thread { Untis.fetch(this) }.start()
        }
    }
}

object OpenSheet {
    var name by mutableStateOf<String?>(null)
}

private fun granted(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
private fun hm(min: Int) = "%02d:%02d".format(min / 60, min % 60)
private val DAYS = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")

private fun greeting(): String {
    val h = LocalTime.now().hour
    return when {
        h < 11 -> "Guten Morgen"
        h < 18 -> "Hallo"
        else -> "Guten Abend"
    }
}

/* ---------------- Bausteine ---------------- */

@Composable
fun OrbitLogo(size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(Brush.radialGradient(listOf(Color(0xFF2E2645), Color(0xFF0E0C16)), center, r), r)
        val pr = r * 0.42f
        val ringTl = Offset(center.x - r * 0.84f, center.y - r * 0.24f)
        val ringSz = Size(r * 1.68f, r * 0.48f)
        rotate(-22f) {
            drawArc(Gold.copy(alpha = 0.55f), 180f, 180f, false, ringTl, ringSz, style = Stroke(r * 0.07f))
        }
        drawCircle(
            Brush.linearGradient(listOf(Color(0xFFF1ECFF), Color(0xFF9177C7)), center - Offset(pr, pr), center + Offset(pr, pr)),
            pr, center,
        )
        rotate(-22f) {
            drawArc(Gold, 0f, 180f, false, ringTl, ringSz, style = Stroke(r * 0.07f, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun RingGauge(modifier: Modifier, progress: Float, color: Color, stroke: Dp = 8.dp) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "ring")
    Canvas(modifier) {
        val sw = stroke.toPx()
        val tl = Offset(sw / 2, sw / 2)
        val sz = Size(size.width - sw, size.height - sw)
        drawArc(Color(0x14FFFFFF), 0f, 360f, false, tl, sz, style = Stroke(sw))
        drawArc(color, -90f, 360f * p, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
    }
}

@Composable
fun Tile(col: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(lerp(Color(0xFF1B1A22), col, 0.22f), Color(0xFF121118)), Offset.Zero, Offset(500f, 800f)))
            .border(1.dp, col.copy(alpha = 0.18f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        content = content,
    )
}

@Composable
fun TileIcon(icon: ImageVector, col: Color) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(lerp(col, Color.White, 0.4f), col))),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp)) }
}

@Composable
fun Kicker(text: String, col: Color) {
    Text(text.uppercase(), color = lerp(col, Color.White, 0.3f), fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun Sub(text: String) {
    Text(text, color = Dim, fontSize = 12.sp, lineHeight = 15.sp)
}

@Composable
fun Big(text: String, col: Color) {
    Text(
        text,
        style = TextStyle(brush = Brush.verticalGradient(listOf(Color.White, lerp(col, Color.White, 0.3f))), fontSize = 34.sp, fontWeight = FontWeight.Bold),
    )
}

@Composable
fun QuickBtn(label: String, icon: ImageVector, on: Boolean, col: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(58.dp).clip(CircleShape)
                .background(if (on) Brush.radialGradient(listOf(lerp(col, Color.White, 0.45f), col)) else SolidColor(Color(0x14FFFFFF)))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = label, tint = if (on) Ink else Color(0xFFCFC9DE), modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (on) Color.White else Color(0xFFCFC9DE), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SmallBtn(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Color(0x18FFFFFF)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

@Composable
fun PillBtn(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0x16FFFFFF)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun OSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(checkedTrackColor = Lav, checkedThumbColor = Ink, uncheckedTrackColor = Color(0xFF181818), uncheckedBorderColor = Color(0xFF2C2C2C)),
    )
}

/* ---------------- Startseite ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrbitHome() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf(PhoneControl.snapshot(ctx)) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    var sheet by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(OpenSheet.name) {
        OpenSheet.name?.let { sheet = it; OpenSheet.name = null }
    }
    var toast by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            st = PhoneControl.snapshot(ctx)
            now = LocalTime.now()
            if (n % 20 == 0) {
                WatchInfo.name = runCatching { Wearable.getNodeClient(ctx).connectedNodes.await().firstOrNull()?.displayName }.getOrNull()
                sendToWatch(ctx, "/orbit/watch/get")
            }
            n++
            delay(1000)
        }
    }
    LaunchedEffect(toast) {
        if (toast.isNotEmpty()) {
            delay(3500)
            toast = ""
        }
    }

    fun act(cmd: String) {
        PhoneControl.apply(ctx, cmd, "Handy")?.let { toast = it }
        st = PhoneControl.snapshot(ctx)
        pushState(ctx)
    }

    val openSetup = setupItems(ctx, st).count { !it.ok }

    Box(Modifier.fillMaxSize().background(OA.Ground)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Kopf
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("orbit", color = OA.Ink, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.3).sp, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(OA.Ink).clickable { sheet = "setup" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = "Einrichtung", tint = Color.White, modifier = Modifier.size(20.dp))
                    if (openSetup > 0) Box(Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape).background(OA.Sky))
                }
            }

            if (Updater.anyUpdate(ctx) || Updater.busy) {
                ARow(Icons.Filled.CheckCircle, "Update " + Updater.latestName, if (Updater.busy) "Wird installiert" else "Jetzt aktualisieren", onClick = { if (!Updater.busy) Updater.runUpdate(ctx) }) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(OA.Sky))
                }
                if (Updater.status.isNotEmpty()) Text(Updater.status, color = OA.Sub, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
            }

            // Uhr
            ACard(radius = 32.dp) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(128.dp).clip(CircleShape).background(Color(0xFF2A2A2A)).padding(6.dp).clip(CircleShape).background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EE dd", Locale.GERMAN)).uppercase(), color = Color(0xFF8CC8FF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(now.format(DateTimeFormatter.ofPattern("HH:mm")), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                            Box(Modifier.width(46.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF333333))) {
                                Box(Modifier.width((46 * (WatchInfo.pct.coerceIn(0, 100)) / 100).dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(OA.Sky))
                            }
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(WatchInfo.name ?: "Pixel Watch", color = OA.Sub, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(if (WatchInfo.pct >= 0) "${WatchInfo.pct}" else "–", color = OA.Ink, fontSize = 46.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp, lineHeight = 46.sp)
                            if (WatchInfo.pct >= 0) Text("%", color = OA.Ink, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Text(
                            if (WatchInfo.name != null) (if (WatchInfo.charging) "verbunden · lädt" else "verbunden") else "nicht verbunden",
                            color = if (WatchInfo.name != null) OA.Ok else OA.Sub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            APill("Suchen", true) {
                                scope.launch { toast = if (sendToWatch(ctx, "/orbit/find_watch")) "Uhr vibriert" else "Uhr nicht erreichbar" }
                            }
                            APill("Kamera", false) { ctx.startActivity(Intent(ctx, CameraActivity::class.java).putExtra("local", true)) }
                        }
                    }
                }
            }

            // Schalter
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val m = Modifier.weight(1f)
                AToggle("Licht", Icons.Filled.FlashlightOn, st.torch, Color(0xFFFFD24A), m) { act(if (st.torch) "torch:off" else "torch:on") }
                AToggle(
                    when (st.ringer) { "silent" -> "Lautlos"; "vibrate" -> "Vibration"; else -> "Laut" },
                    when (st.ringer) { "silent" -> Icons.Filled.NotificationsOff; "vibrate" -> Icons.Filled.Vibration; else -> Icons.Filled.NotificationsActive },
                    st.ringer != "normal", Color.White, m,
                ) { act("ringer:" + when (st.ringer) { "normal" -> "vibrate"; "vibrate" -> "silent"; else -> "normal" }) }
                AToggle("Ruhe", Icons.Filled.DoNotDisturbOn, st.dnd, OA.Sky, m) { act(if (st.dnd) "dnd:off" else "dnd:on") }
                AToggle("Schule", Icons.Filled.School, st.school, OA.Sky, m) { act(if (st.school) "school:off" else "school:on") }
            }

            // Galaxy und Kamera
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ACard(Modifier.weight(1f).height(176.dp), radius = 30.dp, color = OA.Sky) {
                    Column(Modifier.padding(18.dp).fillMaxWidth().height(140.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text("Galaxy", color = OA.SkyInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Column {
                            Text("${st.bat}", color = OA.SkyInk, fontSize = 72.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-4).sp, lineHeight = 68.sp)
                            Text(if (st.chg) "Prozent · lädt" else "Prozent", color = OA.SkyInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                ACard(Modifier.weight(1f).height(176.dp), radius = 30.dp, color = OA.Ink, onClick = {
                    ctx.startActivity(Intent(ctx, CameraActivity::class.java).putExtra("local", true))
                }) {
                    Box(Modifier.padding(18.dp).fillMaxWidth().height(140.dp)) {
                        Text("Fernauslöser", color = Color(0xFFA9A9A9), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Box(Modifier.align(Alignment.Center).size(70.dp, 54.dp).border(2.dp, Color(0xFF3A3A3A), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(18.dp).border(2.dp, Color(0xFFFFD24A), CircleShape))
                        }
                        Text("Kamera", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart))
                    }
                }
            }

            // Stundenplan
            val ln = lessonNow()
            ARow(
                Icons.Filled.CalendarMonth,
                ln?.first ?: "Stundenplan",
                ln?.second ?: if (Untis.configured(ctx)) "Kein Unterricht mehr" else "WebUntis einrichten",
                onClick = { sheet = "untis" },
            ) {
                if (ln != null) Text(ln.third, color = OA.SkyText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            // Schulmodus
            ARow(Icons.Filled.School, "Schulmodus", if (st.school) "An · nichts klingelt" else schoolLine(ctx), onClick = { sheet = "school" }) {
                OSwitch(st.school) { act(if (it) "school:on" else "school:off") }
            }

            // Musik
            ARow(Icons.Filled.MusicNote, if (st.music) "Musik läuft" else "Musik", "Lautstärke ${st.vol}/${st.volMax}") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ARound(Icons.Filled.SkipPrevious, "Zurück") { act("media:prev") }
                    ARound(if (st.music) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Start oder Pause", dark = true) { act("media:toggle") }
                    ARound(Icons.Filled.SkipNext, "Weiter") { act("media:next") }
                }
            }

            // PC
            ARow(Icons.Filled.Computer, "PC", PcLink.status, onClick = { sheet = "pc" }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = OA.Ink)
            }

            // Verlauf
            ARow(Icons.Filled.History, "Verlauf", Feed.items.firstOrNull()?.drop(7) ?: "Noch nichts passiert", onClick = { sheet = "feed" }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = OA.Ink)
            }

            Text("Orbit " + Updater.ownName(ctx), color = Color(0xFF9A9A9A), fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
        }

        AnimatedVisibility(toast.isNotEmpty(), Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(20.dp), enter = fadeIn(), exit = fadeOut()) {
            Text(
                toast, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(OA.Ink).padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }

    if (sheet != null) {
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF0C0C0C),
            contentColor = Color.White,
        ) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (sheet) {
                    "school" -> SchoolSheet(st) { act(it) }
                    "setup" -> SetupSheet(st)
                    "pc" -> PcSheet()
                    "untis" -> UntisSheet()
                    "feed" -> {
                        SheetTitle("Verlauf")
                        if (Feed.items.isEmpty()) Sub("Noch nichts passiert")
                        Feed.items.forEach { FeedLine(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedLine(line: String) {
    Row {
        Text(line.take(5), color = Color(0xFF4A4A4A), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        Spacer(Modifier.width(10.dp))
        Text(line.drop(7), color = Color(0xFFD6D0E6), fontSize = 13.sp)
    }
}

@Composable
private fun SheetTitle(t: String) {
    Text(t, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
}

private fun schoolLine(ctx: Context): String {
    if (!School.isAuto(ctx)) return "Nur von Hand · Zeiten antippen"
    val n = SchoolPlan.nextChange(ctx) ?: return "Automatisch · keine Zeiten eingetragen"
    val day = if (n.first.toLocalDate() == LocalDateTime.now().toLocalDate()) "heute" else DAYS[n.first.dayOfWeek.value - 1]
    return (if (n.second) "Startet $day um " else "Endet $day um ") + n.first.format(DateTimeFormatter.ofPattern("HH:mm"))
}

/* ---------------- Blatt: Schulmodus ---------------- */

@Composable
private fun SchoolSheet(st: PState, act: (String) -> Unit) {
    val ctx = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    var auto by remember { mutableStateOf(School.isAuto(ctx)) }
    SheetTitle("Schulmodus")
    Sub("Während der Modus läuft: Nicht stören auf „Keine Unterbrechungen“, Klingelton aus, Musik pausiert, Handy finden bleibt stumm. Wecker sind in dieser Zeit ebenfalls stumm. Danach kommen die vorherigen Einstellungen zurück.")
    if (!st.dndAccess) Text("Ohne Zugriff auf „Nicht stören“ kann Orbit nur auf Vibration stellen. Unter Einrichtung erlauben.", color = Gold, fontSize = 13.sp)
    SheetRow("Jetzt an", "Gilt sofort") { OSwitch(st.school) { act(if (it) "school:on" else "school:off") } }
    SheetRow("Automatisch nach Zeiten", "Startet ${School.LEAD_MIN} Minuten vor Beginn") {
        OSwitch(auto) {
            auto = it
            School.setAuto(ctx, it)
            ver++
        }
    }
    Text("ZEITEN", color = Dim, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    for (d in 1..7) {
        val seen = ver
        val w = School.window(ctx, d)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF141414)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(DAYS[d - 1], color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (w != null) {
                TimeChip(w.first) { School.setWindow(ctx, d, it, w.second); ver++ }
                Text(" – ", color = Dim)
                TimeChip(w.second) { School.setWindow(ctx, d, w.first, it); ver++ }
                Spacer(Modifier.width(8.dp))
            }
            OSwitch(w != null) { on ->
                School.setWindow(ctx, d, if (on) 8 * 60 else null, if (on) 13 * 60 else null)
                ver++
            }
        }
    }
    Sub("Neue Tage starten mit 08:00 – 13:00. Uhrzeit antippen zum Ändern.")
}

@Composable
private fun TimeChip(min: Int, onPick: (Int) -> Unit) {
    val ctx = LocalContext.current
    Text(
        hm(min), color = Lav, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x22FF5A1F)).clickable {
            TimePickerDialog(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert, { _, h, m -> onPick(h * 60 + m) }, min / 60, min % 60, true).show()
        }.padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun SheetRow(title: String, sub: String, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF141414)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Sub(sub)
        }
        trailing()
    }
}

/* ---------------- Blatt: Einrichtung ---------------- */

class SetupItem(val title: String, val why: String, val ok: Boolean, val action: () -> Unit)

private fun setupItems(ctx: Context, st: PState, askNotif: () -> Unit = {}, askCam: () -> Unit = {}): List<SetupItem> {
    val pkg = Uri.parse("package:" + ctx.packageName)
    fun open(i: Intent) = runCatching { ctx.startActivity(i) }
    val list = mutableListOf(
        SetupItem(
            "Benachrichtigungen", "Für Handy finden, Schulmodus und den Kamera-Hinweis.",
            Build.VERSION.SDK_INT < 33 || granted(ctx, Manifest.permission.POST_NOTIFICATIONS), askNotif,
        ),
        SetupItem("Kamera", "Für den Fernauslöser der Uhr.", granted(ctx, Manifest.permission.CAMERA), askCam),
        SetupItem("Zugriff auf „Nicht stören“", "Für Schulmodus, Lautlos und Nicht stören von der Uhr.", st.dndAccess) {
            open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        },
        SetupItem(
            "Bedienungshilfe „Orbit: Tipps von der Uhr“",
            "Damit Tipps auf dem gespiegelten Bildschirm am Handy ankommen. Bedienungshilfen → Installierte Apps. Ist der Schalter gesperrt: App-Info → ⋮ → „Eingeschränkte Einstellungen zulassen“.",
            OrbitAccess.enabled(ctx),
        ) { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        SetupItem(
            "Updates installieren",
            "Damit Orbit sich und die Uhr-App selbst aktualisiert: „Unbekannte Apps installieren“ für Orbit erlauben.",
            Updater.canInstall(ctx),
        ) { open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkg)) },
        SetupItem("Über anderen Apps einblenden", "Damit die Uhr Kamera und Bildschirm starten kann, auch wenn Orbit geschlossen ist.", st.popup) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg))
        },
        SetupItem(
            "Akku nicht einschränken", "Empfohlen auf Samsung, damit der Schulmodus pünktlich startet.",
            ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true,
        ) { open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
    )
    if (Build.VERSION.SDK_INT >= 31 && ctx.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == false) {
        list += SetupItem("Wecker und Erinnerungen", "Für den genauen Start des Schulmodus.", false) {
            open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
        }
    }
    return list
}

@Composable
private fun SetupSheet(st: PState) {
    val ctx = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    val notifL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ver++ }
    val camL = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ver++ }
    val seen = ver
    SheetTitle("Einrichtung")
    Sub("Einmal erlauben, dann funktioniert alles von der Uhr aus.")
    setupItems(ctx, st, { notifL.launch(Manifest.permission.POST_NOTIFICATIONS) }, { camL.launch(Manifest.permission.CAMERA) }).forEach { it2 ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF141414))
                .then(if (!it2.ok) Modifier.clickable { it2.action() } else Modifier)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(it2.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Sub(it2.why)
            }
            Spacer(Modifier.width(10.dp))
            if (it2.ok) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Erteilt", tint = Mint, modifier = Modifier.size(24.dp))
            } else {
                Text(
                    "Erlauben", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Lav).padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

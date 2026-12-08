package app.orbit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhonelinkRing
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Eintrag mit Schalter rechts. */
@Composable
fun ToggleChip(name: String, sub: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (on) OC.Pill else OC.Bubble)
            .clickable(onClick = onClick).padding(horizontal = 7.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(if (on) OC.Lav else OC.Track), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = if (on) OC.OnLav else OC.Lav, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(sub, color = OC.Dim, fontSize = 11.sp, maxLines = 1)
        }
        Box(Modifier.padding(end = 6.dp).size(32.dp, 18.dp).clip(RoundedCornerShape(50)).background(if (on) OC.Lav else OC.Track)) {
            Box(
                Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).padding(3.dp).size(12.dp)
                    .clip(CircleShape).background(if (on) OC.OnLav else OC.Dim),
            )
        }
    }
}

@Composable
fun RoundKey(icon: ImageVector, desc: String, big: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(if (big) 48.dp else 40.dp).clip(CircleShape).background(if (big) OC.Lav else OC.Bubble).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = if (big) OC.OnLav else Color.White, modifier = Modifier.size(if (big) 26.dp else 21.dp)) }
}

/** Runder Schalter: an = leuchtende Kugel, aus = Glas. */
@Composable
private fun OrbSwitch(label: String, icon: ImageVector, on: Boolean, pal: OrbPal, onClick: () -> Unit) {
    Box(
        Modifier.size(66.dp).clip(CircleShape)
            .then(if (on) Modifier else Modifier.background(Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color(0x05FFFFFF)))).border(1.dp, Color(0x1AFFFFFF), CircleShape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Canvas(Modifier.fillMaxSize()) { drawOrb(pal, center, size.minDimension / 2f, glow = false) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = if (on) pal.ink else Color.White, modifier = Modifier.size(22.dp))
            Text(label.uppercase(), color = if (on) pal.ink else OC.Dim, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
        }
    }
}

/** Galaxy steuern: fünf Kugel-Schalter, Musikleiste, Krone = Lautstärke, Rand = Handy-Akku. */
@Composable
fun ControlScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) {
            PhoneLink.requestState(ctx)
            delay(3000)
        }
    }
    LaunchedEffect(PhoneLink.toast) {
        if (PhoneLink.toast.isNotEmpty()) {
            delay(4000)
            PhoneLink.toast = ""
        }
    }
    fun c(cmd: String) {
        ctx.buzz(15)
        scope.launch { PhoneLink.cmd(ctx, cmd) }
    }
    val pct = PhoneLink.pct
    OrbitSpace(Modifier.rotary { st -> c(if (st > 0) "media:volup" else "media:voldown") }) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 6.dp.toPx()
            val r = size.minDimension / 2f - sw
            val tl = Offset(center.x - r, center.y - r)
            drawArc(Color(0xFF0F1624), 0f, 360f, false, tl, Size(r * 2, r * 2), style = Stroke(sw))
            if (pct > 0) {
                rotate(-90f) {
                    drawArc(
                        Brush.sweepGradient(listOf(Orb.Blue, Orb.Violet, Orb.Blue), center), 0f, 360f * pct / 100f, false, tl, Size(r * 2, r * 2),
                        style = Stroke(sw, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Text(
            if (pct < 0) "GALAXY" else "GALAXY · $pct %" + if (PhoneLink.charging) " · LÄDT" else "",
            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 22.dp),
        )
        Column(Modifier.align(Alignment.Center).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrbSwitch("Licht", Icons.Filled.FlashlightOn, PhoneLink.torch, Orb.Amber) { c(if (PhoneLink.torch) "torch:off" else "torch:on") }
                OrbSwitch("Ruhe", Icons.Filled.DoNotDisturbOn, PhoneLink.dnd, Orb.Iris) { c(if (PhoneLink.dnd) "dnd:off" else "dnd:on") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrbSwitch(
                    when (PhoneLink.ringer) { "silent" -> "Aus"; "vibrate" -> "Vibr."; else -> "Laut" },
                    when (PhoneLink.ringer) { "silent" -> Icons.Filled.NotificationsOff; "vibrate" -> Icons.Filled.Vibration; else -> Icons.Filled.NotificationsActive },
                    PhoneLink.ringer != "normal", Orb.Pearl,
                ) { c("ringer:" + when (PhoneLink.ringer) { "normal" -> "vibrate"; "vibrate" -> "silent"; else -> "normal" }) }
                OrbSwitch("Schule", Icons.Filled.School, PhoneLink.school, Orb.Sky) { c(if (PhoneLink.school) "school:off" else "school:on") }
                OrbSwitch("Finden", Icons.Filled.PhonelinkRing, PhoneLink.ringing, Orb.Rose) {
                    val start = !PhoneLink.ringing
                    ctx.buzz(20)
                    scope.launch { if (PhoneLink.send(ctx, "/orbit/find_phone", if (start) "start" else "stop")) PhoneLink.ringing = start }
                }
            }
            Row(
                Modifier.width(196.dp).clip(RoundedCornerShape(30.dp))
                    .background(Brush.linearGradient(listOf(Color(0x42FF8FB3), Color(0x38B794FF))))
                    .border(1.dp, Orb.Pink.copy(alpha = 0.4f), RoundedCornerShape(30.dp)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (PhoneLink.music) "Musik läuft" else "Musik", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x2EFFFFFF))) {
                        Box(Modifier.fillMaxWidth(if (PhoneLink.volMax > 0) PhoneLink.vol / PhoneLink.volMax.toFloat() else 0f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Orb.Pink))
                    }
                }
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(0x1AFFFFFF)).clickable { c("media:prev") }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Zurück", tint = Color.White, modifier = Modifier.size(15.dp))
                }
                Box(Modifier.padding(horizontal = 3.dp).size(40.dp).clickable { c("media:toggle") }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) { drawOrb(Orb.Rose, center, size.minDimension / 2f, glow = false) }
                    Icon(if (PhoneLink.music) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "Start oder Pause", tint = Orb.Rose.ink, modifier = Modifier.size(20.dp))
                }
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(0x1AFFFFFF)).clickable { c("media:next") }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Weiter", tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }
        Text(
            when {
                PhoneLink.toast.isNotEmpty() -> PhoneLink.toast
                PhoneLink.status.isNotEmpty() -> "Galaxy nicht erreichbar"
                !PhoneLink.dndAccess -> "Ruhe/Schule: Zugriff am Galaxy erlauben"
                else -> "KRONE = LAUTSTÄRKE"
            },
            color = if (PhoneLink.toast.isNotEmpty() || PhoneLink.status.isNotEmpty()) OC.Warn else OC.Dim,
            fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, textAlign = TextAlign.Center, maxLines = 2,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp, start = 50.dp, end = 50.dp),
        )
    }
}

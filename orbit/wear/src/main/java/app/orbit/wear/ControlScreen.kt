package app.orbit.wear

import androidx.compose.foundation.background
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

/** Galaxy steuern: Licht, Ruhe, Schulmodus, Klingelton, Musik. */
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
    ListScreen("Galaxy") {
        item {
            Text(
                if (pct < 0) "Akku –" else "Akku $pct %" + if (PhoneLink.charging) " · lädt" else "",
                color = if (pct in 0..20) OC.Crit else OC.Dim, fontSize = 12.sp,
            )
        }
        if (PhoneLink.status.isNotEmpty()) {
            item { Text(PhoneLink.status, color = OC.Warn, fontSize = 11.sp, textAlign = TextAlign.Center) }
        }
        if (PhoneLink.toast.isNotEmpty()) {
            item {
                Text(
                    PhoneLink.toast, color = OC.OnLav, fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(OC.Warn).padding(8.dp),
                )
            }
        }
        item {
            ToggleChip("Taschenlampe", if (PhoneLink.torch) "an" else "aus", Icons.Filled.FlashlightOn, PhoneLink.torch) {
                c(if (PhoneLink.torch) "torch:off" else "torch:on")
            }
        }
        item {
            ToggleChip("Nicht stören", if (PhoneLink.dnd) "an" else "aus", Icons.Filled.DoNotDisturbOn, PhoneLink.dnd) {
                c(if (PhoneLink.dnd) "dnd:off" else "dnd:on")
            }
        }
        item {
            ToggleChip("Schulmodus", if (PhoneLink.school) "nichts klingelt" else "aus", Icons.Filled.School, PhoneLink.school) {
                c(if (PhoneLink.school) "school:off" else "school:on")
            }
        }
        item { SectionLabel("Klingelton") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Pill("Laut", PhoneLink.ringer == "normal") { c("ringer:normal") }
                Pill("Vibr.", PhoneLink.ringer == "vibrate") { c("ringer:vibrate") }
                Pill("Aus", PhoneLink.ringer == "silent") { c("ringer:silent") }
            }
        }
        item { SectionLabel("Musik") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundKey(Icons.Filled.SkipPrevious, "Zurück") { c("media:prev") }
                RoundKey(if (PhoneLink.music) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Start oder Pause", big = true) { c("media:toggle") }
                RoundKey(Icons.Filled.SkipNext, "Weiter") { c("media:next") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundKey(Icons.AutoMirrored.Filled.VolumeDown, "Leiser") { c("media:voldown") }
                Text("${PhoneLink.vol}/${PhoneLink.volMax}", color = OC.Dim, fontSize = 12.sp)
                RoundKey(Icons.AutoMirrored.Filled.VolumeUp, "Lauter") { c("media:volup") }
            }
        }
        if (!PhoneLink.dndAccess) {
            item {
                Text(
                    "Für Lautlos, Nicht stören und Schulmodus: auf dem Galaxy in Orbit unter Einrichtung den Zugriff erlauben.",
                    color = OC.Dim, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

package app.orbit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Startseite im Stil des Pixel-Zifferblatts: Datum in der Blase, Uhrzeit in der Pille,
 * rechts drei Bogen-Anzeigen. Krone drehen oder Funkeln antippen öffnet alle Apps.
 */
@Composable
fun Home(open: (String) -> Unit) {
    val ctx = LocalContext.current
    val now = rememberNow()
    var left by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { PhoneLink.requestBattery(ctx) }
    val toApps = { if (!left) { left = true; open("apps") } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).rotary { toApps() }) {
        val w = maxWidth
        val h = maxHeight
        fun Modifier.at(cx: Float, cy: Float, s: Dp) = this.offset(x = w * cx - s / 2, y = h * cy - s / 2).size(s)

        val today = LocalDate.now()
        val month = today.format(DateTimeFormatter.ofPattern("MMM", Locale.GERMAN)).uppercase().removeSuffix(".")
        val bubble = w * 0.21f

        // Datum
        Box(Modifier.at(0.31f, 0.26f, bubble).clip(CircleShape).background(OC.Bubble), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(month, color = OC.Lav, fontSize = (w.value * 0.062f).sp, fontWeight = FontWeight.ExtraBold)
                Text("${today.dayOfMonth}.", color = OC.Lav, fontSize = (w.value * 0.05f).sp, fontWeight = FontWeight.Bold)
            }
        }

        // Uhrzeit in der Pille
        Box(
            Modifier
                .offset(x = w * 0.05f, y = h * 0.5f - w * 0.1f)
                .size(w * 0.56f, w * 0.2f)
                .clip(RoundedCornerShape(50))
                .background(OC.Pill)
                .clickable { toApps() },
            contentAlignment = Alignment.Center,
        ) {
            Text(now.format(HHMM), color = OC.Lav, fontSize = (w.value * 0.14f).sp, fontWeight = FontWeight.ExtraBold)
        }

        // Funkeln: alle Apps
        Box(Modifier.at(0.31f, 0.74f, bubble).clip(CircleShape).background(OC.Bubble).clickable { toApps() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = "Alle Apps", tint = OC.Lav, modifier = Modifier.size(w * 0.09f))
        }

        // Anzeigen rechts
        val small = w * 0.27f
        val big = w * 0.33f
        ArcGauge(
            Modifier.at(0.63f, 0.24f, small),
            progress = Data.water / Data.waterGoal.toFloat(),
            value = "${Data.water}/${Data.waterGoal}",
            icon = Icons.Filled.WaterDrop,
            valueSize = (small.value * 0.2f).sp,
            onClick = { open("water") },
        )
        val pct = PhoneLink.pct
        ArcGauge(
            Modifier.at(0.77f, 0.5f, big),
            progress = if (pct < 0) 0f else pct / 100f,
            value = if (pct < 0) "–" else "$pct",
            icon = if (PhoneLink.charging) Icons.Filled.BatteryChargingFull else Icons.Filled.PhoneAndroid,
            valueSize = (big.value * 0.27f).sp,
            stroke = w * 0.035f,
            color = if (pct in 0..20) OC.Crit else OC.Lav,
            onClick = { open("battery") },
        )
        ArcGauge(
            Modifier.at(0.63f, 0.76f, small),
            progress = Data.focusDone / 4f,
            value = "${Data.focusDone}",
            icon = Icons.Filled.SelfImprovement,
            valueSize = (small.value * 0.26f).sp,
            onClick = { open("focus") },
        )
    }
}

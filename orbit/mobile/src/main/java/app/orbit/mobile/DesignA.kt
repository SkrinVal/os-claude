package app.orbit.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Entwurf A „Klar“: warmes Hellgrau, Weiß, Schwarz, Hellblau. */
object OA {
    val Ground = Color(0xFFEEEDE8)
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF121212)
    val Sub = Color(0xFF6B6B6B)
    val Sky = Color(0xFF6CB8FF)
    val SkyInk = Color(0xFF0B1B33)
    val SkyText = Color(0xFF1C6FC2)
    val Ok = Color(0xFF2E7D32)
    val Chip = Color(0xFFEEEDE8)
}

@Composable
fun ACard(modifier: Modifier = Modifier, radius: Dp = 26.dp, color: Color = OA.Card, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(radius)).background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

/** Schalter-Kachel: aktiv schwarz, sonst weiß. */
@Composable
fun AToggle(label: String, icon: ImageVector, on: Boolean, iconOn: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(84.dp).clip(RoundedCornerShape(24.dp)).background(if (on) OA.Ink else OA.Card)
            .clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, contentDescription = null, tint = if (on) iconOn else OA.Ink, modifier = Modifier.size(22.dp))
        Text(label, color = if (on) Color.White else OA.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Zeile mit Symbol-Feld links, Text, rechts etwas. */
@Composable
fun ARow(icon: ImageVector, kicker: String, title: String, onClick: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(OA.Card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(OA.Chip), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = OA.Ink, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(kicker, color = OA.Sub, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, color = OA.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
fun APill(label: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
            .then(if (filled) Modifier.background(OA.Ink) else Modifier.border(1.5.dp, OA.Ink, RoundedCornerShape(18.dp)))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (filled) Color.White else OA.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun ARound(icon: ImageVector, desc: String, dark: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (dark) OA.Ink else OA.Chip).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = if (dark) Color.White else OA.Ink, modifier = Modifier.size(19.dp)) }
}

/** Aktuelle oder nächste Stunde aus dem WebUntis-Plan: (Überschrift, Fach, rechts). */
fun lessonNow(): Triple<String, String, String>? {
    val pl = Untis.plan ?: return null
    return runCatching {
        val days = JSONObject(pl).getJSONArray("days")
        val today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        for (i in 0 until days.length()) {
            val d = days.getJSONObject(i)
            if (d.getInt("d") < today) continue
            val ls = d.getJSONArray("l")
            for (k in 0 until ls.length()) {
                val l = ls.getJSONObject(k)
                if (l.getString("st") == "entfall") continue
                val s = l.getInt("s") / 100 * 60 + l.getInt("s") % 100
                val e = l.getInt("e") / 100 * 60 + l.getInt("e") % 100
                val su = l.optString("sl").ifEmpty { l.getString("su") }
                val room = l.optString("ro")
                val name = if (room.isNotEmpty()) "$su · $room" else su
                val n = l.optString("n")
                if (d.getInt("d") == today && now in s until e) {
                    return@runCatching Triple("Jetzt" + if (n.isNotEmpty()) " · $n. Stunde" else "", name, "noch ${e - now} min")
                }
                if (d.getInt("d") > today || s >= now) {
                    val day = if (d.getInt("d") == today) "Heute" else LocalDate.parse(d.getInt("d").toString(), DateTimeFormatter.BASIC_ISO_DATE)
                        .format(DateTimeFormatter.ofPattern("EEEE", java.util.Locale.GERMAN))
                    return@runCatching Triple("Als Nächstes · $day", name, "%02d:%02d".format(s / 60, s % 60))
                }
            }
        }
        null
    }.getOrNull()
}

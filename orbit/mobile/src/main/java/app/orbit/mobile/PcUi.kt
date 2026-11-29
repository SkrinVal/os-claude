package app.orbit.mobile

import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val PcBlue = Color(0xFF6CB8FF)

@Composable
private fun PcBtn(label: String, modifier: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(14.dp))
            .background(if (strong) PcBlue else Color(0xFF181818)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (strong) Color(0xFF000000) else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun PcSheet() {
    val ctx = LocalContext.current
    PcLink.load(ctx)
    var host by remember { mutableStateOf(PcLink.host) }
    var code by remember { mutableStateOf(PcLink.code) }
    var info by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val found = remember { mutableStateListOf<Pair<String, String>>() }
    var text by remember { mutableStateOf("") }
    var confirmOff by remember { mutableStateOf(false) }

    Text("PC", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Text(
        "Auf dem PC läuft das Programm „Orbit PC“. Es zeigt Kopplungscode und IP-Adresse. Handy und PC im selben WLAN.",
        color = Color(0xFF8A8A8A), fontSize = 12.sp,
    )
    Text(PcLink.status, color = if (PcLink.connected) Color(0xFF6BE3A0) else Color(0xFFFFD98A), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PcBtn(if (searching) "Suche …" else "PC suchen", Modifier.weight(1f)) {
            searching = true
            found.clear()
            PcLink.discover { list ->
                found.addAll(list)
                searching = false
                info = if (list.isEmpty()) "Kein PC gefunden. Läuft Orbit PC? Firewall erlaubt?" else ""
            }
        }
    }
    found.forEach { (ip, name) ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF141414)).clickable { host = ip; PcLink.name = name }
                .padding(12.dp),
        ) { Text("$name · $ip", color = Color.White, fontSize = 14.sp) }
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PcBlue, unfocusedBorderColor = Color(0xFF2C2C2C), focusedTextColor = Color.White, unfocusedTextColor = Color.White)
    OutlinedTextField(host, { host = it }, label = { Text("IP-Adresse") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(
        code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("Kopplungscode") }, singleLine = true, colors = fieldColors,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
    )
    PcBtn("Verbinden", Modifier.fillMaxWidth(), strong = true) {
        PcLink.save(ctx, host, code)
        PcLink.send("PING") { ok, msg -> info = if (ok) "Verbunden: " + msg.removePrefix("PONG ") else msg }
    }
    if (info.isNotEmpty()) Text(info, color = Color(0xFF8A8A8A), fontSize = 12.sp)

    Text("TOUCHPAD", color = Color(0xFF8A8A8A), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    Touchpad()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PcBtn("Links", Modifier.weight(1f)) { PcLink.send("CLICK left") }
        PcBtn("Rechts", Modifier.weight(1f)) { PcLink.send("CLICK right") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PcBtn("Folie zurück", Modifier.weight(1f)) { PcLink.send("KEY left") }
        PcBtn("Folie vor", Modifier.weight(1f)) { PcLink.send("KEY right") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PcBtn("Leiser", Modifier.weight(1f)) { PcLink.send("KEY voldown") }
        PcBtn("Start/Pause", Modifier.weight(1f)) { PcLink.send("KEY playpause") }
        PcBtn("Lauter", Modifier.weight(1f)) { PcLink.send("KEY volup") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(text, { text = it }, label = { Text("Text tippen") }, singleLine = true, colors = fieldColors, modifier = Modifier.weight(1f))
        PcBtn("Senden", Modifier.padding(top = 8.dp)) {
            if (text.isNotEmpty()) {
                PcLink.send("TEXT " + Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP))
                text = ""
            }
        }
    }
    PcBtn("Einfügen und Enter", Modifier.fillMaxWidth(), strong = true) {
        if (text.isNotEmpty()) {
            PcLink.send("TEXT " + Base64.encodeToString(text.toByteArray(), Base64.NO_WRAP))
            PcLink.send("KEY enter")
            text = ""
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PcBtn("Enter", Modifier.weight(1f)) { PcLink.send("KEY enter") }
        PcBtn("Löschen", Modifier.weight(1f)) { PcLink.send("KEY backspace") }
        PcBtn("Alt+Tab", Modifier.weight(1f)) { PcLink.send("KEY alt+tab") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PcBtn("Sperren", Modifier.weight(1f)) { PcLink.send("LOCK") }
        PcBtn(if (confirmOff) "Wirklich aus?" else "Ausschalten", Modifier.weight(1f), strong = confirmOff) {
            if (confirmOff) {
                PcLink.send("SHUTDOWN") { ok, _ -> info = if (ok) "PC fährt in 30 Sekunden herunter" else PcLink.status }
                confirmOff = false
            } else {
                confirmOff = true
            }
        }
        PcBtn("Abbrechen", Modifier.weight(1f)) {
            confirmOff = false
            PcLink.send("CANCEL")
        }
    }
}

@Composable
private fun Touchpad() {
    var accX by remember { mutableFloatStateOf(0f) }
    var accY by remember { mutableFloatStateOf(0f) }
    var last by remember { mutableStateOf(0L) }
    Box(
        Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF0C0C0C))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(22.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { PcLink.send("CLICK left") },
                    onDoubleTap = { PcLink.send("CLICK double") },
                    onLongPress = { PcLink.send("CLICK right") },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures { ch, d ->
                    ch.consume()
                    // Schnelle Bewegungen weiter, langsame genau.
                    val speed = kotlin.math.sqrt(d.x * d.x + d.y * d.y)
                    val f = 1.1f + (speed / 18f).coerceAtMost(2.2f)
                    accX += d.x * f
                    accY += d.y * f
                    val now = System.currentTimeMillis()
                    if (now - last >= 16 && (kotlin.math.abs(accX) >= 1 || kotlin.math.abs(accY) >= 1)) {
                        PcLink.send("MOVE ${accX.toInt()} ${accY.toInt()}")
                        accX -= accX.toInt()
                        accY -= accY.toInt()
                        last = now
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Wischen bewegt die Maus", color = Color(0xFF4A4A4A), fontSize = 12.sp)
            Text("Tippen = Klick · Halten = Rechtsklick", color = Color(0xFF4A4A4A), fontSize = 11.sp)
        }
    }
}

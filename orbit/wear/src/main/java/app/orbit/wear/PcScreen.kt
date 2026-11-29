package app.orbit.wear

import android.app.RemoteInput
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Undo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/** Stand der PC-Verbindung, wie das Handy ihn meldet. */
object PcW {
    var ok by mutableStateOf(false)
    var status by mutableStateOf("")
    var msg by mutableStateOf("")

    fun onState(s: String) {
        val p = s.split(";", limit = 3)
        ok = p.getOrNull(0) == "1"
        status = p.getOrNull(1) ?: ""
        msg = p.getOrNull(2) ?: ""
    }
}

/** Gemeinsamer Puffer für Mausbewegung, wird alle 30 ms gesendet. */
private object PadAcc {
    var x = 0f
    var y = 0f
}

/** Touchpad: Wischen = Maus, Tippen = Klick, doppelt = Doppelklick, halten = Rechtsklick, Krone = Scrollen. */
@Composable
fun PcScreen(open: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun cmd(c: String) = scope.launch { PhoneLink.send(ctx, "/orbit/pc", c) }
    LaunchedEffect(Unit) {
        PcW.status = ""
        cmd("PING")
        while (true) {
            delay(30)
            val dx = PadAcc.x.toInt()
            val dy = PadAcc.y.toInt()
            if (dx != 0 || dy != 0) {
                PadAcc.x -= dx
                PadAcc.y -= dy
                PhoneLink.send(ctx, "/orbit/pc", "MOVE $dx $dy")
            }
        }
    }
    KeepScreenOn()
    Box(Modifier.fillMaxSize().background(Color.Black).rotary { s -> cmd("SCROLL ${-s}") }) {
        Box(
            Modifier.fillMaxSize().padding(start = 30.dp, end = 14.dp, top = 40.dp, bottom = 54.dp)
                .clip(RoundedCornerShape(50)).background(OC.Bubble)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { cmd("CLICK left"); ctx.buzz(10) },
                        onDoubleTap = { cmd("CLICK double") },
                        onLongPress = { cmd("CLICK right"); ctx.buzz(30) },
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures { ch, d ->
                        ch.consume()
                        val speed = sqrt(d.x * d.x + d.y * d.y)
                        val f = 2.2f + (speed / 10f).coerceAtMost(4f)
                        PadAcc.x += d.x * f
                        PadAcc.y += d.y * f
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Touchpad", color = OC.Dim, fontSize = 12.sp)
                Text("Krone scrollt", color = OC.Track, fontSize = 10.sp)
            }
        }
        Text(
            when {
                PhoneLink.status.isNotEmpty() -> "Galaxy nicht erreichbar"
                PcW.status.isEmpty() -> "Verbinde …"
                else -> PcW.status
            },
            color = if (PcW.ok) OC.Ok else OC.Warn, fontSize = 11.sp, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 22.dp, start = 30.dp, end = 30.dp),
        )
        EdgeBtn("Mehr", { open("pcmore") }, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun PcMoreScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var withEnter by remember { mutableStateOf(false) }
    fun cmd(c: String) {
        ctx.buzz(15)
        scope.launch { PhoneLink.send(ctx, "/orbit/pc", c) }
    }
    val kb = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence("t")?.toString()
        if (!t.isNullOrEmpty()) {
            cmd("TEXT " + Base64.encodeToString(t.toByteArray(), Base64.NO_WRAP))
            if (withEnter) cmd("KEY enter")
        }
    }
    ListScreen("PC") {
        if (PcW.status.isNotEmpty()) item { Text(PcW.status, color = if (PcW.ok) OC.Ok else OC.Warn, fontSize = 11.sp) }
        item {
            AppChip("Sagen und senden", "Text einfügen, dann Enter", Icons.Filled.KeyboardReturn) {
                withEnter = true
                val i = RemoteInputIntentHelper.createActionRemoteInputIntent()
                RemoteInputIntentHelper.putRemoteInputsExtra(i, listOf(RemoteInput.Builder("t").setLabel("Nachricht an den PC").build()))
                runCatching { kb.launch(i) }
            }
        }
        item {
            AppChip("Tastatur", "Text auf dem PC tippen", Icons.Filled.Keyboard) {
                withEnter = false
                val i = RemoteInputIntentHelper.createActionRemoteInputIntent()
                RemoteInputIntentHelper.putRemoteInputsExtra(i, listOf(RemoteInput.Builder("t").setLabel("Text für den PC").build()))
                runCatching { kb.launch(i) }
            }
        }
        item { AppChip("Folie vor", "Pfeil rechts", Icons.AutoMirrored.Filled.KeyboardArrowRight) { cmd("KEY right") } }
        item { AppChip("Folie zurück", "Pfeil links", Icons.AutoMirrored.Filled.KeyboardArrowLeft) { cmd("KEY left") } }
        item { AppChip("Enter", "", Icons.Filled.KeyboardReturn) { cmd("KEY enter") } }
        item { AppChip("Löschen", "Rücktaste", Icons.Filled.Undo) { cmd("KEY backspace") } }
        item { AppChip("Fenster wechseln", "Alt + Tab", Icons.Filled.SwapHoriz) { cmd("KEY alt+tab") } }
        item { AppChip("Start / Pause", "Medien", Icons.Filled.PlayArrow) { cmd("KEY playpause") } }
        item { AppChip("Lauter", "", Icons.AutoMirrored.Filled.VolumeUp) { cmd("KEY volup") } }
        item { AppChip("Leiser", "", Icons.AutoMirrored.Filled.VolumeDown) { cmd("KEY voldown") } }
        item { AppChip("Sperren", "Windows sperren", Icons.Filled.Lock) { cmd("LOCK") } }
        item {
            AppChip(if (confirm) "Wirklich ausschalten?" else "Ausschalten", if (confirm) "Nochmal tippen: in 30 s aus" else "mit Rückfrage", Icons.Filled.PowerSettingsNew) {
                if (confirm) {
                    cmd("SHUTDOWN")
                    confirm = false
                } else {
                    confirm = true
                }
            }
        }
        item { AppChip("Ausschalten abbrechen", "", Icons.Filled.PowerSettingsNew) { cmd("CANCEL") } }
    }
}


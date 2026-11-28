package app.orbit.wear

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.roundToInt

object MirrorLink {
    var frame by mutableStateOf<ImageBitmap?>(null)
    var info by mutableStateOf("")
    var noAccess by mutableStateOf(false)

    fun onInfo(s: String) {
        when (s) {
            "noaccess", "noaccess-warn" -> noAccess = true
            "ready" -> info = "ready"
            else -> info = s
        }
    }
}

@Composable
private fun NavKey(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Color(0xCC1C1A24)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(15.dp)) }
}

/**
 * Handy-Bildschirm auf der Uhr: Bild in voller Breite, Krone scrollt hoch und runter.
 * Tippen = Tipp am Handy, Wischen = Wischer am Handy, halten = langes Drücken.
 */
@Composable
fun MirrorScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var scrollY by remember { mutableFloatStateOf(0f) }
    fun cmd(c: String) = scope.launch { PhoneLink.send(ctx, "/orbit/mirror/cmd", c) }

    DisposableEffect(Unit) {
        val mc = Wearable.getMessageClient(ctx)
        val dec = Executors.newSingleThreadExecutor()
        val main = Handler(Looper.getMainLooper())
        val l = MessageClient.OnMessageReceivedListener { ev ->
            if (ev.path == "/mirror/frame") {
                val b = ev.data
                dec.execute { BitmapFactory.decodeByteArray(b, 0, b.size)?.let { bm -> val img = bm.asImageBitmap(); main.post { MirrorLink.frame = img } } }
            }
        }
        mc.addListener(l)
        MirrorLink.frame = null
        MirrorLink.info = ""
        MirrorLink.noAccess = false
        val app = ctx.applicationContext
        onDispose {
            mc.removeListener(l)
            dec.shutdown()
            CoroutineScope(Dispatchers.IO).launch { PhoneLink.send(app, "/orbit/mirror/cmd", "stop") }
        }
    }
    LaunchedEffect(Unit) {
        if (!PhoneLink.send(ctx, "/orbit/mirror/open")) MirrorLink.info = "offline"
        while (true) {
            delay(5000)
            PhoneLink.send(ctx, "/orbit/mirror/cmd", "ping")
        }
    }
    KeepScreenOn()

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val f = MirrorLink.frame
        if (f == null) {
            Text(
                when (MirrorLink.info) {
                    "offline" -> PhoneLink.OFFLINE
                    "needtap" -> "Auf dem Galaxy die Mitteilung antippen und „Starten“ wählen. Ohne Antippen: in Orbit „Über anderen Apps einblenden“ erlauben."
                    "denied" -> "Aufnahme auf dem Galaxy abgelehnt."
                    "closed" -> "Übertragung beendet."
                    else -> "Auf dem Galaxy „Starten“ tippen und „Gesamter Bildschirm“ wählen."
                },
                color = OC.Dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 28.dp),
            )
        } else {
            val imgH = wPx * f.height / f.width.toFloat()
            val maxScroll = (imgH - hPx).coerceAtLeast(0f)
            val density = LocalDensity.current
            Box(
                Modifier.fillMaxSize()
                    .rotary { s -> scrollY = (scrollY + s * hPx * 0.18f).coerceIn(0f, maxScroll) }
                    .padding(start = 22.dp)
                    .pointerInput(f.width, f.height) {
                        detectTapGestures(
                            onTap = { p -> cmd("tap:${((p.x + 22.dp.toPx()) / wPx)},${((p.y + scrollY) / imgH)}"); ctx.buzz(8) },
                            onLongPress = { p -> cmd("long:${((p.x + 22.dp.toPx()) / wPx)},${((p.y + scrollY) / imgH)}"); ctx.buzz(30) },
                        )
                    }
                    .pointerInput(f.width, f.height) {
                        var start = Offset.Zero
                        var end = Offset.Zero
                        detectDragGestures(
                            onDragStart = { p -> start = p; end = p },
                            onDrag = { ch, d -> ch.consume(); end += d },
                            onDragEnd = {
                                val off = 22.dp.toPx()
                                cmd("swipe:${(start.x + off) / wPx},${(start.y + scrollY) / imgH},${(end.x + off) / wPx},${(end.y + scrollY) / imgH}")
                            },
                        )
                    },
            ) {
                Image(
                    f, contentDescription = "Handy-Bildschirm", contentScale = ContentScale.FillWidth,
                    modifier = Modifier.offset { IntOffset(with(density) { -22.dp.roundToPx() }, -scrollY.roundToInt()) }
                        .size(with(density) { wPx.toDp() }, with(density) { imgH.toDp() }),
                )
            }
        }
        if (MirrorLink.noAccess) {
            Text(
                "Tipps kommen nicht an: auf dem Galaxy in Orbit → Einrichtung die Bedienungshilfe einschalten.",
                color = OC.OnLav, fontSize = 10.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp, start = 30.dp, end = 30.dp)
                    .clip(CircleShape).background(OC.Warn).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            NavKey(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") { cmd("back") }
            Box(Modifier.size(6.dp))
            NavKey(Icons.Filled.Circle, "Startbildschirm") { cmd("home") }
            Box(Modifier.size(6.dp))
            NavKey(Icons.Filled.CropSquare, "Letzte Apps") { cmd("recents") }
        }
    }
}

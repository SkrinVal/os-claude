package app.orbit.wear

import android.graphics.BitmapFactory
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Timer10
import androidx.compose.material.icons.filled.Timer3
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Locale

/** Zustand der Galaxy-Kamera, wie ihn das Handy meldet. */
object CamLink {
    var frame by mutableStateOf<ImageBitmap?>(null)
    var info by mutableStateOf("")
    var shots by mutableIntStateOf(0)
    var flash by mutableStateOf(false)
    var front by mutableStateOf(false)
    var host by mutableStateOf<String?>(null)
    var port by mutableIntStateOf(0)
    var token = ""
    var wifi by mutableStateOf(false)

    fun onInfo(s: String) {
        val p = s.split(';')
        info = p[0]
        if (p.size >= 3) {
            front = p[1] == "1"
            flash = p[2] == "1"
        }
        if (p.size >= 6 && p[3].isNotEmpty() && (p[4].toIntOrNull() ?: 0) > 0) {
            token = p[5]
            port = p[4].toInt()
            host = p[3]
        }
    }
}

@Composable
private fun CamBtn(icon: ImageVector, desc: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(38.dp).clip(CircleShape).background(Color(0x73000000)).border(1.dp, Color(0x40FFFFFF), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

/**
 * Fernauslöser: Live-Bild vom Galaxy. Krone = Zoom, gezoomt mit dem Finger verschieben,
 * doppelt tippen = 2,5-fach oder zurück. Unten auslösen.
 */
@Composable
fun CameraScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoom by remember { mutableFloatStateOf(1f) }
    var cx by remember { mutableFloatStateOf(0.5f) }
    var cy by remember { mutableFloatStateOf(0.5f) }
    var timer by remember { mutableIntStateOf(0) }
    var count by remember { mutableIntStateOf(0) }
    var flashFx by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val window = ctx.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val mc = Wearable.getMessageClient(ctx)
        val decoder = java.util.concurrent.Executors.newSingleThreadExecutor()
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val l = MessageClient.OnMessageReceivedListener { ev ->
            if (ev.path == "/cam/frame") {
                val bytes = ev.data
                decoder.execute {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { b -> val img = b.asImageBitmap(); main.post { CamLink.frame = img } }
                }
            }
        }
        mc.addListener(l)
        CamLink.frame = null
        CamLink.info = ""
        CamLink.host = null
        val app = ctx.applicationContext
        onDispose {
            mc.removeListener(l)
            decoder.shutdown()
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            CoroutineScope(Dispatchers.IO).launch { PhoneLink.send(app, "/orbit/cam/cmd", "close") }
        }
    }
    LaunchedEffect(Unit) {
        if (!PhoneLink.send(ctx, "/orbit/cam/open")) CamLink.info = "offline"
        while (true) {
            delay(4000)
            PhoneLink.send(ctx, "/orbit/cam/cmd", "ping")
        }
    }
    // Schneller Weg: WLAN der Uhr anfordern und Bilder direkt vom Handy lesen.
    LaunchedEffect(CamLink.host, CamLink.port) {
        val host = CamLink.host ?: return@LaunchedEffect
        val port = CamLink.port
        val tok = CamLink.token
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@LaunchedEffect
        val sockRef = AtomicReference<Socket?>(null)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                Thread {
                    runCatching {
                        val sock = network.socketFactory.createSocket()
                        sockRef.set(sock)
                        sock.tcpNoDelay = true
                        sock.connect(InetSocketAddress(host, port), 3000)
                        val out = DataOutputStream(sock.getOutputStream())
                        out.writeUTF(tok)
                        out.flush()
                        val inp = DataInputStream(BufferedInputStream(sock.getInputStream(), 128 * 1024))
                        main.post { CamLink.wifi = true }
                        while (!sock.isClosed) {
                            val len = inp.readInt()
                            if (len <= 0 || len > 2_000_000) break
                            val b = ByteArray(len)
                            inp.readFully(b)
                            BitmapFactory.decodeByteArray(b, 0, len)?.let { bm -> val img = bm.asImageBitmap(); main.post { CamLink.frame = img } }
                        }
                    }
                    main.post { CamLink.wifi = false }
                }.start()
            }
        }
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        runCatching { cm.requestNetwork(req, cb) }
        try {
            awaitCancellation()
        } finally {
            runCatching { sockRef.get()?.close() }
            runCatching { cm.unregisterNetworkCallback(cb) }
            CamLink.wifi = false
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(zoom, cx, cy) }.drop(1).conflate().collect { (z, x, y) ->
            PhoneLink.send(ctx, "/orbit/cam/cmd", "view:$z,$x,$y")
            delay(70)
        }
    }

    fun resetView() {
        zoom = 1f
        cx = 0.5f
        cy = 0.5f
    }

    fun shoot() {
        if (count > 0) return
        scope.launch {
            for (i in timer downTo 1) {
                count = i
                ctx.buzz(25)
                delay(1000)
            }
            count = 0
            flashFx = true
            ctx.buzz(30)
            PhoneLink.send(ctx, "/orbit/cam/cmd", "shoot")
            delay(160)
            flashFx = false
        }
    }

    val zoomed = zoom > 1.01f
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .rotary { s -> zoom = (if (s > 0) zoom * 1.12f else zoom / 1.12f).coerceIn(1f, 8f) }
            .then(
                if (zoomed) {
                    Modifier.pointerInput("pan") {
                        detectDragGestures { change, drag ->
                            change.consume()
                            cx = (cx - drag.x / size.width / zoom).coerceIn(0f, 1f)
                            cy = (cy - drag.y / size.height / zoom).coerceIn(0f, 1f)
                        }
                    }
                } else {
                    Modifier
                },
            )
            .pointerInput("tap") {
                detectTapGestures(onDoubleTap = { if (zoom > 1.01f) resetView() else zoom = 2.5f })
            },
    ) {
        val f = CamLink.frame
        if (f != null) {
            Image(f, contentDescription = "Kamerabild", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
        } else {
            Text(
                when (CamLink.info) {
                    "offline" -> PhoneLink.OFFLINE
                    "needtap" -> "Auf dem Galaxy die Mitteilung „Kamera öffnen“ antippen. Ohne Antippen: in Orbit unter Einrichtung „Über anderen Apps einblenden“ erlauben."
                    "noperm" -> "Auf dem Galaxy die Kamera erlauben."
                    "fail" -> "Kamera auf dem Galaxy nicht verfügbar."
                    "closed" -> "Kamera geschlossen."
                    else -> "Kamera wird geöffnet"
                },
                color = OC.Dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 30.dp),
            )
        }
        if (flashFx) Box(Modifier.fillMaxSize().background(Color(0xB3FFFFFF)))
        if (count > 0) {
            Text("$count", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.Center))
        }

        // Dunkler Rand, damit die Knöpfe auf jedem Bild lesbar sind
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x8C000000))))
        // Zoom-Bogen links: 1× unten bis 8× oben
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f - 14.dp.toPx()
            val tl = Offset(center.x - r, center.y - r)
            val sz = Size(r * 2, r * 2)
            drawArc(Color(0x59000000), 150f, 60f, false, tl, sz, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
            drawArc(Color.White, 150f, 60f * ((zoom - 1f) / 7f).coerceIn(0.02f, 1f), false, tl, sz, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
        }
        val blink by rememberInfiniteTransition(label = "rec").animateFloat(1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "b")
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 20.dp).clip(RoundedCornerShape(50)).background(Color(0x80000000))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFF5A5A).copy(alpha = if (CamLink.frame != null) blink else 0.3f)))
            Text(" " + String.format(Locale.GERMAN, "%.1f×", zoom), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            if (CamLink.wifi) Text("  WLAN", color = Orb.Blue, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            if (CamLink.shots > 0) Text("  · ${CamLink.shots}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        CamBtn(Icons.Filled.Cameraswitch, "Kamera wechseln", Modifier.align(BiasAlignment(0.72f, -0.5f))) {
            resetView()
            scope.launch { PhoneLink.send(ctx, "/orbit/cam/cmd", "flip") }
        }
        CamBtn(
            when (timer) { 3 -> Icons.Filled.Timer3; 10 -> Icons.Filled.Timer10; else -> Icons.Filled.Timer },
            "Selbstauslöser", Modifier.align(BiasAlignment(0.9f, 0.05f)),
        ) { timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 } }
        Box(
            Modifier.align(BiasAlignment(0.72f, 0.58f)).size(38.dp).clip(CircleShape)
                .then(if (CamLink.flash) Modifier else Modifier.background(Color(0x73000000)).border(1.dp, Color(0x40FFFFFF), CircleShape))
                .clickable { scope.launch { PhoneLink.send(ctx, "/orbit/cam/cmd", "flash") } },
            contentAlignment = Alignment.Center,
        ) {
            if (CamLink.flash) Canvas(Modifier.fillMaxSize()) { drawOrb(Orb.Amber, center, size.minDimension / 2f, glow = false) }
            Icon(if (CamLink.flash) Icons.Filled.FlashOn else Icons.Filled.FlashOff, contentDescription = "Blitz", tint = if (CamLink.flash) Orb.Amber.ink else Color.White, modifier = Modifier.size(19.dp))
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(60.dp)
                .clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(6.dp)
                .clickable { shoot() },
        ) {
            Canvas(Modifier.fillMaxSize()) { drawOrb(if (count > 0) Orb.Sky else Orb.Pearl, center, size.minDimension / 2f, glow = false) }
        }
    }
}

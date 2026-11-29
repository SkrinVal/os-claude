package app.orbit.mobile

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Size
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.Wearable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/** Verbindung zwischen Uhr-Befehlen und offener Kamera. */
object CamBus {
    @Volatile var watchNode: String? = null
    @Volatile var handler: ((String) -> Unit)? = null
}

/** Öffnet die Kamera für die Uhr. Ohne "Über anderen Apps einblenden" nur per Mitteilung. */
fun openCameraForWatch(ctx: Context): Boolean {
    val i = Intent(ctx, CameraActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Settings.canDrawOverlays(ctx) && runCatching { ctx.startActivity(i) }.isSuccess) return true
    val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
    nm.createNotificationChannel(NotificationChannel("orbit_cam", "Kamera für die Uhr", NotificationManager.IMPORTANCE_HIGH))
    val pi = PendingIntent.getActivity(ctx, 2, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val n = Notification.Builder(ctx, "orbit_cam")
        .setSmallIcon(R.drawable.ic_stat)
        .setContentTitle("Kamera öffnen")
        .setContentText("Die Uhr möchte die Kamera nutzen. Tippen zum Öffnen.")
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build()
    runCatching { nm.notify(12, n) }
    return false
}

class CameraActivity : ComponentActivity() {
    private val exec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var previewView: PreviewView? = null
    private var camera: Camera? = null
    private var capture: ImageCapture? = null

    @Volatile private var front = false
    @Volatile private var zoom = 1f
    @Volatile private var cx = 0.5f
    @Volatile private var cy = 0.5f
    @Volatile private var inFlight = 0
    @Volatile private var lastSend = 0L
    @Volatile private var lastPing = 0L

    private var flash by mutableStateOf(false)
    private var status by mutableStateOf("Kamera startet")
    private var shots by mutableIntStateOf(0)
    private var busy by mutableStateOf(false)

    private val myHandler: (String) -> Unit = { c -> main.post { onCmd(c) } }

    private val askCam = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) bind() else {
            status = "Kamera-Erlaubnis fehlt"
            tell("/orbit/cam/info", "noperm")
        }
    }

    /** Ohne Lebenszeichen der Uhr schließt sich die Kamera nach 20 Sekunden. */
    private val watchdog = object : Runnable {
        override fun run() {
            if (CamBus.watchNode != null && SystemClock.elapsedRealtime() - lastPing > 20_000) {
                finish()
                return
            }
            main.postDelayed(this, 5000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (intent.getBooleanExtra("local", false)) CamBus.watchNode = null
        lastPing = SystemClock.elapsedRealtime()
        CamBus.handler = myHandler
        setContent { CamUi() }
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) bind()
        else askCam.launch(Manifest.permission.CAMERA)
        main.postDelayed(watchdog, 5000)
    }

    override fun onDestroy() {
        main.removeCallbacks(watchdog)
        if (CamBus.handler === myHandler) CamBus.handler = null
        tell("/orbit/cam/info", "closed")
        stopServer()
        exec.shutdown()
        super.onDestroy()
    }

    private fun bind() {
        val pv = previewView ?: run {
            main.postDelayed({ bind() }, 100)
            return
        }
        val f = ProcessCameraProvider.getInstance(this)
        f.addListener({
            val pr = runCatching { f.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(pv.surfaceProvider)
            val sel = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(sel)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(exec) { frame(it) }
            val cap = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setFlashMode(if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF)
                .build()
            capture = cap
            pr.unbindAll()
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            camera = runCatching { pr.bindToLifecycle(this, selector, preview, analysis, cap) }.getOrNull()
            if (camera == null) {
                status = "Kamera nicht verfügbar"
                tell("/orbit/cam/info", "fail")
            } else {
                status = if (CamBus.watchNode != null) "Mit der Uhr verbunden" else "Bereit"
                startServer()
                info()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun upright(b: Bitmap, rot: Int, mirror: Boolean): Bitmap {
        if (rot == 0 && !mirror) return b
        val m = Matrix()
        m.postRotate(rot.toFloat())
        if (mirror) m.postScale(-1f, 1f)
        return Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }

    /** Linke obere Ecke des Ausschnitts um den Mittelpunkt (cx, cy). */
    private fun region(w: Int, h: Int, rw: Int, rh: Int, mirrorX: Boolean): IntArray {
        val px = if (mirrorX) 1f - cx else cx
        val x = (px * w - rw / 2f).toInt().coerceIn(0, (w - rw).coerceAtLeast(0))
        val y = (cy * h - rh / 2f).toInt().coerceIn(0, (h - rh).coerceAtLeast(0))
        return intArrayOf(x, y)
    }

    /* ---------- Direkte WLAN-Verbindung zur Uhr: schnell, immer nur das neueste Bild ---------- */

    private var server: ServerSocket? = null
    @Volatile private var sockOut: DataOutputStream? = null
    private val token = UUID.randomUUID().toString().replace("-", "").take(16)
    private val latest = AtomicReference<ByteArray?>(null)
    private val lock = Object()

    private fun wifiIp(): String? {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return null
        for (n in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
            val ip = cm.getLinkProperties(n)?.linkAddresses?.map { it.address }?.firstOrNull { it is Inet4Address }?.hostAddress
            if (ip != null) return ip
        }
        return null
    }

    private fun startServer() {
        if (server != null) return
        Thread {
            runCatching {
                val ss = ServerSocket(0)
                server = ss
                main.post { info() }
                while (!ss.isClosed) {
                    val sock = ss.accept()
                    sock.tcpNoDelay = true
                    sock.soTimeout = 4000
                    val ok = runCatching { DataInputStream(sock.getInputStream()).readUTF() == token }.getOrDefault(false)
                    if (!ok) { runCatching { sock.close() }; continue }
                    sock.soTimeout = 0
                    val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 128 * 1024))
                    sockOut?.let { runCatching { it.close() } }
                    sockOut = out
                    main.post { status = "Mit der Uhr verbunden · WLAN" }
                    Thread { sendLoop(out, sock) }.start()
                }
            }
        }.start()
    }

    private fun sendLoop(out: DataOutputStream, sock: Socket) {
        try {
            while (sockOut === out) {
                val b = synchronized(lock) {
                    if (latest.get() == null) lock.wait(500)
                    latest.getAndSet(null)
                } ?: continue
                out.writeInt(b.size)
                out.write(b)
                out.flush()
            }
        } catch (e: Exception) {
            // Uhr weg: zurück auf Bluetooth
        } finally {
            if (sockOut === out) sockOut = null
            runCatching { sock.close() }
        }
    }

    private fun stopServer() {
        runCatching { server?.close() }
        server = null
        sockOut?.let { runCatching { it.close() } }
        sockOut = null
    }

    /**
     * Vorschaubild für die Uhr, Ausschnitt nach Zoom und Verschiebung.
     * Über WLAN 320 px bis 30 Bilder/s, über Bluetooth 200 px und nie mehr als ein Bild unterwegs.
     */
    private fun frame(img: ImageProxy) {
        try {
            val node = CamBus.watchNode ?: return
            val now = SystemClock.elapsedRealtime()
            val wifi = sockOut != null
            if (wifi) {
                if (now - lastSend < 33) return
            } else if (inFlight >= 1 || now - lastSend < 70) {
                return
            }
            val up = upright(img.toBitmap(), img.imageInfo.rotationDegrees, front)
            val side = (minOf(up.width, up.height) / zoom).toInt().coerceAtLeast(16)
            val r = region(up.width, up.height, side, side, false)
            val crop = Bitmap.createBitmap(up, r[0], r[1], side, side)
            val px = if (wifi) 320 else 200
            val outBmp = Bitmap.createScaledBitmap(crop, px, px, true)
            val bos = ByteArrayOutputStream()
            outBmp.compress(Bitmap.CompressFormat.JPEG, if (wifi) 70 else 45, bos)
            lastSend = now
            if (wifi) {
                latest.set(bos.toByteArray())
                synchronized(lock) { lock.notifyAll() }
            } else {
                inFlight++
                Wearable.getMessageClient(this).sendMessage(node, "/cam/frame", bos.toByteArray())
                    .addOnCompleteListener { inFlight = (inFlight - 1).coerceAtLeast(0) }
            }
        } catch (e: Exception) {
            inFlight = 0
        } finally {
            img.close()
        }
    }

    private fun shoot() {
        val cap = capture ?: return
        if (busy) return
        busy = true
        status = "Foto wird gespeichert"
        cap.takePicture(exec, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val res = runCatching {
                    val rot = image.imageInfo.rotationDegrees
                    val raw = try { image.toBitmap() } finally { image.close() }
                    var b = upright(raw, rot, false)
                    if (zoom > 1.01f) {
                        val rw = (b.width / zoom).toInt().coerceAtLeast(16)
                        val rh = (b.height / zoom).toInt().coerceAtLeast(16)
                        val r = region(b.width, b.height, rw, rh, front)
                        b = Bitmap.createBitmap(b, r[0], r[1], rw, rh)
                    }
                    save(b)
                }
                main.post {
                    busy = false
                    if (res.isSuccess) {
                        shots++
                        status = "Gespeichert in Galerie › Orbit"
                        tell("/orbit/cam/shot", "ok")
                        Feed.add(this@CameraActivity, "Foto aufgenommen")
                    } else {
                        status = "Foto fehlgeschlagen"
                        tell("/orbit/cam/shot", "fail")
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                main.post {
                    busy = false
                    status = "Foto fehlgeschlagen"
                    tell("/orbit/cam/shot", "fail")
                }
            }
        })
    }

    private fun save(b: Bitmap) {
        val name = "Orbit_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".jpg"
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Orbit")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: error("Kein Speicher")
        val os = contentResolver.openOutputStream(uri) ?: error("Kein Speicher")
        os.use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        v.clear()
        v.put(MediaStore.Images.Media.IS_PENDING, 0)
        contentResolver.update(uri, v, null, null)
    }

    private fun onCmd(c: String) {
        lastPing = SystemClock.elapsedRealtime()
        val k = c.substringBefore(':')
        val v = c.substringAfter(':', "")
        when (k) {
            "hello" -> {
                status = "Mit der Uhr verbunden"
                info()
            }
            "view" -> {
                val p = v.split(',')
                zoom = p.getOrNull(0)?.toFloatOrNull()?.coerceIn(1f, 8f) ?: zoom
                cx = p.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 1f) ?: cx
                cy = p.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f, 1f) ?: cy
            }
            "shoot" -> shoot()
            "flip" -> flip()
            "flash" -> toggleFlash()
            "close" -> finish()
        }
    }

    private fun flip() {
        front = !front
        zoom = 1f
        cx = 0.5f
        cy = 0.5f
        bind()
    }

    private fun toggleFlash() {
        flash = !flash
        capture?.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        info()
    }

    private fun info() = tell(
        "/orbit/cam/info",
        "ready;" + (if (front) 1 else 0) + ";" + (if (flash) 1 else 0) + ";" + (wifiIp() ?: "") + ";" + (server?.localPort ?: 0) + ";" + token,
    )

    private fun tell(path: String, data: String) {
        val n = CamBus.watchNode ?: return
        Wearable.getMessageClient(this).sendMessage(n, path, data.toByteArray())
    }

    @Composable
    private fun RoundBtn(icon: ImageVector, desc: String, onClick: () -> Unit) {
        Box(
            Modifier.size(54.dp).clip(CircleShape).background(Color(0x66000000)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(26.dp)) }
    }

    @Composable
    private fun CamUi() {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { c -> PreviewView(c).also { it.scaleType = PreviewView.ScaleType.FILL_CENTER; previewView = it } },
                modifier = Modifier.fillMaxSize(),
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().systemBarsPadding().padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    status + if (shots > 0) " · $shots Fotos" else "",
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x88000000)).padding(horizontal = 14.dp, vertical = 6.dp),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    RoundBtn(Icons.Filled.Close, "Schließen") { finish() }
                    Box(
                        Modifier.size(78.dp).clip(CircleShape).border(5.dp, Color.White, CircleShape).padding(9.dp)
                            .clip(CircleShape).background(if (busy) Color(0xFFB4A3FF) else Color.White).clickable { shoot() },
                    )
                    RoundBtn(Icons.Filled.Cameraswitch, "Kamera wechseln") { flip() }
                }
                RoundBtn(if (flash) Icons.Filled.FlashOn else Icons.Filled.FlashOff, "Blitz") { toggleFlash() }
            }
        }
    }
}

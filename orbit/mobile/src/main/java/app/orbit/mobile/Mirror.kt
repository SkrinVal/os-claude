package app.orbit.mobile

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.wearable.Wearable
import java.io.ByteArrayOutputStream

/** Führt Tipps und Wischer von der Uhr auf dem Handy aus. Muss in den Bedienungshilfen aktiviert sein. */
class OrbitAccess : AccessibilityService() {
    companion object {
        @Volatile var inst: OrbitAccess? = null

        fun enabled(ctx: Context): Boolean {
            if (inst != null) return true
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.contains(ComponentName(ctx, OrbitAccess::class.java).flattenToString())
        }
    }

    override fun onServiceConnected() { inst = this }
    override fun onUnbind(intent: Intent?): Boolean { inst = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        val p = Path()
        p.moveTo(x1, y1)
        if (x2 != x1 || y2 != y1) p.lineTo(x2, y2)
        dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null)
    }
}

/** Fragt die Erlaubnis zur Bildschirmaufnahme ab und startet den Dienst. */
class MirrorActivity : ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK && r.data != null) {
            startForegroundService(Intent(this, MirrorService::class.java).putExtra("code", r.resultCode).putExtra("data", r.data))
        } else {
            MirrorService.tell(this, "denied")
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        ask.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    }
}

/** Schickt den Handy-Bildschirm verkleinert an die Uhr, etwa 8 Bilder pro Sekunde. */
class MirrorService : Service() {
    companion object {
        @Volatile var running = false
        @Volatile var watchNode: String? = null
        @Volatile var lastPing = 0L
        var screenW = 1080
        var screenH = 2340

        fun tell(ctx: Context, info: String) {
            val n = watchNode ?: return
            Wearable.getMessageClient(ctx).sendMessage(n, "/orbit/mirror/info", info.toByteArray())
        }

        fun open(ctx: Context): Boolean {
            if (running) {
                tell(ctx, "ready")
                return true
            }
            val i = Intent(ctx, MirrorActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Settings.canDrawOverlays(ctx) && runCatching { ctx.startActivity(i) }.isSuccess) return true
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
            nm.createNotificationChannel(NotificationChannel("orbit_mirror", "Bildschirm für die Uhr", NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(ctx, 3, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            runCatching {
                nm.notify(
                    14,
                    Notification.Builder(ctx, "orbit_mirror").setSmallIcon(R.drawable.ic_stat)
                        .setContentTitle("Bildschirm an die Uhr senden").setContentText("Tippen, dann „Starten“.")
                        .setContentIntent(pi).setAutoCancel(true).build(),
                )
            }
            return false
        }

        /** Befehl von der Uhr: tap:x,y · swipe:x1,y1,x2,y2 · back · home · recents · stop · ping */
        fun command(ctx: Context, c: String): String? {
            lastPing = SystemClock.elapsedRealtime()
            if (c == "ping") return null
            if (c == "stop") {
                ctx.stopService(Intent(ctx, MirrorService::class.java))
                return null
            }
            val a = OrbitAccess.inst ?: return "noaccess"
            val k = c.substringBefore(':')
            val v = c.substringAfter(':', "").split(',').mapNotNull { it.toFloatOrNull() }
            when (k) {
                "tap" -> if (v.size >= 2) a.gesture(v[0] * screenW, v[1] * screenH, v[0] * screenW, v[1] * screenH, 60)
                "long" -> if (v.size >= 2) a.gesture(v[0] * screenW, v[1] * screenH, v[0] * screenW, v[1] * screenH, 700)
                "swipe" -> if (v.size >= 4) a.gesture(v[0] * screenW, v[1] * screenH, v[2] * screenW, v[3] * screenH, 280)
                "back" -> a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                "home" -> a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                "recents" -> a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                "notifications" -> a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
            }
            return null
        }
    }

    private var mp: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val thread = HandlerThread("orbit-mirror").apply { start() }
    private val h = Handler(thread.looper)
    @Volatile private var inFlight = 0
    private var last = 0L

    private val watchdog = object : Runnable {
        override fun run() {
            if (SystemClock.elapsedRealtime() - lastPing > 25_000) {
                stopSelf()
                return
            }
            h.postDelayed(this, 5000)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("orbit_mirror_run", "Bildschirm wird gesendet", NotificationManager.IMPORTANCE_LOW))
        val stopPi = PendingIntent.getService(this, 4, Intent(this, MirrorService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "orbit_mirror_run").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Bildschirm geht an die Uhr").setContentText("Tippen beendet.").setContentIntent(stopPi).setOngoing(true).build()
        if (intent?.action == "stop") {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(13, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val code = intent?.getIntExtra("code", 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra("data", Intent::class.java)
        else @Suppress("DEPRECATION") intent?.getParcelableExtra("data")
        if (data == null || running) return START_NOT_STICKY
        val proj = runCatching { getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data) }.getOrNull()
        if (proj == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        mp = proj
        proj.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, h)
        val b = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        screenW = b.width()
        screenH = b.height()
        val w = 320
        val hh = (screenH.toFloat() / screenW * w).toInt() / 2 * 2
        val r = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2)
        reader = r
        val dpi = (resources.displayMetrics.densityDpi * w / screenW).coerceAtLeast(80)
        vd = proj.createVirtualDisplay("orbit", w, hh, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, h)
        r.setOnImageAvailableListener({ rd -> frame(rd) }, h)
        running = true
        lastPing = SystemClock.elapsedRealtime()
        h.postDelayed(watchdog, 5000)
        tell(this, "ready")
        Feed.add(this, "Bildschirm an Uhr")
        return START_NOT_STICKY
    }

    private fun frame(rd: ImageReader) {
        val img = rd.acquireLatestImage() ?: return
        try {
            val node = watchNode ?: return
            val now = SystemClock.elapsedRealtime()
            if (inFlight >= 2 || now - last < 110) return
            val plane = img.planes[0]
            val pxStride = plane.pixelStride
            val rowW = plane.rowStride / pxStride
            val full = Bitmap.createBitmap(rowW, img.height, Bitmap.Config.ARGB_8888)
            full.copyPixelsFromBuffer(plane.buffer)
            val bmp = if (rowW != img.width) Bitmap.createBitmap(full, 0, 0, img.width, img.height) else full
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 55, bos)
            inFlight++
            last = now
            Wearable.getMessageClient(this).sendMessage(node, "/mirror/frame", bos.toByteArray())
                .addOnCompleteListener { inFlight = (inFlight - 1).coerceAtLeast(0) }
        } catch (e: Exception) {
            inFlight = 0
        } finally {
            img.close()
        }
    }

    override fun onDestroy() {
        running = false
        h.removeCallbacks(watchdog)
        runCatching { vd?.release() }
        runCatching { reader?.close() }
        runCatching { mp?.stop() }
        tell(this, "closed")
        thread.quitSafely()
        super.onDestroy()
    }
}

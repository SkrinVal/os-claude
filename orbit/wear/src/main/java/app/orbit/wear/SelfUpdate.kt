package app.orbit.wear

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Die Uhr lädt ihr Update selbst aus dem Release "orbit-latest", passend zum eigenen Prozessor,
 * bevorzugt über WLAN. Fortschritt geht als Meldung ans Handy.
 */
object SelfUpdate {
    private const val BASE = "https://github.com/SkrinVal/os-claude/releases/download/orbit-latest/"
    @Volatile private var running = false
    var state by mutableStateOf("")

    fun abi(): String? = Build.SUPPORTED_ABIS.firstOrNull { it == "arm64-v8a" || it == "armeabi-v7a" }

    /** Startet als Vordergrunddienst, damit Android den Download nicht abbricht. Sonst direkt. */
    fun start(ctx: Context) {
        if (running) return
        val app = ctx.applicationContext
        try {
            app.startForegroundService(Intent(app, SelfUpdateService::class.java))
        } catch (e: Exception) {
            run(app) {}
        }
    }

    fun run(ctx: Context, done: () -> Unit) {
        if (running) { done(); return }
        running = true
        Thread {
            try {
                work(ctx)
            } catch (e: Exception) {
                say(ctx, "Uhr: Laden fehlgeschlagen (" + (e.message ?: e.javaClass.simpleName) + ")")
            } finally {
                running = false
                done()
            }
        }.start()
    }

    private fun say(ctx: Context, s: String) {
        state = s
        WatchUpdate.report(ctx, s)
    }

    private fun work(ctx: Context) {
        if (WatchUpdate.node == null) {
            WatchUpdate.node = runCatching { Tasks.await(Wearable.getNodeClient(ctx).connectedNodes).firstOrNull()?.id }.getOrNull()
        }
        val abi = abi() ?: run { say(ctx, "Uhr: Prozessor nicht unterstützt"); return }
        say(ctx, "Uhr sucht WLAN …")
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        var wifi: Network? = null
        val got = CountDownLatch(1)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { wifi = network; got.countDown() }
        }
        runCatching {
            cm.requestNetwork(
                NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build(),
                cb,
            )
        }
        got.await(20, TimeUnit.SECONDS)
        val f = File(ctx.cacheDir, "self-update.apk")
        try {
            download(ctx, wifi, BASE + "orbit-uhr-$abi.apk", f, if (wifi != null) "WLAN" else "Handy-Verbindung")
        } finally {
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
        say(ctx, "Uhr: Update geladen, wird installiert")
        WatchUpdate.install(ctx, f)
    }

    private fun download(ctx: Context, net: Network?, url: String, dest: File, via: String) {
        var u = URL(url)
        repeat(6) {
            val c = (net?.openConnection(u) ?: u.openConnection()) as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", "Orbit")
            val code = c.responseCode
            if (code in 300..399) {
                u = URL(u, c.getHeaderField("Location"))
                c.disconnect()
                return@repeat
            }
            if (code != 200) error("Download: $code")
            val total = c.contentLengthLong
            var done = 0L
            var last = -1
            c.inputStream.use { inp ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct / 5 != last) { last = pct / 5; say(ctx, "Uhr lädt über $via: $pct % (${total / 1_000_000} MB)") }
                        }
                    }
                }
            }
            c.disconnect()
            if (total > 0 && done != total) error("unvollständig ($done von $total)")
            return
        }
        error("Zu viele Weiterleitungen")
    }
}

class SelfUpdateService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel("orbit_update", "Updates", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "orbit_update")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Orbit-Update")
            .setContentText("Wird geladen")
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(41, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(41, n)
        } catch (e: Exception) {
            // Ohne Vordergrund trotzdem laden.
        }
        SelfUpdate.run(applicationContext) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
        return START_NOT_STICKY
    }
}

/** Nach dem Einspielen der Zwischenversion sofort die volle Uhr-App nachladen. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED && IS_LITE) SelfUpdate.start(context)
    }
}

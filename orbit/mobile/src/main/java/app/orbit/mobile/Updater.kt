package app.orbit.mobile

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Selbst-Update: holt die neueste Version aus GitHub (Release „orbit-latest“),
 * installiert die Handy-App und schickt die Uhr-App per Funk an die Uhr.
 */
object Updater {
    private const val BASE = "https://github.com/SkrinVal/os-claude/releases/download/orbit-latest/"

    var latest by mutableIntStateOf(0)
    var latestName by mutableStateOf("")
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)

    fun ownCode(ctx: Context): Int = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()
    fun ownName(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""

    fun phoneBehind(ctx: Context) = latest > ownCode(ctx)
    fun watchBehind() = latest > 0 && (WatchInfo.version in 1 until latest || WatchInfo.lite)
    fun anyUpdate(ctx: Context) = phoneBehind(ctx) || watchBehind()

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    /** Kopiert mit Prozentanzeige in [status]. */
    private fun copyWithProgress(inp: java.io.InputStream, out: java.io.OutputStream, total: Long, label: String) {
        val buf = ByteArray(64 * 1024)
        var done = 0L
        var last = -1
        while (true) {
            val n = inp.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            done += n
            if (total > 0) {
                val pct = (done * 100 / total).toInt()
                if (pct != last) { last = pct; status = "$label $pct % (${total / 1_000_000} MB)" }
            }
        }
    }

    private fun download(url: String, dest: File) {
        var u = URL(url)
        repeat(5) {
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 10_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Orbit")
            val code = c.responseCode
            if (code in 300..399) {
                u = URL(u, c.getHeaderField("Location"))
                c.disconnect()
                return@repeat
            }
            if (code != 200) error("Download: $code")
            val len = c.contentLengthLong
            c.inputStream.use { inp -> dest.outputStream().use { copyWithProgress(inp, it, len, "Lade …") } }
            c.disconnect()
            return
        }
        error("Zu viele Weiterleitungen")
    }

    /** Prüft im Hintergrund, ob es eine neuere Version gibt. */
    fun check(ctx: Context, notify: Boolean): Boolean {
        return try {
            val f = File(ctx.cacheDir, "version.json")
            download(BASE + "version.json", f)
            val j = JSONObject(f.readText())
            latest = j.getInt("code")
            latestName = j.optString("name")
            ctx.getSharedPreferences("update", Context.MODE_PRIVATE).edit().putInt("latest", latest).putString("name", latestName).apply()
            if (notify && anyUpdate(ctx)) showNote(ctx)
            // Während eines Updates bleibt der Fortschritt stehen.
            if (!busy) status = if (anyUpdate(ctx)) "Version $latestName bereit" else "Aktuell ($latestName)"
            true
        } catch (e: Exception) {
            status = "Prüfung fehlgeschlagen: " + (e.message ?: "")
            false
        }
    }

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("update", Context.MODE_PRIVATE)
        if (latest == 0) {
            latest = p.getInt("latest", 0)
            latestName = p.getString("name", "") ?: ""
        }
    }

    /** Erst die Uhr, dann das Handy: das Handy-Update beendet die App. */
    fun runUpdate(ctx: Context) {
        if (busy) return
        busy = true
        val app = ctx.applicationContext
        Thread {
            try {
                // Uhr-Version frisch abfragen. Ohne Antwort würde die Uhr sonst still übersprungen.
                status = "Frage die Uhr …"
                runCatching {
                    Tasks.await(Wearable.getNodeClient(app).connectedNodes).forEach {
                        Tasks.await(Wearable.getMessageClient(app).sendMessage(it.id, "/orbit/watch/get", ByteArray(0)))
                    }
                }
                var waited = 0
                while (waited < 8000 && WatchInfo.version == 0) { Thread.sleep(250); waited += 250 }
                val watchUnknown = WatchInfo.version == 0
                if (watchBehind()) {
                    if (WatchInfo.abi.isNotBlank()) {
                        // Neue Uhr-Versionen laden selbst, passend zum Prozessor, über WLAN.
                        Tasks.await(Wearable.getNodeClient(app).connectedNodes).forEach {
                            Tasks.await(Wearable.getMessageClient(app).sendMessage(it.id, "/orbit/update/self", ByteArray(0)))
                        }
                        status = "Uhr lädt das Update selbst …"
                    } else {
                        // Alte Uhr-Version: kleine Zwischenversion schicken, die lädt den Rest selbst.
                        status = "Lade Uhr-App …"
                        val wf = File(app.cacheDir, "orbit-uhr.apk")
                        download(BASE + "orbit-uhr.apk", wf)
                        status = "Sende an die Uhr …"
                        sendToWatch(app, wf)
                        status = "Uhr installiert gerade und lädt danach den Rest über WLAN."
                    }
                }
                if (phoneBehind(app)) {
                    status = "Lade Handy-App …"
                    val pf = File(app.cacheDir, "orbit-handy.apk")
                    download(BASE + "orbit-handy.apk", pf)
                    status = "Installiere Handy-App …"
                    install(app, pf)
                }
                if (watchUnknown) status = "Uhr antwortet nicht. Orbit auf der Uhr öffnen, dann nochmal tippen."
                else if (!watchBehind() && !phoneBehind(app)) status = "Alles aktuell"
            } catch (e: Exception) {
                status = "Update fehlgeschlagen: " + (e.message ?: e.javaClass.simpleName)
            } finally {
                busy = false
            }
        }.start()
    }

    private fun sendToWatch(ctx: Context, f: File) {
        val nodes = Tasks.await(Wearable.getNodeClient(ctx).connectedNodes)
        val node = nodes.firstOrNull() ?: error("Keine Uhr verbunden")
        val cc = Wearable.getChannelClient(ctx)
        val ch = Tasks.await(cc.openChannel(node.id, "/orbit/update"))
        val out = Tasks.await(cc.getOutputStream(ch))
        out.use { o ->
            java.io.DataOutputStream(o).writeLong(f.length())
            f.inputStream().use { copyWithProgress(it, o, f.length(), "Sende an die Uhr …") }
            o.flush()
        }
    }

    /** Installiert eine APK. Android fragt beim ersten Mal nach, danach meist nicht mehr. */
    fun install(ctx: Context, f: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            f.inputStream().use { inp ->
                s.openWrite("orbit.apk", 0, f.length()).use { out ->
                    inp.copyTo(out)
                    s.fsync(out)
                }
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val sender = PendingIntent.getBroadcast(ctx, id, Intent(ctx, InstallReceiver::class.java), flags).intentSender
            s.commit(sender)
        }
    }

    fun showNote(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel("orbit_update", "Updates", NotificationManager.IMPORTANCE_DEFAULT))
        val run = PendingIntent.getBroadcast(
            ctx, 31, Intent(ctx, UpdateReceiver::class.java).setAction("run"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, "orbit_update").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Orbit-Update bereit")
            .setContentText("Version $latestName für Handy und Uhr. Tippen installiert.")
            .setContentIntent(run).setAutoCancel(true).build()
        runCatching { nm.notify(30, n) }
    }

    /** Alle 6 Stunden nachsehen. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, 32, Intent(ctx, UpdateReceiver::class.java).setAction("check"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 60_000, AlarmManager.INTERVAL_HOUR * 6, pi)
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                Updater.load(app)
                when (intent.action) {
                    "run" -> {
                        Updater.check(app, notify = false)
                        Updater.runUpdate(app)
                    }
                    else -> {
                        runCatching {
                            val n = Tasks.await(Wearable.getNodeClient(app).connectedNodes)
                            n.forEach { Tasks.await(Wearable.getMessageClient(app).sendMessage(it.id, "/orbit/watch/get", ByteArray(0))) }
                        }
                        Thread.sleep(1500)
                        Updater.check(app, notify = true)
                    }
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}

/** Antwort des Paket-Installers. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (confirm != null) runCatching { context.startActivity(confirm) }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.status = "Handy-App aktualisiert"
            else -> Updater.status = "Installation: " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "fehlgeschlagen")
        }
    }
}

package app.orbit.wear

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
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import java.io.File

class WatchListener : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        PhoneLink.onMessage(this, event.path, event.data, event.sourceNodeId)
    }

    /**
     * Update vom Handy: zuerst 8 Byte Länge, dann die APK. Wird hier vollständig gelesen,
     * damit der Dienst nicht vor dem Ende beendet wird. Erst bei passender Größe installieren.
     */
    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path != "/orbit/update") return
        WatchUpdate.node = channel.nodeId
        val f = File(cacheDir, "update.apk")
        try {
            val inp = Tasks.await(Wearable.getChannelClient(this).getInputStream(channel))
            val total = java.io.DataInputStream(inp).readLong()
            var got = 0L
            f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (got < total) {
                    val n = inp.read(buf, 0, minOf(buf.size.toLong(), total - got).toInt())
                    if (n < 0) break
                    out.write(buf, 0, n)
                    got += n
                }
            }
            inp.close()
            if (got != total || total < 1000) {
                WatchUpdate.report(this, "Uhr: Datei unvollständig ($got von $total Byte)")
                return
            }
            WatchUpdate.report(this, "Uhr: Update empfangen, wird installiert")
            WatchUpdate.install(this, f)
        } catch (e: Exception) {
            WatchUpdate.report(this, "Uhr: Empfang fehlgeschlagen (" + (e.message ?: e.javaClass.simpleName) + ")")
        }
    }
}

/** Installiert die empfangene Uhr-App. */
object WatchUpdate {
    @Volatile var node: String? = null

    fun report(ctx: Context, s: String) {
        val n = node ?: return
        Wearable.getMessageClient(ctx).sendMessage(n, "/orbit/update/state", s.toByteArray())
    }

    fun install(ctx: Context, f: File) {
        try {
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
                s.commit(PendingIntent.getBroadcast(ctx, id, Intent(ctx, WatchInstallReceiver::class.java), flags).intentSender)
            }
        } catch (e: Exception) {
            report(ctx, "Uhr: Installation nicht möglich (" + (e.message ?: e.javaClass.simpleName) + ")")
        }
    }
}

class WatchInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                if (confirm == null) return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                WatchUpdate.report(context, "Uhr: Bitte auf der Uhr bestätigen")
                if (runCatching { context.startActivity(confirm) }.isFailure) {
                    // Falls Android das Öffnen im Hintergrund verbietet: Mitteilung zum Antippen.
                    val nm = context.getSystemService(NotificationManager::class.java) ?: return
                    nm.createNotificationChannel(NotificationChannel("orbit_update", "Updates", NotificationManager.IMPORTANCE_HIGH))
                    val pi = PendingIntent.getActivity(context, 40, confirm, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    runCatching {
                        nm.notify(
                            40,
                            Notification.Builder(context, "orbit_update").setSmallIcon(android.R.drawable.stat_sys_download_done)
                                .setContentTitle("Orbit-Update").setContentText("Tippen zum Installieren").setContentIntent(pi).setAutoCancel(true).build(),
                        )
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> WatchUpdate.report(context, "Uhr aktualisiert")
            else -> WatchUpdate.report(context, "Uhr: " + (intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Installation fehlgeschlagen"))
        }
    }
}

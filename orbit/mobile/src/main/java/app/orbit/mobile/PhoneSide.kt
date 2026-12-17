package app.orbit.mobile

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.tasks.await

/** Nimmt Anfragen der Uhr an. */
class PhoneListener : WearableListenerService() {
    private fun reply(event: MessageEvent, path: String, data: String) {
        Wearable.getMessageClient(this).sendMessage(event.sourceNodeId, path, data.toByteArray())
    }

    override fun onMessageReceived(event: MessageEvent) {
        val data = String(event.data)
        when (event.path) {
            "/orbit/battery/get" -> {
                val bm = getSystemService(BatteryManager::class.java)
                val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                reply(event, "/orbit/battery", "$pct;${if (bm?.isCharging == true) 1 else 0}")
            }
            "/orbit/state/get" -> reply(event, "/orbit/state", PhoneControl.stateJson(this))
            "/orbit/cmd" -> {
                PhoneControl.apply(this, data)?.let { reply(event, "/orbit/toast", it) }
                reply(event, "/orbit/state", PhoneControl.stateJson(this))
            }
            "/orbit/find_phone" -> when {
                data == "stop" -> Ringer.stop(this)
                School.isOn(this) -> reply(event, "/orbit/toast", "Schulmodus aktiv: Handy klingelt nicht.")
                else -> {
                    Ringer.start(this)
                    Feed.add(this, "Handy klingelt · Uhr")
                }
            }
            "/orbit/cam/open" -> {
                CamBus.watchNode = event.sourceNodeId
                val h = CamBus.handler
                if (h != null) h("hello")
                else if (!openCameraForWatch(this)) reply(event, "/orbit/cam/info", "needtap")
            }
            "/orbit/cam/cmd" -> CamBus.handler?.invoke(data)
            "/orbit/update/state" -> {
                Updater.status = data
                if (data.startsWith("Uhr aktualisiert")) Feed.add(this, data)
            }
            "/orbit/tt/get" -> {
                Untis.load(this)
                val src = event.sourceNodeId
                val force = data == "force"
                Thread {
                    val stale = System.currentTimeMillis() - Untis.fetchedAt > 10 * 60_000
                    val err = if (Untis.configured(this) && (force || stale || Untis.plan == null)) Untis.fetch(this) else null
                    val mc = Wearable.getMessageClient(this)
                    when {
                        !Untis.configured(this) -> mc.sendMessage(src, "/orbit/tt/err", "Auf dem Galaxy in Orbit die Kachel Stundenplan öffnen und WebUntis einrichten.".toByteArray())
                        Untis.plan != null -> {
                            mc.sendMessage(src, "/orbit/tt", Untis.plan!!.toByteArray())
                            if (err != null) mc.sendMessage(src, "/orbit/tt/err", "Alter Stand. $err".toByteArray())
                        }
                        else -> mc.sendMessage(src, "/orbit/tt/err", (err ?: "Kein Plan").toByteArray())
                    }
                }.start()
            }
            "/orbit/mirror/open" -> {
                MirrorService.watchNode = event.sourceNodeId
                MirrorService.lastPing = android.os.SystemClock.elapsedRealtime()
                if (!OrbitAccess.enabled(this)) reply(event, "/orbit/mirror/info", "noaccess-warn")
                if (!MirrorService.open(this)) reply(event, "/orbit/mirror/info", "needtap")
            }
            "/orbit/mirror/cmd" -> {
                MirrorService.watchNode = event.sourceNodeId
                MirrorService.command(this, data)?.let { reply(event, "/orbit/mirror/info", it) }
            }
            "/orbit/pc" -> {
                PcLink.load(this)
                val src = event.sourceNodeId
                PcLink.send(data) { ok, msg ->
                    if (!data.startsWith("MOVE") && !data.startsWith("SCROLL")) {
                        Wearable.getMessageClient(this).sendMessage(src, "/orbit/pc/state", "${if (ok) 1 else 0};${PcLink.status};$msg".toByteArray())
                    }
                    if (ok && (data == "SHUTDOWN" || data == "LOCK")) Feed.add(this, if (data == "LOCK") "PC gesperrt · Uhr" else "PC fährt herunter · Uhr")
                }
            }
            "/orbit/watch/state" -> {
                val p = data.split(";")
                WatchInfo.pct = p.getOrNull(0)?.toIntOrNull() ?: -1
                WatchInfo.charging = p.getOrNull(1) == "1"
                p.getOrNull(2)?.toIntOrNull()?.let { WatchInfo.version = it }
                p.getOrNull(3)?.takeIf { it.isNotBlank() }?.let { WatchInfo.abi = it }
                WatchInfo.lite = p.getOrNull(4) == "lite"
            }
        }
    }
}

object Ringer {
    private var player: MediaPlayer? = null
    private const val NOTE_ID = 7
    private const val CHANNEL = "orbit_find"

    fun start(ctx: Context) {
        stop(ctx, notifyWatch = false)
        val am = ctx.getSystemService(AudioManager::class.java)
        runCatching { am?.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                setDataSource(ctx, uri)
                isLooping = true
                prepare()
                start()
            }
        }.getOrNull()
        showNote(ctx)
        Handler(Looper.getMainLooper()).postDelayed({ stop(ctx) }, 60_000)
    }

    fun stop(ctx: Context, notifyWatch: Boolean = true) {
        val wasRinging = player != null
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        ctx.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID)
        if (notifyWatch && wasRinging) {
            Thread {
                runCatching {
                    val nodes = com.google.android.gms.tasks.Tasks.await(Wearable.getNodeClient(ctx).connectedNodes)
                    nodes.forEach { Wearable.getMessageClient(ctx).sendMessage(it.id, "/orbit/find_phone/stopped", ByteArray(0)) }
                }
            }.start()
        }
    }

    private fun showNote(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Handy finden", NotificationManager.IMPORTANCE_HIGH))
        val stopPi = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, StopReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val note = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Hier bin ich")
            .setContentText("Gesucht von der Pixel Watch. Tippen zum Stoppen.")
            .setContentIntent(stopPi)
            .addAction(Notification.Action.Builder(null as Icon?, "Stopp", stopPi).build())
            .setOngoing(true)
            .build()
        runCatching { nm.notify(NOTE_ID, note) }
    }
}

class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Ringer.stop(context)
}

suspend fun sendToWatch(ctx: Context, path: String, data: String = ""): Boolean = try {
    val nodes = Wearable.getNodeClient(ctx).connectedNodes.await()
    for (n in nodes) Wearable.getMessageClient(ctx).sendMessage(n.id, path, data.toByteArray()).await()
    nodes.isNotEmpty()
} catch (e: Exception) {
    false
}

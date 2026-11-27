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

/** Nimmt Anfragen der Uhr an: Akkustand und Handy finden. */
class PhoneListener : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            "/orbit/battery/get" -> {
                val bm = getSystemService(BatteryManager::class.java)
                val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                val charging = bm?.isCharging == true
                Wearable.getMessageClient(this)
                    .sendMessage(event.sourceNodeId, "/orbit/battery", "$pct;${if (charging) 1 else 0}".toByteArray())
            }
            "/orbit/find_phone" -> {
                if (String(event.data) == "stop") Ringer.stop(this) else Ringer.start(this)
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

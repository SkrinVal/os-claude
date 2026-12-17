package app.orbit.mobile

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject
import java.time.LocalTime
import java.time.format.DateTimeFormatter

const val NEED_DND = "Zugriff auf „Nicht stören“ fehlt. In Orbit auf dem Handy unter Einrichtung erlauben."

class OrbitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val cm = getSystemService(CameraManager::class.java) ?: return
        runCatching {
            PhoneControl.torchId = cm.cameraIdList.firstOrNull { id ->
                val c = cm.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId == PhoneControl.torchId) PhoneControl.torchOn = enabled
                }
            }, Handler(Looper.getMainLooper()))
        }
    }
}

data class PState(
    val bat: Int,
    val chg: Boolean,
    val ringer: String,
    val dnd: Boolean,
    val dndAccess: Boolean,
    val torch: Boolean,
    val music: Boolean,
    val vol: Int,
    val volMax: Int,
    val school: Boolean,
    val popup: Boolean,
)

/** Alles, was die Uhr am Galaxy schalten darf. */
object PhoneControl {
    @Volatile var torchOn = false
    @Volatile var torchId: String? = null

    fun dndAccess(ctx: Context) =
        ctx.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    fun canPopUp(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun dndOn(ctx: Context): Boolean {
        val f = ctx.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
            ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    fun snapshot(ctx: Context): PState {
        val am = ctx.getSystemService(AudioManager::class.java)
        val bm = ctx.getSystemService(BatteryManager::class.java)
        return PState(
            bat = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1,
            chg = bm?.isCharging == true,
            ringer = when (am?.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "silent"
                AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
                else -> "normal"
            },
            dnd = dndOn(ctx),
            dndAccess = dndAccess(ctx),
            torch = torchOn,
            music = am?.isMusicActive == true,
            vol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0,
            volMax = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15,
            school = School.isOn(ctx),
            popup = canPopUp(ctx),
        )
    }

    fun stateJson(ctx: Context): String {
        val s = snapshot(ctx)
        return JSONObject()
            .put("bat", s.bat).put("chg", s.chg).put("ringer", s.ringer)
            .put("dnd", s.dnd).put("dndAccess", s.dndAccess).put("torch", s.torch)
            .put("music", s.music).put("vol", s.vol).put("volMax", s.volMax)
            .put("school", s.school).put("popup", s.popup)
            .toString()
    }

    private fun setTorch(ctx: Context, on: Boolean) {
        val id = torchId ?: error("Keine Taschenlampe gefunden")
        ctx.getSystemService(CameraManager::class.java)!!.setTorchMode(id, on)
        torchOn = on
    }

    fun mediaKey(am: AudioManager, code: Int) {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** Führt einen Befehl aus. Rückgabe: Fehlertext oder null. */
    fun apply(ctx: Context, cmd: String, from: String = "Uhr"): String? {
        val k = cmd.substringBefore(':')
        val v = cmd.substringAfter(':', "")
        val am = ctx.getSystemService(AudioManager::class.java)!!
        val nm = ctx.getSystemService(NotificationManager::class.java)!!
        val school = School.isOn(ctx)
        return try {
            val label = when (k) {
                "torch" -> {
                    setTorch(ctx, v == "on")
                    if (v == "on") "Taschenlampe an" else "Taschenlampe aus"
                }
                "ringer" -> {
                    if (school && v != "silent") return "Schulmodus aktiv: Handy bleibt lautlos."
                    am.ringerMode = when (v) {
                        "silent" -> AudioManager.RINGER_MODE_SILENT
                        "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                        else -> AudioManager.RINGER_MODE_NORMAL
                    }
                    "Klingelton: " + when (v) { "silent" -> "lautlos"; "vibrate" -> "Vibration"; else -> "laut" }
                }
                "dnd" -> {
                    if (!dndAccess(ctx)) return NEED_DND
                    if (school && v == "off") return "Schulmodus aktiv: Nicht stören bleibt an."
                    nm.setInterruptionFilter(
                        if (v == "on") NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL,
                    )
                    if (v == "on") "Nicht stören an" else "Nicht stören aus"
                }
                "media" -> {
                    if (school && ((v == "toggle" && !am.isMusicActive) || v == "volup")) return "Schulmodus aktiv: keine Musik."
                    when (v) {
                        "toggle" -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                        "next" -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT)
                        "prev" -> mediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                        "volup" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                        "voldown" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                        else -> return "Unbekannter Befehl"
                    }
                    when (v) {
                        "toggle" -> "Musik: Start/Pause"
                        "next" -> "Musik: nächster Titel"
                        "prev" -> "Musik: voriger Titel"
                        "volup" -> "Musik lauter"
                        else -> "Musik leiser"
                    }
                }
                "school" -> {
                    if (v == "on") School.turnOn(ctx, auto = false) else School.turnOff(ctx, manual = true)
                    return null
                }
                else -> return "Unbekannter Befehl"
            }
            Feed.add(ctx, "$label · $from")
            null
        } catch (e: SecurityException) {
            NEED_DND
        } catch (e: Exception) {
            e.message ?: "Fehler"
        }
    }
}

/** Verlauf der letzten Aktionen. */
object Feed {
    val items = mutableStateListOf<String>()
    private var loaded = false
    private val main = Handler(Looper.getMainLooper())

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val s = ctx.getSharedPreferences("feed", Context.MODE_PRIVATE).getString("l", "") ?: ""
        items.clear()
        items.addAll(s.split('\n').filter { it.isNotBlank() })
    }

    fun add(ctx: Context, text: String) {
        val app = ctx.applicationContext
        val line = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) + "  " + text
        main.post {
            load(app)
            items.add(0, line)
            while (items.size > 30) items.removeAt(items.size - 1)
            app.getSharedPreferences("feed", Context.MODE_PRIVATE).edit().putString("l", items.joinToString("\n")).apply()
        }
    }
}

/** Was die Uhr über sich meldet. */
object WatchInfo {
    var name by mutableStateOf<String?>(null)
    var pct by mutableIntStateOf(-1)
    var charging by mutableStateOf(false)
    var version by mutableIntStateOf(0)
    /** Prozessortyp der Uhr, z. B. arm64-v8a. Leer bei alten Uhr-Versionen. */
    var abi = ""
    /** Uhr hat nur die Zwischenversion und lädt die volle selbst nach. */
    var lite = false
}

/** Schickt den aktuellen Handy-Zustand an alle verbundenen Uhren. */
fun pushState(ctx: Context) {
    val app = ctx.applicationContext
    Thread {
        runCatching {
            val nodes = Tasks.await(Wearable.getNodeClient(app).connectedNodes)
            val b = PhoneControl.stateJson(app).toByteArray()
            nodes.forEach { Tasks.await(Wearable.getMessageClient(app).sendMessage(it.id, "/orbit/state", b)) }
        }
    }.start()
}

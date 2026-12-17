package app.orbit.wear

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.time.LocalDate

/** Farben nach dem Pixel-Zifferblatt: Lavendel auf Schwarz, gedeckte Flächen. */
object OC {
    // Orbit-Stil: Weltall-Schwarz, Glas, Hellblau mit Violett und Rosa als Leuchten.
    val Lav = Color(0xFF8CCBFF)
    val LavDeep = Color(0xFF3E8EF0)
    val OnLav = Color(0xFF06152B)
    val Pill = Color(0x338CCBFF)
    val Bubble = Color(0x14FFFFFF)
    val Track = Color(0xFF1B2433)
    val Glow = Color(0x00000000)
    val Dim = Color(0xFF7F93AD)
    val Ok = Color(0xFF7BD88F)
    val Warn = Color(0xFFFFC857)
    val Crit = Color(0xFFFF7A8A)
}

fun Context.buzz(vararg pattern: Long) {
    val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
    }
    if (v == null || pattern.isEmpty()) return
    val effect = if (pattern.size == 1) {
        VibrationEffect.createOneShot(pattern[0], VibrationEffect.DEFAULT_AMPLITUDE)
    } else {
        VibrationEffect.createWaveform(longArrayOf(0L, *pattern), -1)
    }
    v.vibrate(effect)
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Tageswerte, die auf der Uhr gespeichert bleiben. Um Mitternacht beginnt ein neuer Tag. */
object Data {
    private var prefs: SharedPreferences? = null
    val HABITS = listOf("Lesen", "Sport", "Vitamine", "Spaziergang")

    var water by mutableIntStateOf(0)
    var waterGoal by mutableIntStateOf(8)
    var focusDone by mutableIntStateOf(0)
    var breaths by mutableIntStateOf(0)
    var counter by mutableIntStateOf(0)
    var gridView by mutableStateOf(true)
    val habits = mutableStateListOf(false, false, false, false)

    private fun today() = LocalDate.now().toString()

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE)
        prefs = p
        val same = p.getString("day", "") == today()
        water = if (same) p.getInt("water", 0) else 0
        focusDone = if (same) p.getInt("focus", 0) else 0
        breaths = if (same) p.getInt("breaths", 0) else 0
        waterGoal = p.getInt("goal", 8)
        counter = p.getInt("counter", 0)
        gridView = p.getBoolean("grid", true)
        HABITS.indices.forEach { habits[it] = same && p.getBoolean("h$it", false) }
    }

    fun save() {
        val e = prefs?.edit() ?: return
        e.putString("day", today())
        e.putInt("water", water)
        e.putInt("focus", focusDone)
        e.putInt("breaths", breaths)
        e.putInt("goal", waterGoal)
        e.putInt("counter", counter)
        e.putBoolean("grid", gridView)
        HABITS.indices.forEach { e.putBoolean("h$it", habits[it]) }
        e.apply()
    }
}

/** Verbindung zur Orbit-App auf dem Galaxy über die Wear-Datenschicht. */
object PhoneLink {
    const val OFFLINE = "Galaxy nicht erreichbar. Ist Orbit auf dem Handy installiert?"
    var pct by mutableIntStateOf(-1)
    var charging by mutableStateOf(false)
    var status by mutableStateOf("")
    var ringing by mutableStateOf(false)
    var ringer by mutableStateOf("normal")
    var dnd by mutableStateOf(false)
    var dndAccess by mutableStateOf(true)
    var torch by mutableStateOf(false)
    var music by mutableStateOf(false)
    var school by mutableStateOf(false)
    var vol by mutableIntStateOf(0)
    var volMax by mutableIntStateOf(15)
    var toast by mutableStateOf("")

    suspend fun send(ctx: Context, path: String, data: String = ""): Boolean = try {
        val nodes = Wearable.getNodeClient(ctx).connectedNodes.await()
        for (n in nodes) {
            Wearable.getMessageClient(ctx).sendMessage(n.id, path, data.toByteArray()).await()
        }
        nodes.isNotEmpty()
    } catch (e: Exception) {
        false
    }

    suspend fun requestBattery(ctx: Context) {
        status = if (send(ctx, "/orbit/battery/get")) "" else OFFLINE
    }

    suspend fun requestState(ctx: Context) {
        status = if (send(ctx, "/orbit/state/get")) "" else OFFLINE
    }

    suspend fun cmd(ctx: Context, c: String) {
        if (!send(ctx, "/orbit/cmd", c)) status = OFFLINE
    }

    fun onMessage(ctx: Context, path: String, data: ByteArray, source: String) {
        when (path) {
            "/orbit/battery" -> {
                val p = String(data).split(";")
                pct = p.getOrNull(0)?.toIntOrNull() ?: -1
                charging = p.getOrNull(1) == "1"
                status = ""
            }
            "/orbit/state" -> runCatching {
                val j = JSONObject(String(data))
                pct = j.optInt("bat", -1)
                charging = j.optBoolean("chg")
                ringer = j.optString("ringer", "normal")
                dnd = j.optBoolean("dnd")
                dndAccess = j.optBoolean("dndAccess", true)
                torch = j.optBoolean("torch")
                music = j.optBoolean("music")
                school = j.optBoolean("school")
                vol = j.optInt("vol")
                volMax = j.optInt("volMax", 15)
                status = ""
            }
            "/orbit/toast" -> {
                toast = String(data)
                ctx.buzz(60)
            }
            "/orbit/update/self" -> SelfUpdate.start(ctx)
            "/orbit/watch/get" -> {
                if (IS_LITE) SelfUpdate.start(ctx)
                val bm = ctx.getSystemService(BatteryManager::class.java)
                val p = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                val c = if (bm?.isCharging == true) 1 else 0
                val v = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
                Wearable.getMessageClient(ctx).sendMessage(source, "/orbit/watch/state", "$p;$c;$v;${SelfUpdate.abi() ?: ""};${if (IS_LITE) "lite" else "full"}".toByteArray())
            }
            "/orbit/find_watch" -> ctx.buzz(700, 300, 700, 300, 700, 300, 700)
            "/orbit/find_phone/stopped" -> ringing = false
            "/orbit/cam/info" -> CamLink.onInfo(String(data))
            "/orbit/pc/state" -> PcW.onState(String(data))
            "/orbit/mirror/info" -> MirrorLink.onInfo(String(data))
            "/orbit/tt" -> TT.onPlan(ctx, String(data))
            "/orbit/tt/err" -> TT.err = String(data)
            "/orbit/cam/shot" -> {
                if (String(data) == "ok") {
                    CamLink.shots++
                    ctx.buzz(40)
                } else {
                    CamLink.info = "shotfail"
                }
            }
        }
    }
}

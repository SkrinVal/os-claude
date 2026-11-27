package app.orbit.mobile

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.view.KeyEvent
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Schulmodus: Nicht stören auf "Keine Unterbrechungen", Klingelton aus, Musik pausiert,
 * Handy finden bleibt stumm. Vorherige Einstellungen werden danach wiederhergestellt.
 */
object School {
    const val LEAD_MIN = 2
    private const val NOTE_ID = 11
    private const val CHANNEL = "orbit_school"

    private fun p(ctx: Context) = ctx.getSharedPreferences("school", Context.MODE_PRIVATE)

    fun isOn(ctx: Context) = p(ctx).getBoolean("on", false)
    fun isAuto(ctx: Context) = p(ctx).getBoolean("auto", false)
    fun wasAuto(ctx: Context) = p(ctx).getBoolean("autoOn", false)
    fun skipUntil(ctx: Context) = p(ctx).getLong("skipUntil", 0L)

    fun setAuto(ctx: Context, v: Boolean) {
        p(ctx).edit().putBoolean("auto", v).putLong("skipUntil", 0L).apply()
        SchoolPlan.reschedule(ctx)
    }

    /** Minuten ab Mitternacht; day: 1 = Montag … 7 = Sonntag. null = frei. */
    fun window(ctx: Context, day: Int): Pair<Int, Int>? {
        val s = p(ctx).getInt("s$day", -1)
        val e = p(ctx).getInt("e$day", -1)
        return if (s in 0..1439 && e in 1..1439 && e > s) s to e else null
    }

    fun setWindow(ctx: Context, day: Int, start: Int?, end: Int?) {
        val ed = p(ctx).edit()
        if (start == null || end == null) {
            ed.remove("s$day").remove("e$day")
        } else {
            val s = start.coerceIn(0, 1438)
            val e = if (end > s) end.coerceAtMost(1439) else (s + 60).coerceAtMost(1439)
            ed.putInt("s$day", s).putInt("e$day", e)
        }
        ed.apply()
        SchoolPlan.reschedule(ctx)
    }

    fun turnOn(ctx: Context, auto: Boolean) {
        val pr = p(ctx)
        val am = ctx.getSystemService(AudioManager::class.java)!!
        val nm = ctx.getSystemService(NotificationManager::class.java)!!
        if (!pr.getBoolean("on", false)) {
            pr.edit()
                .putBoolean("on", true)
                .putBoolean("autoOn", auto)
                .putInt("prevRinger", am.ringerMode)
                .putInt("prevFilter", nm.currentInterruptionFilter)
                .apply()
        }
        Ringer.stop(ctx, notifyWatch = false)
        if (nm.isNotificationPolicyAccessGranted) {
            runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE) }
        }
        val silent = runCatching { am.ringerMode = AudioManager.RINGER_MODE_SILENT }.isSuccess
        if (!silent) runCatching { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE }
        if (am.isMusicActive) runCatching { PhoneControl.mediaKey(am, KeyEvent.KEYCODE_MEDIA_PAUSE) }
        showNote(ctx)
        Feed.add(ctx, if (auto) "Schulmodus an · nach Zeitplan" else "Schulmodus an")
        pushState(ctx)
    }

    fun turnOff(ctx: Context, manual: Boolean) {
        val pr = p(ctx)
        if (!pr.getBoolean("on", false)) return
        val am = ctx.getSystemService(AudioManager::class.java)!!
        val nm = ctx.getSystemService(NotificationManager::class.java)!!
        if (nm.isNotificationPolicyAccessGranted) {
            val f = pr.getInt("prevFilter", NotificationManager.INTERRUPTION_FILTER_ALL)
            runCatching {
                nm.setInterruptionFilter(if (f == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) NotificationManager.INTERRUPTION_FILTER_ALL else f)
            }
        }
        runCatching { am.ringerMode = pr.getInt("prevRinger", AudioManager.RINGER_MODE_NORMAL) }
        val ed = pr.edit().putBoolean("on", false).putBoolean("autoOn", false)
        if (manual) SchoolPlan.currentWindowEnd(ctx)?.let { ed.putLong("skipUntil", it) }
        ed.apply()
        nm.cancel(NOTE_ID)
        Feed.add(ctx, "Schulmodus aus")
        pushState(ctx)
    }

    private fun showNote(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Schulmodus", NotificationManager.IMPORTANCE_LOW))
        val off = PendingIntent.getBroadcast(
            ctx, 5, Intent(ctx, SchoolReceiver::class.java).setAction(SchoolPlan.ACTION_OFF),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            ctx, 6, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Schulmodus aktiv")
            .setContentText("Nichts klingelt. Tippen für Einstellungen.")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null as Icon?, "Beenden", off).build())
            .setOngoing(true)
            .build()
        runCatching { nm.notify(NOTE_ID, n) }
    }
}

/** Plant den nächsten Start oder das nächste Ende über den Wecker-Dienst. */
object SchoolPlan {
    const val ACTION_TICK = "app.orbit.SCHOOL_TICK"
    const val ACTION_OFF = "app.orbit.SCHOOL_OFF"

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Ende des Fensters, in dem wir gerade sind (Start zählt LEAD_MIN Minuten früher). */
    fun currentWindowEnd(ctx: Context): Long? {
        val now = LocalDateTime.now()
        val w = School.window(ctx, now.dayOfWeek.value) ?: return null
        val start = now.toLocalDate().atStartOfDay().plusMinutes((w.first - School.LEAD_MIN).toLong())
        val end = now.toLocalDate().atStartOfDay().plusMinutes(w.second.toLong())
        return if (!now.isBefore(start) && now.isBefore(end)) millis(end) else null
    }

    /** Nächster Zeitpunkt, an dem sich etwas ändert. */
    fun nextChange(ctx: Context): Pair<LocalDateTime, Boolean>? {
        val now = LocalDateTime.now()
        val list = mutableListOf<Pair<LocalDateTime, Boolean>>()
        for (d in 0..7) {
            val date = now.toLocalDate().plusDays(d.toLong())
            val w = School.window(ctx, date.dayOfWeek.value) ?: continue
            list += date.atStartOfDay().plusMinutes((w.first - School.LEAD_MIN).toLong()) to true
            list += date.atStartOfDay().plusMinutes(w.second.toLong()) to false
        }
        return list.filter { it.first.isAfter(now) }.minByOrNull { it.first }
    }

    fun reschedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, SchoolReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.cancel(pi)
        if (!School.isAuto(ctx)) return
        val end = currentWindowEnd(ctx)
        if (end != null && !School.isOn(ctx) && System.currentTimeMillis() >= School.skipUntil(ctx)) {
            School.turnOn(ctx, auto = true)
        }
        if (end == null && School.isOn(ctx) && School.wasAuto(ctx)) School.turnOff(ctx, manual = false)
        val next = nextChange(ctx) ?: return
        val t = millis(next.first)
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        } catch (e: SecurityException) {
            // Ohne genaue Wecker lieber etwas früher einschalten als zu spät.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, if (next.second) t - 120_000 else t, pi)
        }
    }
}

class SchoolReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == SchoolPlan.ACTION_OFF) School.turnOff(context, manual = true)
        SchoolPlan.reschedule(context)
    }
}

/** Nach Neustart, Update oder Zeitänderung neu planen. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            -> SchoolPlan.reschedule(context)
        }
    }
}

package app.orbit.mobile

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * WebUntis: Anmeldung per QR-Code aus „Zugriff über Untis Mobile“ (Schlüssel bleibt auf dem Handy)
 * oder per Benutzername und Passwort. Holt den Stundenplan für zwei Wochen.
 */
object Untis {
    var status by mutableStateOf("")
    var plan by mutableStateOf<String?>(null)
    var fetchedAt = 0L
    private var loaded = false

    private fun p(ctx: Context) = ctx.getSharedPreferences("untis", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        plan = p(ctx).getString("plan", null)
        fetchedAt = p(ctx).getLong("at", 0L)
        status = if (configured(ctx)) "Eingerichtet" else "Nicht eingerichtet"
    }

    fun configured(ctx: Context) = p(ctx).getString("server", "").orEmpty().isNotEmpty() &&
        (p(ctx).getString("key", "").orEmpty().isNotEmpty() || p(ctx).getString("pw", "").orEmpty().isNotEmpty())

    fun server(ctx: Context) = p(ctx).getString("server", "").orEmpty()
    fun school(ctx: Context) = p(ctx).getString("school", "").orEmpty()
    fun user(ctx: Context) = p(ctx).getString("user", "").orEmpty()

    /** untis://setschool?url=…&school=…&user=…&key=… */
    fun fromLink(ctx: Context, link: String): Boolean {
        val u = runCatching { Uri.parse(link.trim()) }.getOrNull() ?: return false
        if (u.scheme != "untis") return false
        val server = u.getQueryParameter("url")?.removePrefix("https://")?.removeSuffix("/") ?: return false
        val school = u.getQueryParameter("school") ?: return false
        val user = u.getQueryParameter("user") ?: return false
        val key = u.getQueryParameter("key") ?: return false
        p(ctx).edit().putString("server", server).putString("school", school).putString("user", user)
            .putString("key", key).remove("pw").apply()
        status = "Eingerichtet für $user"
        return true
    }

    fun setPassword(ctx: Context, server: String, school: String, user: String, pw: String) {
        p(ctx).edit().putString("server", server.trim().removePrefix("https://").removeSuffix("/"))
            .putString("school", school.trim()).putString("user", user.trim()).putString("pw", pw).remove("key").apply()
        status = "Eingerichtet für ${user.trim()}"
    }

    fun forget(ctx: Context) {
        p(ctx).edit().clear().apply()
        plan = null
        status = "Nicht eingerichtet"
    }

    /* ---------- TOTP für den QR-Schlüssel ---------- */

    private fun base32(s: String): ByteArray {
        val alpha = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val clean = s.uppercase().filter { it in alpha }
        val out = java.io.ByteArrayOutputStream()
        var buf = 0
        var bits = 0
        for (c in clean) {
            buf = (buf shl 5) or alpha.indexOf(c)
            bits += 5
            if (bits >= 8) {
                out.write((buf shr (bits - 8)) and 0xFF)
                bits -= 8
            }
        }
        return out.toByteArray()
    }

    private fun totp(secret: String, t: Long): String {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(base32(secret), "HmacSHA1"))
        val h = mac.doFinal(ByteBuffer.allocate(8).putLong(t / 30_000).array())
        val o = h[h.size - 1].toInt() and 0xF
        val bin = ((h[o].toInt() and 0x7F) shl 24) or ((h[o + 1].toInt() and 0xFF) shl 16) or
            ((h[o + 2].toInt() and 0xFF) shl 8) or (h[o + 3].toInt() and 0xFF)
        return "%06d".format(bin % 1_000_000)
    }

    /* ---------- HTTP ---------- */

    private class Session(val cookie: String, val personType: Int, val personId: Int)

    private fun post(url: String, body: JSONObject, cookie: String?): Pair<JSONObject, List<String>> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "Orbit")
        if (cookie != null) c.setRequestProperty("Cookie", cookie)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        val cookies = c.headerFields["Set-Cookie"] ?: c.headerFields["set-cookie"] ?: emptyList()
        c.disconnect()
        if (code !in 200..299) error("Server antwortet mit $code")
        val j = JSONObject(text)
        j.optJSONObject("error")?.let { error(it.optString("message", "Fehler")) }
        return j to cookies
    }

    private fun rpc(method: String, params: Any) = JSONObject().put("id", "orbit").put("method", method).put("params", params).put("jsonrpc", "2.0")

    private fun schoolCookie(school: String) =
        "schoolname=\"_" + android.util.Base64.encodeToString(school.toByteArray(), android.util.Base64.NO_WRAP) + "\""

    private fun login(ctx: Context): Session {
        val server = server(ctx)
        val school = school(ctx)
        val user = user(ctx)
        val key = p(ctx).getString("key", "").orEmpty()
        val enc = URLEncoder.encode(school, "UTF-8")
        if (key.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val auth = JSONObject().put("clientTime", now).put("user", user).put("otp", totp(key, now))
            val (j, cookies) = post(
                "https://$server/WebUntis/jsonrpc_intern.do?m=getUserData2017&school=$enc&v=i2.2",
                rpc("getUserData2017", JSONArray().put(JSONObject().put("auth", auth))), null,
            )
            val sid = cookies.flatMap { it.split(";") }.map { it.trim() }.firstOrNull { it.startsWith("JSESSIONID=") }
                ?: error("Keine Sitzung erhalten")
            val ud = j.getJSONObject("result").getJSONObject("userData")
            val type = when (ud.optString("elemType")) { "STUDENT" -> 5; "TEACHER" -> 2; "CLASS" -> 1; else -> 5 }
            return Session("$sid; ${schoolCookie(school)}", type, ud.getInt("elemId"))
        }
        val (j, _) = post(
            "https://$server/WebUntis/jsonrpc.do?school=$enc",
            rpc("authenticate", JSONObject().put("user", user).put("password", p(ctx).getString("pw", "")).put("client", "Orbit")), null,
        )
        val r = j.getJSONObject("result")
        return Session("JSESSIONID=${r.getString("sessionId")}; ${schoolCookie(school)}", r.optInt("personType", 5), r.getInt("personId"))
    }

    private fun ymd(d: LocalDate) = d.format(DateTimeFormatter.BASIC_ISO_DATE).toInt()

    /**
     * Zählt seit Schuljahresbeginn bis heute: Entfall, Vertretung, Raumänderung, gesamt,
     * jeweils fürs Schuljahr, diesen Monat und diese Woche, dazu pro Fach, wie oft es stattfand.
     */
    private fun computeStats(url: String, s: Session): JSONObject {
        val today = LocalDate.now()
        val sy = runCatching { post(url, rpc("getCurrentSchoolyear", JSONObject()), s.cookie).first.optJSONObject("result") }.getOrNull()
        var start = sy?.optInt("startDate", 0)?.takeIf { it > 0 }?.let { LocalDate.parse(it.toString(), DateTimeFormatter.BASIC_ISO_DATE) }
            ?: LocalDate.of(if (today.monthValue >= 8) today.year else today.year - 1, 9, 1)
        val syStart = start
        val month0 = today.withDayOfMonth(1)
        val week0 = today.with(DayOfWeek.MONDAY)
        val nowMin = LocalDateTime.now().let { it.hour * 100 + it.minute }
        class C { var total = 0; var entfall = 0; var vertretung = 0; var raum = 0 }
        val year = C(); val month = C(); val week = C()
        class S { var had = 0; var entfall = 0; var vertretung = 0; var planned = 0 }
        val subj = sortedMapOf<String, S>()
        val seen = HashSet<String>()
        while (!start.isAfter(today)) {
            val end = minOf(start.plusDays(27), today)
            val opt = JSONObject()
                .put("element", JSONObject().put("id", s.personId).put("type", s.personType))
                .put("startDate", ymd(start)).put("endDate", ymd(end))
                .put("subjectFields", JSONArray().put("name").put("longname"))
                .put("roomFields", JSONArray().put("name"))
                .put("teacherFields", JSONArray().put("name"))
            val arr = post(url, rpc("getTimetable", JSONObject().put("options", opt)), s.cookie).first.optJSONArray("result") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val pj = arr.getJSONObject(i)
                val key = pj.optString("id") + "/" + pj.optInt("date")
                if (!seen.add(key)) continue
                val date = LocalDate.parse(pj.getInt("date").toString(), DateTimeFormatter.BASIC_ISO_DATE)
                if (date.isAfter(today) || (date == today && pj.getInt("endTime") > nowMin)) continue
                val su = pj.optJSONArray("su")?.optJSONObject(0)
                val name = su?.optString("longname")?.ifBlank { null } ?: su?.optString("name") ?: continue
                val code = pj.optString("code", "")
                val te = pj.optJSONArray("te")?.optJSONObject(0)
                val ro = pj.optJSONArray("ro")?.optJSONObject(0)
                val ent = code == "cancelled"
                val ver = !ent && (te?.has("orgid") == true || code == "irregular")
                val raum = !ent && !ver && ro?.has("orgid") == true
                for ((c, from) in listOf(year to syStart, month to month0, week to week0)) {
                    if (date.isBefore(from)) continue
                    c.total++
                    if (ent) c.entfall++
                    if (ver) c.vertretung++
                    if (raum) c.raum++
                }
                val sc = subj.getOrPut(name) { S() }
                sc.planned++
                if (ent) sc.entfall++ else sc.had++
                if (ver) sc.vertretung++
            }
            start = end.plusDays(1)
        }
        fun j(c: C) = JSONObject().put("total", c.total).put("entfall", c.entfall).put("vertretung", c.vertretung).put("raum", c.raum)
        val subjects = JSONArray()
        subj.entries.sortedByDescending { it.value.planned }.forEach { (k, v) ->
            subjects.put(JSONObject().put("su", k).put("had", v.had).put("entfall", v.entfall).put("vertretung", v.vertretung).put("planned", v.planned))
        }
        return JSONObject()
            .put("from", syStart.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
            .put("year", j(year)).put("month", j(month)).put("week", j(week))
            .put("subjects", subjects)
            .put("at", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM. HH:mm")))
    }

    fun stats(): JSONObject? = plan?.let { runCatching { JSONObject(it).optJSONObject("stats") }.getOrNull() }?.takeIf { it.has("year") }

    /** Holt den Plan. Liefert null oder einen Fehlertext. Läuft im Hintergrund. */
    fun fetch(ctx: Context): String? = try {
        val s = login(ctx)
        val server = server(ctx)
        val url = "https://$server/WebUntis/jsonrpc.do?school=" + URLEncoder.encode(school(ctx), "UTF-8")
        var start = LocalDate.now()
        if (start.dayOfWeek == DayOfWeek.SATURDAY) start = start.plusDays(2)
        if (start.dayOfWeek == DayOfWeek.SUNDAY) start = start.plusDays(1)
        val monday = start.with(DayOfWeek.MONDAY)
        val end = monday.plusDays(11)
        val opt = JSONObject()
            .put("element", JSONObject().put("id", s.personId).put("type", s.personType))
            .put("startDate", ymd(monday)).put("endDate", ymd(end))
            .put("showInfo", true).put("showSubstText", true).put("showLsText", true)
            .put("roomFields", JSONArray().put("name"))
            .put("subjectFields", JSONArray().put("name").put("longname"))
            .put("teacherFields", JSONArray().put("name"))
        val (tj, _) = post(url, rpc("getTimetable", JSONObject().put("options", opt)), s.cookie)
        val periods = tj.getJSONArray("result")
        val grid = runCatching { post(url, rpc("getTimegridUnits", JSONObject()), s.cookie).first.getJSONArray("result") }.getOrNull()
        // Statistik übers Schuljahr: höchstens alle 6 Stunden neu, sonst gespeicherte nehmen
        val statsAge = System.currentTimeMillis() - p(ctx).getLong("statsAt", 0L)
        if (statsAge > 6 * 3600_000L || p(ctx).getString("stats", null) == null) {
            runCatching { computeStats(url, s) }.getOrNull()?.let {
                p(ctx).edit().putString("stats", it.toString()).putLong("statsAt", System.currentTimeMillis()).apply()
            }
        }
        runCatching { post(url, rpc("logout", JSONObject()), s.cookie) }
        val names = mutableMapOf<Int, String>()
        if (grid != null && grid.length() > 0) {
            val units = grid.getJSONObject(0).getJSONArray("timeUnits")
            for (i in 0 until units.length()) {
                val u = units.getJSONObject(i)
                names[u.getInt("startTime")] = u.optString("name", "${i + 1}")
            }
        }
        val byDay = sortedMapOf<Int, JSONArray>()
        for (i in 0 until periods.length()) {
            val pj = periods.getJSONObject(i)
            val su = pj.optJSONArray("su")?.optJSONObject(0)
            val ro = pj.optJSONArray("ro")?.optJSONObject(0)
            val te = pj.optJSONArray("te")?.optJSONObject(0)
            val code = pj.optString("code", "")
            val st = when {
                code == "cancelled" -> "entfall"
                te?.has("orgid") == true || code == "irregular" -> "vertretung"
                ro?.has("orgid") == true -> "raum"
                else -> "ok"
            }
            val info = listOf(pj.optString("substText"), pj.optString("info"), pj.optString("lstext")).filter { it.isNotBlank() }.joinToString(" · ")
            val start0 = pj.getInt("startTime")
            val l = JSONObject()
                .put("s", start0).put("e", pj.getInt("endTime"))
                .put("n", names[start0] ?: "")
                .put("su", su?.optString("name") ?: pj.optString("lstext", "–"))
                .put("sl", su?.optString("longname") ?: "")
                .put("ro", ro?.optString("name") ?: "")
                .put("ro0", ro?.optString("orgname") ?: "")
                .put("te", te?.optString("name") ?: "")
                .put("st", st).put("info", info)
            byDay.getOrPut(pj.getInt("date")) { JSONArray() }.put(l)
        }
        val days = JSONArray()
        byDay.forEach { (d, arr) ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it) }.sortedBy { it.getInt("s") }
            days.put(JSONObject().put("d", d).put("l", JSONArray(list)))
        }
        val out = JSONObject()
            .put("at", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM. HH:mm")))
            .put("days", days)
            .put("stats", p(ctx).getString("stats", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject())
            .toString()
        plan = out
        fetchedAt = System.currentTimeMillis()
        p(ctx).edit().putString("plan", out).putLong("at", fetchedAt).apply()
        status = "Stand " + JSONObject(out).getString("at")
        null
    } catch (e: Exception) {
        status = "Fehler: " + (e.message ?: e.javaClass.simpleName)
        status
    }

    /** Beginn und Ende des Unterrichts je Wochentag dieser Woche (Entfall zählt nicht). */
    fun schoolWindows(): Map<Int, Pair<Int, Int>> {
        val pl = plan ?: return emptyMap()
        val res = mutableMapOf<Int, Pair<Int, Int>>()
        val days = JSONObject(pl).getJSONArray("days")
        val thisWeek = LocalDate.now().let { if (it.dayOfWeek.value >= 6) it.plusDays(7) else it }.with(DayOfWeek.MONDAY)
        for (i in 0 until days.length()) {
            val d = days.getJSONObject(i)
            val date = LocalDate.parse(d.getInt("d").toString(), DateTimeFormatter.BASIC_ISO_DATE)
            if (date.isBefore(thisWeek) || !date.isBefore(thisWeek.plusDays(7))) continue
            val ls = d.getJSONArray("l")
            var s = Int.MAX_VALUE
            var e = 0
            for (k in 0 until ls.length()) {
                val l = ls.getJSONObject(k)
                if (l.getString("st") == "entfall") continue
                val a = l.getInt("s") / 100 * 60 + l.getInt("s") % 100
                val b = l.getInt("e") / 100 * 60 + l.getInt("e") % 100
                if (a < s) s = a
                if (b > e) e = b
            }
            if (e > 0) res[date.dayOfWeek.value] = s to e
        }
        return res
    }
}

package app.orbit.wear

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebRequestError

/** Zustand einer Browser-Seite, damit auf der Uhr sichtbar ist, warum etwas nicht lädt. */
class WebState {
    var loading by mutableStateOf(true)
    var pct by mutableIntStateOf(0)
    var error by mutableStateOf("")
    var slow by mutableStateOf(false)
    var host = ""
    var test by mutableStateOf("")
}

/** Prüft das Netz der Uhr ohne Browser-Engine: Verbindungsart, Uhrzeit, Namensauflösung, HTTPS. */
fun netTest(ctx: Context, hosts: List<String>, out: (String) -> Unit) {
    Thread {
        val sb = StringBuilder()
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val via = when {
            caps == null -> "kein Netz"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "WLAN"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth (Handy)"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobilfunk"
            else -> "anderes Netz"
        }
        sb.append("Netz: ").append(via).append('\n')
        sb.append("Uhrzeit: ").append(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))).append('\n')
        out(sb.toString() + "prüft …")
        for (h in hosts.distinct().filter { it.isNotBlank() }) {
            val dns = runCatching { java.net.InetAddress.getAllByName(h).size }.fold({ "ok" }, { "Fehler" })
            val https = runCatching {
                val c = java.net.URL("https://$h/").openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000; c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", "Orbit")
                val code = c.responseCode
                c.disconnect()
                "HTTP $code"
            }.getOrElse { it.javaClass.simpleName }
            sb.append(h).append(": DNS ").append(dns).append(", ").append(https).append('\n')
            out(sb.toString())
        }
    }.start()
}

private fun errText(e: WebRequestError): String = when {
    e.code == WebRequestError.ERROR_SECURITY_SSL -> "Sichere Verbindung fehlgeschlagen"
    e.code == WebRequestError.ERROR_SECURITY_BAD_CERT -> "Zertifikat ungültig, Uhrzeit prüfen"
    else -> errCat(e)
} + " (Code ${e.code})"

private fun errCat(e: WebRequestError): String = when (e.category) {
    WebRequestError.ERROR_CATEGORY_NETWORK -> "Keine Verbindung zum Internet"
    WebRequestError.ERROR_CATEGORY_SECURITY -> "Sicherheitsfehler (Zertifikat)"
    WebRequestError.ERROR_CATEGORY_URI -> "Adresse nicht gefunden"
    WebRequestError.ERROR_CATEGORY_CONTENT -> "Seite nicht lesbar"
    WebRequestError.ERROR_CATEGORY_PROXY -> "Proxy-Fehler"
    WebRequestError.ERROR_CATEGORY_SAFEBROWSING -> "Seite gesperrt"
    else -> "Ladefehler"
}

/** Hängt Fortschritt, Ladefehler und Abstürze an die Seite. */
@Composable
fun rememberWebState(ctx: Context, session: GeckoSession): WebState {
    val st = remember { WebState() }
    DisposableEffect(session) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(s: GeckoSession, u: String) {
                st.loading = true; st.error = ""; st.pct = 0; st.test = ""
                android.net.Uri.parse(u).host?.let { st.host = it }
            }
            override fun onPageStop(s: GeckoSession, success: Boolean) { st.loading = false }
            override fun onProgressChange(s: GeckoSession, progress: Int) { st.pct = progress }
        }
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadError(s: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
                uri?.let { android.net.Uri.parse(it).host }?.let { st.host = it }
                st.error = errText(error) + if (st.host.isNotEmpty()) "\n" + st.host else ""
                st.loading = false
                return null
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCrash(s: GeckoSession) { st.error = "Browser abgestürzt"; st.loading = false }
            override fun onKill(s: GeckoSession) { st.error = "Browser wegen Speicher beendet"; st.loading = false }
        }
        onDispose {
            session.progressDelegate = null
            session.navigationDelegate = null
            session.contentDelegate = null
        }
    }
    LaunchedEffect(st.loading) {
        st.slow = false
        if (st.loading) { delay(25_000); if (st.loading) st.slow = true }
    }
    return st
}

/** Neu laden, auch nach einem Absturz. */
fun reloadWeb(ctx: Context, key: String, url: String) {
    val s = Gecko.sessions[key] ?: return
    if (!s.isOpen) s.open(Gecko.rt(ctx))
    s.loadUri(url)
}

/** Ladeanzeige oder Fehler mit Knopf zum Neuladen. */
@Composable
fun WebStatus(st: WebState, onReload: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    if (!st.loading && st.error.isEmpty()) return
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val msg = when {
            st.error.isNotEmpty() -> st.error
            st.slow -> "Lädt sehr lange … ${st.pct} %"
            else -> "Lädt … ${st.pct} %"
        }
        Text(
            msg, color = if (st.error.isNotEmpty()) Color(0xFFFFC24A) else Color(0xFF8A8780),
            fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xCC000000)).padding(8.dp),
        )
        if (st.error.isNotEmpty() || st.slow) {
            Text(
                "Neu laden",
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFFEDEBE6))
                    .clickable(onClick = onReload).padding(horizontal = 18.dp, vertical = 9.dp),
                color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            )
        }
        if (st.error.isNotEmpty()) {
            if (st.test.isEmpty()) {
                Text(
                    "Netz testen",
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF2A2926))
                        .clickable { netTest(ctx, listOf(st.host, "claude.ai", "www.google.com")) { st.test = it } }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    color = Color(0xFFEDEBE6), fontSize = 13.sp,
                )
            } else {
                Text(st.test, color = Color(0xFFEDEBE6), fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 13.sp)
            }
        }
    }
}

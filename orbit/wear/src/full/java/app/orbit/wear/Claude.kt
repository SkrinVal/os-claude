package app.orbit.wear

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.util.Log
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.InputDeviceCompat
import androidx.core.view.ViewConfigurationCompat
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.ScreenLength
import org.mozilla.geckoview.WebExtension

/*
 * Claude auf der Uhr: claude.ai und claude.ai/code in einer eingebauten Browser-Engine (GeckoView).
 * Anmeldung, Chats und Sitzungen gehören zum claude.ai-Konto des Nutzers. Orbit speichert davon nichts,
 * die Anmeldung bleibt im Browser-Profil der App.
 */

private val CW = Color(0xFFEDEBE6)
private val CG = Color(0xFF8A8780)
private val CL = Color(0xFF2A2926)
private val CB = Color(0xFF8CCBFF)

object Gecko {
    private const val EXT_ID = "claude@orbit.app"
    private const val EXT_URL = "resource://android/assets/claudeext/"
    private var runtime: GeckoRuntime? = null
    var ext: WebExtension? = null
    val sessions = HashMap<String, GeckoSession>()
    val ports = HashMap<String, WebExtension.Port>()
    var onMsg: ((String, JSONObject) -> Unit)? = null
    var pending: String? = null

    fun rt(ctx: Context): GeckoRuntime = runtime ?: run {
        val dm = ctx.resources.displayMetrics
        // Etwa 320 CSS-Pixel Breite für den sichtbaren Bereich, damit claude.ai seine Handy-Ansicht zeigt.
        val density = (dm.widthPixels * 0.80f / 320f).coerceIn(0.8f, dm.density)
        val s = GeckoRuntimeSettings.Builder()
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .displayDensityOverride(density)
            .consoleOutput(false)
            .build()
        val r = GeckoRuntime.create(ctx.applicationContext, s)
        runtime = r
        r.webExtensionController.ensureBuiltIn(EXT_URL, EXT_ID).accept(
            { e -> ext = e; sessions.forEach { (k, ss) -> attach(k, ss) } },
            { t -> Log.w("Orbit", "Claude-Erweiterung", t) },
        )
        r
    }

    private fun attach(key: String, s: GeckoSession) {
        val e = ext ?: return
        s.webExtensionController.setMessageDelegate(e, object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                ports[key] = port
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                        (message as? JSONObject)?.let { onMsg?.invoke(key, it) }
                    }
                    override fun onDisconnect(port: WebExtension.Port) {
                        if (ports[key] === port) ports.remove(key)
                    }
                })
                onMsg?.invoke(key, JSONObject().put("type", "ready"))
            }
        }, "orbit")
    }

    fun session(ctx: Context, key: String, url: String): GeckoSession = sessions[key] ?: run {
        val r = rt(ctx)
        val s = GeckoSession(
            GeckoSessionSettings.Builder()
                .usePrivateMode(false)
                .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                .build()
        )
        s.open(r)
        sessions[key] = s
        attach(key, s)
        s.loadUri(url)
        s
    }

    fun post(key: String, msg: JSONObject): Boolean {
        val p = ports[key] ?: return false
        return runCatching { p.postMessage(msg) }.isSuccess
    }
}

/** Diktat über die Spracheingabe der Uhr. */
@Composable
private fun rememberDictate(onText: (String) -> Unit): () -> Unit {
    val l = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onText)
    }
    return {
        runCatching {
            l.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Frag Claude")
            )
        }
    }
}

@Composable
private fun Cap(t: String, c: Color = CG) =
    Text(t, color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)

@Composable
private fun Hair() = Box(Modifier.fillMaxWidth().height(1.dp).background(CL))

@Composable
private fun WhitePill(text: String, mic: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(CW).clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (mic) Icon(Icons.Filled.Mic, null, tint = Color.Black, modifier = Modifier.size(16.dp))
        Text(text, color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Start: Chat oder Code. */
@Composable
fun ClaudeScreen(open: (String) -> Unit) {
    val dictate = rememberDictate { t -> Gecko.pending = t; open("claude_chat") }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CurvedTime()
        Column(
            Modifier.fillMaxSize().padding(start = 30.dp, end = 30.dp, top = 38.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Cap("CLAUDE")
            Spacer(Modifier.height(4.dp))
            BigRow("Chat", "Fragen") { open("claude_chat") }
            Hair()
            BigRow("Code", "Sitzungen") { open("claude_code") }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(50.dp).clip(CircleShape).background(CW).clickable { dictate() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Mic, "Sprechen", tint = Color.Black, modifier = Modifier.size(22.dp)) }
            }
        }
    }
}

@Composable
private fun BigRow(t: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(t, color = CW, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
        Text(sub, color = CG, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
    }
}

/** claude.ai (Chat) oder claude.ai/code im runden Rahmen. */
@Composable
fun ClaudeWebScreen(mode: String) {
    val ctx = LocalContext.current
    KeepScreenOn()
    val url = if (mode == "code") "https://claude.ai/code" else "https://claude.ai/new"
    val session = remember { Gecko.session(ctx, mode, url) }
    var loading by remember { mutableStateOf(true) }
    var hasText by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    DisposableEffect(session) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(s: GeckoSession, u: String) { loading = true }
            override fun onPageStop(s: GeckoSession, success: Boolean) { loading = false }
        }
        Gecko.onMsg = { key, m ->
            if (key == mode) when (m.optString("type")) {
                "ready" -> Gecko.pending?.let { t ->
                    if (Gecko.post(mode, JSONObject().put("type", "insert").put("text", t))) Gecko.pending = null
                }
                "inserted" -> { hasText = true; note = "" }
                "sent" -> hasText = false
                "noinput" -> note = "Kein Eingabefeld gefunden"
                "done" -> ctx.buzz(0, 120, 80, 120)
            }
        }
        onDispose {
            Gecko.onMsg = null
            session.progressDelegate = null
        }
    }
    // Falls die Seite schon offen war: diktierten Text direkt einfügen.
    LaunchedEffect(Unit) {
        repeat(40) {
            val t = Gecko.pending ?: return@LaunchedEffect
            if (Gecko.post(mode, JSONObject().put("type", "insert").put("text", t))) { Gecko.pending = null; return@LaunchedEffect }
            delay(500)
        }
    }
    LaunchedEffect(note) { if (note.isNotEmpty()) { delay(2500); note = "" } }

    val dictate = rememberDictate { t ->
        if (!Gecko.post(mode, JSONObject().put("type", "insert").put("text", t))) {
            Gecko.pending = t
            note = "Seite lädt noch"
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val w = maxWidth
        val h = maxHeight
        // Sichtbarer Bereich: 80 % breit, von 12 % bis 80 % der Höhe. So bleibt Text auf dem runden Glas sichtbar.
        AndroidView(
            modifier = Modifier
                .offset(x = w * 0.10f, y = h * 0.12f)
                .width(w * 0.80f)
                .height(h * 0.68f)
                .clip(RoundedCornerShape(18.dp)),
            factory = { c ->
                GeckoView(c).apply {
                    setSession(session)
                    isFocusableInTouchMode = true
                    setOnGenericMotionListener { v, ev -> rotaryScroll(v.context, session, ev) }
                    post { requestFocus() }
                }
            },
            onRelease = { it.releaseSession() },
        )
        CurvedTime()
        Text(
            if (mode == "code") "CODE" else "CHAT",
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
            color = CG, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp,
        )
        if (loading) {
            Text(
                "Lädt …",
                modifier = Modifier.align(Alignment.Center),
                color = CG, fontSize = 13.sp,
            )
        }
        if (note.isNotEmpty()) {
            Text(
                note,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 58.dp),
                color = CB, fontSize = 11.sp,
            )
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasText) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).border(1.5.dp, Color(0xFF3A3934), CircleShape)
                        .clickable { dictate() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Mic, "Weiter sprechen", tint = CW, modifier = Modifier.size(18.dp)) }
                WhitePill("Senden", mic = false) {
                    ctx.buzz(15)
                    Gecko.post(mode, JSONObject().put("type", "send"))
                }
            } else {
                WhitePill(if (mode == "code") "Nachricht" else "Sprechen", mic = true) { dictate() }
            }
        }
    }
}

/** Krone dreht, Seite scrollt. */
private fun rotaryScroll(ctx: Context, s: GeckoSession, ev: MotionEvent): Boolean {
    if (ev.action != MotionEvent.ACTION_SCROLL || !ev.isFromSource(InputDeviceCompat.SOURCE_ROTARY_ENCODER)) return false
    val f = ViewConfigurationCompat.getScaledVerticalScrollFactor(android.view.ViewConfiguration.get(ctx), ctx)
    val dy = -ev.getAxisValue(MotionEvent.AXIS_SCROLL) * f
    s.panZoomController.scrollBy(ScreenLength.zero(), ScreenLength.fromPixels(dy.toDouble()))
    return true
}

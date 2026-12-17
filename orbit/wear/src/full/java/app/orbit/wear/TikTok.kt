package app.orbit.wear

import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.wear.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.InputDeviceCompat
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.ScreenLength

/*
 * TikTok auf der Uhr: tiktok.com im eingebauten Browser, mit dem eigenen Konto des Nutzers.
 * Krone: ein Rasten weiter = nächstes Video, zurück = voriges.
 */
@Composable
fun TikTokScreen() {
    val ctx = LocalContext.current
    KeepScreenOn()
    val session = remember { Gecko.session(ctx, "tiktok", "https://www.tiktok.com/foryou") }
    var loading by remember { mutableStateOf(true) }
    DisposableEffect(session) {
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(s: GeckoSession, u: String) { loading = true }
            override fun onPageStop(s: GeckoSession, success: Boolean) { loading = false }
        }
        onDispose { session.progressDelegate = null }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize().clip(CircleShape),
            factory = { c ->
                GeckoView(c).apply {
                    setSession(session)
                    isFocusableInTouchMode = true
                    var acc = 0f
                    setOnGenericMotionListener { _, ev ->
                        if (ev.action != MotionEvent.ACTION_SCROLL || !ev.isFromSource(InputDeviceCompat.SOURCE_ROTARY_ENCODER)) return@setOnGenericMotionListener false
                        acc += ev.getAxisValue(MotionEvent.AXIS_SCROLL)
                        if (kotlin.math.abs(acc) >= 1f) {
                            val dir = if (acc < 0) 1.0 else -1.0
                            acc = 0f
                            c.buzz(10)
                            session.panZoomController.scrollBy(ScreenLength.zero(), ScreenLength.fromVisualViewportHeight(dir))
                        }
                        true
                    }
                    post { requestFocus() }
                }
            },
            onRelease = { it.releaseSession() },
        )
        if (loading) {
            Text("Lädt …", modifier = Modifier.align(Alignment.Center), color = Color(0xFF8A8780), fontSize = 13.sp)
        }
    }
}

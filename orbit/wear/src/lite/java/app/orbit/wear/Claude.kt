package app.orbit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text

/** In der Zwischenversion: Claude kommt mit der vollen Uhr-App. */
@Composable
fun ClaudeScreen(open: (String) -> Unit) = ClaudeWebScreen("chat")

@Composable
fun TikTokScreen() = LiteWait("TikTok wird nachgeladen")

@Composable
fun ClaudeWebScreen(mode: String) = LiteWait("Claude wird nachgeladen")

@Composable
private fun LiteWait(title: String) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CurvedTime()
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, color = Color(0xFFEDEBE6), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(SelfUpdate.state.ifEmpty { "Uhr im WLAN lassen" }, color = Color(0xFF8A8780), fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(
                "Jetzt laden",
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFFEDEBE6))
                    .clickable { SelfUpdate.start(ctx) }.padding(horizontal = 18.dp, vertical = 10.dp),
                color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

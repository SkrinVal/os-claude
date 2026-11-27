package app.orbit.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val Lav = Color(0xFFD3C8FF)
private val OnLav = Color(0xFF1E1734)
private val Bg = Color(0xFF0E0C14)
private val Card = Color(0xFF1C1926)
private val Dim = Color(0xFFADA6C2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Lav, onPrimary = OnLav, background = Bg, surface = Bg)) {
                PhoneHome()
            }
        }
    }
}

@Composable
private fun Tile(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Card).padding(18.dp)) { content() }
}

@Composable
fun PhoneHome() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var watch by remember { mutableStateOf<String?>(null) }
    var bat by remember { mutableIntStateOf(0) }
    var info by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            watch = runCatching { Wearable.getNodeClient(ctx).connectedNodes.await().firstOrNull()?.displayName }.getOrNull()
            bat = ctx.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
            delay(5000)
        }
    }
    Column(
        Modifier.fillMaxSize().background(Bg).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Orbit", color = Lav, fontSize = 38.sp, fontWeight = FontWeight.SemiBold)
        Text("Begleiter für die Pixel Watch", color = Dim, fontSize = 15.sp)
        Tile {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (watch != null) Color(0xFFA8E6C1) else Color(0xFFFFA6A0)))
                Spacer(Modifier.width(10.dp))
                Text(if (watch != null) "$watch verbunden" else "Keine Uhr verbunden", color = Color.White, fontSize = 16.sp)
            }
        }
        Tile {
            Column {
                Text("AKKU GALAXY", color = Dim, fontSize = 12.sp, letterSpacing = 1.5.sp)
                Text("$bat %", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { bat / 100f }, modifier = Modifier.fillMaxWidth(), color = Lav, trackColor = Color(0xFF2E2A3C))
            }
        }
        Button(
            onClick = { scope.launch { info = if (sendToWatch(ctx, "/orbit/find_watch")) "Uhr vibriert" else "Uhr nicht erreichbar" } },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Lav, contentColor = OnLav),
        ) { Text("Uhr klingeln lassen", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        Button(
            onClick = { Ringer.stop(ctx) },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Card, contentColor = Color.White),
        ) { Text("Klingeln am Handy stoppen", fontSize = 16.sp) }
        if (info.isNotEmpty()) Text(info, color = Dim)
        Tile {
            Text(
                "Die App muss nur installiert sein. Die Uhr fragt hier den Akkustand ab und lässt das Handy klingeln. " +
                    "Für Benachrichtigungen beim Klingeln bitte die Erlaubnis geben.",
                color = Dim, fontSize = 14.sp,
            )
        }
    }
}

package app.orbit.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import androidx.compose.runtime.Composable

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Data.load(this)
        appCtx = applicationContext
        if (IS_LITE) SelfUpdate.start(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        // Für automatische Bildschirm-Tests: direkt eine Funktion öffnen.
        val route = intent?.getStringExtra("route")
            ?: if (intent?.component?.className?.endsWith("SearchAlias") == true) "voice" else null
        val grid = intent?.getStringExtra("view")
        if (grid != null) Data.gridView = grid != "list"
        setContent { MaterialTheme { OrbitApp(route) } }
    }
}

@Composable
fun OrbitApp(route: String? = null) {
    val nav = rememberSwipeDismissableNavController()
    val open: (String) -> Unit = { nav.navigate(it) }
    androidx.compose.runtime.LaunchedEffect(route) { if (route != null && route != "apps") runCatching { nav.navigate(route) } }
    // Orbit startet direkt in der App-Übersicht. Das echte Zifferblatt der Uhr bleibt das Zifferblatt.
    SwipeDismissableNavHost(navController = nav, startDestination = "apps") {
        composable("apps") { Apps(open) }
        composable("stopwatch") { StopwatchScreen() }
        composable("focus") { FocusScreen() }
        composable("breathe") { BreatheScreen() }
        composable("water") { WaterScreen() }
        composable("habits") { HabitsScreen() }
        composable("counter") { CounterScreen() }
        composable("decide") { DecideScreen() }
        composable("world") { WorldScreen() }
        composable("light") { LightScreen() }
        composable("battery") { BatteryScreen() }
        composable("findphone") { FindPhoneScreen() }
        composable("camera") { CameraScreen() }
        composable("control") { ControlScreen() }
        composable("calc") { CalcScreen() }
        composable("formulas") { FormulasScreen() }
        composable("voice") { VoiceScreen(open) }
        composable("pc") { PcScreen(open) }
        composable("pcmore") { PcMoreScreen() }
        composable("mirror") { MirrorScreen() }
        composable("plan") { TimetableScreen() }
        composable("now") { NowScreen() }
        composable("redox") { RedoxScreen() }
        composable("claude") { ClaudeScreen(open) }
        composable("tiktok") { TikTokScreen() }
        composable("claude_chat") { ClaudeWebScreen("chat") }
        composable("claude_code") { ClaudeWebScreen("code") }
        composable("vibe") { VibeScreen() }
        composable("g_orbit") { OrbitGameScreen() }
        composable("g_shield") { ShieldGameScreen() }
        composable("g_hop") { HopGameScreen() }
        composable("g_tilt") { TiltGameScreen() }
        composable("g_wheel") { WheelGameScreen() }
        composable("units") { UnitsScreen() }
        composable("molar") { MolarScreen() }
        composable("pse") { PseScreen() }
        composable("lconj") { LatinConjScreen() }
        composable("ldecl") { LatinDeclScreen() }
        composable("lpron") { LatinPronScreen() }
        composable("lgram") { LatinGramScreen() }
        composable("lstamm") { StammQuizScreen() }
        composable("lvok") { LatinVocabScreen() }
        composable("timer") { TimerScreen() }
        composable("talk") { TalkScreen() }
        composable("teams") { TeamsScreen() }
        composable("split") { SplitScreen() }
        composable("compass") { CompassScreen() }
        composable("level") { LevelScreen() }
        composable("noise") { NoiseScreen() }
        composable("metro") { MetronomeScreen() }
        composable("hiit") { HiitScreen() }
        composable("mathq") { MathQuizScreen() }
        composable("capitals") { CapitalsScreen() }
    }
}

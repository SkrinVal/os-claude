package app.orbit.wear

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.PhonelinkRing
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.wear.compose.foundation.lazy.items

data class Feature(val route: String, val name: String, val icon: ImageVector, val phone: Boolean = false, val school: Boolean = false)

val FEATURES = listOf(
    Feature("stopwatch", "Stoppuhr", Icons.Filled.Timer),
    Feature("focus", "Fokus", Icons.Filled.SelfImprovement),
    Feature("breathe", "Atmen", Icons.Filled.Spa),
    Feature("water", "Trinken", Icons.Filled.WaterDrop),
    Feature("habits", "Gewohnheiten", Icons.Filled.TaskAlt),
    Feature("counter", "Zähler", Icons.Filled.AddCircle),
    Feature("decide", "Entscheider", Icons.Filled.Casino),
    Feature("world", "Weltzeit", Icons.Filled.Public),
    Feature("light", "Uhr-Licht", Icons.Filled.FlashlightOn),
    Feature("camera", "Kamera", Icons.Filled.PhotoCamera, phone = true),
    Feature("control", "Galaxy steuern", Icons.Filled.Tune, phone = true),
    Feature("battery", "Handy-Akku", Icons.Filled.BatteryFull, phone = true),
    Feature("findphone", "Handy finden", Icons.Filled.PhonelinkRing, phone = true),
    Feature("calc", "Rechner", Icons.Filled.Calculate, school = true),
    Feature("formulas", "Formeln", Icons.Filled.Functions, school = true),
)

fun subFor(route: String): String = when (route) {
    "stopwatch" -> if (SW.running) "läuft" else "bereit"
    "focus" -> if (Focus.running) "${Focus.phase} läuft" else "${Data.focusDone} Runden heute"
    "breathe" -> "${Data.breaths} Atemzüge heute"
    "water" -> "${Data.water} von ${Data.waterGoal} Gläsern"
    "habits" -> "${Data.habits.count { it }} von ${Data.HABITS.size} erledigt"
    "counter" -> "${Data.counter}"
    "decide" -> "Würfel, Münze, Ja/Nein"
    "world" -> "6 Städte"
    "light" -> "Weiß oder Rot"
    "battery" -> if (PhoneLink.pct < 0) "Galaxy" else "${PhoneLink.pct} %"
    "camera" -> "Vorschau, Zoom, Auslösen"
    "control" -> if (PhoneLink.school) "Schulmodus an" else "Licht, Ruhe, Musik"
    "calc" -> "wissenschaftlich"
    "formulas" -> "Mathe, Physik, Chemie"
    "findphone" -> if (PhoneLink.ringing) "klingelt" else "klingeln lassen"
    else -> ""
}

@Composable
fun Apps(open: (String) -> Unit) {
    ListScreen("Orbit") {
        item { SectionLabel("Mit dem Galaxy") }
        items(FEATURES.filter { it.phone }) { f -> AppChip(f.name, subFor(f.route), f.icon) { open(f.route) } }
        item { SectionLabel("Schule") }
        items(FEATURES.filter { it.school }) { f -> AppChip(f.name, subFor(f.route), f.icon) { open(f.route) } }
        item { SectionLabel("Am Handgelenk") }
        items(FEATURES.filter { !it.phone && !it.school }) { f -> AppChip(f.name, subFor(f.route), f.icon) { open(f.route) } }
    }
}

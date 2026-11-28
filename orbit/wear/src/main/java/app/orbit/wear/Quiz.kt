package app.orbit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.delay
import kotlin.random.Random

val CAPITALS = listOf(
    "Frankreich" to "Paris", "Italien" to "Rom", "Spanien" to "Madrid", "Portugal" to "Lissabon",
    "Österreich" to "Wien", "Schweiz" to "Bern", "Polen" to "Warschau", "Tschechien" to "Prag",
    "Ungarn" to "Budapest", "Niederlande" to "Amsterdam", "Belgien" to "Brüssel", "Dänemark" to "Kopenhagen",
    "Schweden" to "Stockholm", "Norwegen" to "Oslo", "Finnland" to "Helsinki", "Irland" to "Dublin",
    "Vereinigtes Königreich" to "London", "Griechenland" to "Athen", "Kroatien" to "Zagreb", "Rumänien" to "Bukarest",
    "Bulgarien" to "Sofia", "Slowakei" to "Bratislava", "Slowenien" to "Ljubljana", "Ukraine" to "Kiew",
    "Türkei" to "Ankara", "Russland" to "Moskau", "Island" to "Reykjavík", "Estland" to "Tallinn",
    "Lettland" to "Riga", "Litauen" to "Vilnius", "Serbien" to "Belgrad", "USA" to "Washington, D.C.",
    "Kanada" to "Ottawa", "Mexiko" to "Mexiko-Stadt", "Brasilien" to "Brasília", "Argentinien" to "Buenos Aires",
    "Australien" to "Canberra", "Japan" to "Tokio", "China" to "Peking", "Indien" to "Neu-Delhi",
    "Ägypten" to "Kairo", "Kenia" to "Nairobi",
)

data class Question(val q: String, val answers: List<String>, val right: Int)

/** Frage mit vier Antworten, Punktestand und Serie. */
@Composable
fun QuizScreen(title: String, gen: () -> Question) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf(gen()) }
    var picked by remember { mutableIntStateOf(-1) }
    var score by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(picked) {
        if (picked >= 0) {
            delay(if (picked == q.right) 650 else 1300)
            q = gen()
            picked = -1
        }
    }
    Screen(title) {
        Text("$score / $total" + if (streak >= 3) " · Serie $streak" else "", color = OC.Dim, fontSize = 11.sp)
        Text(q.q, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 0..1) {
                        val i = row * 2 + c
                        val bg = when {
                            picked < 0 -> OC.Bubble
                            i == q.right -> OC.Ok
                            i == picked -> OC.Crit
                            else -> OC.Bubble
                        }
                        Box(
                            Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp)).background(bg)
                                .clickable(enabled = picked < 0) {
                                    picked = i
                                    total++
                                    if (i == q.right) { score++; streak++; ctx.buzz(20) } else { streak = 0; ctx.buzz(120) }
                                }.padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                q.answers[i], color = if (picked >= 0 && (i == q.right || i == picked)) OC.OnLav else Color.White,
                                fontSize = if (q.answers[i].length > 10) 10.sp else 13.sp, textAlign = TextAlign.Center, maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun mathQuestion(): Question {
    val op = Random.nextInt(4)
    val (text, res) = when (op) {
        0 -> { val a = Random.nextInt(12, 99); val b = Random.nextInt(12, 99); "$a + $b" to a + b }
        1 -> { val a = Random.nextInt(30, 150); val b = Random.nextInt(5, a); "$a − $b" to a - b }
        2 -> { val a = Random.nextInt(3, 13); val b = Random.nextInt(3, 13); "$a × $b" to a * b }
        else -> { val b = Random.nextInt(2, 13); val r = Random.nextInt(2, 13); "${b * r} ÷ $b" to r }
    }
    val wrong = mutableSetOf<Int>()
    while (wrong.size < 3) {
        val w = res + listOf(-10, -2, -1, 1, 2, 10, -3, 3).random()
        if (w != res && w >= 0) wrong += w
    }
    val all = (wrong + res).shuffled()
    return Question("$text = ?", all.map { it.toString() }, all.indexOf(res))
}

private fun capitalQuestion(): Question {
    val (land, stadt) = CAPITALS.random()
    val others = CAPITALS.map { it.second }.filter { it != stadt }.shuffled().take(3)
    val all = (others + stadt).shuffled()
    return Question(land, all, all.indexOf(stadt))
}

@Composable
fun MathQuizScreen() = QuizScreen("Kopfrechnen") { mathQuestion() }

@Composable
fun CapitalsScreen() = QuizScreen("Hauptstädte") { capitalQuestion() }

package app.orbit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Text

/** Formelsammlung: Schulstoff Mathematik, Physik, Chemie. */
val FORMULAS: List<Pair<String, List<Pair<String, String>>>> = listOf(
    "Mathematik" to listOf(
        "1. Binomische Formel" to "(a + b)² = a² + 2ab + b²",
        "2. Binomische Formel" to "(a − b)² = a² − 2ab + b²",
        "3. Binomische Formel" to "(a + b)(a − b) = a² − b²",
        "Mitternachtsformel" to "x = (−b ± √(b² − 4ac)) / 2a",
        "pq-Formel" to "x = −p/2 ± √((p/2)² − q)",
        "Pythagoras" to "a² + b² = c²",
        "Sinus" to "sin α = Gegenkathete / Hypotenuse",
        "Kosinus" to "cos α = Ankathete / Hypotenuse",
        "Tangens" to "tan α = Gegenkathete / Ankathete",
        "Kreis" to "A = π r²   U = 2π r",
        "Kugel" to "V = 4/3 π r³   O = 4π r²",
        "Zylinder" to "V = π r² h",
        "Kegel" to "V = 1/3 π r² h",
        "Pyramide" to "V = 1/3 G h",
        "Steigung" to "m = (y₂ − y₁) / (x₂ − x₁)",
        "Gerade" to "y = m x + t",
        "Potenzen" to "aᵐ · aⁿ = aᵐ⁺ⁿ   (aᵐ)ⁿ = aᵐ·ⁿ",
        "Logarithmus" to "log_a(x) = ln x / ln a",
        "Ableitung Potenz" to "(xⁿ)′ = n · xⁿ⁻¹",
        "Produktregel" to "(u · v)′ = u′v + uv′",
        "Kettenregel" to "f(g(x))′ = f′(g(x)) · g′(x)",
        "Prozent" to "W = G · p / 100",
        "Zinseszins" to "Kₙ = K₀ · (1 + p/100)ⁿ",
    ),
    "Physik" to listOf(
        "Geschwindigkeit" to "v = s / t",
        "Beschleunigung" to "a = Δv / Δt",
        "Kraft" to "F = m · a",
        "Gewichtskraft" to "F_G = m · g   g ≈ 9,81 m/s²",
        "Dichte" to "ρ = m / V",
        "Druck" to "p = F / A",
        "Arbeit" to "W = F · s",
        "Leistung" to "P = W / t",
        "Kinetische Energie" to "E_kin = ½ m v²",
        "Lageenergie" to "E_pot = m · g · h",
        "Impuls" to "p = m · v",
        "Federkraft" to "F = D · s",
        "Ohmsches Gesetz" to "U = R · I",
        "Elektrische Leistung" to "P = U · I",
        "Reihenschaltung" to "R = R₁ + R₂",
        "Parallelschaltung" to "1/R = 1/R₁ + 1/R₂",
        "Wärme" to "Q = c · m · ΔT",
        "Welle" to "c = λ · f",
        "Lichtgeschwindigkeit" to "c ≈ 3,00 · 10⁸ m/s",
    ),
    "Chemie" to listOf(
        "Stoffmenge" to "n = m / M",
        "Konzentration" to "c = n / V",
        "Avogadro-Konstante" to "N_A ≈ 6,022 · 10²³ mol⁻¹",
        "Molares Volumen" to "V_m ≈ 22,4 L/mol (0 °C, 1013 hPa)",
        "Ideales Gas" to "p V = n R T   R ≈ 8,314 J/(mol·K)",
        "pH-Wert" to "pH = −log c(H₃O⁺)",
        "pH und pOH" to "pH + pOH = 14 (25 °C)",
        "Massenanteil" to "w = m(Stoff) / m(Gemisch)",
        "Molare Massen" to "H 1,008 · C 12,011 · N 14,007 · O 15,999 g/mol",
        "Weitere" to "Na 22,990 · S 32,06 · Cl 35,45 g/mol",
    ),
)

@Composable
fun FormulasScreen() {
    ListScreen("Formeln") {
        FORMULAS.forEach { (group, list) ->
            item { SectionLabel(group) }
            items(list) { (name, f) ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(OC.Bubble).padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Text(name, color = OC.Dim, fontSize = 11.sp)
                    Text(f, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

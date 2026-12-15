package app.orbit.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState

/*
 * Redox-Lernkarten 1/7 bis 7/7, nach KARTEN.md.
 * Alle Maße sind in Pixeln der 450×450-Vorlage angegeben und werden auf die
 * echte Bildschirmgröße umgerechnet. Der Inhalt bleibt in der Mitte (330 breit),
 * damit auf dem runden Bildschirm nichts abgeschnitten wird.
 */

private val R_BG = Color(0xFF0B0C0F)
private val R_OX = Color(0xFFFDBA74)
private val R_OXBG = Color(0xFF3A2416)
private val R_OXTXT = Color(0xFFF3E3D3)
private val R_RED = Color(0xFF93B4FF)
private val R_REDBG = Color(0xFF16223F)
private val R_REDTXT = Color(0xFFDCE6FF)
private val R_GREY = Color(0xFF1C1D21)
private val R_HEAD = Color(0xFF8A8F98)
private val R_SUB = Color(0xFFC3C7CE)
private val R_FOOT = Color(0xFFA8ADB5)

/** Umrechnung Vorlage → Bildschirm. Schriftgröße folgt dem Bildschirm, nicht der Systemschrift, damit alles passt. */
private class RK(val u: Float, val den: Density) {
    fun d(n: Number): Dp = (n.toFloat() * u).dp
    fun s(n: Number): TextUnit = with(den) { (n.toFloat() * u).dp.toSp() }
}

@Composable
fun RedoxScreen() {
    KeepScreenOn()
    val state = rememberPagerState(pageCount = { 7 })
    BoxWithConstraints(Modifier.fillMaxSize().background(R_BG)) {
        val k = RK(minOf(maxWidth, maxHeight).value / 450f, LocalDensity.current)
        HorizontalPager(state = state, modifier = Modifier.fillMaxSize()) { p ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(k.d(330)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    when (p) {
                        0 -> Card1(k)
                        1 -> Card2(k)
                        2 -> Card3(k)
                        3 -> Card4(k)
                        4 -> Card5(k)
                        5 -> Card6(k)
                        else -> Card7(k)
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = k.d(30)),
            horizontalArrangement = Arrangement.spacedBy(k.d(7)),
        ) {
            repeat(7) { i ->
                val on = i == state.currentPage
                Box(
                    Modifier.size(if (on) k.d(10) else k.d(7)).clip(CircleShape)
                        .background(if (on) Color.White else Color(0xFF3A3D44))
                        .align(Alignment.CenterVertically)
                )
            }
        }
    }
}

// ---------- Bausteine ----------

@Composable
private fun RT(
    k: RK, text: AnnotatedString, size: Number, color: Color,
    bold: Boolean = false, mono: Boolean = false, align: TextAlign = TextAlign.Center,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = k.s(size),
            lineHeight = k.s(size.toFloat() * 1.22f),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            textAlign = align,
        ),
    )
}

@Composable
private fun RT(
    k: RK, text: String, size: Number, color: Color,
    bold: Boolean = false, mono: Boolean = false, align: TextAlign = TextAlign.Center,
    modifier: Modifier = Modifier,
) = RT(k, AnnotatedString(text), size, color, bold, mono, align, modifier)

@Composable
private fun Head(k: RK, t: String) {
    BasicText(
        t,
        style = TextStyle(
            color = R_HEAD, fontSize = k.s(14), fontWeight = FontWeight.Bold,
            letterSpacing = k.s(1.6f), textAlign = TextAlign.Center,
        ),
    )
    Gap(k, 12)
}

@Composable
private fun Gap(k: RK, n: Number) = Spacer(Modifier.height(k.d(n)))

@Composable
private fun Box1(k: RK, bg: Color, vpad: Number = 10, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(k.d(14))).background(bg)
            .padding(horizontal = k.d(12), vertical = k.d(vpad)),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun RowBox(k: RK, bg: Color, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(k.d(12))).background(bg)
            .padding(horizontal = k.d(13), vertical = k.d(8)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Färbt "Ox" orange und "Red" blau, Rest in [base]. */
private fun oxRed(s: String, base: Color): AnnotatedString = buildAnnotatedString {
    val rx = Regex("\\bOx\\b|\\bRed\\b")
    var i = 0
    for (m in rx.findAll(s)) {
        withStyle(SpanStyle(color = base)) { append(s.substring(i, m.range.first)) }
        withStyle(SpanStyle(color = if (m.value == "Ox") R_OX else R_RED)) { append(m.value) }
        i = m.range.last + 1
    }
    withStyle(SpanStyle(color = base)) { append(s.substring(i)) }
}

// ---------- Karten ----------

@Composable
private fun Card1(k: RK) {
    Head(k, "REDOX · 1/7")
    Box1(k, R_OXBG) {
        RT(k, "Oxidation", 26, R_OX, bold = true)
        RT(k, "e⁻ abgeben · Ladung ↑", 18, R_OXTXT)
    }
    Gap(k, 12)
    Box1(k, R_REDBG) {
        RT(k, "Reduktion", 26, R_RED, bold = true)
        RT(k, "e⁻ aufnehmen · Ladung ↓", 18, R_REDTXT)
    }
    Gap(k, 12)
    RT(k, "Ox: e⁻ rechts · Red: e⁻ links", 15, R_FOOT)
}

@Composable
private fun Card2(k: RK) {
    Head(k, "PERIODENSYSTEM · 2/7")
    Row(verticalAlignment = Alignment.Top) {
        RT(k, "I II III", 21, R_OX, bold = true, mono = true, modifier = Modifier.padding(top = k.d(6)))
        Column(Modifier.padding(horizontal = k.d(10)), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(k.d(3)).height(k.d(38)).background(Color.White))
            RT(k, "IV", 13, R_HEAD, bold = true, mono = true)
        }
        RT(k, "V VI VII", 21, R_RED, bold = true, mono = true, modifier = Modifier.padding(top = k.d(6)))
    }
    Gap(k, 8)
    Box1(k, R_GREY, vpad = 9) {
        RT(k, "Salzbildung", 14, R_HEAD)
        RT(k, oxRed("links Ox · rechts Red", Color.White), 20, Color.White, bold = true)
    }
    Gap(k, 12)
    Box1(k, R_GREY, vpad = 9) {
        RT(k, "Elektrolyse", 14, R_HEAD)
        RT(k, oxRed("links Red · rechts Ox", Color.White), 20, Color.White, bold = true)
    }
    Gap(k, 12)
    RT(k, "Salzbildung: links gibt, rechts nimmt", 15, R_SUB)
}

@Composable
private fun ChargeRow(k: RK, items: List<Pair<String, String>>, bg: Color, fg: Color, label: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(k.d(8))) {
        items.forEach { (roman, q) ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(k.d(10))).background(bg).padding(vertical = k.d(5)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RT(k, roman, 13, label, bold = true, mono = true)
                RT(k, q, 21, fg, bold = true, mono = true)
            }
        }
    }
}

@Composable
private fun Card3(k: RK) {
    Head(k, "LADUNGEN · 3/7")
    ChargeRow(k, listOf("I" to "1+", "II" to "2+", "III" to "3+"), R_OXBG, R_OX, Color(0xFFD9C3AE))
    Gap(k, 7)
    ChargeRow(k, listOf("V" to "3−", "VI" to "2−", "VII" to "1−"), R_REDBG, R_RED, Color(0xFFC3CEEA))
    Gap(k, 16)
    RT(k, "Immer zu zweit:", 16, R_SUB)
    Gap(k, 12)
    RT(k, "H₂ N₂ O₂ F₂", 19, Color.White, bold = true, mono = true)
    RT(k, "Cl₂ Br₂ I₂", 19, Color.White, bold = true, mono = true)
}

@Composable
private fun ElemRow(k: RK, els: List<String>, from: Color, to: Color, fg: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(k.d(6))) {
        els.forEachIndexed { i, e ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(k.d(8)))
                    .background(lerp(from, to, i / (els.size - 1f))).padding(vertical = k.d(8)),
                contentAlignment = Alignment.Center,
            ) { RT(k, e, 17, fg, bold = true, mono = true) }
        }
    }
}

@Composable
private fun Card4(k: RK) {
    Head(k, "REDOXREIHE · 4/7")
    RT(k, "unedel · gibt gern e⁻ ab", 16, R_OX, bold = true)
    Gap(k, 9)
    ElemRow(k, listOf("Li", "Ca", "Mg", "Al", "Zn", "Fe"), Color(0xFF6A3518), Color(0xFF2E2119), Color(0xFFF6E2CF))
    Gap(k, 6)
    ElemRow(k, listOf("Sn", "Pb", "Cu", "Ag", "Pt", "Au"), Color(0xFF1F2534), Color(0xFF1C3A6B), Color(0xFFE3EAFF))
    Gap(k, 9)
    RT(k, "edel · Ion nimmt gern e⁻ auf", 16, R_RED, bold = true)
    Gap(k, 12)
    RT(k, "e⁻ fließen nur unedel → edel", 15, R_SUB)
}

@Composable
private fun Card5(k: RK) {
    Head(k, "METALL IN LÖSUNG · 5/7")
    RT(k, "Festes Metall unedler?\nDann läuft es.", 22, Color.White, bold = true)
    Gap(k, 12)
    RowBox(k, Color(0xFF173323)) {
        RT(k, "Fe in Cu-Lösung", 16, Color(0xFFE6F4EA), align = TextAlign.Start, modifier = Modifier.weight(1f))
        RT(k, "läuft", 16, Color(0xFF6EE7A0), bold = true)
    }
    Gap(k, 10)
    RowBox(k, Color(0xFF3A1A1A)) {
        RT(k, "Cu in Fe-Lösung", 16, Color(0xFFF6E3E3), align = TextAlign.Start, modifier = Modifier.weight(1f))
        RT(k, "nicht", 16, Color(0xFFFCA5A5), bold = true)
    }
    Gap(k, 12)
    RT(k, oxRed("Atom → Ox · Ion → Red", R_SUB), 15, R_SUB)
}

@Composable
private fun Card6(k: RK) {
    Head(k, "ELEKTROLYSE · 6/7")
    Box1(k, R_REDBG) {
        RT(k, "Minuspol = Kathode", 21, R_RED, bold = true)
        RT(k, "Plus-Ionen · Red", 16, R_REDTXT)
        RT(k, "Metall entsteht", 16, R_REDTXT)
    }
    Gap(k, 12)
    Box1(k, R_OXBG) {
        RT(k, "Pluspol = Anode", 21, R_OX, bold = true)
        RT(k, "Minus-Ionen · Ox", 16, R_OXTXT)
        RT(k, "Nichtmetall entsteht", 16, R_OXTXT)
    }
    Gap(k, 12)
    RT(k, "Gegensätze ziehen sich an", 15, R_SUB)
}

@Composable
private fun Card7(k: RK) {
    Head(k, "RECHENWEG · 7/7")
    RowBox(k, R_OXBG) {
        RT(k, "Al → Al³⁺ + 3e⁻", 16, R_OXTXT, bold = true, mono = true, align = TextAlign.Start, modifier = Modifier.weight(1f))
        RT(k, "·2", 16, R_OX, bold = true, mono = true)
    }
    Gap(k, 8)
    RowBox(k, R_REDBG) {
        RT(k, "Cl₂ + 2e⁻ → 2Cl⁻", 16, R_REDTXT, bold = true, mono = true, align = TextAlign.Start, modifier = Modifier.weight(1f))
        RT(k, "·3", 16, R_RED, bold = true, mono = true)
    }
    Gap(k, 10)
    RT(k, "kgV von 3 und 2 = 6 e⁻", 15, R_SUB)
    Gap(k, 10)
    Box1(k, Color(0xFFF2F2EF), vpad = 9) {
        RT(k, "2Al + 3Cl₂ → 2AlCl₃", 19, Color(0xFF141414), bold = true, mono = true)
    }
    Gap(k, 12)
    RT(k, "e⁻ streichen · Salz schreiben", 15, R_SUB)
}

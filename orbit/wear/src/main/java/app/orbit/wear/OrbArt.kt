package app.orbit.wear

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.wear.compose.material3.Icon
import kotlin.math.roundToInt
import kotlin.math.sin

/** Farben einer Glas-Kugel: hell → mittel → dunkel → Rand, dazu Schein und Symbolfarbe. */
class OrbPal(val c0: Color, val c1: Color, val c2: Color, val c3: Color, val glow: Color, val ink: Color)

object Orb {
    val Sky = OrbPal(Color(0xFFE6F4FF), Color(0xFF8CCBFF), Color(0xFF3E8EF0), Color(0xFF163F8C), Color(0xFF6CB8FF), Color(0xFF06152B))
    val Pearl = OrbPal(Color(0xFFFFFFFF), Color(0xFFF4F3EF), Color(0xFFCFCBC0), Color(0xFF8E897D), Color(0x66F4F3EF), Color(0xFF141414))
    val Iris = OrbPal(Color(0xFFF6EEFF), Color(0xFFC9B4FF), Color(0xFF8C6CF0), Color(0xFF4A2FA6), Color(0xFFB794FF), Color(0xFF170A3A))
    val Amber = OrbPal(Color(0xFFFFF6D6), Color(0xFFFFD24A), Color(0xFFD99A00), Color(0xFF7A5200), Color(0xFFFFD24A), Color(0xFF2E2000))
    val Rose = OrbPal(Color(0xFFFFE6EF), Color(0xFFFF8FB3), Color(0xFFD9507E), Color(0xFF7A1F3E), Color(0xFFFF8FB3), Color(0xFF3A0B1E))
    val Mint = OrbPal(Color(0xFFE6FFF4), Color(0xFF7BEFC1), Color(0xFF22B98A), Color(0xFF0B5E45), Color(0xFF4FE0A8), Color(0xFF03241A))
    val Glass = OrbPal(Color(0x33FFFFFF), Color(0x1AFFFFFF), Color(0x0FFFFFFF), Color(0x08FFFFFF), Color(0x00000000), Color.White)

    /** Kategorie → Kugelfarbe. */
    fun forCat(cat: Int) = when (cat) {
        0 -> Sky
        1 -> Pearl
        2 -> Iris
        4 -> Amber
        5 -> Rose
        6 -> Mint
        else -> Pearl
    }
    val all = listOf(Sky, Pearl, Iris, Amber, Rose, Mint)

    val Mist = Color(0xFF7F93AD)
    val Line = Color(0x14FFFFFF)
    val Coral = Color(0xFFFF7A8A)
    val Gold = Color(0xFFFFC857)
    val Violet = Color(0xFFB794FF)
    val Pink = Color(0xFFFF8FB3)
    val Blue = Color(0xFF8CCBFF)
    val Ring = listOf(Blue, Violet, Pink)
}

/** Zeichnet eine Kugel mit Schein, Lichtreflex und Schatten. */
fun DrawScope.drawOrb(p: OrbPal, c: Offset, r: Float, glow: Boolean = true) {
    if (glow && p.glow.alpha > 0f) {
        drawCircle(Brush.radialGradient(listOf(p.glow.copy(alpha = p.glow.alpha * 0.55f), Color.Transparent), c, r * 1.6f), r * 1.6f, c)
    }
    drawCircle(
        Brush.radialGradient(0f to p.c0, 0.26f to p.c1, 0.64f to p.c2, 1f to p.c3, center = Offset(c.x - r * 0.32f, c.y - r * 0.44f), radius = r * 1.55f),
        r, c,
    )
    drawCircle(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.22f)), c.y, c.y + r), r, c)
    drawOval(
        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.75f), Color.Transparent), Offset(c.x - r * 0.12f, c.y - r * 0.55f), r * 0.5f),
        topLeft = Offset(c.x - r * 0.62f, c.y - r * 0.85f), size = Size(r * 0.95f, r * 0.6f),
    )
}

/** Vorgezeichnete Kugel als Bild: beim Scrollen nur noch einsetzen, nicht neu berechnen. */
fun orbBitmap(p: OrbPal, diameter: Int, density: Density): ImageBitmap {
    val pad = (diameter * 0.32f).roundToInt()
    val s = diameter + pad * 2
    val bmp = ImageBitmap(s, s)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bmp), Size(s.toFloat(), s.toFloat())) {
        drawOrb(p, Offset(s / 2f, s / 2f), diameter / 2f)
    }
    return bmp
}

/** Setzt eine vorgezeichnete Kugel mittig auf (cx, cy) mit Maßstab. */
fun DrawScope.placeOrb(bmp: ImageBitmap, cx: Float, cy: Float, scale: Float, alpha: Float) {
    val w = (bmp.width * scale).roundToInt().coerceAtLeast(1)
    drawImage(
        bmp, srcOffset = IntOffset.Zero, srcSize = IntSize(bmp.width, bmp.height),
        dstOffset = IntOffset((cx - w / 2f).roundToInt(), (cy - w / 2f).roundToInt()), dstSize = IntSize(w, w),
        alpha = alpha, filterQuality = FilterQuality.Low,
    )
}

/** Hintergrund: Schwarz mit blauem Nebel oben und funkelnden Sternen. */
@Composable
fun OrbitSpace(modifier: Modifier = Modifier, glowTop: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val stars = remember {
        val r = java.util.Random(7)
        List(28) { floatArrayOf(0.05f + r.nextFloat() * 0.9f, 0.05f + r.nextFloat() * 0.9f, r.nextFloat() * 6.28f, if (r.nextFloat() < 0.2f) 1.6f else 1f) }
    }
    val t by rememberInfiniteTransition(label = "sterne").animateFloat(0f, 6.283f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "t")
    Box(
        modifier.fillMaxSize().background(Color.Black).drawBehind {
            val c = if (glowTop) Offset(size.width / 2f, -size.height * 0.08f) else Offset(size.width / 2f, size.height / 2f)
            drawRect(Brush.radialGradient(0f to Color(0xFF17304F), 0.46f to Color(0xFF070B14), 0.72f to Color.Black, center = c, radius = size.height))
            stars.forEach { s -> drawCircle(Color.White.copy(alpha = 0.12f + 0.7f * ((sin(t + s[2]) + 1f) / 2f)), s[3] * density, Offset(s[0] * size.width, s[1] * size.height)) }
        },
        content = content,
    )
}

/** Kugel mit Symbol als Baustein für Listen und Knöpfe. */
@Composable
fun OrbIcon(p: OrbPal, icon: ImageVector, size: Dp, modifier: Modifier = Modifier, glow: Boolean = true) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawOrb(p, center, this.size.minDimension / 2f, glow) }
        Icon(icon, contentDescription = null, tint = p.ink, modifier = Modifier.padding(size * 0.27f).fillMaxSize())
    }
}


package cl.negociospyme.probaby.ui.components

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Motif
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Fondo suave con degradado y motivos del tema elegido (o cielo nocturno). */
@Composable
fun BabyBackground(modifier: Modifier = Modifier, dense: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    val t = rememberInfiniteTransition(label = "bg")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "p")
    val items = remember(look.theme, dense) {
        val r = Random(look.theme.ordinal * 31 + 7)
        List(if (dense) 14 else 9) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
    }
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(look.bgTop, look.bgBottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            if (look.night) drawNightSky(items, phase) else drawMotifs(look.theme.motif, items, phase, look.theme.primarySoft, look.theme.accent)
        }
        content()
    }
}

private fun DrawScope.drawNightSky(items: List<Triple<Float, Float, Float>>, phase: Float) {
    val w = size.width; val h = size.height
    // Luna
    // Luna suave y discreta para no competir con el contenido.
    val mc = Offset(w * 0.9f, h * 0.17f); val mr = w * 0.045f
    drawCircle(Color(0xFFFFF1C7).copy(alpha = 0.05f), mr * 2f, mc)
    drawCircle(Color(0xFFFFF1C7).copy(alpha = 0.3f), mr, mc)
    drawCircle(Color(0xFF1A2249), mr * 0.85f, Offset(mc.x + mr * 0.45f, mc.y - mr * 0.25f))
    items.forEachIndexed { i, (x, y, z) ->
        val tw = 0.45f + 0.55f * ((sin(phase * 2 + i) + 1) / 2)
        drawStar(Offset(x * w, y * h * 0.9f), w * (0.008f + z * 0.014f), Color(0xFFFFF1C7).copy(alpha = tw * 0.4f))
    }
}

private fun DrawScope.drawMotifs(motif: Motif, items: List<Triple<Float, Float, Float>>, phase: Float, soft: Color, accent: Color) {
    val w = size.width; val h = size.height
    items.forEachIndexed { i, (x, y, z) ->
        val c = Offset(x * w, y * h + sin(phase + i) * w * 0.012f)
        val r = w * (0.035f + z * 0.04f)
        val a = 0.35f + z * 0.25f
        when (motif) {
            Motif.CLOUDS -> if (i % 3 == 0) drawStar(c, r * 0.5f, accent.copy(alpha = a * 0.6f)) else drawCloud(c, r, Color.White.copy(alpha = 0.75f))
            Motif.BEARS -> if (i % 3 == 0) drawHeart(c, r * 0.45f, accent.copy(alpha = a * 0.5f)) else drawBearFace(c, r * 0.6f, soft.copy(alpha = a + 0.2f))
            Motif.BUNNIES -> if (i % 3 == 0) drawCarrotDot(c, r * 0.35f, accent.copy(alpha = a * 0.5f)) else drawBunny(c, r * 0.6f, soft.copy(alpha = a + 0.25f))
            Motif.DINOS -> if (i % 2 == 0) drawEgg(c, r * 0.6f, soft.copy(alpha = a + 0.25f), accent.copy(alpha = a)) else drawFootprint(c, r * 0.45f, soft.copy(alpha = a + 0.3f))
            Motif.FOREST -> if (i % 2 == 0) drawPine(c, r * 0.8f, soft.copy(alpha = a + 0.3f)) else drawMushroom(c, r * 0.5f, accent.copy(alpha = a * 0.6f))
            Motif.SPACE -> if (i % 3 == 0) drawPlanet(c, r * 0.5f, soft.copy(alpha = a + 0.3f), accent.copy(alpha = a)) else drawStar(c, r * 0.35f, accent.copy(alpha = a * 0.55f))
        }
    }
}

fun DrawScope.drawStar(c: Offset, r: Float, color: Color) {
    val p = Path()
    for (k in 0 until 10) {
        val ang = -PI / 2 + k * PI / 5
        val rr = if (k % 2 == 0) r else r * 0.45f
        val px = c.x + (cos(ang) * rr).toFloat(); val py = c.y + (sin(ang) * rr).toFloat()
        if (k == 0) p.moveTo(px, py) else p.lineTo(px, py)
    }
    p.close()
    drawPath(p, color)
}

fun DrawScope.drawCloud(c: Offset, r: Float, color: Color) {
    drawCircle(color, r * 0.55f, Offset(c.x - r * 0.55f, c.y + r * 0.1f))
    drawCircle(color, r * 0.75f, Offset(c.x, c.y - r * 0.1f))
    drawCircle(color, r * 0.55f, Offset(c.x + r * 0.6f, c.y + r * 0.12f))
    drawRect(color, Offset(c.x - r * 0.55f, c.y + r * 0.1f), Size(r * 1.15f, r * 0.55f))
}

private fun DrawScope.drawBearFace(c: Offset, r: Float, color: Color) {
    drawCircle(color, r * 0.38f, Offset(c.x - r * 0.62f, c.y - r * 0.62f))
    drawCircle(color, r * 0.38f, Offset(c.x + r * 0.62f, c.y - r * 0.62f))
    drawCircle(color, r, c)
}

private fun DrawScope.drawBunny(c: Offset, r: Float, color: Color) {
    drawOval(color, Offset(c.x - r * 0.55f, c.y - r * 2f), Size(r * 0.42f, r * 1.4f))
    drawOval(color, Offset(c.x + r * 0.13f, c.y - r * 2f), Size(r * 0.42f, r * 1.4f))
    drawCircle(color, r, c)
}

private fun DrawScope.drawCarrotDot(c: Offset, r: Float, color: Color) = drawCircle(color, r, c)

private fun DrawScope.drawEgg(c: Offset, r: Float, color: Color, spot: Color) {
    drawOval(color, Offset(c.x - r * 0.75f, c.y - r), Size(r * 1.5f, r * 2f))
    drawCircle(spot, r * 0.18f, Offset(c.x - r * 0.2f, c.y - r * 0.3f))
    drawCircle(spot, r * 0.12f, Offset(c.x + r * 0.3f, c.y + r * 0.25f))
}

private fun DrawScope.drawFootprint(c: Offset, r: Float, color: Color) {
    drawOval(color, Offset(c.x - r * 0.6f, c.y - r * 0.2f), Size(r * 1.2f, r * 1.1f))
    for (k in -1..1) drawOval(color, Offset(c.x + k * r * 0.55f - r * 0.18f, c.y - r * 0.95f + kotlin.math.abs(k) * r * 0.2f), Size(r * 0.36f, r * 0.6f))
}

private fun DrawScope.drawPine(c: Offset, r: Float, color: Color) {
    for (k in 0..2) {
        val top = c.y - r + k * r * 0.45f
        val half = r * (0.4f + k * 0.18f)
        drawPath(Path().apply { moveTo(c.x, top); lineTo(c.x - half, top + r * 0.6f); lineTo(c.x + half, top + r * 0.6f); close() }, color)
    }
    drawRect(color, Offset(c.x - r * 0.1f, c.y + r * 0.5f), Size(r * 0.2f, r * 0.3f))
}

private fun DrawScope.drawMushroom(c: Offset, r: Float, color: Color) {
    drawArc(color, 180f, 180f, true, Offset(c.x - r, c.y - r), Size(r * 2, r * 2))
    drawRect(color.copy(alpha = color.alpha * 0.6f), Offset(c.x - r * 0.3f, c.y), Size(r * 0.6f, r * 0.8f))
}

private fun DrawScope.drawPlanet(c: Offset, r: Float, color: Color, ring: Color) {
    drawCircle(color, r, c)
    rotate(-20f, pivot = c) {
        drawOval(ring, Offset(c.x - r * 1.7f, c.y - r * 0.35f), Size(r * 3.4f, r * 0.7f), style = Stroke(width = r * 0.18f))
    }
}

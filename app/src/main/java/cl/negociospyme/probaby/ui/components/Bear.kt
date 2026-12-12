package cl.negociospyme.probaby.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class BearMood { HAPPY, SLEEPING, WORRIED, WAVING, LOVE, LISTENING }

private val Fur = Color(0xFFD8AE86)
private val FurDark = Color(0xFFC0916A)
private val Muzzle = Color(0xFFF7E3CC)
private val Inner = Color(0xFFF6BFCB)
private val Ink = Color(0xFF4A3B3A)
private val Blush = Color(0xFFF59FB4)

/** Osito Pipo, la mascota de ProBaby. Dibujado en vectores y animado. */
@Composable
fun Bear(mood: BearMood, modifier: Modifier = Modifier, size: Dp = 160.dp) {
    val t = rememberInfiniteTransition(label = "bear")
    val breathe by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val blink by t.animateFloat(1f, 1f, infiniteRepeatable(keyframes {
        durationMillis = 4200
        1f at 0; 1f at 3900; 0.1f at 4020; 1f at 4200
    }), label = "k")
    val wave by t.animateFloat(-18f, 22f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "w")
    val float by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)), label = "z")

    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val bob = if (mood == BearMood.SLEEPING) breathe * s * 0.012f else -breathe * s * 0.02f
        translate(top = bob) { drawBear(s, mood, blink, wave) }
        if (mood == BearMood.SLEEPING) drawZs(s, float)
        if (mood == BearMood.LOVE) drawHeart(Offset(s * 0.8f, s * 0.18f - float * s * 0.1f), s * 0.07f, Blush.copy(alpha = 1f - float * 0.6f))
        if (mood == BearMood.LISTENING) drawWaves(s, float)
    }
}

private fun DrawScope.drawBear(s: Float, mood: BearMood, blink: Float, wave: Float) {
    val cx = s / 2
    // Cuerpo
    drawOval(FurDark, Offset(cx - s * 0.27f, s * 0.6f), Size(s * 0.54f, s * 0.42f))
    drawOval(Muzzle, Offset(cx - s * 0.16f, s * 0.68f), Size(s * 0.32f, s * 0.28f))
    // Patita izquierda
    drawOval(Fur, Offset(cx - s * 0.33f, s * 0.70f), Size(s * 0.16f, s * 0.13f))
    // Patita derecha (saluda)
    if (mood == BearMood.WAVING) {
        rotate(wave, pivot = Offset(cx + s * 0.25f, s * 0.70f)) {
            drawOval(Fur, Offset(cx + s * 0.2f, s * 0.46f), Size(s * 0.14f, s * 0.24f))
            drawCircle(Inner, s * 0.03f, Offset(cx + s * 0.27f, s * 0.5f))
        }
    } else {
        drawOval(Fur, Offset(cx + s * 0.17f, s * 0.70f), Size(s * 0.16f, s * 0.13f))
    }
    // Orejas
    for (side in listOf(-1f, 1f)) {
        val ex = cx + side * s * 0.27f
        drawCircle(Fur, s * 0.12f, Offset(ex, s * 0.17f))
        drawCircle(Inner, s * 0.065f, Offset(ex, s * 0.18f))
    }
    // Cabeza
    drawOval(Fur, Offset(cx - s * 0.36f, s * 0.08f), Size(s * 0.72f, s * 0.6f))
    // Hocico
    drawOval(Muzzle, Offset(cx - s * 0.15f, s * 0.38f), Size(s * 0.3f, s * 0.21f))
    // Nariz
    drawOval(Ink, Offset(cx - s * 0.05f, s * 0.41f), Size(s * 0.1f, s * 0.065f))
    drawOval(Color.White.copy(alpha = 0.5f), Offset(cx - s * 0.025f, s * 0.418f), Size(s * 0.03f, s * 0.015f))
    // Mejillas
    drawOval(Blush.copy(alpha = 0.55f), Offset(cx - s * 0.3f, s * 0.42f), Size(s * 0.11f, s * 0.06f))
    drawOval(Blush.copy(alpha = 0.55f), Offset(cx + s * 0.19f, s * 0.42f), Size(s * 0.11f, s * 0.06f))
    // Ojos
    val eyeY = s * 0.33f
    val stroke = Stroke(width = s * 0.022f, cap = StrokeCap.Round)
    for (side in listOf(-1f, 1f)) {
        val ex = cx + side * s * 0.14f
        when {
            mood == BearMood.SLEEPING -> drawArc(Ink, 20f, 140f, false, Offset(ex - s * 0.045f, eyeY - s * 0.04f), Size(s * 0.09f, s * 0.06f), style = stroke)
            mood == BearMood.LOVE -> drawHeart(Offset(ex, eyeY), s * 0.035f, Color(0xFFE5677F))
            mood == BearMood.HAPPY || mood == BearMood.WAVING -> if (blink < 0.5f)
                drawLine(Ink, Offset(ex - s * 0.035f, eyeY), Offset(ex + s * 0.035f, eyeY), stroke.width, StrokeCap.Round)
                else drawArc(Ink, 200f, 140f, false, Offset(ex - s * 0.045f, eyeY - s * 0.025f), Size(s * 0.09f, s * 0.07f), style = stroke)
            else -> {
                val h = s * 0.075f * blink
                drawOval(Ink, Offset(ex - s * 0.032f, eyeY - h / 2), Size(s * 0.064f, h.coerceAtLeast(s * 0.008f)))
                if (blink > 0.6f) drawCircle(Color.White, s * 0.012f, Offset(ex + s * 0.01f, eyeY - h * 0.2f))
            }
        }
    }
    // Cejas preocupadas
    if (mood == BearMood.WORRIED) {
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * s * 0.14f
            drawLine(Ink, Offset(ex - side * s * 0.05f, eyeY - s * 0.085f), Offset(ex + side * s * 0.03f, eyeY - s * 0.06f), s * 0.016f, StrokeCap.Round)
        }
    }
    // Boca
    val mouthTop = s * 0.48f
    when (mood) {
        BearMood.WORRIED -> drawArc(Ink, 200f, 140f, false, Offset(cx - s * 0.05f, mouthTop + s * 0.01f), Size(s * 0.1f, s * 0.06f), style = stroke)
        BearMood.SLEEPING -> drawOval(Ink.copy(alpha = 0.8f), Offset(cx - s * 0.018f, mouthTop + s * 0.01f), Size(s * 0.036f, s * 0.03f))
        BearMood.LISTENING -> drawOval(Ink, Offset(cx - s * 0.025f, mouthTop), Size(s * 0.05f, s * 0.045f))
        else -> {
            drawArc(Ink, 0f, 180f, false, Offset(cx - s * 0.07f, mouthTop - s * 0.03f), Size(s * 0.07f, s * 0.05f), style = stroke)
            drawArc(Ink, 0f, 180f, false, Offset(cx, mouthTop - s * 0.03f), Size(s * 0.07f, s * 0.05f), style = stroke)
        }
    }
    // Moño
    val bowY = s * 0.6f
    drawPath(Path().apply { moveTo(cx, bowY); lineTo(cx - s * 0.09f, bowY - s * 0.045f); lineTo(cx - s * 0.09f, bowY + s * 0.045f); close() }, Color(0xFF9DCBEA))
    drawPath(Path().apply { moveTo(cx, bowY); lineTo(cx + s * 0.09f, bowY - s * 0.045f); lineTo(cx + s * 0.09f, bowY + s * 0.045f); close() }, Color(0xFF9DCBEA))
    drawCircle(Color(0xFF7DB6DD), s * 0.025f, Offset(cx, bowY))
}

private fun DrawScope.drawZs(s: Float, p: Float) {
    for (i in 0..2) {
        val ph = (p + i / 3f) % 1f
        val x = s * (0.72f + ph * 0.18f)
        val y = s * (0.22f - ph * 0.2f)
        val z = s * (0.035f + ph * 0.03f)
        val c = Color(0xFF8C9BD9).copy(alpha = 1f - ph)
        val path = Path().apply { moveTo(x, y); lineTo(x + z, y); lineTo(x, y + z); lineTo(x + z, y + z) }
        drawPath(path, c, style = Stroke(width = s * 0.012f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawWaves(s: Float, p: Float) {
    for (i in 0..1) {
        val r = s * (0.1f + ((p + i * 0.5f) % 1f) * 0.12f)
        val a = 1f - ((p + i * 0.5f) % 1f)
        drawArc(Color(0xFF8C9BD9).copy(alpha = a), -50f, 100f, false, Offset(s * 0.86f - r, s * 0.28f - r), Size(r * 2, r * 2), style = Stroke(s * 0.014f, cap = StrokeCap.Round))
    }
}

fun DrawScope.drawHeart(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + r * 0.9f)
        cubicTo(c.x - r * 1.6f, c.y - r * 0.2f, c.x - r * 0.6f, c.y - r * 1.3f, c.x, c.y - r * 0.4f)
        cubicTo(c.x + r * 0.6f, c.y - r * 1.3f, c.x + r * 1.6f, c.y - r * 0.2f, c.x, c.y + r * 0.9f)
        close()
    }
    drawPath(p, color)
}

@Suppress("unused")
private fun DrawScope.roundRect(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r, r))

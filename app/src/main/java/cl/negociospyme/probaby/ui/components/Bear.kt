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
import androidx.compose.ui.graphics.Brush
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

private val Fur = Color(0xFFD9A97C)
private val FurLight = Color(0xFFEDC9A2)
private val FurDark = Color(0xFFB98559)
private val Outline = Color(0xFF9A6B47)
private val Cream = Color(0xFFFBEBD8)
private val CreamShade = Color(0xFFEFD4B6)
private val Inner = Color(0xFFF7B9C8)
private val InnerDeep = Color(0xFFEE9DB2)
private val Ink = Color(0xFF3B2C2B)
private val Blush = Color(0xFFF59FB4)
private val Bow = Color(0xFF9CCFEF)
private val BowDeep = Color(0xFF6FAFDB)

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
        // Sombra en el suelo
        val shadowW = s * (0.5f - breathe * 0.03f)
        drawOval(Color.Black.copy(alpha = 0.12f), Offset(s * 0.5f - shadowW / 2, s * 0.93f), Size(shadowW, s * 0.055f))
        val bob = if (mood == BearMood.SLEEPING) breathe * s * 0.01f else -breathe * s * 0.018f
        translate(top = bob) { drawBear(s, mood, blink, wave, breathe) }
        if (mood == BearMood.SLEEPING) drawZs(s, float)
        if (mood == BearMood.LOVE) drawHeart(Offset(s * 0.82f, s * 0.16f - float * s * 0.1f), s * 0.07f, Blush.copy(alpha = 1f - float * 0.6f))
        if (mood == BearMood.LISTENING) drawWaves(s, float)
    }
}

private fun DrawScope.oval(color: Color, cx: Float, cy: Float, w: Float, h: Float) =
    drawOval(color, Offset(cx - w / 2, cy - h / 2), Size(w, h))

/** Óvalo con volumen: luz arriba a la izquierda, sombra abajo, y un contorno suave. */
private fun DrawScope.shaded(base: Color, light: Color, dark: Color, cx: Float, cy: Float, w: Float, h: Float, outline: Boolean = true) {
    val r = maxOf(w, h)
    drawOval(
        Brush.radialGradient(listOf(light, base, dark), center = Offset(cx - w * 0.18f, cy - h * 0.22f), radius = r * 0.78f),
        Offset(cx - w / 2, cy - h / 2), Size(w, h),
    )
    if (outline) drawOval(Outline.copy(alpha = 0.28f), Offset(cx - w / 2, cy - h / 2), Size(w, h), style = Stroke(width = r * 0.018f))
}

private fun DrawScope.drawBear(s: Float, mood: BearMood, blink: Float, wave: Float, breathe: Float) {
    val cx = s / 2
    // Patitas (pies) con almohadillas
    for (side in listOf(-1f, 1f)) {
        val fx = cx + side * s * 0.14f
        shaded(Fur, FurLight, FurDark, fx, s * 0.885f, s * 0.17f, s * 0.11f)
        oval(Inner, fx, s * 0.89f, s * 0.07f, s * 0.05f)
        for (k in -1..1) drawCircle(Inner, s * 0.012f, Offset(fx + k * s * 0.028f, s * 0.857f))
    }
    // Cuerpo y pancita
    val bodyW = s * (0.5f + breathe * 0.012f)
    shaded(Fur, FurLight, FurDark, cx, s * 0.75f, bodyW, s * 0.34f)
    drawOval(Brush.verticalGradient(listOf(Cream, CreamShade), startY = s * 0.67f, endY = s * 0.9f),
        Offset(cx - s * 0.15f, s * 0.67f), Size(s * 0.3f, s * 0.22f))
    // Bracitos
    shaded(Fur, FurLight, FurDark, cx - s * 0.235f, s * 0.75f, s * 0.12f, s * 0.17f)
    if (mood == BearMood.WAVING) {
        rotate(wave, pivot = Offset(cx + s * 0.22f, s * 0.7f)) {
            shaded(Fur, FurLight, FurDark, cx + s * 0.26f, s * 0.56f, s * 0.12f, s * 0.2f)
            oval(Inner, cx + s * 0.26f, s * 0.5f, s * 0.055f, s * 0.045f)
        }
    } else {
        shaded(Fur, FurLight, FurDark, cx + s * 0.235f, s * 0.75f, s * 0.12f, s * 0.17f)
    }
    // Orejas
    for (side in listOf(-1f, 1f)) {
        val ex = cx + side * s * 0.255f
        shaded(Fur, FurLight, FurDark, ex, s * 0.155f, s * 0.23f, s * 0.23f)
        drawCircle(Brush.radialGradient(listOf(Inner, InnerDeep), center = Offset(ex, s * 0.17f), radius = s * 0.07f), s * 0.065f, Offset(ex, s * 0.17f))
    }
    // Cabeza (grande, estilo tierno)
    shaded(Fur, FurLight, FurDark, cx, s * 0.375f, s * 0.76f, s * 0.6f)
    // Mechón
    drawArc(FurDark, 200f, 160f, false, Offset(cx - s * 0.035f, s * 0.07f), Size(s * 0.07f, s * 0.06f),
        style = Stroke(width = s * 0.016f, cap = StrokeCap.Round))
    // Brillo de la cabeza
    oval(Color.White.copy(alpha = 0.16f), cx - s * 0.15f, s * 0.2f, s * 0.2f, s * 0.08f)
    // Hocico
    drawOval(Brush.radialGradient(listOf(Cream, CreamShade), center = Offset(cx, s * 0.47f), radius = s * 0.2f),
        Offset(cx - s * 0.16f, s * 0.395f), Size(s * 0.32f, s * 0.22f))
    // Mejillas difuminadas
    for (side in listOf(-1f, 1f)) {
        val c = Offset(cx + side * s * 0.25f, s * 0.47f)
        drawCircle(Brush.radialGradient(listOf(Blush.copy(alpha = 0.75f), Blush.copy(alpha = 0f)), center = c, radius = s * 0.07f), s * 0.07f, c)
    }
    // Nariz
    val nose = Path().apply {
        moveTo(cx - s * 0.055f, s * 0.43f)
        cubicTo(cx - s * 0.055f, s * 0.405f, cx + s * 0.055f, s * 0.405f, cx + s * 0.055f, s * 0.43f)
        cubicTo(cx + s * 0.05f, s * 0.46f, cx + s * 0.015f, s * 0.475f, cx, s * 0.475f)
        cubicTo(cx - s * 0.015f, s * 0.475f, cx - s * 0.05f, s * 0.46f, cx - s * 0.055f, s * 0.43f)
        close()
    }
    drawPath(nose, Ink)
    oval(Color.White.copy(alpha = 0.6f), cx - s * 0.015f, s * 0.425f, s * 0.035f, s * 0.014f)
    // Ojos
    val eyeY = s * 0.355f
    val stroke = Stroke(width = s * 0.024f, cap = StrokeCap.Round)
    for (side in listOf(-1f, 1f)) {
        val ex = cx + side * s * 0.16f
        when {
            mood == BearMood.SLEEPING -> drawArc(Ink, 20f, 140f, false, Offset(ex - s * 0.045f, eyeY - s * 0.035f), Size(s * 0.09f, s * 0.06f), style = stroke)
            mood == BearMood.LOVE -> drawHeart(Offset(ex, eyeY), s * 0.04f, Color(0xFFE5677F))
            (mood == BearMood.HAPPY || mood == BearMood.WAVING) && blink < 0.5f ->
                drawArc(Ink, 20f, 140f, false, Offset(ex - s * 0.04f, eyeY - s * 0.03f), Size(s * 0.08f, s * 0.05f), style = stroke)
            mood == BearMood.HAPPY || mood == BearMood.WAVING ->
                drawArc(Ink, 200f, 140f, false, Offset(ex - s * 0.045f, eyeY - s * 0.02f), Size(s * 0.09f, s * 0.07f), style = stroke)
            else -> {
                val h = s * 0.1f * blink
                oval(Ink, ex, eyeY, s * 0.078f, h.coerceAtLeast(s * 0.01f))
                if (blink > 0.6f) {
                    drawCircle(Color.White, s * 0.019f, Offset(ex + s * 0.013f, eyeY - h * 0.2f))
                    drawCircle(Color.White.copy(alpha = 0.8f), s * 0.009f, Offset(ex - s * 0.014f, eyeY + h * 0.2f))
                }
            }
        }
    }
    // Cejas preocupadas
    if (mood == BearMood.WORRIED) {
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * s * 0.16f
            drawLine(Ink, Offset(ex - side * s * 0.05f, eyeY - s * 0.1f), Offset(ex + side * s * 0.035f, eyeY - s * 0.075f), s * 0.016f, StrokeCap.Round)
        }
    }
    // Boca
    val mouthTop = s * 0.49f
    when (mood) {
        BearMood.WORRIED -> drawArc(Ink, 200f, 140f, false, Offset(cx - s * 0.045f, mouthTop + s * 0.015f), Size(s * 0.09f, s * 0.05f), style = Stroke(s * 0.018f, cap = StrokeCap.Round))
        BearMood.SLEEPING -> oval(Ink.copy(alpha = 0.8f), cx, mouthTop + s * 0.03f, s * 0.034f, s * 0.028f)
        BearMood.LISTENING -> {
            oval(Ink, cx, mouthTop + s * 0.03f, s * 0.05f, s * 0.045f)
            oval(InnerDeep, cx, mouthTop + s * 0.04f, s * 0.03f, s * 0.018f)
        }
        else -> {
            val mStroke = Stroke(s * 0.018f, cap = StrokeCap.Round)
            drawArc(Ink, 0f, 180f, false, Offset(cx - s * 0.06f, mouthTop - s * 0.015f), Size(s * 0.06f, s * 0.045f), style = mStroke)
            drawArc(Ink, 0f, 180f, false, Offset(cx, mouthTop - s * 0.015f), Size(s * 0.06f, s * 0.045f), style = mStroke)
            if (mood == BearMood.WAVING || mood == BearMood.LOVE) {
                // Lengüita
                drawArc(InnerDeep, 0f, 180f, true, Offset(cx - s * 0.022f, mouthTop + s * 0.008f), Size(s * 0.044f, s * 0.035f))
            }
        }
    }
    // Moño
    val bowY = s * 0.625f
    for (side in listOf(-1f, 1f)) {
        val wing = Path().apply {
            moveTo(cx, bowY)
            cubicTo(cx + side * s * 0.04f, bowY - s * 0.07f, cx + side * s * 0.11f, bowY - s * 0.05f, cx + side * s * 0.1f, bowY)
            cubicTo(cx + side * s * 0.11f, bowY + s * 0.05f, cx + side * s * 0.04f, bowY + s * 0.07f, cx, bowY)
            close()
        }
        drawPath(wing, Brush.verticalGradient(listOf(Bow, BowDeep), startY = bowY - s * 0.06f, endY = bowY + s * 0.06f))
    }
    drawCircle(BowDeep, s * 0.027f, Offset(cx, bowY))
    drawCircle(Color.White.copy(alpha = 0.5f), s * 0.009f, Offset(cx - s * 0.008f, bowY - s * 0.009f))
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


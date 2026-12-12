package cl.negociospyme.probaby.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Battery3Bar
import androidx.compose.material.icons.rounded.Battery1Bar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cl.negociospyme.core.rtc.RtcEnv
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Pastel
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun SoftCard(modifier: Modifier = Modifier, padding: Dp = 18.dp, content: @Composable ColumnScope.() -> Unit) {
    val look = LocalLook.current
    Column(
        modifier
            .shadow(if (look.night) 0.dp else 10.dp, RoundedCornerShape(28.dp), ambientColor = look.primary.copy(alpha = 0.25f), spotColor = look.primary.copy(alpha = 0.25f))
            .clip(RoundedCornerShape(28.dp))
            .background(look.card)
            .padding(padding),
        content = content,
    )
}

/** Botón grande, redondeado y con un pequeño rebote al tocarlo. */
@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    color: Color = LocalLook.current.primary,
    textColor: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.5f), label = "s")
    Row(
        modifier
            .scale(scale)
            .fillMaxWidth()
            .shadow(if (enabled) 8.dp else 0.dp, RoundedCornerShape(30.dp), spotColor = color.copy(alpha = 0.5f))
            .clip(RoundedCornerShape(30.dp))
            .background(if (enabled) color else color.copy(alpha = 0.4f))
            .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = if (subtitle != null) 16.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = textColor, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f, fill = icon != null)) {
            Text(text, color = textColor, style = MaterialTheme.typography.titleMedium, textAlign = if (icon == null) TextAlign.Center else TextAlign.Start,
                modifier = if (icon == null) Modifier.fillMaxWidth() else Modifier)
            if (subtitle != null) Text(subtitle, color = textColor.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Botón circular de control con etiqueta. */
@Composable
fun RoundControl(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    activeColor: Color = LocalLook.current.primary,
    enabled: Boolean = true,
    size: Dp = 62.dp,
    onClick: () -> Unit,
) {
    val look = LocalLook.current
    val bg by animateColorAsState(if (active) activeColor else look.card, label = "bg")
    val fg = if (active) Color.White else if (enabled) look.text else look.textSoft.copy(alpha = 0.5f)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.45f), label = "s")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 70.dp)) {
        Box(
            Modifier.scale(scale).size(size)
                .shadow(if (look.night) 0.dp else 6.dp, CircleShape, spotColor = look.primary.copy(alpha = 0.35f))
                .clip(CircleShape).background(bg)
                .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = fg, modifier = Modifier.size(size * 0.44f)) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = look.textSoft, textAlign = TextAlign.Center)
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, dot: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp)) }
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)) }
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun BatteryPill(percent: Int, charging: Boolean, low: Int = 20) {
    if (percent < 0) return
    val color = when { charging -> Pastel.Ok; percent <= low -> Pastel.Alerta; percent <= 40 -> Pastel.Aviso; else -> Pastel.Ok }
    val icon = when { charging -> Icons.Rounded.BatteryChargingFull; percent > 70 -> Icons.Rounded.BatteryFull; percent > 30 -> Icons.Rounded.Battery3Bar; else -> Icons.Rounded.Battery1Bar }
    Pill("$percent%", color, icon = icon)
}

/** Medidor de sonido con barras redondeadas. */
@Composable
fun SoundMeter(level: Float, modifier: Modifier = Modifier, bars: Int = 12, color: Color = LocalLook.current.primary) {
    val v by animateFloatAsState(level, spring(stiffness = 400f), label = "lvl")
    val base = LocalLook.current.textSoft.copy(alpha = 0.18f)
    Canvas(modifier) {
        val gap = size.width * 0.03f
        val bw = (size.width - gap * (bars - 1)) / bars
        for (i in 0 until bars) {
            val on = (i + 1f) / bars <= v + 0.02f
            val h = size.height * (0.35f + 0.65f * (i + 1f) / bars)
            val c = if (!on) base else if (i >= bars * 0.8f) Pastel.Alerta else if (i >= bars * 0.55f) Pastel.Aviso else color
            drawRoundRect(c, Offset(i * (bw + gap), size.height - h), Size(bw, h), CornerRadius(bw / 2, bw / 2))
        }
    }
}

/** Video WebRTC dentro de Compose. */
@Composable
fun VideoView(track: VideoTrack?, modifier: Modifier = Modifier, mirror: Boolean = false, fill: Boolean = false) {
    val renderer = remember { arrayOfNulls<SurfaceViewRenderer>(1) }
    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(RtcEnv.egl.eglBaseContext, null)
                setEnableHardwareScaler(true)
                renderer[0] = this
            }
        },
        update = { v ->
            v.setMirror(mirror)
            v.setScalingType(if (fill) RendererCommon.ScalingType.SCALE_ASPECT_FILL else RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        },
        modifier = modifier,
    )
    DisposableEffect(track) {
        val r = renderer[0]
        if (r != null) track?.let { runCatching { it.addSink(r) } }
        onDispose { if (r != null) track?.let { runCatching { it.removeSink(r) } } }
    }
    DisposableEffect(Unit) { onDispose { renderer[0]?.release() } }
}

@Composable
fun QrImage(text: String, modifier: Modifier = Modifier, dark: Color = Pastel.Tinta) {
    val bmp = remember(text, dark) {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        val scale = 8
        val b = Bitmap.createBitmap(m.width * scale, m.height * scale, Bitmap.Config.ARGB_8888)
        val d = android.graphics.Color.argb(255, (dark.red * 255).toInt(), (dark.green * 255).toInt(), (dark.blue * 255).toInt())
        for (x in 0 until m.width) for (y in 0 until m.height) {
            val c = if (m.get(x, y)) d else android.graphics.Color.WHITE
            for (dx in 0 until scale) for (dy in 0 until scale) b.setPixel(x * scale + dx, y * scale + dy, c)
        }
        b.asImageBitmap()
    }
    Image(bmp, "Código QR de vinculación", modifier)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = LocalLook.current.text, modifier = modifier.padding(top = 6.dp, bottom = 10.dp))
}

@Composable
fun Selectable(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (selected) look.primary else look.cardAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) Color.White else look.text, style = MaterialTheme.typography.labelLarge) }
}

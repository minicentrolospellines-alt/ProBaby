package cl.negociospyme.probaby.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.negociospyme.probaby.R

object Pastel {
    val Celeste = Color(0xFFBFE3F7)
    val CelesteDeep = Color(0xFF6FB6E0)
    val Lavanda = Color(0xFFD9CCF5)
    val LavandaDeep = Color(0xFF9A86D6)
    val Rosa = Color(0xFFF9D1DE)
    val RosaDeep = Color(0xFFE88AA8)
    val Crema = Color(0xFFFFF6E8)
    val Blanco = Color(0xFFFFFFFF)
    val Menta = Color(0xFFCFEFDF)
    val MentaDeep = Color(0xFF5DB894)
    val Durazno = Color(0xFFFFDCC2)
    val Miel = Color(0xFFFFE7A8)
    val Tinta = Color(0xFF3E3A5B)
    val TintaSuave = Color(0xFF77738F)
    val Noche = Color(0xFF141B3A)
    val NocheSurface = Color(0xFF1F2850)
    val NocheAlta = Color(0xFF2B3566)
    val Luna = Color(0xFFFFF1C7)
    val Alerta = Color(0xFFE5677F)
    val Ok = Color(0xFF52B98B)
    val Aviso = Color(0xFFF2B35B)
}

enum class Motif { BEARS, CLOUDS, BUNNIES, DINOS, FOREST, SPACE }

enum class BabyTheme(
    val title: String,
    val premium: Boolean,
    val primary: Color,
    val primarySoft: Color,
    val accent: Color,
    val top: Color,
    val bottom: Color,
    val motif: Motif,
) {
    OSITOS("Ositos", false, Color(0xFFC99A74), Color(0xFFF3E1CF), Pastel.RosaDeep, Pastel.Crema, Color(0xFFF8E6D6), Motif.BEARS),
    NUBES("Nubes y estrellas", false, Pastel.CelesteDeep, Pastel.Celeste, Pastel.LavandaDeep, Color(0xFFE6F4FD), Color(0xFFF4EFFF), Motif.CLOUDS),
    CONEJITOS("Conejitos", true, Pastel.RosaDeep, Pastel.Rosa, Pastel.LavandaDeep, Color(0xFFFFF0F5), Color(0xFFF7EEFF), Motif.BUNNIES),
    DINOSAURIOS("Dinosaurios", true, Pastel.MentaDeep, Pastel.Menta, Color(0xFFF0A35E), Color(0xFFEFFAF3), Color(0xFFFFF6E3), Motif.DINOS),
    BOSQUE("Bosque encantado", true, Color(0xFF6BAA7E), Color(0xFFD7EBD9), Color(0xFFC98BB9), Color(0xFFF1F8EC), Color(0xFFFBF3E6), Motif.FOREST),
    ESPACIO("Espacio y planetas", true, Pastel.LavandaDeep, Pastel.Lavanda, Color(0xFFF0A35E), Color(0xFFEDEBFF), Color(0xFFE3F1FC), Motif.SPACE);

    companion object {
        fun of(id: String) = entries.firstOrNull { it.name == id } ?: OSITOS
    }
}

data class BabyLook(val theme: BabyTheme, val night: Boolean) {
    val bgTop get() = if (night) Pastel.Noche else theme.top
    val bgBottom get() = if (night) Color(0xFF232C5E) else theme.bottom
    val card get() = if (night) Pastel.NocheSurface else Pastel.Blanco
    val cardAlt get() = if (night) Pastel.NocheAlta else theme.primarySoft.copy(alpha = 0.55f)
    val text get() = if (night) Color(0xFFEDEBFF) else Pastel.Tinta
    val textSoft get() = if (night) Color(0xFFB4B6D8) else Pastel.TintaSuave
    val primary get() = if (night) Color(0xFF9DB2F2) else theme.primary
    val primarySoft get() = if (night) Pastel.NocheAlta else theme.primarySoft
    val accent get() = if (night) Pastel.Luna else theme.accent
}

val LocalLook = staticCompositionLocalOf { BabyLook(BabyTheme.OSITOS, false) }

val Nunito = FontFamily(
    Font(R.font.nunito_400, FontWeight.Normal),
    Font(R.font.nunito_600, FontWeight.SemiBold),
    Font(R.font.nunito_700, FontWeight.Bold),
    Font(R.font.nunito_800, FontWeight.ExtraBold),
)

private val AppType = Typography(
    displaySmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp),
)

@Composable
fun ProBabyTheme(themeId: String, nightPref: String, content: @Composable () -> Unit) {
    val theme = BabyTheme.of(themeId)
    val night = when (nightPref) { "night" -> true; "day" -> false; else -> isSystemInDarkTheme() }
    val look = BabyLook(theme, night)
    val scheme = if (night) darkColorScheme(
        primary = look.primary, onPrimary = Pastel.Noche, secondary = look.accent,
        background = look.bgTop, surface = look.card, onSurface = look.text, onBackground = look.text,
        surfaceVariant = look.cardAlt, onSurfaceVariant = look.textSoft, error = Pastel.Alerta,
    ) else lightColorScheme(
        primary = look.primary, onPrimary = Color.White, secondary = look.accent,
        background = look.bgTop, surface = look.card, onSurface = look.text, onBackground = look.text,
        surfaceVariant = look.cardAlt, onSurfaceVariant = look.textSoft, error = Pastel.Alerta,
    )
    CompositionLocalProvider(LocalLook provides look) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppType,
            shapes = Shapes(
                small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(22.dp), large = RoundedCornerShape(30.dp),
            ),
            content = content,
        )
    }
}

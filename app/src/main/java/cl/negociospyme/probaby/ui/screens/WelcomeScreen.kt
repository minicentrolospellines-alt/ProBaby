package cl.negociospyme.probaby.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.MaterialTheme
import cl.negociospyme.probaby.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.negociospyme.probaby.ui.components.BabyBackground
import cl.negociospyme.probaby.ui.components.Bear
import cl.negociospyme.probaby.ui.components.BearMood
import cl.negociospyme.probaby.ui.components.BigButton
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Pastel
import kotlinx.coroutines.delay

@Composable
fun ProBabyLogo(big: Boolean = true) {
    val look = LocalLook.current
    androidx.compose.material3.Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = look.primary)) { append("Pro") }
            withStyle(SpanStyle(color = look.accent)) { append("Baby") }
        },
        style = MaterialTheme.typography.displaySmall.copy(fontSize = if (big) 40.sp else 26.sp),
    )
}

@Composable
fun WelcomeScreen(onCamera: () -> Unit, onMonitor: () -> Unit) {
    val look = LocalLook.current
    val pop = remember { Animatable(0.2f) }
    var showRest by remember { mutableStateOf(false) }
    var mood by remember { mutableStateOf(BearMood.SLEEPING) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow))
        delay(500); mood = BearMood.WAVING
        showRest = true
        delay(2600); mood = BearMood.HAPPY
    }
    BabyBackground(dense = true) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(24.dp))
            Bear(mood, Modifier.scale(pop.value), size = 190.dp)
            Spacer(Modifier.height(10.dp))
            ProBabyLogo()
            Text("Monitor Inteligente", style = MaterialTheme.typography.titleMedium, color = look.textSoft)
            Spacer(Modifier.height(14.dp))
            Text(
                "“Siempre cerquita, incluso desde otra habitación”",
                style = MaterialTheme.typography.titleLarge, color = look.text, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 340.dp),
            )
            Spacer(Modifier.height(30.dp))
            AnimatedVisibility(showRest, enter = fadeIn() + slideInVertically { it / 3 }) {
                Column(Modifier.widthIn(max = 460.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("¿Qué será este teléfono?", style = MaterialTheme.typography.titleMedium, color = look.textSoft)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Soy la cámara del bebé", icon = Icons.Rounded.ChildCare,
                        subtitle = "Se queda en la habitación, junto a la cuna", onClick = onCamera)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Soy el monitor de mamá o papá", icon = Icons.Rounded.Favorite,
                        subtitle = "Para ver y escuchar desde otra habitación",
                        color = if (look.night) look.primarySoft else Pastel.LavandaDeep, onClick = onMonitor)
                    Spacer(Modifier.height(26.dp))
                    Text(
                        "ProBaby es una herramienta complementaria de vigilancia. No es un dispositivo médico ni reemplaza la supervisión de un adulto.",
                        style = MaterialTheme.typography.bodySmall, color = look.textSoft, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                        Text("Creado por NegociosPyme", style = MaterialTheme.typography.labelMedium, color = look.textSoft)
                    }
                }
            }
        }
    }
}

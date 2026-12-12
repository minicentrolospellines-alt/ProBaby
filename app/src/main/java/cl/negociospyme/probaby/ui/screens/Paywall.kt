package cl.negociospyme.probaby.ui.screens

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import cl.negociospyme.probaby.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cl.negociospyme.probaby.billing.Access
import cl.negociospyme.probaby.billing.Offer
import cl.negociospyme.probaby.billing.Plans
import cl.negociospyme.probaby.ui.components.BabyBackground
import cl.negociospyme.probaby.ui.components.Bear
import cl.negociospyme.probaby.ui.components.BearMood
import cl.negociospyme.probaby.ui.components.BigButton
import cl.negociospyme.probaby.ui.components.SoftCard
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Pastel

private val benefits = listOf(
    "Video y audio en vivo, sin límite de tiempo",
    "Avisos de posible llanto, movimiento y batería",
    "Alerta inmediata si se corta la conexión",
    "Hablarle a tu bebé y canciones de cuna",
    "Toda la familia: una suscripción sirve para los padres vinculados a la misma cámara",
    "Sin publicidad",
)

/** Pantalla de planes. [onBack] es null cuando la prueba terminó y no hay otra salida que suscribirse. */
@Composable
fun PaywallScreen(onBack: (() -> Unit)?, onChangeRole: () -> Unit) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val plan by Plans.state.collectAsState()
    var selected by remember { mutableStateOf<Offer?>(null) }
    LaunchedEffect(Unit) { Plans.init(ctx); Plans.refresh() }
    LaunchedEffect(plan.offers) { if (selected == null) selected = plan.offers.firstOrNull() }

    BabyBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth()) { if (onBack != null) BackCircle(onBack) }
            Bear(if (plan.entitled) BearMood.LOVE else BearMood.WAVING, size = 140.dp)
            Text(
                when (plan.access) {
                    Access.EXPIRED -> "Tu prueba gratis terminó"
                    Access.TRIAL -> if (plan.trialDaysLeft == 1) tr("Te queda 1 día de prueba") else trf("Te quedan %s días de prueba", plan.trialDaysLeft)
                    else -> "¡Gracias por ser Premium!"
                },
                style = MaterialTheme.typography.headlineSmall, color = look.text, textAlign = TextAlign.Center,
            )
            Text("Sigue cuidando a tu bebé con ProBaby Premium", style = MaterialTheme.typography.bodyLarge, color = look.textSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))

            SoftCard(Modifier.fillMaxWidth().widthIn(max = 480.dp)) {
                benefits.forEach { b ->
                    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(Pastel.Ok.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, null, tint = Pastel.Ok, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(b, color = look.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            if (plan.access == Access.SUBSCRIBED || plan.access == Access.LIFETIME || plan.access == Access.FAMILY) {
                Text(
                    when (plan.access) {
                        Access.LIFETIME -> "Tienes ProBaby para siempre."
                        Access.FAMILY -> "Tienes Premium gracias a otro padre de tu familia."
                        else -> "Tu suscripción está activa."
                    },
                    color = look.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
                if (plan.access == Access.SUBSCRIBED) TextButton({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Plans.MANAGE_URL))) }) {
                    Text("Administrar suscripción en Google Play")
                }
            } else {
                if (plan.offers.isEmpty()) {
                    Text(plan.message ?: "Cargando planes de Google Play…", color = look.textSoft,
                        style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp))
                }
                plan.offers.forEach { o ->
                    val sel = selected?.id == o.id
                    Row(
                        Modifier.fillMaxWidth().widthIn(max = 480.dp).padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (sel) look.primarySoft else look.card)
                            .border(if (sel) 3.dp else 1.dp, if (sel) look.primary else look.textSoft.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                            .clickable { selected = o }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(o.title, color = look.text, style = MaterialTheme.typography.titleMedium)
                            Text(o.period, color = look.textSoft, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(o.price, color = look.text, style = MaterialTheme.typography.titleLarge)
                    }
                }
                Spacer(Modifier.height(12.dp))
                BigButton("Suscribirme", Modifier.widthIn(max = 480.dp), enabled = selected != null && plan.billingReady) {
                    selected?.let { Plans.buy(ctx as Activity, it) }
                }
                TextButton({ Plans.refresh() }) { Text("Restaurar compras") }
                Text(
                    "La suscripción se renueva automáticamente y se cobra en tu cuenta de Google Play. Puedes cancelarla cuando quieras desde Google Play › Pagos y suscripciones. El teléfono que funciona como cámara no necesita suscripción.",
                    style = MaterialTheme.typography.bodySmall, color = look.textSoft, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp),
                )
                if (onBack == null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onChangeRole) { Text("Usar este teléfono como cámara del bebé", color = look.textSoft) }
                }
            }
        }
    }
}

/** Aviso amable cuando quedan 2 días o menos de prueba. */
@Composable
fun TrialBanner(onPlans: () -> Unit) {
    val plan by Plans.state.collectAsState()
    val look = LocalLook.current
    if (plan.access != Access.TRIAL || plan.trialDaysLeft > 2) return
    Row(
        Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(bottom = 12.dp).clip(RoundedCornerShape(20.dp))
            .background(look.accent.copy(alpha = 0.22f)).clickable(onClick = onPlans).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(if (plan.trialDaysLeft <= 1) "Tu prueba gratis termina hoy" else trf("Quedan %s días de prueba gratis", plan.trialDaysLeft),
            color = look.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text("Ver planes", color = look.primary.takeIf { !look.night } ?: Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

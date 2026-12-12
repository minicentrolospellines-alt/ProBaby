package cl.negociospyme.probaby.ui.screens

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import cl.negociospyme.probaby.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.negociospyme.core.transport.FoundCamera
import cl.negociospyme.core.transport.LanBrowser
import cl.negociospyme.probaby.session.MonitorSession
import cl.negociospyme.probaby.session.Pairing
import cl.negociospyme.probaby.ui.components.BabyBackground
import cl.negociospyme.probaby.ui.components.Bear
import cl.negociospyme.probaby.ui.components.BearMood
import cl.negociospyme.probaby.ui.components.BigButton
import cl.negociospyme.probaby.ui.components.SoftCard
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Pastel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult

@Composable
fun PairScreen(onPaired: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var code by remember { mutableStateOf("") }
    val found = remember { mutableStateListOf<FoundCamera>() }
    var selected by remember { mutableStateOf<FoundCamera?>(null) }

    DisposableEffect(Unit) {
        val b = LanBrowser(ctx) { f ->
            if (found.none { it.cameraId == f.cameraId }) found.add(f)
            if (selected == null) selected = f
        }
        b.start()
        onDispose { b.stop() }
    }

    fun finish() {
        MonitorSession.stop()
        onPaired()
    }

    val scan = rememberLauncherForActivityResult(ScanContract()) { res ->
        val text = res.contents ?: return@rememberLauncherForActivityResult
        val qr = Pairing.parseQr(text)
        if (qr == null) { error = "Ese código no es de ProBaby."; return@rememberLauncherForActivityResult }
        busy = true; error = null
        scope.launch {
            try {
                Pairing.pair(ctx, qr.host, qr.port, qr.cameraId, qr.secret, viaQr = true)
                finish()
            } catch (e: Exception) {
                error = (e as? Pairing.PairError)?.message ?: "No se pudo vincular. Intenta de nuevo."
            } finally { busy = false }
        }
    }

    BabyBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth()) {
                BackCircle(onBack)
            }
            Bear(when { busy -> BearMood.LISTENING; error != null -> BearMood.WORRIED; else -> BearMood.WAVING }, size = 140.dp)
            Text("Conectemos con la cámara", style = MaterialTheme.typography.headlineSmall, color = look.text, textAlign = TextAlign.Center)
            Text("En el teléfono del bebé toca “Vincular a mamá o papá”.", style = MaterialTheme.typography.bodyMedium,
                color = look.textSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))

            BigButton("Escanear código QR", Modifier.widthIn(max = 460.dp), icon = Icons.Rounded.QrCodeScanner, enabled = !busy) {
                error = null
                scan.launch(ScanOptions().apply {
                    setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    setPrompt(tr("Apunta al código QR que muestra la cámara del bebé"))
                    setBeepEnabled(false)
                    setOrientationLocked(false)
                })
            }

            Spacer(Modifier.height(22.dp))
            Text("o usa el código de 6 números", style = MaterialTheme.typography.titleSmall, color = look.textSoft)
            Spacer(Modifier.height(12.dp))

            SoftCard(Modifier.fillMaxWidth().widthIn(max = 460.dp)) {
                Text("Cámaras encontradas en tu WiFi", style = MaterialTheme.typography.titleSmall, color = look.text)
                Spacer(Modifier.height(8.dp))
                if (found.isEmpty()) {
                    Text("Buscando… Asegúrate de que ambos teléfonos estén en la misma red WiFi.",
                        style = MaterialTheme.typography.bodyMedium, color = look.textSoft)
                }
                found.forEach { f ->
                    val sel = selected?.cameraId == f.cameraId
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(if (sel) look.primarySoft else look.cardAlt.copy(alpha = 0.4f))
                            .clickable { selected = f }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(look.primary.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Videocam, null, tint = look.primary)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(f.name, Modifier.weight(1f), color = look.text, style = MaterialTheme.typography.bodyLarge)
                        if (sel) Icon(Icons.Rounded.CheckCircle, null, tint = Pastel.Ok)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    code, { v -> code = v.filter { it.isDigit() }.take(6) },
                    singleLine = true, placeholder = { Text("000000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    textStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 6.sp, textAlign = TextAlign.Center),
                    shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                BigButton("Vincular", enabled = !busy && code.length == 6 && selected != null) {
                    val cam = selected ?: return@BigButton
                    busy = true; error = null
                    scope.launch {
                        try {
                            Pairing.pair(ctx, cam.host, cam.port, cam.cameraId, code, viaQr = false)
                            finish()
                        } catch (e: Exception) {
                            error = (e as? Pairing.PairError)?.message ?: "No se pudo vincular. Intenta de nuevo."
                        } finally { busy = false }
                    }
                }
            }
            if (busy) {
                Spacer(Modifier.height(14.dp))
                Text("Conectando de forma segura…", color = look.textSoft, style = MaterialTheme.typography.bodyMedium)
            }
            error?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, color = Pastel.Alerta, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 460.dp))
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.Center) {
                Text("La conexión es directa entre tus teléfonos y va cifrada de extremo a extremo.",
                    style = MaterialTheme.typography.bodySmall, color = look.textSoft, textAlign = TextAlign.Center)
            }
        }
    }
}

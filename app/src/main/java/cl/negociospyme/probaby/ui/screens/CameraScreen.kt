package cl.negociospyme.probaby.ui.screens

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import cl.negociospyme.probaby.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import cl.negociospyme.probaby.ProBabyApp
import cl.negociospyme.probaby.service.CameraService
import cl.negociospyme.probaby.session.CameraSession
import cl.negociospyme.probaby.ui.components.BabyBackground
import cl.negociospyme.probaby.ui.components.BatteryPill
import cl.negociospyme.probaby.ui.components.Bear
import cl.negociospyme.probaby.ui.components.BearMood
import cl.negociospyme.probaby.ui.components.BigButton
import cl.negociospyme.probaby.ui.components.Pill
import cl.negociospyme.probaby.ui.components.QrImage
import cl.negociospyme.probaby.ui.components.SoftCard
import cl.negociospyme.probaby.ui.components.SoundMeter
import cl.negociospyme.probaby.ui.components.VideoView
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Pastel
import cl.negociospyme.probaby.ui.theme.ProBabyTheme
import kotlinx.coroutines.delay

private val cameraPerms = buildList {
    add(Manifest.permission.CAMERA); add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

@Composable
fun CameraScreen(onChangeRole: () -> Unit) {
    val prefs = ProBabyApp.instance.prefs
    // La pantalla de la cámara siempre usa el aspecto nocturno para no iluminar la habitación.
    ProBabyTheme(prefs.theme, "night") { CameraContent(onChangeRole) }
}

@Composable
private fun CameraContent(onChangeRole: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = ProBabyApp.instance.prefs
    val look = LocalLook.current
    val ui by CameraSession.ui.collectAsState()
    var babyName by remember { mutableStateOf(prefs.babyName) }
    var granted by remember {
        mutableStateOf(cameraPerms.take(2).all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED })
    }
    var askedOnce by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        granted = res[Manifest.permission.CAMERA] == true && res[Manifest.permission.RECORD_AUDIO] == true
        askedOnce = true
        if (granted) CameraService.start(ctx)
    }

    // Pantalla siempre encendida mientras transmite (atenuada en modo ahorro).
    val activity = ctx as? Activity
    DisposableEffect(ui.running, ui.lowPower) {
        val w = activity?.window
        if (ui.running) w?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        w?.attributes = w?.attributes?.apply { screenBrightness = if (ui.lowPower) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        onDispose {
            w?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            w?.attributes = w?.attributes?.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }

    BabyBackground {
        when {
            babyName.isBlank() || !prefs.disclaimerAccepted -> NameSetup(prefs.babyName, onBack = onChangeRole) { name ->
                prefs.babyName = name; prefs.disclaimerAccepted = true; babyName = name
                launcher.launch(cameraPerms)
            }
            !granted -> PermissionNeeded(askedOnce, onBack = onChangeRole) { launcher.launch(cameraPerms) }
            !ui.running -> Stopped(ui.error, onStart = { CameraService.start(ctx) }, onChangeRole = onChangeRole)
            else -> Running(ui, babyName, onChangeRole)
        }
        AnimatedVisibility(ui.running && ui.lowPower, enter = fadeIn(), exit = fadeOut()) {
            LowPowerOverlay(ui.parents.size) { CameraSession.setLowPower(false) }
        }
    }

    LaunchedEffect(granted, babyName) {
        if (granted && babyName.isNotBlank() && prefs.disclaimerAccepted && !CameraSession.ui.value.running) CameraService.start(ctx)
    }
}

@Composable
private fun NameSetup(initial: String, onBack: () -> Unit, onDone: (String) -> Unit) {
    val look = LocalLook.current
    var name by remember { mutableStateOf(initial) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth()) { BackCircle(onBack) }
        Bear(BearMood.HAPPY, size = 150.dp)
        Text("¿Cómo se llama tu bebé?", style = MaterialTheme.typography.headlineSmall, color = look.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            name, { name = it.take(30) }, singleLine = true, placeholder = { Text("Nombre del bebé") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            shape = RoundedCornerShape(22.dp), modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        SoftCard(Modifier.widthIn(max = 460.dp)) {
            Text("Antes de comenzar", style = MaterialTheme.typography.titleSmall, color = look.text)
            Spacer(Modifier.height(6.dp))
            Text(
                "• Pon este teléfono a más de 1 metro de la cuna y fuera del alcance del bebé.\n" +
                    "• Déjalo conectado al cargador.\n" +
                    "• ProBaby es una ayuda complementaria: no es un dispositivo médico, no detecta problemas respiratorios ni previene la muerte súbita, y no reemplaza la supervisión de un adulto.",
                style = MaterialTheme.typography.bodyMedium, color = look.textSoft,
            )
        }
        Spacer(Modifier.height(22.dp))
        BigButton("Entendido, activar cámara", Modifier.widthIn(max = 460.dp), enabled = name.isNotBlank()) { onDone(name.trim()) }
    }
}

@Composable
private fun PermissionNeeded(asked: Boolean, onBack: () -> Unit, onAsk: () -> Unit) {
    val look = LocalLook.current
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp)) { BackCircle(onBack) }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Bear(BearMood.WORRIED, size = 140.dp)
        Text("Necesito la cámara y el micrófono", style = MaterialTheme.typography.titleLarge, color = look.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            if (asked) "Sin estos permisos no puedo mostrar ni escuchar al bebé. Si los rechazaste, actívalos en Ajustes del teléfono › Apps › ProBaby › Permisos."
            else "El video y el audio viajan cifrados solo hacia los teléfonos que tú autorices.",
            color = look.textSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(20.dp))
        BigButton("Permitir", Modifier.widthIn(max = 420.dp), onClick = onAsk)
    }
}

@Composable
private fun Stopped(error: String?, onStart: () -> Unit, onChangeRole: () -> Unit) {
    val look = LocalLook.current
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp)) { BackCircle(onChangeRole) }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Bear(if (error != null) BearMood.WORRIED else BearMood.SLEEPING, size = 150.dp)
        Text(if (error != null) "Algo salió mal" else "La cámara está en pausa", style = MaterialTheme.typography.titleLarge, color = look.text)
        if (error != null) Text(error, color = look.textSoft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))
        BigButton("Activar cámara", Modifier.widthIn(max = 420.dp), icon = Icons.Rounded.Videocam, onClick = onStart)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onChangeRole) { Text("Usar este teléfono como monitor", color = look.textSoft) }
    }
}

@Composable
private fun Running(ui: cl.negociospyme.probaby.session.CameraUi, babyName: String, onChangeRole: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    var showFamily by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    if (confirmExit) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text("¿Salir de la cámara?") },
        text = { Text("La transmisión se detendrá y los padres dejarán de ver y escuchar al bebé.") },
        confirmButton = { TextButton({ confirmExit = false; onChangeRole() }) { Text("Salir", color = Pastel.Alerta) } },
        dismissButton = { TextButton({ confirmExit = false }) { Text("Seguir transmitiendo") } },
    )
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().widthIn(max = 560.dp), verticalAlignment = Alignment.CenterVertically) {
            BackCircle({ confirmExit = true })
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(trf("Cámara de %s", babyName), style = MaterialTheme.typography.titleLarge, color = look.text)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val n = ui.parents.size
                    Pill(if (n == 0) "Esperando" else if (n == 1) "1 padre mirando" else trf("%s padres mirando", n),
                        if (n > 0) Pastel.Ok else Pastel.Aviso, dot = true)
                    Spacer(Modifier.width(8.dp))
                    BatteryPill(ui.battery, ui.charging)
                    if (ui.nightActive) { Spacer(Modifier.width(8.dp)); Pill("Nocturno", look.accent, icon = Icons.Rounded.Bedtime) }
                    val remoteOn by CameraSession.remoteOn.collectAsState()
                    if (remoteOn) { Spacer(Modifier.width(8.dp)); Pill("Internet", Pastel.Ok, icon = Icons.Rounded.Public) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        SoftCard(Modifier.fillMaxWidth().widthIn(max = 560.dp), padding = 10.dp) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(20.dp)).background(Color.Black)) {
                val streamer = CameraSession.streamer
                VideoView(streamer?.videoTrack, Modifier.fillMaxSize(), mirror = streamer?.frontCamera == true)
                SoundMeter(ui.level, Modifier.align(Alignment.BottomEnd).padding(10.dp).size(70.dp, 26.dp))
            }
        }
        Spacer(Modifier.height(14.dp))

        if (ui.justPaired != null) {
            SoftCard(Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bear(BearMood.LOVE, size = 64.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(trf("¡Listo! %s ya puede ver a %s.", ui.justPaired, babyName), Modifier.weight(1f), color = look.text, style = MaterialTheme.typography.titleSmall)
                    IconButton({ CameraSession.dismissPaired() }) { Icon(Icons.Rounded.Close, "Cerrar", tint = look.textSoft) }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (ui.pairingOpen) PairingCard(ui) else {
            BigButton("Vincular a mamá o papá", Modifier.widthIn(max = 560.dp), icon = Icons.Rounded.PersonAdd,
                subtitle = "Muestra un código QR para el otro teléfono") { CameraSession.openPairing() }
        }
        Spacer(Modifier.height(14.dp))

        if (ui.sound != null) {
            SoftCard(Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, null, tint = look.accent)
                    Spacer(Modifier.width(10.dp))
                    Text(trf("Sonando: %s", tr(ui.sound.title)), Modifier.weight(1f), color = look.text, style = MaterialTheme.typography.titleSmall)
                    TextButton({ CameraSession.stopSound() }) { Text("Detener") }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        Row(Modifier.widthIn(max = 560.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Modo ahorro", Modifier.weight(1f), icon = Icons.Rounded.Bedtime, color = look.primarySoft) { CameraSession.setLowPower(true) }
            BigButton("Familia", Modifier.weight(1f), icon = Icons.Rounded.Group, color = look.primarySoft) { showFamily = !showFamily }
        }
        if (showFamily) {
            Spacer(Modifier.height(14.dp))
            FamilyOnCamera()
        }
        Spacer(Modifier.height(14.dp))
        TextButton({ CameraService.stop(ctx) }) {
            Icon(Icons.Rounded.PowerSettingsNew, null, tint = look.textSoft)
            Spacer(Modifier.width(6.dp))
            Text("Detener cámara", color = look.textSoft)
        }
        Text(
            "Consejo: deja el teléfono cargando y a más de 1 metro de la cuna. Puedes bloquear la pantalla: la transmisión continúa.",
            style = MaterialTheme.typography.bodySmall, color = look.textSoft, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp),
        )
    }
}

@Composable
private fun PairingCard(ui: cl.negociospyme.probaby.session.CameraUi) {
    val look = LocalLook.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ui.pairingExpiresAt) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    val left = ((ui.pairingExpiresAt - now) / 1000).coerceAtLeast(0)
    SoftCard(Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Vincular un padre", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = look.text)
            IconButton({ CameraSession.closePairing() }) { Icon(Icons.Rounded.Close, "Cerrar", tint = look.textSoft) }
        }
        Text("En el teléfono de mamá o papá abre ProBaby › “Soy el monitor” y escanea este código.",
            style = MaterialTheme.typography.bodyMedium, color = look.textSoft)
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).padding(10.dp)) {
                QrImage(ui.pairingQr, Modifier.size(220.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("¿No puedes escanear? Usa este código:", style = MaterialTheme.typography.bodyMedium, color = look.textSoft,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(ui.pairingCode.chunked(3).joinToString("  "), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = look.accent, letterSpacing = 4.sp,
            style = MaterialTheme.typography.displaySmall)
        Text(trf("Expira en %s · Ambos teléfonos deben estar en la misma red WiFi", "${left / 60}:${(left % 60).toString().padStart(2, '0')}"),
            style = MaterialTheme.typography.bodySmall, color = look.textSoft, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
private fun FamilyOnCamera() {
    val look = LocalLook.current
    val prefs = ProBabyApp.instance.prefs
    var list by remember { mutableStateOf(prefs.parents()) }
    SoftCard(Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
        Text("Padres autorizados", style = MaterialTheme.typography.titleMedium, color = look.text)
        Spacer(Modifier.height(6.dp))
        if (list.isEmpty()) Text("Todavía no hay teléfonos vinculados.", color = look.textSoft, style = MaterialTheme.typography.bodyMedium)
        list.forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, Modifier.weight(1f), color = look.text, style = MaterialTheme.typography.bodyLarge)
                TextButton({ CameraSession.revoke(p.id); list = prefs.parents() }) { Text("Quitar acceso", color = Pastel.Alerta) }
            }
        }
    }
}

@Composable
private fun LowPowerOverlay(parents: Int, onWake: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures(onDoubleTap = { onWake() }) },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(110.dp).clickable(enabled = false) {}) { Bear(BearMood.SLEEPING, size = 110.dp) }
            Spacer(Modifier.height(8.dp))
            Text(if (parents > 0) "Transmitiendo · ahorro de energía" else "Esperando a mamá o papá",
                color = Color.White.copy(alpha = 0.35f), style = MaterialTheme.typography.bodyMedium)
            Text("Toca dos veces para salir", color = Color.White.copy(alpha = 0.25f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

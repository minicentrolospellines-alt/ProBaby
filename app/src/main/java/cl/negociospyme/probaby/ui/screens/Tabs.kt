package cl.negociospyme.probaby.ui.screens

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SentimentVeryDissatisfied
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import cl.negociospyme.probaby.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cl.negociospyme.core.sound.SoundId
import cl.negociospyme.probaby.BuildConfigInfo
import cl.negociospyme.probaby.ProBabyApp
import cl.negociospyme.probaby.data.BabyEvent
import cl.negociospyme.probaby.data.EventType
import cl.negociospyme.probaby.service.MonitorService
import cl.negociospyme.probaby.session.Link
import cl.negociospyme.probaby.session.MonitorSession
import cl.negociospyme.probaby.session.MonitorUi
import cl.negociospyme.probaby.ui.components.BabyBackground
import cl.negociospyme.probaby.ui.components.Bear
import cl.negociospyme.probaby.ui.components.BearMood
import cl.negociospyme.probaby.ui.components.BigButton
import cl.negociospyme.probaby.ui.components.Pill
import cl.negociospyme.probaby.ui.components.SectionTitle
import cl.negociospyme.probaby.ui.components.Selectable
import cl.negociospyme.probaby.ui.components.SoftCard
import cl.negociospyme.probaby.ui.theme.BabyTheme
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Pastel
import kotlinx.coroutines.delay
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Acción de "volver" de las secciones (vuelve a Inicio). */
val LocalTabBack = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun BackCircle(onClick: () -> Unit, tint: Color = LocalLook.current.text, bg: Color = LocalLook.current.card) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", tint = tint) }
}

@Composable
private fun TabPage(title: String, content: @Composable () -> Unit) {
    val back = LocalTabBack.current
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Row(Modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                BackCircle(back)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall, color = LocalLook.current.text)
            }
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ============================ Actividad ============================

private fun startOfDay(offsetDays: Int = 0): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.DAY_OF_YEAR, offsetDays)
}.timeInMillis

private fun fmtDuration(ms: Long): String {
    val m = ms / 60_000
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}

private fun EventType.icon(): ImageVector = when (this) {
    EventType.CRY -> Icons.Rounded.SentimentVeryDissatisfied
    EventType.MOTION -> Icons.AutoMirrored.Rounded.DirectionsRun
    EventType.LOW_BATTERY -> Icons.Rounded.BatteryAlert
    EventType.DISCONNECTED -> Icons.Rounded.WifiOff
    EventType.RECONNECTED -> Icons.Rounded.Wifi
    EventType.PHOTO -> Icons.Rounded.CameraAlt
    EventType.SOUND -> Icons.Rounded.MusicNote
    EventType.SLEEP_START -> Icons.Rounded.Bedtime
    EventType.SLEEP_END -> Icons.Rounded.WbSunny
}

private fun EventType.color(): Color = when (this) {
    EventType.CRY, EventType.DISCONNECTED, EventType.LOW_BATTERY -> Pastel.Alerta
    EventType.MOTION -> Pastel.Aviso
    EventType.SLEEP_START, EventType.SLEEP_END -> Pastel.LavandaDeep
    else -> Pastel.Ok
}

@Composable
fun ActivityTab() {
    val look = LocalLook.current
    val store = ProBabyApp.instance.events
    var day by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); refresh++ } }
    val from = startOfDay(-day); val to = startOfDay(-day + 1)
    val events = remember(day, refresh) { store.events(from).filter { it.ts < to } }
    val sleeps = remember(day, refresh) { store.sleeps(startOfDay(-day - 1)) }
    val now = System.currentTimeMillis()
    val sleptMs = sleeps.sumOf { s ->
        val st = maxOf(s.start, from); val en = minOf(s.end ?: now, to)
        if (en > st) en - st else 0L
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dayFmt = remember { SimpleDateFormat(if (cl.negociospyme.probaby.I18n.lang == "en") "EEEE, MMMM d" else "EEEE d 'de' MMMM", cl.negociospyme.probaby.I18n.locale) }

    TabPage("Actividad") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Selectable("Hoy", day == 0) { day = 0 }
            Selectable("Ayer", day == 1) { day = 1 }
            Selectable("Hace 2 días", day == 2) { day = 2 }
        }
        Text(dayFmt.format(Date(from)).replaceFirstChar { it.uppercase() }, color = look.textSoft,
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Sueño", fmtDuration(sleptMs), Icons.Rounded.Bedtime, Pastel.LavandaDeep, Modifier.weight(1f))
            StatCard("Llantos", events.count { it.type == EventType.CRY }.toString(), Icons.Rounded.SentimentVeryDissatisfied, Pastel.Alerta, Modifier.weight(1f))
            StatCard("Movimientos", events.count { it.type == EventType.MOTION }.toString(), Icons.AutoMirrored.Rounded.DirectionsRun, Pastel.Aviso, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        SectionTitle("Línea de tiempo")
        if (events.isEmpty()) {
            SoftCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Bear(BearMood.SLEEPING, size = 90.dp)
                    Text("Todo tranquilo por aquí", color = look.textSoft, style = MaterialTheme.typography.bodyLarge)
                }
            }
        } else SoftCard(Modifier.fillMaxWidth()) {
            events.forEach { e -> EventRow(e, timeFmt.format(Date(e.ts))) }
        }
        Spacer(Modifier.height(10.dp))
        Text("El historial se guarda solo en este teléfono durante 30 días. Nunca se guardan imágenes ni audio.",
            style = MaterialTheme.typography.bodySmall, color = look.textSoft)
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    val look = LocalLook.current
    SoftCard(modifier, padding = 12.dp) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = look.text, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = look.textSoft)
    }
}

@Composable
private fun EventRow(e: BabyEvent, time: String) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(time, color = look.textSoft, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(46.dp))
        Box(Modifier.size(32.dp).clip(CircleShape).background(e.type.color().copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(e.type.icon(), null, tint = e.type.color(), modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(e.type.label, color = look.text, style = MaterialTheme.typography.bodyLarge)
            if (e.detail.isNotBlank()) Text(e.detail, color = look.textSoft, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ============================ Sonidos ============================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundsTab(ui: MonitorUi) {
    val look = LocalLook.current
    var minutes by remember { mutableIntStateOf(30) }
    var vol by remember(ui.volume) { mutableFloatStateOf(ui.volume) }
    val connected = ui.link == Link.STREAMING || ui.link == Link.CONNECTED
    TabPage("Sonidos") {
        Text("Se reproducen en el teléfono del bebé. Puedes cambiarlos desde aquí sin entrar a la habitación.",
            color = look.textSoft, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        if (!connected) {
            Pill("Conéctate a la cámara para usar los sonidos", Pastel.Aviso)
            Spacer(Modifier.height(12.dp))
        }
        if (ui.sound != null) {
            SoftCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bear(BearMood.SLEEPING, size = 56.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Sonando ahora", style = MaterialTheme.typography.labelMedium, color = look.textSoft)
                        Text(ui.sound.title, style = MaterialTheme.typography.titleMedium, color = look.text)
                        if (ui.soundEndsAt > 0) {
                            val left = ((ui.soundEndsAt - System.currentTimeMillis()) / 60_000).coerceAtLeast(0)
                            Text(trf("Se apaga en %s min", left), style = MaterialTheme.typography.bodySmall, color = look.textSoft)
                        }
                    }
                    Box(Modifier.size(48.dp).clip(CircleShape).background(Pastel.Alerta).clickable { MonitorSession.stopSound() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Stop, "Detener", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Volumen", style = MaterialTheme.typography.labelMedium, color = look.textSoft)
                Slider(vol, { vol = it }, valueRange = 0.05f..1f, onValueChangeFinished = { MonitorSession.setVolume(vol) })
            }
            Spacer(Modifier.height(14.dp))
        }
        SectionTitle("Apagar después de")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15 to "15 min", 30 to "30 min", 60 to "1 hora", 0 to "Sin límite").forEach { (m, l) ->
                Selectable(l, minutes == m) { minutes = m }
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionTitle("Canciones de cuna")
        SoundGrid(SoundId.entries.filter { it.isMusic }, ui, connected) { MonitorSession.playSound(it, minutes) }
        Spacer(Modifier.height(10.dp))
        SectionTitle("Sonidos relajantes")
        SoundGrid(SoundId.entries.filter { !it.isMusic }, ui, connected) { MonitorSession.playSound(it, minutes) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundGrid(items: List<SoundId>, ui: MonitorUi, enabled: Boolean, onPlay: (SoundId) -> Unit) {
    val look = LocalLook.current
    val palette = listOf(Pastel.Celeste, Pastel.Lavanda, Pastel.Rosa, Pastel.Menta, Pastel.Durazno, Pastel.Miel)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 3) {
        items.forEachIndexed { i, s ->
            val playing = ui.sound == s
            val base = palette[(s.ordinal) % palette.size]
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(base, base.copy(alpha = 0.6f))))
                    .then(if (playing) Modifier.border(3.dp, look.primary, RoundedCornerShape(24.dp)) else Modifier)
                    .clickable(enabled = enabled) { onPlay(s) }
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (s.isMusic) Icons.Rounded.MusicNote else soundIcon(s), null, tint = Pastel.Tinta, modifier = Modifier.size(28.dp))
                Spacer(Modifier.height(6.dp))
                Text(s.title, color = Pastel.Tinta, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
            }
        }
    }
}

private fun soundIcon(s: SoundId): ImageVector = when (s) {
    SoundId.RAIN -> Icons.Rounded.Umbrella
    SoundId.WAVES -> Icons.Rounded.Waves
    SoundId.HEART -> Icons.Rounded.Favorite
    else -> Icons.Rounded.GraphicEq
}

// ============================ Familia ============================

@Composable
fun FamilyTab(ui: MonitorUi, onAddCamera: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val prefs = ProBabyApp.instance.prefs
    var cameras by remember { mutableStateOf(prefs.cameras()) }
    var confirmRevoke by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ui.link) { if (ui.link == Link.STREAMING || ui.link == Link.CONNECTED) MonitorSession.requestFamily() }

    TabPage("Familia") {
        SectionTitle("Cámaras vinculadas")
        SoftCard(Modifier.fillMaxWidth()) {
            cameras.forEach { c ->
                val active = c.id == (prefs.activeCameraId ?: cameras.firstOrNull()?.id)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(look.primarySoft), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Videocam, null, tint = look.primary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = look.text, style = MaterialTheme.typography.bodyLarge)
                        if (active) Text("Viendo ahora", color = Pastel.Ok, style = MaterialTheme.typography.labelMedium)
                    }
                    if (!active) TextButton({ prefs.activeCameraId = c.id; MonitorSession.stop(); MonitorService.start(ctx); cameras = prefs.cameras() }) { Text("Ver") }
                    TextButton({
                        prefs.removeCamera(c.id)
                        if (prefs.activeCameraId == c.id) prefs.activeCameraId = prefs.cameras().firstOrNull()?.id
                        MonitorSession.stop(); cameras = prefs.cameras()
                        if (cameras.isNotEmpty()) MonitorService.start(ctx) else { MonitorService.stop(ctx); onAddCamera() }
                    }) { Text("Olvidar", color = Pastel.Alerta) }
                }
            }
            Spacer(Modifier.height(6.dp))
            BigButton("Agregar otra cámara", icon = Icons.Rounded.Add, color = look.primarySoft, textColor = look.text, onClick = onAddCamera)
        }
        Spacer(Modifier.height(16.dp))
        SectionTitle(trf("Padres con acceso a %s", ui.cameraName.ifBlank { tr("la cámara") }))
        SoftCard(Modifier.fillMaxWidth()) {
            if (ui.family.isEmpty()) Text(
                if (ui.link == Link.STREAMING || ui.link == Link.CONNECTED) "Cargando…" else "Conéctate a la cámara para ver quién tiene acceso.",
                color = look.textSoft, style = MaterialTheme.typography.bodyMedium)
            ui.family.forEach { m ->
                val me = m.id == prefs.deviceId
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (m.online) Pastel.Ok else look.textSoft.copy(alpha = 0.4f)))
                    Spacer(Modifier.width(10.dp))
                    Text(m.name + if (me) tr(" (este teléfono)") else "", Modifier.weight(1f), color = look.text, style = MaterialTheme.typography.bodyLarge)
                    if (!me) TextButton({ confirmRevoke = m.id }) { Text("Quitar", color = Pastel.Alerta) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Para sumar a otro padre o cuidador: en el teléfono del bebé toca “Vincular a mamá o papá” y escanea el código desde su teléfono. Pueden mirar hasta 4 personas a la vez.",
                style = MaterialTheme.typography.bodySmall, color = look.textSoft)
        }
    }
    confirmRevoke?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmRevoke = null },
            title = { Text("¿Quitar acceso?") },
            text = { Text("Ese teléfono dejará de ver y escuchar la cámara de inmediato. Para volver a darle acceso habrá que vincularlo de nuevo.") },
            confirmButton = { TextButton({ MonitorSession.revoke(id); confirmRevoke = null }) { Text("Quitar acceso", color = Pastel.Alerta) } },
            dismissButton = { TextButton({ confirmRevoke = null }) { Text("Cancelar") } },
        )
    }
}

// ============================ Ajustes ============================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(onThemeChanged: (String) -> Unit, onNightChanged: (String) -> Unit, onChangeRole: () -> Unit, onPlans: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val prefs = ProBabyApp.instance.prefs
    var name by remember { mutableStateOf(prefs.babyName) }
    var theme by remember { mutableStateOf(prefs.theme) }
    var night by remember { mutableStateOf(prefs.nightUi) }
    var cry by remember { mutableIntStateOf(prefs.crySensitivity) }
    var motion by remember { mutableIntStateOf(prefs.motionSensitivity) }
    var motionAlerts by remember { mutableStateOf(prefs.motionAlerts) }
    var lowBatt by remember { mutableIntStateOf(prefs.lowBatteryAt) }
    var confirmWipe by remember { mutableStateOf(false) }
    var showLegal by remember { mutableStateOf(false) }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val src: Bitmap = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                val s = maxOf(info.size.width, info.size.height)
                if (s > 600) d.setTargetSize(info.size.width * 600 / s, info.size.height * 600 / s)
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            } else @Suppress("DEPRECATION") MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri)
            FileOutputStream(BabyPhoto.file()).use { src.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            BabyPhoto.version.intValue++
        }
    }

    TabPage("Ajustes") {
        SectionTitle("Bebé")
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { BabyAvatar(64) }
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(name, { name = it.take(30); prefs.babyName = name }, Modifier.weight(1f), singleLine = true,
                    label = { Text("Nombre") }, shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
            }
            Text("Toca la imagen para elegir una foto. Se guarda solo en este teléfono.", style = MaterialTheme.typography.bodySmall,
                color = look.textSoft, modifier = Modifier.padding(top = 8.dp))
        }

        SectionTitle("Tema")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 3) {
            BabyTheme.entries.forEach { t ->
                val sel = theme == t.name
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                        .background(Brush.verticalGradient(listOf(t.top, t.primarySoft)))
                        .then(if (sel) Modifier.border(3.dp, t.primary, RoundedCornerShape(22.dp)) else Modifier)
                        .clickable { theme = t.name; onThemeChanged(t.name) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(t.primary), contentAlignment = Alignment.Center) {
                        if (sel) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(t.title, color = Pastel.Tinta, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            listOf("auto" to "Automático", "day" to "Día", "night" to "Noche").forEach { (k, l) ->
                Selectable(l, night == k) { night = k; onNightChanged(k) }
            }
        }

        SectionTitle("Idioma")
        var lang by remember { mutableStateOf(prefs.lang) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            listOf("auto" to "Automático", "es" to "Español", "en" to "English", "pt" to "Português").forEach { (k, l) ->
                Selectable(l, lang == k) {
                    lang = k; prefs.lang = k
                    cl.negociospyme.probaby.I18n.init(k)
                    (ctx as? android.app.Activity)?.recreate()
                }
            }
        }

        SectionTitle("Alertas")
        SoftCard(Modifier.fillMaxWidth()) {
            Text("Sensibilidad al llanto", style = MaterialTheme.typography.titleSmall, color = look.text)
            LevelPicker(cry) { cry = it; prefs.crySensitivity = it; MonitorSession.pushSensitivity() }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Avisar movimiento", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = look.text)
                Switch(motionAlerts, { motionAlerts = it; prefs.motionAlerts = it })
            }
            if (motionAlerts) LevelPicker(motion) { motion = it; prefs.motionSensitivity = it; MonitorSession.pushSensitivity() }
            Spacer(Modifier.height(12.dp))
            Text(trf("Avisar batería baja de la cámara al %s%%", lowBatt), style = MaterialTheme.typography.titleSmall, color = look.text)
            Slider(lowBatt.toFloat(), { lowBatt = it.toInt() }, valueRange = 10f..40f, steps = 5, onValueChangeFinished = { prefs.lowBatteryAt = lowBatt })
            Text("La alerta de desconexión siempre está activa y suena con el tono de alarma.",
                style = MaterialTheme.typography.bodySmall, color = look.textSoft)
        }

        SectionTitle("Plan")
        val plan by cl.negociospyme.probaby.billing.Plans.state.collectAsState()
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, tint = look.accent)
                Spacer(Modifier.width(8.dp))
                Text(
                    when (plan.access) {
                        cl.negociospyme.probaby.billing.Access.TRIAL -> trf("Prueba gratis · quedan %s días", plan.trialDaysLeft)
                        cl.negociospyme.probaby.billing.Access.SUBSCRIBED -> "ProBaby Premium · activo"
                        cl.negociospyme.probaby.billing.Access.LIFETIME -> "ProBaby para siempre"
                        cl.negociospyme.probaby.billing.Access.FAMILY -> "Premium compartido por tu familia"
                        cl.negociospyme.probaby.billing.Access.EXPIRED -> "Prueba terminada"
                    },
                    style = MaterialTheme.typography.titleSmall, color = look.text,
                )
            }
            TextButton(onPlans) { Text("Ver planes") }
        }

        SectionTitle("Privacidad y seguridad")
        SoftCard(Modifier.fillMaxWidth()) {
            Text("• El video y el audio viajan directo entre tus teléfonos, cifrados (DTLS-SRTP), sin pasar por servidores de NegociosPyme.\n" +
                "• Solo los teléfonos que vinculaste pueden conectarse. Puedes quitar el acceso cuando quieras.\n" +
                "• No guardamos imágenes ni audio. Las fotos que tomes quedan solo en tu galería.",
                style = MaterialTheme.typography.bodyMedium, color = look.textSoft)
            TextButton({ showLegal = true }) { Text("Aviso importante y términos") }
        }

        SectionTitle("Este teléfono")
        SoftCard(Modifier.fillMaxWidth()) {
            TextButton(onChangeRole) { Text("Usar como cámara del bebé") }
            TextButton({ confirmWipe = true }) { Text("Borrar todos los datos de ProBaby", color = Pastel.Alerta) }
            Text(trf("Versión %s · Creado por NegociosPyme", BuildConfigInfo.versionName(ctx)), style = MaterialTheme.typography.bodySmall, color = look.textSoft,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp))
        }
    }

    if (confirmWipe) AlertDialog(
        onDismissRequest = { confirmWipe = false },
        title = { Text("¿Borrar todo?") },
        text = { Text("Se eliminarán las cámaras vinculadas, el historial, la foto del bebé y las preferencias de este teléfono. No se puede deshacer.") },
        confirmButton = { TextButton({
            confirmWipe = false
            MonitorService.stop(ctx)
            ProBabyApp.instance.events.clear()
            BabyPhoto.file().delete()
            ProBabyApp.instance.prefs.wipeAll()
            onChangeRole()
        }) { Text("Borrar", color = Pastel.Alerta) } },
        dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancelar") } },
    )
    if (showLegal) AlertDialog(
        onDismissRequest = { showLegal = false },
        title = { Text("Aviso importante") },
        text = { Text(LEGAL_NOTICE) },
        confirmButton = { TextButton({ showLegal = false }) { Text("Entendido") } },
    )
}

const val LEGAL_NOTICE = "ProBaby es una herramienta complementaria de vigilancia. No es un dispositivo médico, no monitorea la respiración ni signos vitales, no detecta problemas respiratorios y no previene la muerte súbita del lactante.\n\n" +
    "La detección de llanto y movimiento es aproximada: puede fallar o avisar sin motivo. Las alertas dependen de la red WiFi, la batería y el sistema operativo de ambos teléfonos.\n\n" +
    "Nunca reemplaza la supervisión de un adulto. Sigue las recomendaciones de sueño seguro de tu pediatra."

@Composable
private fun LevelPicker(value: Int, onChange: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        listOf(1 to "Baja", 2 to "Media", 3 to "Alta").forEach { (v, l) -> Selectable(l, value == v) { onChange(v) } }
    }
}

package cl.negociospyme.probaby.ui.screens

import cl.negociospyme.probaby.tr
import cl.negociospyme.probaby.trf
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import cl.negociospyme.probaby.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cl.negociospyme.core.rtc.VideoQuality
import cl.negociospyme.probaby.ProBabyApp
import cl.negociospyme.probaby.service.MonitorService
import cl.negociospyme.probaby.session.Link
import cl.negociospyme.probaby.session.MonitorSession
import cl.negociospyme.probaby.session.MonitorUi
import cl.negociospyme.probaby.ui.components.BabyBackground
import cl.negociospyme.probaby.ui.components.BatteryPill
import cl.negociospyme.probaby.ui.components.Bear
import cl.negociospyme.probaby.ui.components.BearMood
import cl.negociospyme.probaby.ui.components.Pill
import cl.negociospyme.probaby.ui.components.RoundControl
import cl.negociospyme.probaby.ui.components.SoftCard
import cl.negociospyme.probaby.ui.components.SoundMeter
import cl.negociospyme.probaby.ui.components.VideoView
import cl.negociospyme.probaby.ui.theme.LocalLook
import cl.negociospyme.probaby.ui.theme.Pastel
import kotlinx.coroutines.delay
import java.io.File

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Inicio", Icons.Rounded.Home),
    ACTIVITY("Actividad", Icons.Rounded.Insights),
    SOUNDS("Sonidos", Icons.Rounded.LibraryMusic),
    FAMILY("Familia", Icons.Rounded.Group),
    SETTINGS("Ajustes", Icons.Rounded.Settings),
}

/** Estado compartido de la foto del bebé (se incrementa al cambiarla). */
object BabyPhoto {
    var version = mutableIntStateOf(0)
    fun file() = File(ProBabyApp.instance.filesDir, "baby.jpg")
}

@Composable
fun MonitorScreen(
    onAddCamera: () -> Unit,
    onNoCameras: () -> Unit,
    onChangeRole: () -> Unit,
    onThemeChanged: (String) -> Unit,
    onNightChanged: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val ui by MonitorSession.ui.collectAsState()
    var tab by remember { mutableStateOf(Tab.HOME) }
    var fullscreen by remember { mutableStateOf(false) }
    var showPlans by remember { mutableStateOf(false) }
    val plan by cl.negociospyme.probaby.billing.Plans.state.collectAsState()
    // Nunca se corta una vigilancia que ya estaba en curso al abrir la pantalla.
    val alreadyWatching = remember { MonitorSession.ui.value.running }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(plan.entitled) {
        cl.negociospyme.probaby.billing.Plans.init(ctx)
        if (plan.entitled || alreadyWatching) MonitorService.start(ctx)
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(ui.link) {
        if (ui.link == Link.REVOKED && ProBabyApp.instance.prefs.cameras().isEmpty()) {
            MonitorService.stop(ctx)
            Toast.makeText(ctx, tr("La cámara quitó el acceso a este teléfono."), Toast.LENGTH_LONG).show()
            onNoCameras()
        }
    }

    if (!plan.entitled && !alreadyWatching) {
        PaywallScreen(onBack = null, onChangeRole = onChangeRole)
        return
    }
    if (showPlans) {
        BackHandler { showPlans = false }
        PaywallScreen(onBack = { showPlans = false }, onChangeRole = onChangeRole)
        return
    }
    if (fullscreen) {
        BackHandler { fullscreen = false }
        FullscreenVideo(ui) { fullscreen = false }
        return
    }
    if (tab != Tab.HOME) BackHandler { tab = Tab.HOME }

    BabyBackground {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                androidx.compose.runtime.CompositionLocalProvider(LocalTabBack provides { tab = Tab.HOME }) {
                Crossfade(tab, label = "tab") { t ->
                    when (t) {
                        Tab.HOME -> HomeTab(ui, onFullscreen = { fullscreen = true }, onSounds = { tab = Tab.SOUNDS }, onPlans = { showPlans = true })
                        Tab.ACTIVITY -> ActivityTab()
                        Tab.SOUNDS -> SoundsTab(ui)
                        Tab.FAMILY -> FamilyTab(ui, onAddCamera)
                        Tab.SETTINGS -> SettingsTab(onThemeChanged, onNightChanged, onChangeRole, onPlans = { showPlans = true })
                    }
                }
                }
            }
            BottomBar(tab) { tab = it }
        }
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(look.card)
            .navigationBarsPadding()
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Tab.entries.forEach { t ->
            val sel = t == current
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { onSelect(t) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (sel) look.primarySoft else Color.Transparent)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) { Icon(t.icon, t.label, tint = if (sel) look.primary else look.textSoft) }
                Text(t.label, style = MaterialTheme.typography.labelSmall, color = if (sel) look.primary else look.textSoft, maxLines = 1)
            }
        }
    }
}

@Composable
fun BabyAvatar(size: Int = 52) {
    val look = LocalLook.current
    val v by BabyPhoto.version
    val bmp = remember(v) {
        val f = BabyPhoto.file()
        if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull() else null
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(look.primarySoft), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, "Foto del bebé", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Bear(BearMood.HAPPY, size = (size * 0.9f).dp)
    }
}

@Composable
fun LinkPill(link: Link) {
    when (link) {
        Link.STREAMING -> Pill("En vivo", Pastel.Ok, dot = true)
        Link.CONNECTED -> Pill("Conectando video…", Pastel.Aviso, dot = true)
        Link.CONNECTING -> Pill("Conectando…", Pastel.Aviso, dot = true)
        Link.RECONNECTING -> Pill("Reconectando…", Pastel.Alerta, dot = true)
        Link.REVOKED -> Pill("Sin acceso", Pastel.Alerta, dot = true)
        Link.IDLE -> Pill("Desconectado", Pastel.Alerta, dot = true)
    }
}

private val mainHandler = Handler(Looper.getMainLooper())

@Composable
private fun HomeTab(ui: MonitorUi, onFullscreen: () -> Unit, onSounds: () -> Unit, onPlans: () -> Unit) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val prefs = ProBabyApp.instance.prefs
    val video by MonitorSession.video.collectAsState()
    val events = ProBabyApp.instance.events
    var sleeping by remember { mutableStateOf(events.openSleep() != null) }
    var showQuality by remember { mutableStateOf(false) }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok && !MonitorSession.setTalking(true)) Toast.makeText(ctx, tr("Intenta de nuevo en un segundo"), Toast.LENGTH_SHORT).show()
    }
    fun photo() = MonitorSession.takePhoto { ok ->
        mainHandler.post { Toast.makeText(ctx, tr(if (ok) "Foto guardada en tu galería (Imágenes/ProBaby)" else "No se pudo tomar la foto"), Toast.LENGTH_SHORT).show() }
    }
    val storagePerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) photo() }

    LaunchedEffect(ui.banner) { if (ui.banner != null) { delay(6000); MonitorSession.dismissBanner() } }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().widthIn(max = 640.dp), verticalAlignment = Alignment.CenterVertically) {
            BabyAvatar()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(prefs.babyName.ifBlank { "Mi bebé" }, style = MaterialTheme.typography.titleLarge, color = look.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinkPill(ui.link)
                    if (ui.remote && (ui.link == Link.STREAMING || ui.link == Link.CONNECTED)) {
                        Spacer(Modifier.width(6.dp)); Pill("Internet", Pastel.LavandaDeep, icon = Icons.Rounded.Public)
                    }
                    Spacer(Modifier.width(6.dp))
                    BatteryPill(ui.battery, ui.charging, prefs.lowBatteryAt)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        TrialBanner(onPlans)

        AnimatedVisibility(ui.banner != null, enter = slideInVertically() + fadeIn(), exit = slideOutVertically() + fadeOut()) {
            SoftCard(Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(bottom = 12.dp), padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Bear(BearMood.LISTENING, size = 48.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(ui.banner ?: "", Modifier.weight(1f), color = look.text, style = MaterialTheme.typography.titleSmall)
                    IconButton({ MonitorSession.dismissBanner() }) { Icon(Icons.Rounded.Close, "Cerrar", tint = look.textSoft) }
                }
            }
        }

        // Video
        SoftCard(Modifier.fillMaxWidth().widthIn(max = 640.dp), padding = 8.dp) {
            Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(22.dp)).background(Color(0xFF0E1330))) {
                if (video != null) {
                    VideoView(video, Modifier.fillMaxSize())
                } else {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Bear(if (ui.link == Link.RECONNECTING) BearMood.WORRIED else BearMood.LISTENING, size = 110.dp)
                        Text(
                            when (ui.link) {
                                Link.RECONNECTING -> "Buscando la cámara…"
                                Link.REVOKED -> "Este teléfono ya no tiene acceso"
                                else -> trf("Conectando con %s…", ui.cameraName.ifBlank { tr("la cámara") })
                            },
                            color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleSmall,
                        )
                        if (ui.link == Link.RECONNECTING) Text("Revisa que el teléfono del bebé tenga WiFi y batería.",
                            color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp))
                    }
                }
                Row(Modifier.align(Alignment.TopStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (ui.nightOn) Pill("Visión nocturna", Pastel.Luna, icon = Icons.Rounded.NightsStay)
                    if (ui.sound != null) { Spacer(Modifier.width(6.dp)); Pill(ui.sound.title, Color.White, icon = Icons.Rounded.MusicNote) }
                }
                Box(Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(8.dp)) {
                    SoundMeter(ui.level, Modifier.size(84.dp, 26.dp))
                }
                IconButton(onFullscreen, Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
                    Icon(Icons.Rounded.Fullscreen, "Pantalla completa", tint = Color.White)
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        // Controles principales
        Row(Modifier.fillMaxWidth().widthIn(max = 640.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundControl(if (ui.listening) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (ui.listening) "Escuchando" else "Silencio",
                active = ui.listening) { MonitorSession.setListening(!ui.listening) }
            RoundControl(Icons.Rounded.Mic, if (ui.talking) "Hablando" else "Hablar", active = ui.talking, activeColor = Pastel.RosaDeep,
                enabled = ui.link == Link.STREAMING) {
                if (ui.talking) MonitorSession.setTalking(false)
                else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    if (!MonitorSession.setTalking(true)) Toast.makeText(ctx, tr("Intenta de nuevo en un segundo"), Toast.LENGTH_SHORT).show()
                } else micPerm.launch(Manifest.permission.RECORD_AUDIO)
            }
            RoundControl(Icons.Rounded.MusicNote, "Canciones", active = ui.sound != null, activeColor = look.accent, enabled = ui.link == Link.STREAMING || ui.link == Link.CONNECTED, onClick = onSounds)
            RoundControl(Icons.Rounded.PhotoCamera, "Foto", enabled = video != null) {
                if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
                    storagePerm.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                else photo()
            }
        }
        if (ui.talking) {
            Spacer(Modifier.height(8.dp))
            Text("Tu voz se escucha en la habitación del bebé. Toca de nuevo para terminar.", color = look.textSoft,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))

        // Controles de cámara
        SoftCard(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundControl(Icons.Rounded.Cameraswitch, if (ui.frontCamera) "Frontal" else "Trasera", size = 50.dp) { MonitorSession.switchCamera() }
                RoundControl(Icons.Rounded.HighQuality, trf("Calidad %s", tr(ui.quality.label)), size = 50.dp, active = showQuality) { showQuality = !showQuality }
                val nightLabel = when (ui.nightMode) { "on" -> "Nocturno"; "off" -> "Normal"; else -> "Auto" }
                RoundControl(if (ui.nightMode == "off") Icons.Rounded.WbSunny else Icons.Rounded.NightsStay, trf("Visión: %s", tr(nightLabel)), size = 50.dp,
                    active = ui.nightMode == "on") {
                    MonitorSession.setNight(when (ui.nightMode) { "auto" -> "on"; "on" -> "off"; else -> "auto" })
                }
            }
            AnimatedVisibility(showQuality) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    VideoQuality.entries.forEach { q ->
                        cl.negociospyme.probaby.ui.components.Selectable(q.label, ui.quality == q) {
                            MonitorSession.setQuality(q); prefs.quality = q.name
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Registro de sueño
        SoftCard(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Bear(if (sleeping) BearMood.SLEEPING else BearMood.HAPPY, size = 64.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (sleeping) "Durmiendo" else "Despierto", style = MaterialTheme.typography.titleMedium, color = look.text)
                    Text(if (sleeping) "Toca cuando despierte para registrar el sueño" else "Toca cuando se duerma",
                        style = MaterialTheme.typography.bodySmall, color = look.textSoft)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (sleeping) look.accent else look.primary)
                        .clickable { if (sleeping) events.endSleep() else events.startSleep(); sleeping = !sleeping }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (sleeping) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (sleeping) "Despertó" else "Se durmió", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun FullscreenVideo(ui: MonitorUi, onExit: () -> Unit) {
    val video by MonitorSession.video.collectAsState()
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onExit)) {
        VideoView(video, Modifier.fillMaxSize())
        Row(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            BackCircle(onExit, tint = Color.White, bg = Color.Black.copy(alpha = 0.4f))
            Spacer(Modifier.width(10.dp))
            LinkPill(ui.link)
            Spacer(Modifier.width(8.dp))
            BatteryPill(ui.battery, ui.charging)
        }
        Box(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(16.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.4f)).padding(8.dp)) {
            SoundMeter(ui.level, Modifier.size(100.dp, 30.dp))
        }
        Text("Toca la imagen o la flecha para salir", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp))
    }
}

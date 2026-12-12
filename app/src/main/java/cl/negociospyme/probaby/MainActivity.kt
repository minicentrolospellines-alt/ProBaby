package cl.negociospyme.probaby

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import cl.negociospyme.probaby.service.CameraService
import cl.negociospyme.probaby.service.MonitorService
import cl.negociospyme.probaby.ui.screens.CameraScreen
import cl.negociospyme.probaby.ui.screens.MonitorScreen
import cl.negociospyme.probaby.ui.screens.PairScreen
import cl.negociospyme.probaby.ui.screens.WelcomeScreen
import cl.negociospyme.probaby.ui.theme.ProBabyTheme

enum class Route { WELCOME, CAMERA, PAIR, MONITOR }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = ProBabyApp.instance.prefs

        fun initial(): Route = when (prefs.role) {
            "camera" -> Route.CAMERA
            "monitor" -> if (prefs.cameras().isEmpty()) Route.PAIR else Route.MONITOR
            else -> Route.WELCOME
        }

        setContent {
            var themeId by remember { mutableStateOf(prefs.theme) }
            var nightPref by remember { mutableStateOf(prefs.nightUi) }
            var route by remember { mutableStateOf(initial()) }

            fun resetRole() {
                CameraService.stop(this)
                MonitorService.stop(this)
                prefs.role = null
                route = Route.WELCOME
            }

            ProBabyTheme(themeId, nightPref) {
                AnimatedContent(route, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "nav") { r ->
                    when (r) {
                        Route.WELCOME -> WelcomeScreen(
                            onCamera = { prefs.role = "camera"; route = Route.CAMERA },
                            onMonitor = { prefs.role = "monitor"; route = if (prefs.cameras().isEmpty()) Route.PAIR else Route.MONITOR },
                        )
                        Route.CAMERA -> {
                            BackHandler { moveTaskToBack(true) }
                            CameraScreen(onChangeRole = ::resetRole)
                        }
                        Route.PAIR -> {
                            BackHandler {
                                if (prefs.cameras().isEmpty()) { prefs.role = null; route = Route.WELCOME } else route = Route.MONITOR
                            }
                            PairScreen(
                                onPaired = { route = Route.MONITOR },
                                onBack = if (prefs.cameras().isEmpty()) ({ prefs.role = null; route = Route.WELCOME }) else ({ route = Route.MONITOR }),
                            )
                        }
                        Route.MONITOR -> {
                            BackHandler { moveTaskToBack(true) }
                            MonitorScreen(
                                onAddCamera = { route = Route.PAIR },
                                onNoCameras = { route = Route.PAIR },
                                onChangeRole = ::resetRole,
                                onThemeChanged = { themeId = it; prefs.theme = it },
                                onNightChanged = { nightPref = it; prefs.nightUi = it },
                            )
                        }
                    }
                }
            }
        }
    }
}

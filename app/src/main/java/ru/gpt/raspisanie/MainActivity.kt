package ru.gpt.raspisanie

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    /** День из уведомления. */
    private val requested = MutableStateFlow<LocalDate?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        read(intent)
        Sync.schedule(this)
        setContent { App() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(intent: Intent?) {
        val date = intent?.getStringExtra("date") ?: return
        intent.removeExtra("date")
        requested.value = runCatching { LocalDate.parse(date) }.getOrNull()
    }

    @Composable
    private fun App() {
        val store = remember { Store.get(this) }
        val version by store.version.collectAsState()
        val theme = remember(version) { store.theme }
        val dark = when (theme) {
            1 -> false
            2 -> true
            else -> isSystemInDarkTheme()
        }
        LaunchedEffect(dark) {
            val clear = android.graphics.Color.TRANSPARENT
            val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
            enableEdgeToEdge(bars, bars)
        }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        val group = remember(version) { store.group }
        LaunchedEffect(group?.id) {
            if (group != null && Build.VERSION.SDK_INT >= 33 && !Notes.allowed(this@MainActivity)) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        var screen by rememberSaveable { mutableStateOf("home") }
        val date by requested.collectAsState()
        LaunchedEffect(date) { if (date != null) screen = "home" }

        val hue = remember(version) { store.hue }
        val wallpaper = remember(version) { store.wallpaperColors }
        val black = remember(version) { store.black }

        val holiday = remember(version) { store.holidayActive() }

        AppTheme(dark, hue, wallpaper, black) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Box(Modifier.safeDrawingPadding()) {
                    if (holiday) SnowLayer(Modifier.fillMaxSize(), dark)
                    Box(Modifier.fillMaxSize().padding(top = if (holiday) 24.dp else 0.dp)) {
                        BackHandler(screen != "home") { screen = "home" }
                        when {
                            group == null -> GroupScreen(onDone = { screen = "home" }, onBack = null)
                            screen == "groups" -> GroupScreen(onDone = { screen = "home" }, onBack = { screen = "home" })
                            screen == "teachers" -> TeacherScreen(onBack = { screen = "home" })
                            screen == "stats" -> StatsScreen(onBack = { screen = "home" })
                            screen == "settings" -> SettingsScreen(onBack = { screen = "home" }, onGroup = { screen = "groups" })
                            else -> HomeScreen(
                                requested = date,
                                onRequestedShown = { requested.value = null },
                                onGroup = { screen = "groups" },
                                onSettings = { screen = "settings" },
                                onTeachers = { screen = "teachers" },
                                onStats = { screen = "stats" },
                            )
                        }
                    }
                    if (holiday) Garland(Modifier.align(Alignment.TopCenter))
                }
            }
        }
    }
}

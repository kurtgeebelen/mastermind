package io.github.kurtgeebelen.codekraker

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kurtgeebelen.codekraker.engine.Match
import io.github.kurtgeebelen.codekraker.engine.Player
import io.github.kurtgeebelen.codekraker.engine.Settings
import io.github.kurtgeebelen.codekraker.engine.SoloGame
import io.github.kurtgeebelen.codekraker.net.NsdNetwork
import io.github.kurtgeebelen.codekraker.ui.DuelScreen
import io.github.kurtgeebelen.codekraker.ui.MenuScreen
import io.github.kurtgeebelen.codekraker.ui.ProblemDialog
import io.github.kurtgeebelen.codekraker.ui.SoloScreen
import io.github.kurtgeebelen.codekraker.ui.theme.CodekrakerTheme
import java.io.File
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val settingsStore by lazy { JsonFileStore(File(filesDir, "settings.json"), Settings::toJson, Settings::fromJson) }

    /** This installation's random id for two-phone play, made and saved on first use. */
    private val playerId: String by lazy {
        val settings = settingsStore.load() ?: Settings()
        settings.playerId.ifEmpty {
            UUID.randomUUID().toString().also { settingsStore.save(settings.copy(playerId = it)) }
        }
    }

    private val viewModel: GameViewModel by viewModels {
        viewModelFactory {
            initializer {
                playerId // Saved before the view model reads the settings, so it keeps the id.
                GameViewModel(
                    store = JsonFileStore(File(filesDir, "game.json"), SoloGame::toJson, SoloGame::fromJson),
                    settingsStore = settingsStore,
                )
            }
        }
    }

    private val duelViewModel: DuelViewModel by viewModels {
        viewModelFactory {
            initializer {
                DuelViewModel(
                    network = NsdNetwork(applicationContext),
                    store = JsonFileStore(File(filesDir, "match.json"), Match::toJson, Match::fromJson),
                    me = Player(playerId, deviceName()),
                )
            }
        }
    }

    /** The name the other player sees: the phone's name from its settings. */
    private fun deviceName(): String =
        android.provider.Settings.Global.getString(contentResolver, android.provider.Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Light status and navigation bar icons on the dark table.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            CodekrakerTheme {
                App(viewModel, duelViewModel)
            }
        }
    }

    /** The app is no longer visible: Android may kill it from here on, so save now. */
    override fun onStop() {
        super.onStop()
        viewModel.save()
    }
}

/**
 * Shows the current screen: two-phone play while a match runs, otherwise the menu or the
 * game alone. There, the back button goes to the menu (the game is kept).
 */
@Composable
fun App(vm: GameViewModel, duel: DuelViewModel) {
    if (duel.phase != null) {
        DuelScreen(duel, manual = vm.settings.manual, onManual = vm::chooseManual)
    } else {
        BackHandler(enabled = vm.screen != Screen.MENU) { vm.toMenu() }
        when (vm.screen) {
            Screen.MENU -> MenuScreen(vm, duel)
            Screen.SOLO -> SoloScreen(vm)
        }
    }
    duel.problem?.let { ProblemDialog(it, onDismiss = duel::dismissProblem) }
}

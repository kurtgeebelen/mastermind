package io.github.kurtgeebelen.codekraker.ui

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.kurtgeebelen.codekraker.DuelViewModel
import io.github.kurtgeebelen.codekraker.GameViewModel
import io.github.kurtgeebelen.codekraker.R
import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.ui.theme.WoodColors

/** Android 17's permission for the local network; two-phone play needs it (see CLAUDE.md). */
private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

/**
 * The start screen: continue a game, choose the rules, start a game alone, or start or join
 * a game on two phones.
 */
@Composable
fun MenuScreen(vm: GameViewModel, duel: DuelViewModel) {
    var confirmNewGame by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    // Two-phone play waits for the "Nearby devices" permission (Android 17 and newer only).
    val context = LocalContext.current
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) afterPermission?.invoke() else permissionDenied = true
        afterPermission = null
    }
    val withNetwork = { action: () -> Unit ->
        if (Build.VERSION.SDK_INT >= 37 && context.checkSelfPermission(LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            afterPermission = action
            permission.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            action()
        }
    }
    Column(
        Modifier.fillMaxSize().background(WoodColors.Background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.displaySmall,
                color = WoodColors.Text,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp).testTag("title"),
            )
            PegRow(Code.of(0, 3, 2, 1), 36.dp, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
            if (vm.canContinue) {
                Button(onClick = vm::continueGame, modifier = Modifier.fillMaxWidth().testTag("continue")) {
                    Text(stringResource(R.string.menu_continue))
                }
            }
            duel.resumable?.let { name ->
                Button(onClick = { withNetwork(duel::resume) }, modifier = Modifier.fillMaxWidth().testTag("continueDuel")) {
                    Text(if (name.isEmpty()) stringResource(R.string.friend_continue_unnamed) else stringResource(R.string.friend_continue, name))
                }
            }

            SectionTitle(stringResource(R.string.menu_rules))
            for (preset in Preset.entries) {
                Choice(presetName(preset), presetText(preset), selected = vm.settings.preset == preset, tag = "preset-${preset.name}") {
                    vm.choose(preset)
                }
            }
            Text(stringResource(R.string.pins_help), color = WoodColors.TextDim, style = MaterialTheme.typography.bodyMedium)

            SectionTitle(stringResource(R.string.menu_alone))
            Text(stringResource(R.string.menu_alone_text), color = WoodColors.TextDim, style = MaterialTheme.typography.bodyMedium)
            val newGame = { if (vm.canContinue) confirmNewGame = true else vm.newGame() }
            if (vm.canContinue) {
                OutlinedButton(onClick = newGame, modifier = Modifier.fillMaxWidth().testTag("newGame")) {
                    Text(stringResource(R.string.new_game))
                }
            } else {
                Button(onClick = newGame, modifier = Modifier.fillMaxWidth().testTag("newGame")) {
                    Text(stringResource(R.string.new_game))
                }
            }

            SectionTitle(stringResource(R.string.menu_friend))
            Text(stringResource(R.string.menu_friend_text), color = WoodColors.TextDim, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { withNetwork { duel.host(vm.settings.preset.rules) } },
                    modifier = Modifier.weight(1f).testTag("hostGame"),
                ) { Text(stringResource(R.string.friend_host)) }
                OutlinedButton(onClick = { withNetwork(duel::join) }, modifier = Modifier.weight(1f).testTag("joinGame")) {
                    Text(stringResource(R.string.friend_join))
                }
            }
        }
    }

    if (permissionDenied) {
        AlertDialog(
            onDismissRequest = { permissionDenied = false },
            title = { Text(stringResource(R.string.permission_title)) },
            text = { Text(stringResource(R.string.permission_text)) },
            confirmButton = { TextButton(onClick = { permissionDenied = false }) { Text(stringResource(R.string.ok)) } },
        )
    }

    if (confirmNewGame) ConfirmNewGame(onConfirm = { confirmNewGame = false; vm.newGame() }, onDismiss = { confirmNewGame = false })
}

@Composable
fun ConfirmNewGame(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.confirm_new_title)) },
        text = { Text(stringResource(R.string.confirm_new_text)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirmNewGame")) { Text(stringResource(R.string.new_game)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

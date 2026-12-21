package io.github.kurtgeebelen.codekraker.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.kurtgeebelen.codekraker.GameViewModel
import io.github.kurtgeebelen.codekraker.R
import io.github.kurtgeebelen.codekraker.engine.Board
import io.github.kurtgeebelen.codekraker.engine.SoloGame
import kotlinx.coroutines.delay

/** Pause after the last answer before the game-over dialog, so the player sees the pins land. */
const val GameOverDelayMillis = 1000L

/** A game alone: the phone made the code, the player cracks it. */
@Composable
fun SoloScreen(vm: GameViewModel) {
    val game = vm.game ?: return
    var confirmNewGame by remember { mutableStateOf(false) }
    var showGameOver by remember(game.seed) { mutableStateOf(false) }
    LaunchedEffect(game.seed, game.isOver) {
        if (game.isOver) {
            delay(GameOverDelayMillis)
            showGameOver = true
        }
    }
    val entry = vm.entry
    PlayLayout(
        status = { Status(lastRow(game.board), soloTurn(game)) },
        board = { modifier ->
            CodeBoard(
                game.board,
                secret = game.secret.takeIf { game.isOver },
                modifier = modifier.testTag("board"),
                entry = entry,
                onSlotTap = vm::tapSlot,
            )
        },
        controls = entry?.let { { GuessControls(it, onPick = vm::pick, onErase = vm::erase, onGuess = { vm.guess() }) } },
    ) {
        BarButton(R.drawable.ic_menu, stringResource(R.string.menu), "menu", onClick = vm::toMenu)
        BarButton(R.drawable.ic_new_game, stringResource(R.string.new_game), "newGame") {
            if (game.isOver || game.board.rows.isEmpty()) vm.newGame() else confirmNewGame = true
        }
    }

    if (confirmNewGame) ConfirmNewGame(onConfirm = { confirmNewGame = false; vm.newGame() }, onDismiss = { confirmNewGame = false })

    if (showGameOver) {
        val guesses = game.board.rows.size
        AlertDialog(
            onDismissRequest = { showGameOver = false },
            title = { Text(stringResource(if (game.isCracked) R.string.cracked_title else R.string.not_cracked_title)) },
            text = {
                Text(if (game.isCracked) pluralStringResource(R.plurals.won_text, guesses, guesses) else stringResource(R.string.lost_text))
            },
            confirmButton = {
                TextButton(onClick = { showGameOver = false; vm.newGame() }, modifier = Modifier.testTag("playAgain")) {
                    Text(stringResource(R.string.new_game))
                }
            },
            dismissButton = { TextButton(onClick = { showGameOver = false }) { Text(stringResource(R.string.close)) } },
            modifier = Modifier.testTag("gameOver"),
        )
    }
}

/**
 * The answer to the last guess in words, or what the game is about before the first one:
 * for the code maker, [breaker] is the name of the other player.
 */
@Composable
fun lastRow(board: Board, breaker: String? = null): String {
    val rows = board.rules.rows
    val last = board.rows.lastOrNull() ?: return if (breaker == null) {
        pluralStringResource(R.plurals.start_text, rows, rows)
    } else {
        pluralStringResource(R.plurals.maker_start, rows, breaker, rows)
    }
    return stringResource(R.string.row_result, board.rows.size, pinsText(last.feedback))
}

@Composable
private fun soloTurn(game: SoloGame): String = when {
    game.isCracked -> stringResource(R.string.cracked_title)
    game.isOver -> stringResource(R.string.not_cracked_title)
    else -> stringResource(R.string.turn_guess)
}

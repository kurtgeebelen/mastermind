package io.github.kurtgeebelen.codekraker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kurtgeebelen.codekraker.DuelPhase
import io.github.kurtgeebelen.codekraker.DuelProblem
import io.github.kurtgeebelen.codekraker.DuelViewModel
import io.github.kurtgeebelen.codekraker.R
import io.github.kurtgeebelen.codekraker.engine.Duel
import io.github.kurtgeebelen.codekraker.engine.Match
import io.github.kurtgeebelen.codekraker.engine.Role
import io.github.kurtgeebelen.codekraker.engine.Verdict
import io.github.kurtgeebelen.codekraker.ui.theme.WoodColors
import kotlinx.coroutines.delay

/** After this long without finding a game, a hint about the Wi-Fi appears. */
private const val NoGameHintMillis = 8_000L

/**
 * Two-phone play: the screen for the current [DuelPhase]. [manual] is the player's choice to
 * place the pins by hand as code maker; [onManual] changes it.
 */
@Composable
fun DuelScreen(vm: DuelViewModel, manual: Boolean, onManual: (Boolean) -> Unit) {
    var confirmLeave by remember { mutableStateOf(false) }
    BackHandler {
        if (vm.phase == DuelPhase.PLAYING) confirmLeave = true else vm.leave()
    }
    when (vm.phase) {
        DuelPhase.HOSTING -> HostLobby(vm)
        DuelPhase.JOINING -> JoinLobby(vm)
        DuelPhase.PLAYING -> DuelPlay(vm, manual, onManual, onLeave = { confirmLeave = true })
        null -> Unit
    }
    if (confirmLeave) {
        val name = vm.match?.opponent?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.leave_title)) },
            text = { Text(stringResource(R.string.leave_text, name)) },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; vm.leave() }, modifier = Modifier.testTag("confirmLeave")) {
                    Text(stringResource(R.string.leave))
                }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** The host waits for the other phone. */
@Composable
private fun HostLobby(vm: DuelViewModel) {
    val match = vm.match ?: return
    Lobby(stringResource(R.string.host_title), onCancel = vm::leave) {
        Text(stringResource(R.string.host_text), color = WoodColors.TextDim, textAlign = TextAlign.Center)
        Text(stringResource(R.string.host_name, match.me.name), color = WoodColors.Text, textAlign = TextAlign.Center, modifier = Modifier.testTag("hostName"))
        match.rules?.let { Text(stringResource(R.string.host_rules, rulesText(it)), color = WoodColors.TextDim, textAlign = TextAlign.Center) }
        CircularProgressIndicator(color = WoodColors.Accent, modifier = Modifier.padding(16.dp).size(40.dp))
    }
}

/** The guest picks one of the games found on the network. */
@Composable
private fun JoinLobby(vm: DuelViewModel) {
    var showHint by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(NoGameHintMillis)
        showHint = true
    }
    Lobby(stringResource(R.string.join_title), onCancel = vm::leave) {
        for (offer in vm.offers) {
            Text(
                offer.name,
                color = WoodColors.Text,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(WoodColors.ChoiceSelected)
                    .clickable { vm.choose(offer) }.padding(16.dp).testTag("offer"),
            )
        }
        Text(stringResource(R.string.join_searching), color = WoodColors.TextDim, textAlign = TextAlign.Center)
        CircularProgressIndicator(color = WoodColors.Accent, modifier = Modifier.padding(8.dp).size(32.dp))
        if (showHint && vm.offers.isEmpty()) {
            Text(stringResource(R.string.join_none), color = WoodColors.TextDim, textAlign = TextAlign.Center, modifier = Modifier.testTag("noGameHint"))
        }
    }
}

@Composable
private fun Lobby(title: String, onCancel: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(WoodColors.Background).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = WoodColors.Text, modifier = Modifier.padding(vertical = 16.dp))
            content()
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().testTag("cancel")) { Text(stringResource(R.string.cancel)) }
        }
    }
}

/** In a match: waiting for a game, making the code, or the game itself. */
@Composable
private fun DuelPlay(vm: DuelViewModel, manual: Boolean, onManual: (Boolean) -> Unit, onLeave: () -> Unit) {
    val match = vm.match ?: return
    val duel = match.duel
    val name = match.opponent?.name.orEmpty()
    val banner = when {
        vm.connected -> null
        match.opponent == null -> stringResource(R.string.connecting)
        else -> stringResource(R.string.connection_lost, name)
    }
    when {
        match.opponent == null && duel == null -> Lobby(stringResource(R.string.connecting), onCancel = vm::leave) {
            CircularProgressIndicator(color = WoodColors.Accent, modifier = Modifier.padding(16.dp).size(40.dp))
        }
        duel == null -> Panel(banner, onLeave) {
            if (match.role == Role.HOST) {
                Text(stringResource(R.string.joined, name), style = MaterialTheme.typography.headlineSmall, color = WoodColors.Text, textAlign = TextAlign.Center)
                match.rules?.let { Text(rulesText(it), color = WoodColors.TextDim, textAlign = TextAlign.Center) }
                MakerChoice(match, name, vm::newGame)
            } else {
                Text(stringResource(R.string.waiting_game, name), color = WoodColors.Text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.testTag("waitingGame"))
                CircularProgressIndicator(color = WoodColors.Accent, modifier = Modifier.padding(16.dp).size(40.dp))
            }
        }
        duel.isMaker && duel.secret == null -> CodeSetup(vm, match, name, manual, onManual, banner, onLeave)
        else -> DuelGame(vm, match, duel, name, banner, onLeave)
    }
}

/** A screen with a centred column, and the bottom bar with "Leave". */
@Composable
private fun Panel(banner: String?, onLeave: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(WoodColors.Background)) {
        Column(
            Modifier.weight(1f).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (banner != null) Banner(banner)
                content()
            }
        }
        BottomBar { LeaveButton(onLeave) }
    }
}

@Composable
private fun RowScope.LeaveButton(onLeave: () -> Unit) =
    BarButton(R.drawable.ic_leave, stringResource(R.string.leave), "leave", onClick = onLeave)

/** Host: who makes the code of the next game. Taking turns is the suggested (filled) button. */
@Composable
private fun MakerChoice(match: Match, name: String, onChoose: (hostMakes: Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.choose_maker), color = WoodColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (hostMakes in listOf(true, false)) {
                val label = if (hostMakes) stringResource(R.string.maker_me) else stringResource(R.string.maker_them, name)
                val modifier = Modifier.weight(1f).testTag(if (hostMakes) "makerMe" else "makerThem")
                if (hostMakes == match.hostMakesNext) {
                    Button(onClick = { onChoose(hostMakes) }, modifier = modifier) { Text(label, maxLines = 1) }
                } else {
                    OutlinedButton(onClick = { onChoose(hostMakes) }, modifier = modifier) { Text(label, maxLines = 1) }
                }
            }
        }
    }
}

/** The points so far: "You 3 – 5 Tablet". */
@Composable
private fun ScoreLine(match: Match, name: String) {
    val score = match.score
    Text(
        stringResource(R.string.score, score.mine, score.theirs, name),
        color = WoodColors.Accent,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag("score"),
    )
}

/** The code maker puts the secret code together, and chooses who places the pins. */
@Composable
private fun CodeSetup(
    vm: DuelViewModel,
    match: Match,
    name: String,
    manual: Boolean,
    onManual: (Boolean) -> Unit,
    banner: String?,
    onLeave: () -> Unit,
) {
    val entry = vm.entry ?: return
    Panel(banner, onLeave) {
        ScoreLine(match, name)
        Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineSmall, color = WoodColors.Text, textAlign = TextAlign.Center)
        Text(stringResource(R.string.setup_text, name), color = WoodColors.TextDim, textAlign = TextAlign.Center)
        EntryRow(entry, 52.dp, vm::tapSlot, Modifier.clip(RoundedCornerShape(12.dp)).background(WoodColors.Board).padding(6.dp).testTag("codeRow"))
        Palette(entry.rules.colors, entry::canPut, vm::pick)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = vm::erase, enabled = !entry.isEmpty, modifier = Modifier.weight(1f).testTag("erase")) {
                Icon(painterResource(R.drawable.ic_backspace), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.erase))
            }
            OutlinedButton(onClick = vm::randomCode, modifier = Modifier.weight(1f).testTag("random")) {
                Icon(painterResource(R.drawable.ic_shuffle), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.random))
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.pins_who))
            Choice(stringResource(R.string.pins_auto), stringResource(R.string.pins_auto_text), selected = !manual, tag = "manual-false") { onManual(false) }
            Choice(stringResource(R.string.pins_manual), stringResource(R.string.pins_manual_text), selected = manual, tag = "manual-true") { onManual(true) }
        }
        Button(onClick = { vm.ready(manual) }, enabled = entry.isComplete, modifier = Modifier.fillMaxWidth().testTag("ready")) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.ready))
        }
    }
}

/** A game on two phones, from either side: the board, and what this player does now. */
@Composable
private fun DuelGame(vm: DuelViewModel, match: Match, duel: Duel, name: String, banner: String?, onLeave: () -> Unit) {
    var showGameOver by remember(duel.info.id) { mutableStateOf(false) }
    LaunchedEffect(duel.info.id, duel.isOver) {
        if (duel.isOver) {
            delay(GameOverDelayMillis)
            showGameOver = true
        }
    }
    val entry = vm.entry?.takeIf { duel.canGuess }
    val pins = vm.pins?.takeIf { duel.awaitsAnswer }
    val shownCode = if (duel.isMaker) duel.secret else duel.code?.takeIf { duel.isOver }
    PlayLayout(
        status = {
            ScoreLine(match, name)
            Status(if (duel.isStarted) lastRow(duel.board, name.takeIf { duel.isMaker }) else rulesText(duel.rules), duelTurn(duel, name))
        },
        board = { modifier ->
            CodeBoard(
                duel.board,
                secret = shownCode,
                modifier = modifier.testTag("board"),
                entry = entry,
                pending = duel.pending,
                wrongRows = duel.wrongRows,
                onSlotTap = if (entry != null) vm::tapSlot else null,
            )
        },
        controls = when {
            duel.isOver -> {
                {
                    if (match.role == Role.HOST) {
                        MakerChoice(match, name, vm::newGame)
                    } else {
                        Text(stringResource(R.string.waiting_new_game, name), color = WoodColors.TextDim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(8.dp))
                    }
                    Text(stringResource(R.string.score_help), color = WoodColors.TextDim, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            entry != null -> { { GuessControls(entry, onPick = vm::pick, onErase = vm::erase, onGuess = { vm.guess() }) } }
            pins != null -> { { PinPad(duel.secret!!, duel.pending!!, duel.board.rows.size + 1, pins, vm::tapPin, vm::answer) } }
            else -> null
        },
        banner = banner,
    ) {
        LeaveButton(onLeave)
    }

    if (showGameOver) GameOver(duel, name, onDismiss = { showGameOver = false })
}

/** What this player does now, or waits for. */
@Composable
private fun duelTurn(duel: Duel, name: String): String = when {
    duel.isOver && duel.isMaker -> stringResource(if (duel.board.isCracked) R.string.their_cracked_title else R.string.their_not_cracked_title)
    duel.isOver -> stringResource(if (duel.board.isCracked) R.string.cracked_title else R.string.not_cracked_title)
    !duel.isStarted -> stringResource(R.string.waiting_code, name)
    duel.isMaker && duel.awaitsAnswer -> stringResource(R.string.place_pins)
    duel.isMaker -> stringResource(R.string.waiting_guess, name)
    duel.pending != null -> if (duel.manual) stringResource(R.string.waiting_pins, name) else stringResource(R.string.waiting_answer)
    else -> stringResource(R.string.turn_guess)
}

/** The end of a game: who cracked what, the points, and whether the pins were right. */
@Composable
private fun GameOver(duel: Duel, name: String, onDismiss: () -> Unit) {
    val guesses = duel.board.rows.size
    val cracked = duel.board.isCracked
    val points = duel.board.makerPoints
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        duel.isMaker && cracked -> R.string.their_cracked_title
                        duel.isMaker -> R.string.their_not_cracked_title
                        cracked -> R.string.cracked_title
                        else -> R.string.not_cracked_title
                    },
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        duel.isMaker && cracked -> pluralStringResource(R.plurals.their_cracked_text, guesses, name, guesses)
                        duel.isMaker -> stringResource(R.string.their_not_cracked_text, name)
                        cracked -> pluralStringResource(R.plurals.won_duel_text, guesses, name, guesses)
                        else -> stringResource(R.string.lost_duel_text, name)
                    },
                )
                Text(if (duel.isMaker) pluralStringResource(R.plurals.points_me, points, points) else pluralStringResource(R.plurals.points_them, points, name, points))
                val verdict = duel.verdict
                val check = when {
                    duel.isMaker && !duel.manual -> null
                    duel.isMaker -> stringResource(if (verdict == Verdict.MISTAKES) R.string.verdict_mine_mistakes else R.string.verdict_mine_right)
                    verdict == null -> stringResource(R.string.verdict_pending)
                    verdict == Verdict.RIGHT -> stringResource(if (duel.manual) R.string.verdict_right_manual else R.string.verdict_right_auto, name)
                    verdict == Verdict.MISTAKES -> stringResource(R.string.verdict_mistakes, name)
                    else -> stringResource(R.string.verdict_dishonest, name)
                }
                if (check != null) {
                    Text(check, fontWeight = if (verdict == Verdict.RIGHT) null else FontWeight.Bold, modifier = Modifier.testTag("verdict"))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("gameOverOk")) { Text(stringResource(R.string.ok)) } },
        modifier = Modifier.testTag("gameOver"),
    )
}

/** Why two-phone play stopped. */
@Composable
fun ProblemDialog(problem: DuelProblem, onDismiss: () -> Unit) {
    val text = when (problem) {
        DuelProblem.VERSION_MISMATCH -> R.string.problem_version
        DuelProblem.BUSY -> R.string.problem_busy
        DuelProblem.OPPONENT_LEFT -> R.string.problem_left
        DuelProblem.BROKEN -> R.string.problem_broken
        DuelProblem.CONNECT_FAILED -> R.string.problem_connect
        DuelProblem.NETWORK_FAILED -> R.string.problem_network
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.problem_title)) },
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("problemOk")) { Text(stringResource(R.string.ok)) } },
        modifier = Modifier.testTag("problem"),
    )
}

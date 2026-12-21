package io.github.kurtgeebelen.codekraker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kurtgeebelen.codekraker.R
import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Entry
import io.github.kurtgeebelen.codekraker.engine.Pin
import io.github.kurtgeebelen.codekraker.engine.PinEntry
import io.github.kurtgeebelen.codekraker.ui.theme.WoodColors

/** A coloured peg seen from above: round, with a shine at the top left and a shadow. */
fun DrawScope.drawPeg(color: Int, center: Offset, radius: Float, alpha: Float = 1f) {
    drawCircle(Color.Black.copy(alpha = 0.28f * alpha), radius, center + Offset(radius * 0.08f, radius * 0.14f))
    drawCircle(WoodColors.Pegs[color].copy(alpha = alpha), radius, center)
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.5f * alpha), Color.Transparent),
            center = center + Offset(-radius * 0.35f, -radius * 0.4f),
            radius = radius * 0.7f,
        ),
        radius,
        center,
    )
    drawCircle(Color.Black.copy(alpha = 0.2f * alpha), radius, center, style = Stroke(radius * 0.08f))
}

/** An empty hole in the wood. */
fun DrawScope.drawHole(center: Offset, radius: Float) {
    drawCircle(WoodColors.Hole, radius, center)
    drawCircle(Color.Black.copy(alpha = 0.3f), radius, center, style = Stroke(radius * 0.3f))
}

/** An answer pin: black or white, or an empty hole for [Pin.NONE]. */
fun DrawScope.drawPin(pin: Pin, center: Offset, radius: Float, holeRadius: Float = radius * 0.45f) {
    when (pin) {
        Pin.NONE -> drawHole(center, holeRadius)
        Pin.BLACK -> {
            drawCircle(WoodColors.PinBlack, radius, center)
            drawCircle(Color.White.copy(alpha = 0.3f), radius * 0.3f, center + Offset(-radius * 0.3f, -radius * 0.3f))
            drawCircle(Color.White.copy(alpha = 0.25f), radius, center, style = Stroke(radius * 0.12f))
        }
        Pin.WHITE -> {
            drawCircle(WoodColors.PinWhite, radius, center)
            drawCircle(Color.Black.copy(alpha = 0.35f), radius, center, style = Stroke(radius * 0.12f))
        }
    }
}

/** The name of colour [color], for TalkBack. */
@Composable
fun colorName(color: Int): String = stringResource(
    when (color) {
        0 -> R.string.color_1
        1 -> R.string.color_2
        2 -> R.string.color_3
        3 -> R.string.color_4
        4 -> R.string.color_5
        5 -> R.string.color_6
        6 -> R.string.color_7
        7 -> R.string.color_8
        else -> R.string.color_9
    },
)

/** One peg of colour [color], or an empty hole (null), in a square of [size]; [selected] rings it. */
@Composable
fun Peg(color: Int?, size: Dp, modifier: Modifier = Modifier, selected: Boolean = false, alpha: Float = 1f) {
    Canvas(modifier.size(size)) {
        val radius = this.size.minDimension * 0.4f
        if (color != null) drawPeg(color, center, radius, alpha) else drawHole(center, radius * 0.45f)
        if (selected) drawCircle(WoodColors.Cursor, radius * 1.2f, center, style = Stroke(radius * 0.14f))
    }
}

/** The pegs of [code] in a row, e.g. to show the code next to a guess. */
@Composable
fun PegRow(code: Code, size: Dp, modifier: Modifier = Modifier) {
    Row(modifier) { for (color in code.pegs) Peg(color, size) }
}

/** A code being put together: tap a slot to select it (and again to empty it). */
@Composable
fun EntryRow(entry: Entry, size: Dp, onTap: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(MaterialTheme.shapes.medium), horizontalArrangement = Arrangement.Center) {
        entry.slots.forEachIndexed { i, color ->
            Peg(color, size, Modifier.clip(CircleShape).clickable { onTap(i) }.testTag("slot-$i"), selected = entry.cursor == i)
        }
    }
}

/** One button per colour; a colour that can't go in the selected slot is dimmed. */
@Composable
fun Palette(colors: Int, enabled: (Int) -> Boolean, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val size = minOf(maxWidth / colors, 56.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (color in 0 until colors) {
                val on = enabled(color)
                val name = colorName(color)
                Peg(
                    color, size, alpha = if (on) 1f else 0.25f,
                    modifier = Modifier.clip(CircleShape).clickable(enabled = on) { onPick(color) }
                        .semantics { contentDescription = name }.testTag("color-$color"),
                )
            }
        }
    }
}

/** What the code breaker uses: the colours, erase, and the button to send the guess. */
@Composable
fun GuessControls(entry: Entry, onPick: (Int) -> Unit, onErase: () -> Unit, onGuess: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Palette(entry.rules.colors, entry::canPut, onPick)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onErase, enabled = !entry.isEmpty, modifier = Modifier.weight(1f).testTag("erase")) {
                Icon(painterResource(R.drawable.ic_backspace), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.erase))
            }
            Button(onClick = onGuess, enabled = entry.isComplete, modifier = Modifier.weight(1f).testTag("guess")) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.guess))
            }
        }
    }
}

/**
 * The code maker's pins, by hand: the code and the guess one above the other, so they are
 * easy to compare, and a hole per peg to tap (black, white, empty).
 */
@Composable
fun PinPad(secret: Code, guess: Code, guessNumber: Int, pins: PinEntry, onTap: (Int) -> Unit, onAnswer: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val pegSize = 40.dp
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.your_code), color = WoodColors.TextDim, modifier = Modifier.width(96.dp))
            PegRow(secret, pegSize)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.their_guess, guessNumber), color = WoodColors.TextDim, modifier = Modifier.width(96.dp))
            PegRow(guess, pegSize)
        }
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pins.holes.forEachIndexed { i, pin ->
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { onTap(i) }.testTag("pin-$i"),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(WoodColors.Board, size.minDimension / 2)
                        drawPin(pin, center, size.minDimension * 0.3f, holeRadius = size.minDimension * 0.16f)
                    }
                }
            }
        }
        Text(stringResource(R.string.pins_tap), color = WoodColors.TextDim, style = MaterialTheme.typography.bodySmall)
        Button(onClick = onAnswer, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("answer")) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.answer))
        }
    }
}

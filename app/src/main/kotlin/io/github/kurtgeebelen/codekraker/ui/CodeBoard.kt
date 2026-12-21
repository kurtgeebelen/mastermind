package io.github.kurtgeebelen.codekraker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.kurtgeebelen.codekraker.R
import io.github.kurtgeebelen.codekraker.engine.Board
import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Entry
import io.github.kurtgeebelen.codekraker.engine.PinEntry
import io.github.kurtgeebelen.codekraker.ui.theme.WoodColors

/**
 * The board: the secret code on top ([secret], or a cover while it is hidden), the guesses
 * with their pins, and the row being filled in: [entry] while the player puts a guess
 * together, or [pending], a guess waiting for its answer. Rows in [wrongRows] get a red mark
 * around their pins. With [onSlotTap], a tap on a peg of the [entry] row reports its slot.
 */
@Composable
fun CodeBoard(
    board: Board,
    secret: Code?,
    modifier: Modifier = Modifier,
    entry: Entry? = null,
    pending: Code? = null,
    wrongRows: List<Int> = emptyList(),
    onSlotTap: ((Int) -> Unit)? = null,
) {
    val rules = board.rules
    val hidden = stringResource(R.string.secret_hidden)
    BoxWithConstraints(modifier.semantics { if (secret == null) contentDescription = hidden }) {
        val maxCell = with(LocalDensity.current) { 64.dp.toPx() }
        val layout = remember(constraints.maxWidth, constraints.maxHeight, rules) {
            BoardLayout(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), rules.pegs, rules.rows, maxCell)
        }
        val measurer = rememberTextMeasurer()
        val current = board.rows.size
        val tap by rememberUpdatedState(onSlotTap)
        val input = if (onSlotTap == null) {
            Modifier
        } else {
            Modifier.pointerInput(layout, current) {
                detectTapGestures { point -> layout.slotAt(point, current)?.let { tap?.invoke(it) } }
            }
        }
        Canvas(Modifier.fillMaxSize().then(input)) {
            drawWood(layout)
            drawSecret(layout, secret, measurer)
            val labelStyle = TextStyle(color = WoodColors.Label, fontSize = (layout.cell * 0.32f).toSp(), fontWeight = FontWeight.Bold)
            val active = !board.isOver && (entry != null || pending != null)
            for (row in 0 until rules.rows) {
                if (row == current && active) {
                    val r = layout.rowRect(row)
                    drawRoundRect(WoodColors.CurrentRow, r.topLeft, r.size, CornerRadius(layout.cell * 0.2f))
                }
                val style = if (row <= current) labelStyle else labelStyle.copy(color = WoodColors.Label.copy(alpha = 0.45f))
                drawCentered(measurer, "${row + 1}", style, layout.labelCenter(row))
                val pegs: List<Int?> = when {
                    row < current -> board.rows[row].guess.pegs
                    row == current && pending != null -> pending.pegs
                    row == current && entry != null -> entry.slots
                    else -> List(rules.pegs) { null }
                }
                pegs.forEachIndexed { slot, color ->
                    val at = layout.pegCenter(row, slot)
                    if (color == null) drawHole(at, layout.holeRadius) else drawPeg(color, at, layout.pegRadius)
                }
                if (row == current && entry != null && pending == null && !board.isOver) {
                    entry.cursor?.let { drawCircle(WoodColors.Cursor, layout.pegRadius * 1.12f, layout.pegCenter(row, it), style = Stroke(layout.cell * 0.06f)) }
                }
                val pins = if (row < current) PinEntry.of(board.rows[row].feedback, rules.pegs) else PinEntry(rules)
                pins.holes.forEachIndexed { i, pin -> drawPin(pin, layout.pinCenter(row, i), layout.pinRadius, layout.pinHoleRadius) }
                if (row in wrongRows) {
                    val r = layout.pinsRect(row)
                    drawRoundRect(WoodColors.Wrong, r.topLeft, r.size, CornerRadius(layout.cell * 0.12f), style = Stroke(layout.cell * 0.06f))
                }
            }
        }
    }
}

/** The wooden board. */
private fun DrawScope.drawWood(layout: BoardLayout) {
    val board = layout.board
    val corner = CornerRadius(layout.cell * 0.3f)
    drawRoundRect(WoodColors.Board, board.topLeft, board.size, corner)
    drawRoundRect(WoodColors.Background.copy(alpha = 0.5f), board.topLeft, board.size, corner, style = Stroke(layout.cell * 0.05f))
}

/** The secret code, or a cover with question marks while it is hidden. */
private fun DrawScope.drawSecret(layout: BoardLayout, secret: Code?, measurer: TextMeasurer) {
    val r: Rect = layout.secret
    val corner = CornerRadius(layout.cell * 0.2f)
    drawRoundRect(WoodColors.Secret, r.topLeft, r.size, corner)
    if (secret != null) {
        secret.pegs.forEachIndexed { slot, color -> drawPeg(color, layout.secretCenter(slot), layout.pegRadius) }
    } else {
        drawRoundRect(WoodColors.Shield, r.topLeft, r.size, corner)
        val style = TextStyle(color = WoodColors.Accent.copy(alpha = 0.8f), fontSize = (layout.cell * 0.45f).toSp(), fontWeight = FontWeight.Bold)
        for (slot in 0 until layout.pegs) drawCentered(measurer, "?", style, layout.secretCenter(slot))
    }
}

private fun DrawScope.drawCentered(measurer: TextMeasurer, text: String, style: TextStyle, center: Offset) {
    val measured = measurer.measure(text, style)
    drawText(measured, topLeft = center - Offset(measured.size.width / 2f, measured.size.height / 2f))
}

package io.github.kurtgeebelen.codekraker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kurtgeebelen.codekraker.R
import io.github.kurtgeebelen.codekraker.engine.Feedback
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.engine.Rules
import io.github.kurtgeebelen.codekraker.ui.theme.WoodColors

/**
 * A game screen, alone or on two phones: the [board] with a [status] line above it, the
 * [controls] (colours, pins) under it in portrait and next to it in landscape, an optional
 * [banner] (connection trouble), and a bottom [bar].
 */
@Composable
fun PlayLayout(
    status: @Composable () -> Unit,
    board: @Composable (Modifier) -> Unit,
    controls: (@Composable ColumnScope.() -> Unit)?,
    banner: String? = null,
    bar: @Composable RowScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(WoodColors.Background)) {
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            if (maxWidth > maxHeight) {
                // Landscape: the board on the left, the rest on the right.
                val side = minOf(maxWidth * 0.5f, 440.dp)
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    board(Modifier.weight(1f).fillMaxHeight())
                    Column(
                        Modifier.width(side).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (banner != null) Banner(banner)
                        status()
                        controls?.invoke(this)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (banner != null) Banner(banner)
                    status()
                    board(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp))
                    controls?.invoke(this)
                }
            }
        }
        BottomBar(content = bar)
    }
}

/** A warning strip above the status, e.g. while the connection is down. */
@Composable
fun Banner(text: String) {
    Text(
        text,
        color = WoodColors.Background,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(4.dp).clip(RoundedCornerShape(8.dp))
            .background(WoodColors.Accent).padding(6.dp).testTag("banner"),
    )
}

/** What happened last ([result]), and what to do now ([turn]). */
@Composable
fun Status(result: String, turn: String) {
    Column(Modifier.fillMaxWidth().padding(4.dp).testTag("status"), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(result, color = WoodColors.TextDim, textAlign = TextAlign.Center)
        Text(turn, color = WoodColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = WoodColors.TextDim, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
}

/** One option of a choice, with a title and an explanation. */
@Composable
fun Choice(title: String, text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) WoodColors.ChoiceSelected else WoodColors.Choice)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(tag)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = WoodColors.Text, fontWeight = FontWeight.Bold)
            Text(text, color = WoodColors.TextDim, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** The pins of an answer in words, e.g. "2 black, 1 white". */
@Composable
fun pinsText(feedback: Feedback): String {
    val parts = buildList {
        if (feedback.black > 0) add(stringResource(R.string.pins_black, feedback.black))
        if (feedback.white > 0) add(stringResource(R.string.pins_white, feedback.white))
    }
    return if (parts.isEmpty()) stringResource(R.string.pins_none) else parts.joinToString(stringResource(R.string.pins_separator))
}

@Composable
fun presetName(preset: Preset): String = stringResource(
    when (preset) {
        Preset.EASY -> R.string.preset_easy
        Preset.CLASSIC -> R.string.preset_classic
        Preset.HARD -> R.string.preset_hard
    },
)

@Composable
fun presetText(preset: Preset): String = stringResource(
    when (preset) {
        Preset.EASY -> R.string.preset_easy_text
        Preset.CLASSIC -> R.string.preset_classic_text
        Preset.HARD -> R.string.preset_hard_text
    },
)

/** The rules in words: the preset's name and what it means. */
@Composable
fun rulesText(rules: Rules): String = Preset.of(rules)?.let { "${presetName(it)}. ${presetText(it)}" } ?: ""

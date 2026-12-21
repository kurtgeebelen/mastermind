package io.github.kurtgeebelen.codekraker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** All colours of the game in one place: a dark walnut table, a lighter wooden board, brass. */
object WoodColors {
    val Background = Color(0xFF2B1D16)
    val Bar = Color(0xFF1C120D)
    val BarDivider = Color(0xFF4A3426)
    val Text = Color(0xFFFFF5E8)
    val TextDim = Color(0xFFD8C3AE)
    val Choice = Color(0xFF3D2A1F)
    val ChoiceSelected = Color(0xFF6B4A33)
    val Accent = Color(0xFFFFC857)

    val Board = Color(0xFF8A6446)
    val Secret = Color(0xFF5A3D2B)
    val Shield = Color(0xFF3A271C)
    val Hole = Color(0xFF4A3223)
    val Label = Color(0xFFF1DCC5)
    val CurrentRow = Color(0x40FFC857)
    val Cursor = Accent
    val PinBlack = Color(0xFF141414)
    val PinWhite = Color(0xFFF8F8F8)
    val Wrong = Color(0xFFE53935)

    /** The colours of the pegs, in the order of the engine's colour numbers. */
    val Pegs = listOf(
        Color(0xFFE53935), // red
        Color(0xFF1E88E5), // blue
        Color(0xFF43A047), // green
        Color(0xFFFDD835), // yellow
        Color(0xFFFB8C00), // orange
        Color(0xFF8E24AA), // purple
        Color(0xFF26C6DA), // turquoise
        Color(0xFFF48FB1), // pink
        Color(0xFFEEEEEE), // white
    )
}

@Composable
fun CodekrakerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = WoodColors.Accent,
            onPrimary = WoodColors.Background,
            background = WoodColors.Background,
            onBackground = WoodColors.Text,
            surface = WoodColors.Choice,
            onSurface = WoodColors.Text,
            surfaceContainerHigh = WoodColors.Choice,
            onSurfaceVariant = WoodColors.TextDim,
            outline = WoodColors.TextDim,
            outlineVariant = WoodColors.BarDivider,
            secondaryContainer = WoodColors.ChoiceSelected,
            onSecondaryContainer = WoodColors.Text,
        ),
        content = content,
    )
}

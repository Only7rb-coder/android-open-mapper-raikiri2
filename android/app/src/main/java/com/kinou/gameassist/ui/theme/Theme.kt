package com.kinou.gameassist.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BlackLabelColorScheme = darkColorScheme(
    primary = LabelAccent,
    secondary = LabelTechnical,
    tertiary = LabelSuccess,
    error = LabelDanger,
    background = LabelVoid,
    surface = LabelGraphite,
    surfaceVariant = LabelTitanium,
    outline = LabelBorder,
    onPrimary = LabelVoid,
    onSecondary = LabelVoid,
    onBackground = LabelText,
    onSurface = LabelText,
    onSurfaceVariant = LabelSecondaryText
)

@Composable
fun GameAssistTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BlackLabelColorScheme,
        typography = Typography,
        content = content
    )
}

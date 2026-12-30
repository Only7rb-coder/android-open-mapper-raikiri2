package com.kinou.gameassist.ui.theme

import androidx.compose.ui.graphics.Color

/** OpenMapper Black Label design tokens. Keep product accents restrained and surfaces neutral. */
val LabelVoid = Color(0xFF080A0B)
val LabelGraphite = Color(0xFF111517)
val LabelTitanium = Color(0xFF1A2021)
val LabelBorder = Color(0xFF2B3433)
val LabelAccent = Color(0xFFD2B477) // brushed brass: precision, not neon
val LabelTechnical = Color(0xFF84C5B4) // measured/technical state
val LabelSuccess = Color(0xFF82C99A)
val LabelWarning = Color(0xFFE5A85C)
val LabelDanger = Color(0xFFE17C76)
val LabelText = Color(0xFFF3F1EA)
val LabelSecondaryText = Color(0xFFA0AAA6)
val LabelMutedText = Color(0xFF68736F)

// Stable names retained for the existing UI components while they migrate to semantic tokens.
val DarkBackground = LabelVoid
val DarkSurface = LabelGraphite
val DarkCard = LabelTitanium
val DarkCardBorder = LabelBorder
val NeonCyan = LabelAccent
val NeonGreen = LabelSuccess
val NeonPink = LabelDanger
val NeonOrange = LabelWarning
val NeonYellow = Color(0xFFE2CE83)
val TextPrimary = LabelText
val TextSecondary = LabelSecondaryText
val TextMuted = LabelMutedText

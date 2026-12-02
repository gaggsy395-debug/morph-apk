package com.example.core.design

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.R

enum class MorphFontChoice(val displayName: String) {
    PLUS_JAKARTA_SANS("Plus Jakarta Sans"),
    SPACE_GROTESK("Space Grotesk"),
    OUTFIT("Outfit"),
    PLAYFAIR_DISPLAY("Playfair Display"),
    JETBRAINS_MONO("JetBrains Mono")
}

enum class MorphFontWeightChoice(val displayName: String, val weight: FontWeight) {
    LIGHT("Light", FontWeight.Light),
    NORMAL("Regular", FontWeight.Normal),
    MEDIUM("Medium", FontWeight.Medium),
    SEMIBOLD("Semibold", FontWeight.SemiBold),
    BOLD("Bold", FontWeight.Bold)
}

enum class MorphTextAlignChoice(val displayName: String, val textAlign: TextAlign) {
    START("Left", TextAlign.Start),
    CENTER("Center", TextAlign.Center),
    END("Right", TextAlign.End)
}

object MorphFonts {
    val PlusJakartaSans = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
    val SpaceGrotesk = FontFamily(Font(R.font.space_grotesk, FontWeight.Normal))
    val Outfit = FontFamily(Font(R.font.outfit, FontWeight.Normal))
    val PlayfairDisplay = FontFamily(Font(R.font.playfair_display, FontWeight.Normal))
    val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

    fun resolve(choice: MorphFontChoice): FontFamily = when (choice) {
        MorphFontChoice.PLUS_JAKARTA_SANS -> PlusJakartaSans
        MorphFontChoice.SPACE_GROTESK -> SpaceGrotesk
        MorphFontChoice.OUTFIT -> Outfit
        MorphFontChoice.PLAYFAIR_DISPLAY -> PlayfairDisplay
        MorphFontChoice.JETBRAINS_MONO -> JetBrainsMono
    }
}

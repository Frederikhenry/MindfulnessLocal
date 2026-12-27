package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import bo.com.fdx.mindfulnesslocal.feature.sessiondetail.SessionAssessmentField

enum class MnemonicSemanticFamily {
    CALM,
    ATTENTION,
    ENERGY,
    FATIGUE,
    STRESS,
    PAIN,
    NEUTRAL,
}

data class MnemonicPalette(
    val container: Color,
    val content: Color,
    val indicator: Color,
    val symbol: String,
    val categoryCue: String,
)

object MnemonicColorPolicy {
    fun familyForObservationKey(canonicalKey: String?): MnemonicSemanticFamily {
        if (canonicalKey.isNullOrBlank()) return MnemonicSemanticFamily.NEUTRAL
        val suffix = canonicalKey.substringAfterLast('.')
        return when (suffix) {
            "calm",
            "relaxation",
            "serenity",
            "peace",
            "relief",
            "deep_breathing",
            "regular_breathing",
            "soft_breath",
            -> MnemonicSemanticFamily.CALM

            "focused",
            "present",
            "clear",
            "acceptance",
            -> MnemonicSemanticFamily.ATTENTION

            "rested",
            "energized",
            "light",
            "gratitude",
            "joy",
            -> MnemonicSemanticFamily.ENERGY

            "fatigue",
            "tired",
            "sleepy",
            "sleepiness",
            "heavy",
            -> MnemonicSemanticFamily.FATIGUE

            "tension",
            "tense",
            "shallow_breathing",
            "irregular_breathing",
            "held_breath",
            "lack_of_concentration",
            "scattered",
            "wandering",
            "frustration",
            "anxiety",
            "fear",
            "anger",
            "sadness",
            "guilt",
            "confusion",
            "distractions",
            "restlessness",
            "time_pressure",
            "self_demand",
            -> MnemonicSemanticFamily.STRESS

            "pain",
            "pressure",
            "itching",
            "physical_discomfort",
            -> MnemonicSemanticFamily.PAIN

            else -> MnemonicSemanticFamily.NEUTRAL
        }
    }

    fun familyForAssessmentField(field: SessionAssessmentField): MnemonicSemanticFamily = when (field) {
        SessionAssessmentField.STRESS,
        SessionAssessmentField.ANXIETY,
        SessionAssessmentField.MENTAL_NOISE,
        -> MnemonicSemanticFamily.STRESS

        SessionAssessmentField.ENERGY -> MnemonicSemanticFamily.ENERGY
        SessionAssessmentField.FOCUS -> MnemonicSemanticFamily.ATTENTION
        SessionAssessmentField.MOOD -> MnemonicSemanticFamily.NEUTRAL
    }

    @Composable
    fun paletteOrNull(
        family: MnemonicSemanticFamily,
        darkTheme: Boolean = isSystemInDarkTheme(),
    ): MnemonicPalette? = semanticPaletteOrNull(family = family, darkTheme = darkTheme)

    fun semanticPaletteOrNull(
        family: MnemonicSemanticFamily,
        darkTheme: Boolean,
    ): MnemonicPalette? {
        if (family == MnemonicSemanticFamily.NEUTRAL) return null
        return if (darkTheme) {
            when (family) {
                MnemonicSemanticFamily.CALM -> MnemonicPalette(
                    container = Color(0xFF163350),
                    content = Color(0xFFDCECFB),
                    indicator = Color(0xFF6DB2F2),
                    symbol = "●",
                    categoryCue = "Calma",
                )
                MnemonicSemanticFamily.ATTENTION -> MnemonicPalette(
                    container = Color(0xFF103834),
                    content = Color(0xFFD1F3EF),
                    indicator = Color(0xFF5AD1C7),
                    symbol = "◆",
                    categoryCue = "Atención",
                )
                MnemonicSemanticFamily.ENERGY -> MnemonicPalette(
                    container = Color(0xFF17381D),
                    content = Color(0xFFD9F3DE),
                    indicator = Color(0xFF70D181),
                    symbol = "▲",
                    categoryCue = "Energía",
                )
                MnemonicSemanticFamily.FATIGUE -> MnemonicPalette(
                    container = Color(0xFF2F204D),
                    content = Color(0xFFECE2FB),
                    indicator = Color(0xFFB394EE),
                    symbol = "◐",
                    categoryCue = "Fatiga",
                )
                MnemonicSemanticFamily.STRESS -> MnemonicPalette(
                    container = Color(0xFF47270C),
                    content = Color(0xFFFCE3CA),
                    indicator = Color(0xFFF09A43),
                    symbol = "■",
                    categoryCue = "Estrés e inquietud",
                )
                MnemonicSemanticFamily.PAIN -> MnemonicPalette(
                    container = Color(0xFF4B1814),
                    content = Color(0xFFFCE0DD),
                    indicator = Color(0xFFED766B),
                    symbol = "✚",
                    categoryCue = "Malestar físico",
                )
                MnemonicSemanticFamily.NEUTRAL -> null
            }
        } else {
            when (family) {
                MnemonicSemanticFamily.CALM -> MnemonicPalette(
                    container = Color(0xFFD9E9FB),
                    content = Color(0xFF0A2E4D),
                    indicator = Color(0xFF1A5E9A),
                    symbol = "●",
                    categoryCue = "Calma",
                )
                MnemonicSemanticFamily.ATTENTION -> MnemonicPalette(
                    container = Color(0xFFD2F0ED),
                    content = Color(0xFF063632),
                    indicator = Color(0xFF0E6F67),
                    symbol = "◆",
                    categoryCue = "Atención",
                )
                MnemonicSemanticFamily.ENERGY -> MnemonicPalette(
                    container = Color(0xFFD9EEDC),
                    content = Color(0xFF0C3614),
                    indicator = Color(0xFF216E30),
                    symbol = "▲",
                    categoryCue = "Energía",
                )
                MnemonicSemanticFamily.FATIGUE -> MnemonicPalette(
                    container = Color(0xFFE8DFF8),
                    content = Color(0xFF2B1854),
                    indicator = Color(0xFF5F3FA3),
                    symbol = "◐",
                    categoryCue = "Fatiga",
                )
                MnemonicSemanticFamily.STRESS -> MnemonicPalette(
                    container = Color(0xFFFBE4CC),
                    content = Color(0xFF4D2300),
                    indicator = Color(0xFF9C4D00),
                    symbol = "■",
                    categoryCue = "Estrés e inquietud",
                )
                MnemonicSemanticFamily.PAIN -> MnemonicPalette(
                    container = Color(0xFFFADEDB),
                    content = Color(0xFF54110B),
                    indicator = Color(0xFF9E2118),
                    symbol = "✚",
                    categoryCue = "Malestar físico",
                )
                MnemonicSemanticFamily.NEUTRAL -> null
            }
        }
    }
}

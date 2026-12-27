package bo.com.fdx.mindfulnesslocal.feature.manualsession

import androidx.compose.ui.graphics.Color
import bo.com.fdx.mindfulnesslocal.anclaDarkColorScheme
import bo.com.fdx.mindfulnesslocal.anclaLightColorScheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ContextualHelpAndThemeTest {
    @Test
    fun contextualHelpCoversAllTopicsInBeginnerPlainSpanishWithoutJargon() {
        val forbiddenTerms = listOf(
            Regex("""\bD[1-7]\b"""),
            Regex("""\bRoom\b""", RegexOption.IGNORE_CASE),
            Regex("""\bSQL(?:ite)?\b""", RegexOption.IGNORE_CASE),
            Regex("""\bDAO\b"""),
            Regex("""\bJSON\b""", RegexOption.IGNORE_CASE),
        )

        ContextualHelpTopic.entries.forEach { topic ->
            val content = ContextualHelpCatalog.contentFor(topic)
            assertTrue(content.title.isNotBlank(), "Empty title for $topic")
            assertTrue(content.summary.isNotBlank(), "Empty summary for $topic")
            assertTrue(content.bullets.size >= 2, "Expected at least 2 bullets for $topic")
            assertTrue(content.example.isNotBlank(), "Empty example for $topic")
            assertTrue(content.accessibilityLabel.isNotBlank(), "Empty accessibility label for $topic")

            val fullText = buildString {
                append(content.title).append(' ')
                append(content.summary).append(' ')
                append(content.bullets.joinToString(" ")).append(' ')
                append(content.example).append(' ')
                append(content.accessibilityLabel)
            }
            forbiddenTerms.forEach { regex ->
                assertFalse(
                    regex.containsMatchIn(fullText),
                    "Forbidden internal jargon ${regex.pattern} found in help topic $topic",
                )
            }
        }
    }

    @Test
    fun mnemonicFamiliesExposeUniqueShapesAndWcagContrastInLightAndDarkThemes() {
        val nonNeutralFamilies = MnemonicSemanticFamily.entries.filter { it != MnemonicSemanticFamily.NEUTRAL }
        val symbols = nonNeutralFamilies.map { family ->
            val light = MnemonicColorPolicy.semanticPaletteOrNull(family, darkTheme = false)
            val dark = MnemonicColorPolicy.semanticPaletteOrNull(family, darkTheme = true)
            assertNotNull(light)
            assertNotNull(dark)
            assertTrue(light.symbol.isNotBlank())
            assertEquals(light.symbol, dark.symbol, "Shape symbol mismatch for $family")
            assertTrue(
                contrastRatio(light.content, light.container) >= 4.5,
                "Light contrast too low for $family",
            )
            assertTrue(
                contrastRatio(dark.content, dark.container) >= 4.5,
                "Dark contrast too low for $family",
            )
            light.symbol
        }

        assertEquals(nonNeutralFamilies.size, symbols.toSet().size)
    }

    @Test
    fun materialColorSchemesMeetWcagAaContrastInLightAndDarkModes() {
        val light = anclaLightColorScheme()
        val dark = anclaDarkColorScheme()

        listOf("light" to light, "dark" to dark).forEach { (name, scheme) ->
            assertTrue(contrastRatio(scheme.onPrimary, scheme.primary) >= 4.5, "$name primary contrast < 4.5")
            assertTrue(
                contrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.5,
                "$name primaryContainer contrast < 4.5",
            )
            assertTrue(contrastRatio(scheme.onSecondary, scheme.secondary) >= 4.5, "$name secondary contrast < 4.5")
            assertTrue(
                contrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.5,
                "$name secondaryContainer contrast < 4.5",
            )
            assertTrue(contrastRatio(scheme.onTertiary, scheme.tertiary) >= 4.5, "$name tertiary contrast < 4.5")
            assertTrue(
                contrastRatio(scheme.onTertiaryContainer, scheme.tertiaryContainer) >= 4.5,
                "$name tertiaryContainer contrast < 4.5",
            )
            assertTrue(contrastRatio(scheme.onSurface, scheme.surface) >= 4.5, "$name surface contrast < 4.5")
            assertTrue(
                contrastRatio(scheme.onSurfaceVariant, scheme.surfaceContainerLow) >= 4.5,
                "$name settings card contrast < 4.5",
            )
            assertTrue(
                contrastRatio(scheme.onSurfaceVariant, scheme.surfaceVariant) >= 4.5,
                "$name surfaceVariant contrast < 4.5",
            )
            assertTrue(contrastRatio(scheme.onBackground, scheme.background) >= 4.5, "$name background contrast < 4.5")
            assertTrue(contrastRatio(scheme.onError, scheme.error) >= 4.5, "$name error contrast < 4.5")
            assertTrue(
                contrastRatio(scheme.onErrorContainer, scheme.errorContainer) >= 4.5,
                "$name errorContainer contrast < 4.5",
            )
        }
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(component: Float): Double {
            val d = component.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}

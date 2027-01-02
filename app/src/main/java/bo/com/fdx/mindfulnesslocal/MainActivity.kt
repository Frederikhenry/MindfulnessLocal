package bo.com.fdx.mindfulnesslocal

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bo.com.fdx.mindfulnesslocal.navigation.AnclaDeepLinkParser
import bo.com.fdx.mindfulnesslocal.navigation.AnclaNavHost
import bo.com.fdx.mindfulnesslocal.navigation.PendingExternalRoute
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingExternalRouteFlow = MutableStateFlow<PendingExternalRoute?>(null)
    private var nextRequestId: Long = 1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            dispatchDeepLinkIfPresent(intent)
        }
        val appGraph = (application as AnclaApplication).appGraph
        setContent {
            val pendingExternalRoute by pendingExternalRouteFlow.collectAsStateWithLifecycle()
            AnclaTheme {
                AnclaNavHost(
                    appGraph = appGraph,
                    pendingExternalRoute = pendingExternalRoute,
                    onExternalRouteConsumed = { consumedId ->
                        if (pendingExternalRouteFlow.value?.requestId == consumedId) {
                            pendingExternalRouteFlow.value = null
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchDeepLinkIfPresent(intent)
    }

    private fun dispatchDeepLinkIfPresent(intent: Intent?) {
        val parsed = AnclaDeepLinkParser.parse(intent?.dataString) ?: return
        pendingExternalRouteFlow.value = PendingExternalRoute(
            requestId = nextRequestId++,
            route = parsed,
        )
    }
}

fun anclaLightColorScheme(): ColorScheme = lightColorScheme(
    primary = Color(0xFF1F634D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC6EAD9),
    onPrimaryContainer = Color(0xFF062018),
    secondary = Color(0xFF81374E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6D9E2),
    onSecondaryContainer = Color(0xFF33101B),
    tertiary = Color(0xFF765727),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE2B4),
    onTertiaryContainer = Color(0xFF2B1900),
    surface = Color(0xFFFCFCF8),
    onSurface = Color(0xFF1A1C1B),
    surfaceVariant = Color(0xFFE1E8DE),
    onSurfaceVariant = Color(0xFF39423D),
    background = Color(0xFFF4F6EF),
    onBackground = Color(0xFF1A1C1B),
    surfaceDim = Color(0xFFDADFD5),
    surfaceBright = Color(0xFFFCFCF8),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F6EF),
    surfaceContainer = Color(0xFFEDF0E8),
    surfaceContainerHigh = Color(0xFFE7EBE2),
    surfaceContainerHighest = Color(0xFFE1E6DC),
    surfaceTint = Color(0xFF1F634D),
    outline = Color(0xFF66716B),
    outlineVariant = Color(0xFFBFC8C3),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

fun anclaDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = Color(0xFFB8D9C9),
    onPrimary = Color(0xFF0E2019),
    primaryContainer = Color(0xFF244D3F),
    onPrimaryContainer = Color(0xFFD9F5E9),
    secondary = Color(0xFFE7A7B7),
    onSecondary = Color(0xFF3B1521),
    secondaryContainer = Color(0xFF5A2535),
    onSecondaryContainer = Color(0xFFFADAE3),
    tertiary = Color(0xFFEBC58B),
    onTertiary = Color(0xFF3D2A0B),
    tertiaryContainer = Color(0xFF543B16),
    onTertiaryContainer = Color(0xFFFFE2B4),
    surface = Color(0xFF141A16),
    onSurface = Color(0xFFE7EEEA),
    surfaceVariant = Color(0xFF28322E),
    onSurfaceVariant = Color(0xFFD2DDD7),
    background = Color(0xFF101511),
    onBackground = Color(0xFFE7EEEA),
    surfaceDim = Color(0xFF101511),
    surfaceBright = Color(0xFF353F37),
    surfaceContainerLowest = Color(0xFF0B100C),
    surfaceContainerLow = Color(0xFF171E19),
    surfaceContainer = Color(0xFF1C251F),
    surfaceContainerHigh = Color(0xFF242E27),
    surfaceContainerHighest = Color(0xFF2D3930),
    surfaceTint = Color(0xFFB8D9C9),
    outline = Color(0xFF8E9B95),
    outlineVariant = Color(0xFF434E49),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

private val anclaTypography = Typography().let { defaults ->
    Typography(
        headlineSmall = defaults.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp),
        titleLarge = defaults.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = defaults.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val anclaShapes = Shapes(
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun AnclaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) {
        anclaDarkColorScheme()
    } else {
        anclaLightColorScheme()
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = anclaTypography,
        shapes = anclaShapes,
        content = content,
    )
}

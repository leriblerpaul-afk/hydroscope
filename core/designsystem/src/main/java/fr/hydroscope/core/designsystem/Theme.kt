package fr.hydroscope.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Espacements du design system (pas de valeurs codées en dur dans les écrans). */
object Spacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp

    /** Taille minimale des zones tactiles (recommandation d'accessibilité Android). */
    val touchTarget: Dp = 48.dp
}

internal val HydroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

val LocalDarkTheme = staticCompositionLocalOf { false }

@Composable
fun HydroScopeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** Couleurs tirées du fond d'écran (Android 12 et plus) ; sinon palette HydroScope. */
    dynamicColor: Boolean = false,
    motion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scheme = when {
        dynamicColor && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            if (darkTheme) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(LocalDarkTheme provides darkTheme, LocalMotion provides motion) {
        MaterialTheme(
            colorScheme = scheme,
            typography = HydroTypography,
            shapes = HydroShapes,
            content = content,
        )
    }
}

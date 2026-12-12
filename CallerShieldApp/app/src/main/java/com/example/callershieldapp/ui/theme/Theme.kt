package com.example.callershieldapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class CallerShieldSemanticColors(
    val heroContainer: Color,
    val onHeroContainer: Color,
    val heroMuted: Color,
    val heroNodeBg: Color,
    val safeSignal: Color,
    val safeContainer: Color,
    val onSafeContainer: Color,
    val warningSignal: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val dangerSignal: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color
)

private val LightSemanticColors = CallerShieldSemanticColors(
    heroContainer = HeroContainerLight,
    onHeroContainer = OnHeroContainerLight,
    heroMuted = HeroMutedLight,
    heroNodeBg = HeroNodeBgLight,
    safeSignal = SafeSignalLight,
    safeContainer = SafeContainerLight,
    onSafeContainer = OnSafeContainerLight,
    warningSignal = AmberTertiaryLight,
    warningContainer = AmberTertiaryContainerLight,
    onWarningContainer = AmberOnTertiaryContainerLight,
    dangerSignal = CrimsonErrorLight,
    dangerContainer = CrimsonErrorContainerLight,
    onDangerContainer = CrimsonOnErrorContainerLight
)

private val DarkSemanticColors = CallerShieldSemanticColors(
    heroContainer = HeroContainerDark,
    onHeroContainer = OnHeroContainerDark,
    heroMuted = HeroMutedDark,
    heroNodeBg = HeroNodeBgDark,
    safeSignal = SafeSignalDark,
    safeContainer = SafeContainerDark,
    onSafeContainer = OnSafeContainerDark,
    warningSignal = AmberTertiaryDark,
    warningContainer = AmberTertiaryContainerDark,
    onWarningContainer = AmberOnTertiaryContainerDark,
    dangerSignal = CrimsonErrorDark,
    dangerContainer = CrimsonErrorContainerDark,
    onDangerContainer = CrimsonOnErrorContainerDark
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = SlatePrimaryDark,
    onPrimary = SlateOnPrimaryDark,
    primaryContainer = SlatePrimaryContainerDark,
    onPrimaryContainer = SlateOnPrimaryContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = SlateOnSecondaryDark,
    secondaryContainer = SlateSecondaryContainerDark,
    onSecondaryContainer = SlateOnSecondaryContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = AmberOnTertiaryDark,
    tertiaryContainer = AmberTertiaryContainerDark,
    onTertiaryContainer = AmberOnTertiaryContainerDark,
    error = CrimsonErrorDark,
    onError = CrimsonOnErrorDark,
    errorContainer = CrimsonErrorContainerDark,
    onErrorContainer = CrimsonOnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark
)

private val LightColorScheme = lightColorScheme(
    primary = SlatePrimaryLight,
    onPrimary = SlateOnPrimaryLight,
    primaryContainer = SlatePrimaryContainerLight,
    onPrimaryContainer = SlateOnPrimaryContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = SlateOnSecondaryLight,
    secondaryContainer = SlateSecondaryContainerLight,
    onSecondaryContainer = SlateOnSecondaryContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = AmberOnTertiaryLight,
    tertiaryContainer = AmberTertiaryContainerLight,
    onTertiaryContainer = AmberOnTertiaryContainerLight,
    error = CrimsonErrorLight,
    onError = CrimsonOnErrorLight,
    errorContainer = CrimsonErrorContainerLight,
    onErrorContainer = CrimsonOnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight
)

@Composable
fun CallerShieldAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

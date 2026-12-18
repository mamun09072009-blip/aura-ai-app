package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.model.ThemeMode

private val ObsidianDarkColorScheme = darkColorScheme(
    primary = AuraMint,
    onPrimary = AuraMintDeep,
    primaryContainer = AuraMintContainer,
    onPrimaryContainer = AuraMintOnContainer,
    secondary = AuraCobalt,
    onSecondary = AuraCobaltDeep,
    secondaryContainer = AuraCobaltContainer,
    onSecondaryContainer = AuraCobaltOnContainer,
    tertiary = AuraAmber,
    onTertiary = AuraAmberDeep,
    tertiaryContainer = AuraAmberContainer,
    onTertiaryContainer = AuraAmberOnContainer,
    background = ObsidianCanvas,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceBright,
    surfaceContainerHighest = Color(0xFF2B3750),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = AuraErrorDark,
    onError = Color(0xFF3E000A),
    errorContainer = AuraErrorContainerDark,
    onErrorContainer = AuraOnErrorContainerDark
)

private val PorcelainLightColorScheme = lightColorScheme(
    primary = TealPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = TealOnContainerLight,
    secondary = CobaltSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = CobaltContainerLight,
    onSecondaryContainer = CobaltOnContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberOnContainerLight,
    background = PorcelainCanvas,
    onBackground = PorcelainTextPrimary,
    surface = PorcelainSurface,
    onSurface = PorcelainTextPrimary,
    surfaceVariant = PorcelainSurfaceElevated,
    onSurfaceVariant = PorcelainTextSecondary,
    surfaceContainerLowest = PorcelainSurface,
    surfaceContainerLow = PorcelainCanvas,
    surfaceContainer = PorcelainSurfaceElevated,
    surfaceContainerHigh = PorcelainSurfaceBright,
    surfaceContainerHighest = Color(0xFFD6DFED),
    outline = PorcelainOutline,
    outlineVariant = PorcelainOutlineSubtle,
    error = AuraErrorLight,
    onError = Color.White,
    errorContainer = AuraErrorContainerLight,
    onErrorContainer = AuraOnErrorContainerLight
)

val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AuraAiTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (useDark) ObsidianDarkColorScheme else PorcelainLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content
    )
}

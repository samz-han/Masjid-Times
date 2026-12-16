package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

private val LightColors = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = PureWhite,
    primaryContainer = EmeraldSoft,
    onPrimaryContainer = EmeraldDeep,
    secondary = EmeraldSage,
    onSecondary = PureWhite,
    secondaryContainer = SoftSurfaceVariant,
    onSecondaryContainer = CharcoalText,
    tertiary = GoldAccent,
    onTertiary = PureWhite,
    tertiaryContainer = GoldContainerLight,
    onTertiaryContainer = CharcoalText,
    background = AlabasterBg,
    onBackground = CharcoalText,
    surface = PureWhite,
    onSurface = CharcoalText,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = MutedCharcoal,
    outline = SubtleOutline,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorBgLight,
    onErrorContainer = ErrorCrimson
)

private val DarkColors = darkColorScheme(
    primary = EmeraldMint,
    onPrimary = EmeraldDeep,
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldMint,
    secondary = EmeraldSage,
    onSecondary = PureWhite,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurface,
    tertiary = GoldAccent,
    onTertiary = CharcoalText,
    tertiaryContainer = GoldContainerDark,
    onTertiaryContainer = GoldContainerLight,
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMutedText,
    outline = DarkOutline,
    error = ErrorBgLight,
    onError = ErrorCrimson,
    errorContainer = ErrorBgDark,
    onErrorContainer = ErrorBgLight
)

val MasjidShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MasjidTimesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    isUrdu: Boolean = true,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = buildAppTypography(isUrdu = isUrdu),
        shapes = MasjidShapes,
        content = content
    )
}

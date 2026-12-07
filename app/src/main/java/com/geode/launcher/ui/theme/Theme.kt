package com.geode.launcher.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Orange80,
    onPrimary = OnOrange80,
    primaryContainer = OrangeContainer80,
    onPrimaryContainer = OnOrangeContainer80,
    secondary = Brown80,
    onSecondary = OnBrown80,
    secondaryContainer = BrownContainer80,
    onSecondaryContainer = OnBrownContainer80,
    tertiary = Ember80,
    onTertiary = OnEmber80,
    tertiaryContainer = EmberContainer80,
    onTertiaryContainer = OnEmberContainer80,
    background = Surface80,
    surface = Surface80,
    surfaceVariant = SurfaceVariant80,
    onSurfaceVariant = OnSurfaceVariant80,
    outline = Outline80,
    surfaceTint = Orange80
)

private val LightColorScheme = lightColorScheme(
    primary = Orange40,
    onPrimary = OnOrange40,
    primaryContainer = OrangeContainer40,
    onPrimaryContainer = OnOrangeContainer40,
    secondary = Brown40,
    onSecondary = OnBrown40,
    secondaryContainer = BrownContainer40,
    onSecondaryContainer = OnBrownContainer40,
    tertiary = Ember40,
    onTertiary = OnEmber40,
    tertiaryContainer = EmberContainer40,
    onTertiaryContainer = OnEmberContainer40,
    background = Surface40,
    surface = Surface40,
    surfaceVariant = SurfaceVariant40,
    onSurfaceVariant = OnSurfaceVariant40,
    outline = Outline40,
    surfaceTint = Orange40
)

enum class Theme {
    LIGHT, DARK;

    companion object {
        @Composable
        fun fromInt(value: Int) = when (value) {
            1 -> LIGHT
            2 -> DARK
            else -> if (isSystemInDarkTheme()) DARK else LIGHT
        }
    }
}

val LocalTheme = compositionLocalOf { Theme.LIGHT }

@Composable
fun GeodeLauncherTheme(
    theme: Theme = Theme.fromInt(0),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    blackBackground: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            when {
                theme == Theme.DARK && blackBackground ->
                    dynamicDarkColorScheme(context).copy(surface = Color.Black, background = Color.Black)
                theme == Theme.DARK -> dynamicDarkColorScheme(context)
                else -> dynamicLightColorScheme(context)
            }
        }
        theme == Theme.DARK && blackBackground ->
            DarkColorScheme.copy(surface = Color.Black, background = Color.Black)
        theme == Theme.DARK -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
    )
}

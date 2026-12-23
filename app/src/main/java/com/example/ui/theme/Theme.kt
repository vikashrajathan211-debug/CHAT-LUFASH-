package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

@Immutable
data class LufashColors(
    val drawerBackground: Color,
    val composerBackground: Color,
    val userBubble: Color,
    val codeBackground: Color,
    val border: Color,
    val borderStrong: Color,
    val textTertiary: Color,
    val success: Color,
    val warning: Color,
    val isDark: Boolean
)

val LocalLufashColors = staticCompositionLocalOf {
    LufashColors(
        drawerBackground = LufashDrawerDark,
        composerBackground = LufashComposerDark,
        userBubble = LufashUserBubbleDark,
        codeBackground = LufashCodeBgDark,
        border = LufashBorderDark,
        borderStrong = LufashBorderStrongDark,
        textTertiary = LufashTextTertiaryDark,
        success = LufashSuccessDark,
        warning = LufashWarningDark,
        isDark = true
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = LufashAccentDark,
    onPrimary = LufashOnAccentDark,
    primaryContainer = LufashUserBubbleDark,
    onPrimaryContainer = LufashTextPrimaryDark,
    secondary = LufashTextSecondaryDark,
    onSecondary = LufashObsidian,
    secondaryContainer = LufashSurfaceDark,
    onSecondaryContainer = LufashTextPrimaryDark,
    background = LufashObsidian,
    onBackground = LufashTextPrimaryDark,
    surface = LufashObsidian,
    onSurface = LufashTextPrimaryDark,
    surfaceVariant = LufashSurfaceDark,
    onSurfaceVariant = LufashTextSecondaryDark,
    surfaceContainerLowest = LufashObsidian,
    surfaceContainerLow = LufashDrawerDark,
    surfaceContainer = LufashSurfaceDark,
    surfaceContainerHigh = LufashComposerDark,
    surfaceContainerHighest = LufashUserBubbleDark,
    outline = LufashBorderStrongDark,
    outlineVariant = LufashBorderDark,
    error = LufashErrorDark,
    onError = LufashObsidian
)

private val LightColorScheme = lightColorScheme(
    primary = LufashAccentLight,
    onPrimary = LufashOnAccentLight,
    primaryContainer = LufashUserBubbleLight,
    onPrimaryContainer = LufashTextPrimaryLight,
    secondary = LufashTextSecondaryLight,
    onSecondary = LufashWhite,
    secondaryContainer = LufashSurfaceLight,
    onSecondaryContainer = LufashTextPrimaryLight,
    background = LufashWhite,
    onBackground = LufashTextPrimaryLight,
    surface = LufashWhite,
    onSurface = LufashTextPrimaryLight,
    surfaceVariant = LufashSurfaceLight,
    onSurfaceVariant = LufashTextSecondaryLight,
    surfaceContainerLowest = LufashWhite,
    surfaceContainerLow = LufashDrawerLight,
    surfaceContainer = LufashSurfaceLight,
    surfaceContainerHigh = LufashComposerLight,
    surfaceContainerHighest = LufashUserBubbleLight,
    outline = Color(0xFFD4D4D8),
    outlineVariant = LufashBorderLight,
    error = LufashErrorLight,
    onError = LufashWhite
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ChatLufashTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val lufashColors = if (darkTheme) {
        LufashColors(
            drawerBackground = LufashDrawerDark,
            composerBackground = LufashComposerDark,
            userBubble = LufashUserBubbleDark,
            codeBackground = LufashCodeBgDark,
            border = LufashBorderDark,
            borderStrong = LufashBorderStrongDark,
            textTertiary = LufashTextTertiaryDark,
            success = LufashSuccessDark,
            warning = LufashWarningDark,
            isDark = true
        )
    } else {
        LufashColors(
            drawerBackground = LufashDrawerLight,
            composerBackground = LufashComposerLight,
            userBubble = LufashUserBubbleLight,
            codeBackground = LufashCodeBgLight,
            border = LufashBorderLight,
            borderStrong = Color(0xFFD4D4D8),
            textTertiary = Color(0xFF71717A),
            success = Color(0xFF16A34A),
            warning = Color(0xFFD97706),
            isDark = false
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalLufashColors provides lufashColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}

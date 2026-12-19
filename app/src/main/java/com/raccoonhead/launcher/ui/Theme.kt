package com.raccoonhead.launcher.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.raccoonhead.launcher.data.LauncherSettings
import com.raccoonhead.launcher.data.ThemeMode

@Composable
fun RaccoonheadTheme(settings: LauncherSettings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = remember(settings.themeMode, settings.useWallpaperColors, systemDark, context) {
        when (settings.themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.AUTO -> if (settings.useWallpaperColors) wallpaperIsDark(context) ?: systemDark else systemDark
        }
    }

    val colorScheme = remember(settings.useWallpaperColors, dark, context) {
        when {
            settings.useWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            settings.useWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> {
                val seed = wallpaperSeed(context)
                if (seed != null) {
                    if (dark) darkColorScheme(primary = seed)
                    else lightColorScheme(primary = seed)
                } else if (dark) darkColorScheme() else lightColorScheme()
            }
            else -> if (dark) darkColorScheme() else lightColorScheme()
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        // The home screen draws directly over the wallpaper (no opaque root
        // Surface), so the default content color would be black. Provide the
        // scheme's on-background color globally; opaque Surfaces still override.
        CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
            content()
        }
    }
}

private fun wallpaperColors(context: Context): android.app.WallpaperColors? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
    return try {
        WallpaperManager.getInstance(context)
            .getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
    } catch (_: Exception) {
        null
    }
}

private fun wallpaperSeed(context: Context): Color? {
    val colors = wallpaperColors(context) ?: return null
    val c: AndroidColor = colors.primaryColor ?: return null
    return Color(c.red(), c.green(), c.blue())
}

private fun wallpaperIsDark(context: Context): Boolean? {
    val colors = wallpaperColors(context) ?: return null
    val c = colors.primaryColor ?: return null
    // Relative luminance approximation (0..1)
    val lum = 0.2126 * c.red() + 0.7152 * c.green() + 0.0722 * c.blue()
    // Also consider secondary/tertiary if present
    val c2 = colors.secondaryColor
    val lum2 = c2?.let { 0.2126 * it.red() + 0.7152 * it.green() + 0.0722 * it.blue() }
    val avg = listOfNotNull(lum, lum2).average()
    return avg < 0.45
}

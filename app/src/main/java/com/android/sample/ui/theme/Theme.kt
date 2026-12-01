// Co-authored-by: Claude Opus 5.5
// Co-authored by: Gemini AI Agent
package com.android.sample.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.android.sample.model.preferences.ThemeMode

private val DarkColorScheme =
    darkColorScheme(primary = Purple80, secondary = PurpleGrey80, tertiary = Pink80)

private val LightColorScheme =
    lightColorScheme(
        primary = Purple40,
        secondary = PurpleGrey40,
        tertiary = Pink40,

        /* Other default colors to override
        background = Color(0xFFFFFBFE),
        surface = Color(0xFFFFFBFE),
        onPrimary = Color.White,
        onSecondary = Color.White,
        onTertiary = Color.White,
        onBackground = Color(0xFF1C1B1F),
        onSurface = Color(0xFF1C1B1F),
        */
    )

/**
 * Whether the app is currently drawn in its dark appearance, as provided by [DidYouStudyTheme].
 *
 * Null outside of [DidYouStudyTheme]; helpers such as [eventColor] then follow the device setting.
 */
val LocalDarkTheme = compositionLocalOf<Boolean?> { null }

/**
 * Resolves this [ThemeMode] to a dark/light decision, following the device setting for
 * [ThemeMode.SYSTEM].
 *
 * @return True when the app should be drawn in its dark appearance.
 */
@Composable
fun ThemeMode.isDark(): Boolean =
    when (this) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

/**
 * Applies the app's Material theme and exposes the resolved appearance through [LocalDarkTheme], so
 * that colors outside of the Material scheme (such as event colors) follow the same choice.
 *
 * @param darkTheme Whether to use the dark appearance; defaults to the device setting.
 * @param dynamicColor Whether to use the wallpaper-based colors on Android 12 and above.
 * @param content Content drawn with the theme.
 */
@Composable
fun DidYouStudyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
  val colorScheme =
      when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
          val context = LocalContext.current
          if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
      }
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as Activity).window
      val insetsController = WindowCompat.getInsetsController(window, view)
      insetsController.isAppearanceLightStatusBars = !darkTheme
      insetsController.isAppearanceLightNavigationBars = !darkTheme
    }
  }

  CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
  }
}

package io.github.dorianmeric.mitsuremote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B5FA5),
    secondary = Color(0xFF4C6B80),
    tertiary = Color(0xFF5E5B7E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FC4FF),
    secondary = Color(0xFFB4C9DA),
    tertiary = Color(0xFFC7C2E9),
)

/** Simple Material 3 theme for the app. */
@Composable
fun MitsuAcTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

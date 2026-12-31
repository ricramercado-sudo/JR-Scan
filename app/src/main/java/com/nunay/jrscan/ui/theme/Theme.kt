package com.nunay.jrscan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont

val PurplePrimary = Color(0xFF6A4AEB)
val PurpleAccent = Color(0xFF6F00FF)
val LavenderSoft = Color(0xFFF3E8FF)
val IceBlueSoft = Color(0xFFE0F2FE)

private val LightColors = lightColorScheme(
    primary = PurplePrimary,
    onPrimary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1A1A1A),
    surface = Color.White,
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = LavenderSoft
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBC79FD),
    onPrimary = Color.White,
    background = Color(0xFF0F0D15),
    onBackground = Color(0xFFF4F2F8),
    surface = Color(0xFF181423),
    onSurface = Color(0xFFF4F2F8),
    surfaceVariant = Color(0xFF241E33)
)

val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = listOf()
)

val InterFont = FontFamily(
    Font(googleFont = GoogleFont("Inter"), fontProvider = provider)
)

@Composable
fun JRScanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}

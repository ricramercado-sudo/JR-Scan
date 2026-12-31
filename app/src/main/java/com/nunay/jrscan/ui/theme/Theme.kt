package com.nunay.jrscan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont

val PurplePrimary = Color(0xFF7C3AED)
val PurpleSoft = Color(0xFF9D6BFF)
val LavenderTint = Color(0xFFE9D5FF)

private val LightColors = lightColorScheme(
    primary = PurplePrimary,
    onPrimary = Color.White,
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF141218),
    surface = Color.White,
    onSurface = Color(0xFF141218),
    surfaceVariant = Color(0xFFF3EEFF)
)

private val DarkColors = darkColorScheme(
    primary = PurpleSoft,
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

val InstrumentSerifFont = FontFamily(
    Font(googleFont = GoogleFont("Instrument Serif"), fontProvider = provider)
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

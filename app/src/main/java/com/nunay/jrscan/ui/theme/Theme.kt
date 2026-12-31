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
val LavenderBg = Color(0xFFF3E8FF)
val IceBlueBg = Color(0xFFE0F2FE)

private val LightColors = lightColorScheme(
    primary = PurplePrimary,
    onPrimary = Color.White,
    background = Color(0xFFFAFAFC),
    onBackground = Color(0xFF141218),
    surface = Color.White,
    onSurface = Color(0xFF141218),
    surfaceVariant = LavenderBg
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

// Si agregas tus archivos .otf de Goldplay en app/src/main/res/font/ (en minúsculas: goldplay_bold.otf),
// puedes cambiar esta línea a:
// val GoldplayFont = FontFamily(Font(R.font.goldplay_bold, FontWeight.Bold))
val DisplayFont = InterFont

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

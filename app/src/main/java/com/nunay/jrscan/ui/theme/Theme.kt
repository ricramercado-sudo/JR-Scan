package com.nunay.jrscan.ui.theme

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val Purple = Color(0xFF7030F5)
val Accent = Color(0xFFF28BE3)
val AccentSoft = Color(0xFFFDEBFA)
val Crop = Color(0xFFC83AF5)
val Lavender = Color(0xFFF2EEFC)
val Ink = Color(0xFF232536)
val Fondo = Brush.verticalGradient(listOf(Color(0xFFF4F1FD), Color(0xFFFAFAFD), Color(0xFFFDF5FC)))

@Composable
fun JRScanTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(
        primary = Purple, surface = Color.White, onSurface = Ink, onBackground = Ink,
        secondaryContainer = AccentSoft, onSecondaryContainer = Ink,
        surfaceVariant = Color(0xFFEEEFF4), onSurfaceVariant = Ink,
        surfaceContainerHigh = Color.White, outline = Color(0xFFC9CBD6)
    ),
    content = content
)

/* Botones secundarios en gris azulado, para que el morado destaque. */
@Composable
fun SoftText(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) =
    TextButton(onClick, colors = ButtonDefaults.textButtonColors(contentColor = Ink), content = content)

@Composable
fun SoftOutline(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    OutlinedButton(onClick, modifier, colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink), content = content)

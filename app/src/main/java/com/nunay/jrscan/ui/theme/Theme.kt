package com.nunay.jrscan.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val Purple = Color(0xFF7030F5)
val Lavender = Color(0xFFF1E4FF)
val Ink = Color(0xFF1A1A1A)
val Fondo = Brush.verticalGradient(listOf(Lavender, Color(0xFFFCFAFF), Color(0xFFDFF1FE)))

@Composable
fun JRScanTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(primary = Purple, surface = Color.White, onSurface = Ink, onBackground = Ink),
    content = content
)

package dev.snnsphere.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SphereColors = darkColorScheme(
    primary = Color(0xFF72B7FF),
    onPrimary = Color(0xFF061426),
    secondary = Color(0xFF91A8C4),
    background = Color(0xFF05070B),
    onBackground = Color(0xFFEAF2FC),
    surface = Color(0xFF101722),
    onSurface = Color(0xFFEAF2FC),
    surfaceVariant = Color(0xFF182333),
    onSurfaceVariant = Color(0xFFA9B8CA),
    outline = Color(0xFF2B3A4C),
)

@Composable
fun SphereTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SphereColors, content = content)
}

package sk.rezo.rytmus.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Zdrojová farba: terakota #C0582A (teplá, „rytmus srdca“), terciárna zelenomodrá = splnené.
val LightColors = lightColorScheme(
    primary = Color(0xFFA0471F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBCD), onPrimaryContainer = Color(0xFF380D00),
    secondary = Color(0xFF77574A), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBCD), onSecondaryContainer = Color(0xFF2C160B),
    tertiary = Color(0xFF2F6A5B), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFB3F0DD), onTertiaryContainer = Color(0xFF002019),
    background = Color(0xFFFFF8F5), onBackground = Color(0xFF231915),
    surface = Color(0xFFFFF8F5), onSurface = Color(0xFF231915),
    surfaceVariant = Color(0xFFF5DED5), onSurfaceVariant = Color(0xFF53433D),
    outline = Color(0xFF85736C), outlineVariant = Color(0xFFD8C2BA),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF1EC),
    surfaceContainer = Color(0xFFFCEAE4), surfaceContainerHigh = Color(0xFFF6E5DE),
    surfaceContainerHighest = Color(0xFFF0DFD8),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB596), onPrimary = Color(0xFF5A1C00),
    primaryContainer = Color(0xFF7E3010), onPrimaryContainer = Color(0xFFFFDBCD),
    secondary = Color(0xFFE7BEAE), onSecondary = Color(0xFF442A1F),
    secondaryContainer = Color(0xFF5D4034), onSecondaryContainer = Color(0xFFFFDBCD),
    tertiary = Color(0xFF97D4C1), onTertiary = Color(0xFF00382D),
    tertiaryContainer = Color(0xFF135143), onTertiaryContainer = Color(0xFFB3F0DD),
    background = Color(0xFF1A110E), onBackground = Color(0xFFF0DFD8),
    surface = Color(0xFF1A110E), onSurface = Color(0xFFF0DFD8),
    surfaceVariant = Color(0xFF53433D), onSurfaceVariant = Color(0xFFD8C2BA),
    outline = Color(0xFFA08D86), outlineVariant = Color(0xFF53433D),
    surfaceContainerLowest = Color(0xFF140C09), surfaceContainerLow = Color(0xFF231915),
    surfaceContainer = Color(0xFF271D19), surfaceContainerHigh = Color(0xFF322823),
    surfaceContainerHighest = Color(0xFF3D322E),
)

/** Farby návykov (uložené ako index). Rovnaké vo svetlej aj tmavej téme, text/ikona cez [onHabitColor]. */
val HabitPalette = listOf(
    Color(0xFFC8553D), // terakota
    Color(0xFFE0A030), // jantár
    Color(0xFF7C9A3A), // oliva
    Color(0xFF2A9D8F), // tyrkys
    Color(0xFF3D7DCA), // modrá
    Color(0xFF5B5FC7), // indigo
    Color(0xFFA2509E), // slivka
    Color(0xFFD9668A), // ruža
)

fun habitColor(index: Int) = HabitPalette[index.mod(HabitPalette.size)]

/** Tmavý alebo biely text podľa svietivosti – kontrast ikony/textu na farbe návyku. */
fun onHabitColor(color: Color) = if (color.luminance() > 0.25f) Color(0xFF1A1110) else Color.White

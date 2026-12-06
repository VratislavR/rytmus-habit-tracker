package sk.rezo.rytmus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sk.rezo.rytmus.ui.theme.habitColor
import java.util.Locale

/** Jazyk z konfigurácie: pri zmene jazyka systému sa obrazovka prekreslí (Locale.getDefault() nie). */
@Composable
@ReadOnlyComposable
fun locale(): Locale = LocalConfiguration.current.locales[0]

/** Kruhový odznak s emoji návyku; dekoratívny, TalkBack ho preskočí (názov je hneď vedľa). */
@Composable
fun HabitBadge(emoji: String, colorIndex: Int, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(habitColor(colorIndex).copy(alpha = 0.2f))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, style = if (size > 48.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge)
    }
}

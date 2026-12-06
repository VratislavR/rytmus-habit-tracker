package sk.rezo.rytmus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.data.Stats
import sk.rezo.rytmus.ui.theme.Spacing
import sk.rezo.rytmus.ui.theme.habitColor
import sk.rezo.rytmus.ui.theme.onHabitColor
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class TodayItem(val habit: Habit, val count: Int, val streak: Int)
data class TodayState(val date: LocalDate, val items: List<TodayItem>, val hasHabits: Boolean)

class TodayViewModel(private val repo: HabitRepository) : ViewModel() {
    private var today = LocalDate.now()
    val date = MutableStateFlow(today)

    /** Aplikácia otvorená cez polnoc: kto pozeral „dnešok“, má vidieť nový dnešok, nie včerajšok. */
    fun onResume() {
        val now = LocalDate.now()
        if (now == today) return
        if (date.value == today) date.value = now
        today = now
    }

    val state = combine(repo.habits, repo.entries, date) { habits, entries, day ->
        val today = LocalDate.now()
        val active = habits.filter { !it.archived }
        val items = active.filter { it.isDue(day) }.map { h ->
            TodayItem(
                habit = h,
                count = entries.firstOrNull { it.habitId == h.id && it.date == day.toEpochDay() }?.count ?: 0,
                streak = Stats.currentStreak(h, Stats.doneDays(h, entries), today),
            )
        }
        TodayState(day, items, active.isNotEmpty())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setCount(habit: Habit, count: Int) {
        val day = date.value
        viewModelScope.launch { repo.setCount(habit.id, day, count.coerceIn(0, Habit.MAX_TARGET)) }
    }
}

@Composable
fun TodayScreen(
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    vm: TodayViewModel = viewModel { TodayViewModel(app.repository) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_habit)) },
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.l, end = Spacing.l,
                top = padding.calculateTopPadding() + Spacing.l,
                bottom = padding.calculateBottomPadding() + 96.dp, // miesto pre FAB
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            item { Header(s) }
            item { WeekStrip(s.date, onSelect = { vm.date.value = it }) }
            when {
                !s.hasHabits -> item { EmptyState(onAdd) }
                s.items.isEmpty() -> item {
                    Text(
                        stringResource(R.string.nothing_due),
                        Modifier.fillMaxWidth().padding(Spacing.xl),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> items(s.items, key = { it.habit.id }) { item ->
                    HabitCard(item, onOpen = { onOpen(item.habit.id) }, onSet = { vm.setCount(item.habit, it) })
                }
            }
        }
    }
}

@Composable
private fun Header(s: TodayState) {
    val today = LocalDate.now()
    val done = s.items.count { it.count >= it.habit.target }
    val total = s.items.size
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val greeting = when {
                s.date != today -> R.string.editing_past_day
                LocalTime.now().hour < 11 -> R.string.greeting_morning
                LocalTime.now().hour < 18 -> R.string.greeting_day
                else -> R.string.greeting_evening
            }
            Text(stringResource(greeting), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                s.date.format(DateTimeFormatter.ofPattern("EEEE d. MMMM", Locale.getDefault()))
                    .replaceFirstChar { it.titlecase(Locale.getDefault()) },
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        if (total > 0) {
            val label = stringResource(R.string.progress_cd, done, total)
            Box(Modifier.size(72.dp).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { done.toFloat() / total },
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.tertiary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeWidth = 8.dp,
                )
                Text("$done/$total", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun WeekStrip(selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        (6 downTo 0).map { today.minusDays(it.toLong()) }.forEach { day ->
            val isSelected = day == selected
            Surface(
                selected = isSelected,
                onClick = { onSelect(day) },
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                shape = MaterialTheme.shapes.medium,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            ) {
                Column(Modifier.padding(vertical = Spacing.s), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelMedium)
                    Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun HabitCard(item: TodayItem, onOpen: () -> Unit, onSet: (Int) -> Unit) {
    val habit = item.habit
    val color = habitColor(habit.color)
    val done = item.count >= habit.target
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = if (done) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(Modifier.padding(Spacing.l), verticalAlignment = Alignment.CenterVertically) {
            HabitBadge(habit.emoji, habit.color)
            Column(Modifier.weight(1f).padding(horizontal = Spacing.m)) {
                Text(habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val parts = buildList {
                    if (habit.target > 1) add("${item.count} / ${habit.target} ${habit.unit}".trim())
                    if (item.streak > 0) add(pluralStringResource(R.plurals.streak_days, item.streak, item.streak))
                }
                if (parts.isNotEmpty()) {
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (habit.target > 1) {
                    Spacer(Modifier.height(Spacing.s))
                    LinearProgressIndicator(
                        progress = { (item.count.toFloat() / habit.target).coerceAtMost(1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
            if (habit.target == 1) {
                FilledIconToggleButton(
                    checked = done,
                    onCheckedChange = { onSet(if (it) 1 else 0) },
                    modifier = Modifier.size(56.dp),
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        checkedContainerColor = color,
                        checkedContentColor = onHabitColor(color),
                    ),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.cd_done, habit.name))
                }
            } else {
                Counter(item.count, habit.name, onSet)
            }
        }
    }
}

@Composable
private fun Counter(count: Int, name: String, onSet: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        val minus = stringResource(R.string.cd_minus, name)
        FilledTonalIconButton(
            onClick = { onSet(count - 1) },
            enabled = count > 0,
            modifier = Modifier.size(48.dp).semantics { contentDescription = minus },
        ) { Text("−", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge) }
        FilledTonalIconButton(onClick = { onSet(count + 1) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_plus, name))
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text("🌱", style = MaterialTheme.typography.displayLarge)
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.empty_body),
            modifier = Modifier.widthIn(max = 360.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onAdd) { Text(stringResource(R.string.add_first_habit)) }
    }
}

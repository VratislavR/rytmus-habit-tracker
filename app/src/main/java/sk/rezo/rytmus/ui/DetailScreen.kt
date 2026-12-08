package sk.rezo.rytmus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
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
import sk.rezo.rytmus.data.Rpg
import sk.rezo.rytmus.data.Stats
import sk.rezo.rytmus.ui.theme.Spacing
import sk.rezo.rytmus.ui.theme.habitColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.roundToInt

data class DetailState(
    val habit: Habit,
    val current: Int,
    val best: Int,
    val rate30: Float?,
    val total: Int,
    val counts: Map<Long, Int>,
    val done: Set<Long>,
    val resisted: Int,
)

class DetailViewModel(handle: SavedStateHandle, private val repo: HabitRepository) : ViewModel() {
    private val id: Long = checkNotNull(handle["id"])
    val deleted = MutableStateFlow(false)

    val state = combine(repo.habit(id), repo.entries, repo.days) { habit, entries, days ->
        habit ?: return@combine null
        val today = LocalDate.now()
        val paused = Rpg.pausedDays(days)
        val done = Stats.doneDays(habit, entries, today, Rpg.hardDays(days), paused)
        DetailState(
            habit = habit,
            current = Stats.currentStreak(habit, done, today, paused),
            best = Stats.bestStreak(habit, done, paused),
            rate30 = Stats.completionRate(habit, done, today.minusDays(29), today, paused = paused),
            total = done.size,
            counts = entries.filter { it.habitId == id }.associate { it.date to it.count },
            done = done,
            resisted = entries.sumOf { if (it.habitId == id) it.resisted else 0 },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggleArchive(habit: Habit) {
        viewModelScope.launch { repo.setArchived(habit, !habit.archived) }
    }

    fun delete(habit: Habit) {
        viewModelScope.launch {
            repo.delete(habit)
            deleted.value = true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    vm: DetailViewModel = viewModel { DetailViewModel(createSavedStateHandle(), app.repository) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val deleted by vm.deleted.collectAsStateWithLifecycle()
    LaunchedEffect(deleted) { if (deleted) onBack() }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val s = state

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s?.habit?.name.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back)) }
                },
                actions = {
                    if (s == null) return@TopAppBar
                    IconButton(onClick = { onEdit(s.habit.id) }) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.cd_more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (s.habit.archived) R.string.unarchive else R.string.archive)) },
                            onClick = { menu = false; vm.toggleArchive(s.habit) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            onClick = { menu = false; confirmDelete = true },
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (s == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            val bad = s.habit.isBad
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitBadge(s.habit.emoji, s.habit.color, size = 72.dp)
                Column(Modifier.padding(start = Spacing.l)) {
                    Text(if (bad) stringResource(R.string.bad_label) else scheduleLabel(s.habit), style = MaterialTheme.typography.titleMedium)
                    if (!bad) {
                        val goal = if (s.habit.target > 1) {
                            stringResource(R.string.goal_count, s.habit.target, s.habit.unit).trim()
                        } else stringResource(R.string.goal_once)
                        Text(goal, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val times = s.habit.reminderTimes
                    Text(
                        if (times.isEmpty()) stringResource(R.string.no_reminders)
                        else stringResource(R.string.reminders_at, times.joinToString(", ")),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (s.habit.archived) {
                        Text(stringResource(R.string.archived_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            val notes = buildList {
                val h = s.habit
                if (h.cue.isNotBlank()) add(stringResource(if (bad) R.string.trigger_line else R.string.cue_line, h.cue))
                if (h.plan.isNotBlank()) add(stringResource(if (bad) R.string.detail_replacement else R.string.detail_minimum, h.plan))
                if (h.identity.isNotBlank()) add(stringResource(R.string.detail_identity, h.identity))
            }
            if (notes.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        notes.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                StatCard(pluralStringResource(R.plurals.days, s.current, s.current), stringResource(if (bad) R.string.stat_clean_current else R.string.stat_current), Modifier.weight(1f))
                StatCard(pluralStringResource(R.plurals.days, s.best, s.best), stringResource(if (bad) R.string.stat_clean_best else R.string.stat_best), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                if (bad) StatCard(s.resisted.toString(), stringResource(R.string.stat_resisted), Modifier.weight(1f))
                else StatCard(s.rate30?.let { "${(it * 100).roundToInt()} %" } ?: "–", stringResource(R.string.stat_rate30), Modifier.weight(1f))
                StatCard(s.total.toString(), stringResource(if (bad) R.string.stat_clean_total else R.string.stat_total), Modifier.weight(1f))
            }
            if (!bad) {
                // Lally a kol. 2010: automatickosť priemerne po 66 dňoch
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Text(stringResource(R.string.automaticity_title), style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator(
                            progress = { (s.total / 66f).coerceAtMost(1f) },
                            modifier = Modifier.fillMaxWidth(),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                        Text(stringResource(R.string.automaticity_body, s.total.coerceAtMost(66)), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Text(stringResource(R.string.heatmap_title), style = MaterialTheme.typography.titleMedium)
            Heatmap(s)
        }
    }

    if (confirmDelete && s != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title, s.habit.name)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(s.habit) }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun scheduleLabel(habit: Habit): String {
    val locale = locale()
    return when (habit.days) {
        Habit.ALL_DAYS -> stringResource(R.string.every_day)
        Habit.WEEKDAYS -> stringResource(R.string.weekdays)
        Habit.WEEKEND -> stringResource(R.string.weekend)
        else -> DayOfWeek.entries.filter { habit.days and Habit.dayBit(it) != 0 }
            .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l)) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Mapa ako na GitHube: stĺpec = týždeň (po–ne), posledných 20 týždňov. */
@Composable
private fun Heatmap(s: DetailState, weeks: Int = 20) {
    val today = LocalDate.now()
    val start = today.with(DayOfWeek.MONDAY).minusWeeks(weeks - 1L)
    val color = habitColor(s.habit.color)
    val doneCount = s.done.count { it >= start.toEpochDay() }
    val description = stringResource(R.string.heatmap_cd, weeks, doneCount)
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        repeat(weeks) { w ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { d ->
                    val day = start.plusDays(w * 7L + d)
                    val count = s.counts[day.toEpochDay()] ?: 0
                    val fill = when {
                        day.isAfter(today) -> MaterialTheme.colorScheme.surface
                        day.toEpochDay() in s.done -> color
                        count > 0 && s.habit.isBad -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                        count > 0 -> color.copy(alpha = 0.4f)
                        s.habit.isDue(day) -> MaterialTheme.colorScheme.surfaceContainerHighest
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    Box(Modifier.size(12.dp).clip(MaterialTheme.shapes.extraSmall).background(fill))
                }
            }
        }
    }
}

package sk.rezo.rytmus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import sk.rezo.rytmus.data.Rpg
import sk.rezo.rytmus.data.Stats
import sk.rezo.rytmus.ui.theme.Spacing
import sk.rezo.rytmus.ui.theme.habitColor
import sk.rezo.rytmus.ui.theme.onHabitColor
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlin.math.roundToInt

data class OverviewRow(val habit: Habit, val counts: Map<Long, Int>, val done: Set<Long>, val rate: Float?)
data class OverviewState(val month: YearMonth, val rows: List<OverviewRow>, val rate: Float?, val paused: Set<Long> = emptySet())

class OverviewViewModel(private val repo: HabitRepository) : ViewModel() {
    private var thisMonth = YearMonth.now()
    val month = MutableStateFlow(thisMonth)

    /** Rovnako ako Dnes: po prelome mesiaca ukáž nový mesiac, ak používateľ pozeral aktuálny. */
    fun onResume() {
        val now = YearMonth.now()
        if (now == thisMonth) return
        if (month.value == thisMonth) month.value = now
        thisMonth = now
    }

    val state = combine(repo.habits, repo.entries, repo.days, month) { habits, entries, days, m ->
        val today = LocalDate.now()
        val hard = Rpg.hardDays(days)
        val paused = Rpg.pausedDays(days)
        val range = m.atDay(1).toEpochDay()..m.atEndOfMonth().toEpochDay()
        val rows = habits.filter { !it.archived }.map { h ->
            val done = Stats.doneDays(h, entries, today, hard, paused)
            OverviewRow(
                habit = h,
                counts = entries.filter { it.habitId == h.id && it.date in range }.associate { it.date to it.count },
                done = done.filterTo(HashSet()) { it in range },
                rate = Stats.completionRate(h, done, m.atDay(1), today, m.atEndOfMonth(), paused),
            )
        }
        val rates = rows.mapNotNull { it.rate }
        OverviewState(m, rows, if (rates.isEmpty()) null else rates.average().toFloat(), paused)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Dobrý návyk: splnené ↔ nič. Zlý návyk: zlyhanie ↔ čistý deň. */
    fun toggle(habit: Habit, date: LocalDate, current: Int, done: Boolean) {
        val count = when {
            habit.isBad -> if (current > 0) 0 else 1
            done -> 0
            else -> habit.target
        }
        viewModelScope.launch { repo.setCount(habit.id, date, count) }
    }
}

private val CELL = 48.dp
private val GAP = 4.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(onOpen: (Long) -> Unit, vm: OverviewViewModel = viewModel { OverviewViewModel(app.repository) }) {
    val state by vm.state.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale()))
                            .replaceFirstChar { it.titlecase(locale()) },
                    )
                },
                actions = {
                    IconButton(onClick = { vm.month.value = month.minusMonths(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.cd_prev_month))
                    }
                    IconButton(onClick = { vm.month.value = month.plusMonths(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.cd_next_month))
                    }
                },
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            if (s.rows.isEmpty()) {
                Text(stringResource(R.string.overview_empty), style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            s.rate?.let { rate ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(Spacing.l)) {
                        Text(stringResource(R.string.month_rate), style = MaterialTheme.typography.titleMedium)
                        Text("${(rate * 100).roundToInt()} %", style = MaterialTheme.typography.displaySmall)
                    }
                }
            }
            MonthGrid(s, onOpen, vm::toggle)
            Text(stringResource(R.string.overview_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MonthGrid(s: OverviewState, onOpen: (Long) -> Unit, onToggle: (Habit, LocalDate, Int, Boolean) -> Unit) {
    val days = (1..s.month.lengthOfMonth()).map { s.month.atDay(it) }
    val today = LocalDate.now()
    val scroll = rememberScrollState()
    val pitch = with(LocalDensity.current) { (CELL + GAP).toPx() }
    LaunchedEffect(s.month) {
        // posuň mriežku tak, aby bol dnešok viditeľný
        if (YearMonth.from(today) == s.month) scroll.scrollTo(((today.dayOfMonth - 4).coerceAtLeast(0) * pitch).toInt())
    }
    Row {
        Column(Modifier.width(132.dp), verticalArrangement = Arrangement.spacedBy(GAP)) {
            Box(Modifier.height(CELL))
            s.rows.forEach { row ->
                Row(
                    Modifier.height(CELL).fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { onOpen(row.habit.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HabitBadge(row.habit.emoji, row.habit.color, size = 32.dp)
                    Column(Modifier.padding(horizontal = Spacing.s)) {
                        Text(row.habit.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        row.rate?.let {
                            Text("${(it * 100).roundToInt()} %", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Column(Modifier.horizontalScroll(scroll), verticalArrangement = Arrangement.spacedBy(GAP)) {
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                days.forEach { day ->
                    Column(Modifier.size(CELL), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        val color = if (day == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale()), style = MaterialTheme.typography.labelSmall, color = color)
                        Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.labelLarge, color = color)
                    }
                }
            }
            s.rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    days.forEach { day ->
                        DayCell(row.habit, day, row.counts[day.toEpochDay()] ?: 0, day.toEpochDay() in row.done, day.toEpochDay() in s.paused, today, onToggle)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(habit: Habit, day: LocalDate, count: Int, done: Boolean, paused: Boolean, today: LocalDate, onToggle: (Habit, LocalDate, Int, Boolean) -> Unit) {
    val color = if (count > 0 && habit.isBad) MaterialTheme.colorScheme.error else habitColor(habit.color)
    val future = day.isAfter(today)
    // zlý návyk sa sleduje až od vytvorenia
    val due = !paused && habit.isDue(day) && (!habit.isBad || day.toEpochDay() >= habit.createdAt)
    val status = stringResource(
        when {
            habit.isBad && count > 0 -> R.string.status_slip
            habit.isBad && done -> R.string.status_clean
            done -> R.string.status_done
            count > 0 -> R.string.status_partial
            paused -> R.string.status_paused
            !due -> R.string.status_not_planned
            else -> R.string.status_open
        },
    )
    val label = "${habit.name}, ${day.format(DateTimeFormatter.ofPattern("d. MMMM", locale()))}: $status"
    Box(
        Modifier
            .size(CELL)
            .clip(MaterialTheme.shapes.small)
            .background(
                when {
                    done -> color
                    count > 0 -> color.copy(alpha = if (habit.isBad) 0.6f else 0.35f)
                    due && !future -> MaterialTheme.colorScheme.surfaceContainerHighest
                    else -> MaterialTheme.colorScheme.surface
                },
            )
            .then(if (future || (!due && count == 0)) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small) else Modifier)
            .toggleable(value = done, enabled = !future && (due || !habit.isBad), role = Role.Checkbox) { onToggle(habit, day, count, done) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        when {
            done -> Icon(Icons.Filled.Check, contentDescription = null, tint = onHabitColor(color))
            count > 0 -> Text(if (habit.isBad) "✕" else count.toString(), style = MaterialTheme.typography.labelMedium)
            !due -> Box(Modifier.size(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline))
        }
    }
}

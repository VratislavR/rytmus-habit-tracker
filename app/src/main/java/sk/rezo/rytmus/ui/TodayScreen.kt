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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Boss
import sk.rezo.rytmus.data.DayLog
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.data.Hero
import sk.rezo.rytmus.data.Rpg
import sk.rezo.rytmus.data.Stats
import sk.rezo.rytmus.ui.theme.Spacing
import sk.rezo.rytmus.ui.theme.habitColor
import sk.rezo.rytmus.ui.theme.onHabitColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

data class TodayItem(
    val habit: Habit,
    val count: Int,
    val resisted: Int,
    /** Koľko treba v tento deň – v náročný deň minimum. */
    val target: Int,
    val done: Boolean,
    val streak: Int,
    val missedYesterday: Boolean,
)

data class TodayState(
    val date: LocalDate,
    val items: List<TodayItem>,
    val hasHabits: Boolean,
    val level: Int,
    val hero: Hero,
)

class TodayViewModel(private val repo: HabitRepository) : ViewModel() {
    private var today = LocalDate.now()
    val date = MutableStateFlow(today)
    val xpGain = MutableStateFlow<Int?>(null)
    val levelUp = MutableStateFlow<Int?>(null)
    private var lastXp: Int? = null
    private var lastLevel: Int? = null

    /** Aplikácia otvorená cez polnoc: kto pozeral „dnešok“, má vidieť nový dnešok, nie včerajšok. */
    fun onResume() {
        val now = LocalDate.now()
        if (now == today) return
        if (date.value == today) date.value = now
        today = now
    }

    val state = combine(repo.habits, repo.entries, repo.days, repo.goals, date) { habits, entries, days, goals, day ->
        val today = LocalDate.now()
        val hard = Rpg.hardDays(days)
        val paused = Rpg.pausedDays(days)
        val epoch = day.toEpochDay()
        val active = habits.filter { !it.archived }
        val items = active.filter { it.isDue(day) && (!it.isBad || epoch >= it.createdAt) }.map { h ->
            val entry = entries.firstOrNull { it.habitId == h.id && it.date == epoch }
            val done = Stats.doneDays(h, entries, today, hard, paused)
            TodayItem(
                habit = h,
                count = entry?.count ?: 0,
                resisted = entry?.resisted ?: 0,
                target = h.targetOn(epoch in hard),
                done = epoch in done,
                streak = Stats.currentStreak(h, done, today, paused),
                missedYesterday = day == today && Stats.missedYesterday(h, done, today, paused),
            )
        }
        val hero = Rpg.compute(habits, entries, days, goals, today)
        celebrate(hero)
        TodayState(day, items, active.isNotEmpty(), days.firstOrNull { it.date == epoch }?.level ?: DayLog.NORMAL, hero)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Prvé načítanie je len východisko; oslavuje sa až prírastok. */
    private fun celebrate(hero: Hero) {
        lastXp?.let { if (hero.totalXp > it) xpGain.value = hero.totalXp - it }
        lastLevel?.let { if (hero.level.level > it) levelUp.value = hero.level.level }
        lastXp = hero.totalXp
        lastLevel = hero.level.level
    }

    fun setCount(habit: Habit, count: Int) {
        val day = date.value
        viewModelScope.launch { repo.setCount(habit.id, day, count.coerceIn(0, Habit.MAX_TARGET)) }
    }

    fun setLevel(level: Int) {
        val day = date.value
        viewModelScope.launch { repo.setDayLevel(day, level) }
    }

    fun resisted(habit: Habit) {
        val day = date.value
        viewModelScope.launch { repo.addResisted(habit.id, day) }
    }
}

@Composable
fun TodayScreen(
    onOpen: (Long) -> Unit,
    onAdd: () -> Unit,
    onGoals: () -> Unit,
    onHero: () -> Unit,
    vm: TodayViewModel = viewModel { TodayViewModel(app.repository) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val xpGain by vm.xpGain.collectAsStateWithLifecycle()
    val levelUp by vm.levelUp.collectAsStateWithLifecycle()
    var urgeFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }

    val gainText = xpGain?.let { stringResource(R.string.xp_gained, it) }
    LaunchedEffect(gainText) {
        if (gainText != null) {
            vm.xpGain.value = null
            snackbar.showSnackbar(gainText)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_habit)) },
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        val good = s.items.filter { !it.habit.isBad }
        val bad = s.items.filter { it.habit.isBad }
        val fresh = freshStart(s.date)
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
            item { HeroBar(s.hero, onHero) }
            s.hero.boss?.let { boss -> item { BossCard(boss, onHero) } }
            if (fresh != null) item { FreshStartCard(fresh, onGoals) }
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
                else -> {
                    item { DayLevelPicker(s.level, vm::setLevel) }
                    if (good.isNotEmpty() && bad.isNotEmpty()) item { SectionTitle(stringResource(R.string.section_good)) }
                    items(good, key = { it.habit.id }) { item ->
                        HabitCard(item, s.level == DayLog.HARD, onOpen = { onOpen(item.habit.id) }, onSet = { vm.setCount(item.habit, it) })
                    }
                    if (bad.isNotEmpty()) item { SectionTitle(stringResource(R.string.section_bad)) }
                    items(bad, key = { it.habit.id }) { item ->
                        BadHabitCard(
                            item,
                            onOpen = { onOpen(item.habit.id) },
                            onUrge = { urgeFor = item.habit.id },
                            onUndo = { vm.setCount(item.habit, item.count - 1) },
                        )
                    }
                }
            }
        }

        val urgeItem = s.items.firstOrNull { it.habit.id == urgeFor }
        if (urgeItem != null) {
            UrgeDialog(
                urgeItem.habit,
                onResisted = { urgeFor = null; vm.resisted(urgeItem.habit) },
                onSlipped = { urgeFor = null; vm.setCount(urgeItem.habit, urgeItem.count + 1) },
                onDismiss = { urgeFor = null },
            )
        }
        levelUp?.let { level ->
            val ranks = stringArrayResource(R.array.ranks)
            AlertDialog(
                onDismissRequest = { vm.levelUp.value = null },
                icon = { Text(Hero.RANK_EMOJI[s.hero.rank], style = MaterialTheme.typography.displaySmall) },
                title = { Text(stringResource(R.string.level_up_title)) },
                text = { Text(stringResource(R.string.level_up_body, level, ranks[s.hero.rank])) },
                confirmButton = { TextButton(onClick = { vm.levelUp.value = null }) { Text(stringResource(R.string.ok)) } },
            )
        }
    }
}

/** Efekt nového začiatku (Dai, Milkman & Riis 2014): pondelok a 1. deň v mesiaci. */
@Composable
private fun freshStart(date: LocalDate): String? = when {
    date != LocalDate.now() -> null
    date.dayOfMonth == 1 -> stringResource(R.string.fresh_start_month)
    date.dayOfWeek == DayOfWeek.MONDAY -> stringResource(R.string.fresh_start_week)
    else -> null
}

@Composable
private fun Header(s: TodayState) {
    val today = LocalDate.now()
    val done = s.items.count { it.done }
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
                s.date.format(DateTimeFormatter.ofPattern("EEEE d. MMMM", locale()))
                    .replaceFirstChar { it.titlecase(locale()) },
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
                    Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, locale()), style = MaterialTheme.typography.labelMedium)
                    Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun HeroBar(hero: Hero, onClick: () -> Unit) {
    val rank = stringArrayResource(R.array.ranks)[hero.rank]
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(Spacing.l), verticalAlignment = Alignment.CenterVertically) {
            Text(Hero.RANK_EMOJI[hero.rank], Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineMedium)
            Column(Modifier.weight(1f).padding(start = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.hero_level, hero.level.level, rank), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { hero.level.progress },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Text(
                    stringResource(R.string.xp_progress, hero.level.xpInLevel, hero.level.xpForNext),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** Týždenná výprava: každé splnenie a ustáté nutkanie je zásah; prehra neexistuje, boss len odíde v nedeľu. */
@Composable
fun BossCard(boss: Boss, onClick: (() -> Unit)? = null) {
    val name = stringArrayResource(R.array.boss_names)[boss.index]
    val colors = CardDefaults.cardColors(
        containerColor = if (boss.defeated) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    )
    val content: @Composable () -> Unit = {
        Row(Modifier.padding(Spacing.l), verticalAlignment = Alignment.CenterVertically) {
            Text(boss.emoji, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineMedium)
            Column(Modifier.weight(1f).padding(start = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.boss_title, name), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { boss.left.toFloat() / boss.hp },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.error,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Text(
                    if (boss.defeated) stringResource(R.string.boss_defeated, Rpg.XP_BOSS)
                    else stringResource(R.string.boss_hp, boss.left, boss.hp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    if (onClick != null) Card(onClick = onClick, colors = colors) { content() } else Card(colors = colors) { content() }
}

@Composable
private fun FreshStartCard(title: String, onGoals: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text("🌅 $title", style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.fresh_start_body), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onGoals) { Text(stringResource(R.string.fresh_start_action)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayLevelPicker(level: Int, onSelect: (Int) -> Unit) {
    // index = DayLog.EASY / NORMAL / HARD / PAUSE
    val labels = listOf(R.string.level_easy, R.string.level_normal, R.string.level_hard, R.string.level_pause)
    val hints = listOf(R.string.level_easy_hint, R.string.level_normal_hint, R.string.level_hard_hint, R.string.level_pause_hint)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        SectionTitle(stringResource(R.string.day_level_title))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = level == i,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                ) { Text(stringResource(label)) }
            }
        }
        Text(
            stringResource(hints[level.coerceIn(0, hints.lastIndex)]),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun HabitCard(item: TodayItem, hardDay: Boolean, onOpen: () -> Unit, onSet: (Int) -> Unit) {
    val habit = item.habit
    val color = habitColor(habit.color)
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = if (item.done) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(Modifier.padding(Spacing.l), verticalAlignment = Alignment.CenterVertically) {
            HabitBadge(habit.emoji, habit.color)
            Column(Modifier.weight(1f).padding(horizontal = Spacing.m)) {
                Text(habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val parts = buildList {
                    if (habit.target > 1) add("${item.count} / ${item.target} ${habit.unit}".trim())
                    if (item.target < habit.target) add(stringResource(R.string.minimum_today))
                    if (item.streak > 0) add(pluralStringResource(R.plurals.streak_days, item.streak, item.streak))
                }
                if (parts.isNotEmpty()) {
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!item.done) {
                    if (hardDay && habit.plan.isNotBlank()) Hint(stringResource(R.string.minimum_line, habit.plan))
                    else if (habit.cue.isNotBlank()) Hint(stringResource(R.string.cue_line, habit.cue))
                    if (item.missedYesterday) {
                        Text(stringResource(R.string.missed_yesterday), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
                if (habit.target > 1) {
                    Spacer(Modifier.height(Spacing.s))
                    LinearProgressIndicator(
                        progress = { (item.count.toFloat() / item.target).coerceAtMost(1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
            if (habit.target == 1) {
                FilledIconToggleButton(
                    checked = item.done,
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
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun BadHabitCard(item: TodayItem, onOpen: () -> Unit, onUrge: () -> Unit, onUndo: () -> Unit) {
    val habit = item.habit
    val slipped = item.count > 0
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(
            containerColor = if (slipped) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(Spacing.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitBadge(habit.emoji, habit.color)
                Column(Modifier.weight(1f).padding(horizontal = Spacing.m)) {
                    Text(habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val parts = buildList {
                        if (item.streak > 0) add(pluralStringResource(R.plurals.clean_days, item.streak, item.streak))
                        if (item.resisted > 0) add(stringResource(R.string.resisted_count, item.resisted))
                    }
                    if (parts.isNotEmpty()) {
                        Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (habit.cue.isNotBlank()) Hint(stringResource(R.string.trigger_line, habit.cue))
                }
                FilledTonalButton(onClick = onUrge) { Text(stringResource(R.string.urge_button)) }
            }
            if (slipped) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.slipped_today),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onUndo) { Text(stringResource(R.string.undo_slip)) }
                }
            }
        }
    }
}

private const val URGE_SECONDS = 90

/** Surfovanie nutkania (Bowen & Marlatt): vlna stúpa a klesá; dialóg vedie 90 s a pripomenie náhradu. */
@Composable
private fun UrgeDialog(habit: Habit, onResisted: () -> Unit, onSlipped: () -> Unit, onDismiss: () -> Unit) {
    var left by rememberSaveable { mutableIntStateOf(URGE_SECONDS) }
    LaunchedEffect(Unit) {
        while (left > 0) {
            delay(1_000)
            left--
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Text("🌊", style = MaterialTheme.typography.displaySmall) },
        title = { Text(stringResource(R.string.urge_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text(stringResource(R.string.urge_body))
                if (habit.plan.isNotBlank()) Text(stringResource(R.string.urge_plan, habit.plan), style = MaterialTheme.typography.titleSmall)
                LinearProgressIndicator(
                    progress = { 1f - left.toFloat() / URGE_SECONDS },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Text(
                    if (left > 0) stringResource(R.string.urge_left, left) else stringResource(R.string.urge_over),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = { TextButton(onClick = onResisted) { Text(stringResource(R.string.urge_resisted)) } },
        dismissButton = { TextButton(onClick = onSlipped) { Text(stringResource(R.string.urge_slipped)) } },
    )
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

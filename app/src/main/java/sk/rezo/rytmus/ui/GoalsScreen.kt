package sk.rezo.rytmus.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Goal
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.ui.theme.Spacing
import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeFormatter

data class GoalItem(val goal: Goal, val habits: Int)

class GoalsViewModel(private val repo: HabitRepository) : ViewModel() {
    val goals = combine(repo.goals, repo.habits) { goals, habits ->
        goals.map { g -> GoalItem(g, habits.count { it.goalId == g.id && !it.archived }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setProgress(goal: Goal, progress: Int) {
        viewModelScope.launch { repo.setGoalProgress(goal, progress) }
    }

    fun setDone(goal: Goal, done: Boolean) {
        viewModelScope.launch { repo.setGoalDone(goal, done) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(onEdit: (Long) -> Unit, vm: GoalsViewModel = viewModel { GoalsViewModel(app.repository) }) {
    val goals by vm.goals.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_goals)) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEdit(0) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_goal)) },
            )
        },
    ) { padding ->
        val list = goals ?: return@Scaffold
        val sections = listOf(
            R.string.goals_short to list.filter { !it.goal.done && !it.goal.longTerm },
            R.string.goals_long to list.filter { !it.goal.done && it.goal.longTerm },
            R.string.goals_done to list.filter { it.goal.done },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.l, end = Spacing.l,
                top = padding.calculateTopPadding() + Spacing.s,
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (list.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.xxl), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🎯", style = MaterialTheme.typography.displayLarge)
                        Text(stringResource(R.string.goals_empty), Modifier.padding(top = Spacing.m), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            sections.forEach { (title, group) ->
                if (group.isEmpty()) return@forEach
                item(key = "h$title") {
                    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                items(group, key = { it.goal.id }) { item ->
                    GoalCard(item, onEdit = { onEdit(item.goal.id) }, onProgress = { vm.setProgress(item.goal, it) }, onDone = { vm.setDone(item.goal, it) })
                }
            }
            item {
                Text(stringResource(R.string.goal_xp_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GoalCard(item: GoalItem, onEdit: () -> Unit, onProgress: (Int) -> Unit, onDone: (Boolean) -> Unit) {
    val goal = item.goal
    Card(
        onClick = onEdit,
        colors = CardDefaults.cardColors(
            containerColor = if (goal.done) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(goal.emoji, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f).padding(horizontal = Spacing.m)) {
                    Text(goal.title, style = MaterialTheme.typography.titleMedium)
                    val meta = listOfNotNull(
                        deadlineText(goal),
                        if (item.habits > 0) pluralStringResource(R.plurals.linked_habits, item.habits, item.habits) else null,
                    )
                    if (meta.isNotEmpty()) {
                        Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (goal.target == 1) {
                    val cd = stringResource(R.string.cd_goal_done, goal.title)
                    Checkbox(checked = goal.done, onCheckedChange = onDone, modifier = Modifier.semantics { contentDescription = cd })
                }
            }
            if (goal.target > 1) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    LinearProgressIndicator(
                        progress = { goal.progress.toFloat() / goal.target },
                        modifier = Modifier.weight(1f),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    Text("${goal.progress} / ${goal.target}", style = MaterialTheme.typography.labelLarge)
                    val minus = stringResource(R.string.cd_minus, goal.title)
                    FilledTonalIconButton(
                        onClick = { onProgress(goal.progress - 1) },
                        enabled = goal.progress > 0,
                        modifier = Modifier.size(48.dp).semantics { contentDescription = minus },
                    ) { Text("−", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge) }
                    FilledTonalIconButton(onClick = { onProgress(goal.progress + 1) }, enabled = !goal.done, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cd_plus, goal.title))
                    }
                }
            }
            if (!goal.done) {
                if (goal.why.isNotBlank()) Line(stringResource(R.string.goal_why_line, goal.why))
                if (goal.obstacle.isNotBlank()) Line(stringResource(R.string.goal_obstacle_line, goal.obstacle))
                if (goal.plan.isNotBlank()) Line(stringResource(R.string.goal_plan_line, goal.plan))
            }
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun deadlineText(goal: Goal): String? {
    val deadline = goal.deadline ?: return null
    val date = stringResource(R.string.goal_deadline, LocalDate.ofEpochDay(deadline).format(DateTimeFormatter.ofPattern("d. M. yyyy", locale())))
    val left = (deadline - LocalDate.now().toEpochDay()).toInt()
    return when {
        goal.done -> date
        left < 0 -> stringResource(R.string.goal_overdue)
        else -> date + " · " + pluralStringResource(R.plurals.days_left, left, left)
    }
}

private val GOAL_EMOJIS = listOf("🎯", "🏃", "🥗", "😴", "💰", "🧘", "📚", "🗣️", "❤️", "💼", "🏠", "✈️", "🎨", "🌱")

/** Predvoľby termínu v poradí R.array.deadline_presets. */
private val DEADLINES = listOf(Period.ofWeeks(1), Period.ofMonths(1), Period.ofMonths(3), Period.ofMonths(6), Period.ofYears(1), Period.ofYears(3))

class GoalEditViewModel(handle: SavedStateHandle, private val repo: HabitRepository) : ViewModel() {
    val id: Long = handle["id"] ?: 0L
    var form by mutableStateOf<Goal?>(null)
        private set
    var targetText by mutableStateOf("1")
    var showErrors by mutableStateOf(false)
    var finished by mutableStateOf(false)
        private set
    private var saving = false

    init {
        viewModelScope.launch {
            val goal = if (id == 0L) {
                Goal(title = "", emoji = "🎯", longTerm = false, deadline = LocalDate.now().plusMonths(3).toEpochDay())
            } else repo.getGoal(id)
            form = goal
            targetText = goal?.target?.toString() ?: "1"
        }
    }

    fun update(transform: (Goal) -> Goal) {
        form = form?.let(transform)
    }

    val target get() = targetText.toIntOrNull()?.takeIf { it in 1..Habit.MAX_TARGET }

    fun save() {
        val goal = form ?: return
        val target = target
        if (goal.title.isBlank() || target == null) {
            showErrors = true
            return
        }
        if (saving) return
        saving = true
        // rovnaké pravidlo ako HabitRepository.setGoalProgress: splnený práve vtedy, keď pokrok dosiahol cieľ
        val progress = goal.progress.coerceIn(0, target)
        val doneAt = if (progress >= target) goal.doneAt ?: LocalDate.now().toEpochDay() else null
        viewModelScope.launch {
            repo.saveGoal(
                goal.copy(
                    title = goal.title.trim(), why = goal.why.trim(), obstacle = goal.obstacle.trim(), plan = goal.plan.trim(),
                    target = target, progress = progress, doneAt = doneAt,
                ),
            )
            finished = true
        }
    }

    fun delete() {
        val goal = form ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            repo.deleteGoal(goal)
            finished = true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalEditScreen(onDone: () -> Unit, vm: GoalEditViewModel = viewModel { GoalEditViewModel(createSavedStateHandle(), app.repository) }) {
    LaunchedEffect(vm.finished) { if (vm.finished) onDone() }
    val goal = vm.form
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (vm.id == 0L) R.string.add_goal else R.string.edit_goal)) },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
                actions = {
                    if (vm.id != 0L) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                    TextButton(onClick = vm::save, enabled = goal != null) { Text(stringResource(R.string.save)) }
                },
            )
        },
    ) { padding ->
        if (goal == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                listOf(false to R.string.goal_short, true to R.string.goal_long).forEach { (long, label) ->
                    FilterChip(selected = goal.longTerm == long, onClick = { vm.update { it.copy(longTerm = long) } }, label = { Text(stringResource(label)) })
                }
            }
            val titleError = vm.showErrors && goal.title.isBlank()
            OutlinedTextField(
                value = goal.title,
                onValueChange = { text -> if (text.length <= Habit.MAX_NAME) vm.update { it.copy(title = text) } },
                label = { Text(stringResource(R.string.field_goal_title)) },
                isError = titleError,
                supportingText = { if (titleError) Text(stringResource(R.string.error_goal_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                GOAL_EMOJIS.forEach { emoji ->
                    val selected = goal.emoji == emoji
                    Box(
                        Modifier
                            .size(48.dp)
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, CircleShape)
                            .selectable(selected, role = Role.RadioButton) { vm.update { it.copy(emoji = emoji) } },
                        contentAlignment = Alignment.Center,
                    ) { Text(emoji, style = MaterialTheme.typography.titleLarge) }
                }
            }

            Text(stringResource(R.string.field_deadline), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            val presets = stringArrayResource(R.array.deadline_presets)
            val today = LocalDate.now()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                // krátkodobé: týždeň až 3 mesiace, dlhodobé: pol roka až 3 roky
                val range = if (goal.longTerm) 3..5 else 0..2
                range.forEach { i ->
                    val date = today.plus(DEADLINES[i]).toEpochDay()
                    FilterChip(selected = goal.deadline == date, onClick = { vm.update { it.copy(deadline = date) } }, label = { Text(presets[i]) })
                }
                FilterChip(selected = goal.deadline == null, onClick = { vm.update { it.copy(deadline = null) } }, label = { Text(stringResource(R.string.deadline_none)) })
            }
            goal.deadline?.let {
                Text(
                    stringResource(R.string.deadline_current, LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("d. M. yyyy", locale()))),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            val targetError = vm.showErrors && vm.target == null
            OutlinedTextField(
                value = vm.targetText,
                onValueChange = { text -> if (text.length <= 6 && text.all(Char::isDigit)) vm.targetText = text },
                label = { Text(stringResource(R.string.field_goal_target)) },
                isError = targetError,
                supportingText = { Text(stringResource(if (targetError) R.string.error_target else R.string.hint_goal_target)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.woop_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WoopField(goal.why, R.string.field_goal_why) { text -> vm.update { it.copy(why = text) } }
            WoopField(goal.obstacle, R.string.field_goal_obstacle) { text -> vm.update { it.copy(obstacle = text) } }
            WoopField(goal.plan, R.string.field_goal_plan) { text -> vm.update { it.copy(plan = text) } }
        }
    }

    if (confirmDelete && goal != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_goal_title, goal.title)) },
            text = { Text(stringResource(R.string.delete_goal_body)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun WoopField(value: String, @StringRes label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= Habit.MAX_TEXT) onChange(it) },
        label = { Text(stringResource(label)) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
    )
}

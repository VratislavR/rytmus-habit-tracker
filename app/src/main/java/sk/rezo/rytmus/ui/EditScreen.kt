package sk.rezo.rytmus.ui

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Attribute
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.reminders.Notifications
import sk.rezo.rytmus.ui.theme.HabitPalette
import sk.rezo.rytmus.ui.theme.Spacing
import sk.rezo.rytmus.ui.theme.onHabitColor
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle

private data class Template(@param:StringRes val name: Int, val emoji: String, val target: Int, @param:StringRes val unit: Int?, val color: Int)

private val TEMPLATES = listOf(
    Template(R.string.t_water, "💧", 8, R.string.u_glasses, 4),
    Template(R.string.t_read, "📚", 20, R.string.u_minutes, 5),
    Template(R.string.t_move, "🏃", 1, null, 2),
    Template(R.string.t_meditate, "🧘", 10, R.string.u_minutes, 3),
    Template(R.string.t_steps, "🚶", 10_000, R.string.u_steps, 2),
    Template(R.string.t_sleep, "😴", 1, null, 5),
    Template(R.string.t_no_sugar, "🍬", 1, null, 7),
    Template(R.string.t_journal, "📝", 1, null, 1),
    Template(R.string.t_language, "🗣️", 15, R.string.u_minutes, 6),
    Template(R.string.t_no_phone, "📵", 1, null, 0),
)

private val EMOJIS = listOf(
    "💧", "📚", "🏃", "🧘", "🚶", "😴", "🍎", "🥗", "💪", "🧠", "📝", "🎯",
    "🎸", "🎨", "🌱", "☀️", "🦷", "💊", "🚭", "📵", "🧹", "💰", "🙏", "❤️",
)

class EditViewModel(handle: SavedStateHandle, private val repo: HabitRepository) : ViewModel() {
    val id: Long = handle["id"] ?: 0L
    var form by mutableStateOf<Habit?>(null)
        private set
    var targetText by mutableStateOf("1")
    var minTargetText by mutableStateOf("1")
    var showErrors by mutableStateOf(false)
    var saved by mutableStateOf(false)
        private set
    private var saving = false // dvojité ťuknutie na Uložiť nesmie vložiť návyk dvakrát
    val goals = repo.goals.map { list -> list.filter { !it.done } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            val habit = if (id == 0L) Habit(name = "", emoji = "🎯") else repo.getHabit(id)
            form = habit
            targetText = habit?.target?.toString() ?: "1"
            minTargetText = habit?.minTarget?.toString() ?: "1"
        }
    }

    fun update(transform: (Habit) -> Habit) {
        form = form?.let(transform)
    }

    val target get() = targetText.toIntOrNull()?.takeIf { it in 1..Habit.MAX_TARGET }

    fun save() {
        val habit = form ?: return
        val bad = habit.isBad
        // zlý návyk: sleduje sa každý deň, počet = zlyhania, cieľ ani jednotka sa nepoužíva
        val target = if (bad) 1 else target
        if (habit.name.isBlank() || (!bad && habit.days == 0) || target == null) {
            showErrors = true
            return
        }
        if (saving) return
        saving = true
        viewModelScope.launch {
            repo.save(
                habit.copy(
                    name = habit.name.trim(),
                    unit = if (bad) "" else habit.unit.trim(),
                    days = if (bad) Habit.ALL_DAYS else habit.days,
                    target = target,
                    minTarget = (minTargetText.toIntOrNull() ?: 1).coerceIn(1, target),
                    cue = habit.cue.trim(),
                    plan = habit.plan.trim(),
                    identity = habit.identity.trim(),
                ),
            )
            saved = true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditScreen(onDone: () -> Unit, vm: EditViewModel = viewModel { EditViewModel(createSavedStateHandle(), app.repository) }) {
    LaunchedEffect(vm.saved) { if (vm.saved) onDone() }
    val habit = vm.form
    val context = LocalContext.current
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (vm.id == 0L) R.string.new_habit else R.string.edit_habit)) },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
                actions = { TextButton(onClick = vm::save, enabled = habit != null) { Text(stringResource(R.string.save)) } },
            )
        },
    ) { padding ->
        if (habit == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(vertical = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            val inset = Modifier.padding(horizontal = Spacing.l)
            val bad = habit.isBad
            if (vm.id == 0L) {
                // typ sa mení len pri vytváraní: pri existujúcom návyku by zmenil význam histórie
                SingleChoiceSegmentedButtonRow(inset.fillMaxWidth()) {
                    listOf(Habit.GOOD to R.string.kind_good, Habit.BAD to R.string.kind_bad).forEachIndexed { i, (kind, label) ->
                        SegmentedButton(
                            selected = habit.kind == kind,
                            onClick = { vm.update { it.copy(kind = kind) } },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(stringResource(label)) }
                    }
                }
            }
            if (bad) {
                Text(stringResource(R.string.bad_hint), inset, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vm.id == 0L && !bad) {
                Section(stringResource(R.string.templates), inset)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Spacing.l),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    items(TEMPLATES) { t ->
                        val name = stringResource(t.name)
                        val unit = t.unit?.let { stringResource(it) }.orEmpty()
                        SuggestionChip(
                            onClick = {
                                vm.update { it.copy(name = name, emoji = t.emoji, unit = unit, color = t.color) }
                                vm.targetText = t.target.toString()
                            },
                            label = { Text("${t.emoji} $name") },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = habit.name,
                onValueChange = { text -> if (text.length <= Habit.MAX_NAME) vm.update { it.copy(name = text) } },
                label = { Text(stringResource(R.string.field_name)) },
                isError = vm.showErrors && habit.name.isBlank(),
                supportingText = { if (vm.showErrors && habit.name.isBlank()) Text(stringResource(R.string.error_name)) },
                singleLine = true,
                modifier = inset.fillMaxWidth(),
            )

            Section(stringResource(R.string.field_icon), inset)
            FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                EMOJIS.forEach { emoji ->
                    val selected = habit.emoji == emoji
                    Box(
                        Modifier
                            .size(48.dp)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                CircleShape,
                            )
                            .selectable(selected, role = Role.RadioButton) { vm.update { it.copy(emoji = emoji) } },
                        contentAlignment = Alignment.Center,
                    ) { Text(emoji, style = MaterialTheme.typography.titleLarge) }
                }
            }

            Section(stringResource(R.string.field_color), inset)
            val colorNames = stringArrayResource(R.array.color_names)
            FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                HabitPalette.forEachIndexed { index, color ->
                    val selected = habit.color == index
                    Box(
                        Modifier
                            .size(48.dp)
                            .background(color, CircleShape)
                            .selectable(selected, role = Role.RadioButton) { vm.update { it.copy(color = index) } }
                            .semantics { contentDescription = colorNames.getOrElse(index) { "" } },
                        contentAlignment = Alignment.Center,
                    ) { if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = onHabitColor(color)) }
                }
            }

            Section(stringResource(R.string.field_attribute), inset)
            val attributeNames = stringArrayResource(R.array.attribute_names)
            FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Attribute.entries.forEach { attr ->
                    FilterChip(
                        selected = habit.attribute == attr.ordinal,
                        onClick = { vm.update { it.copy(attribute = attr.ordinal) } },
                        label = { Text("${attr.emoji} ${attributeNames[attr.ordinal]}") },
                    )
                }
            }

            if (!bad) {
                Section(stringResource(R.string.field_days), inset)
                FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    listOf(
                        Habit.ALL_DAYS to R.string.every_day,
                        Habit.WEEKDAYS to R.string.weekdays,
                        Habit.WEEKEND to R.string.weekend,
                    ).forEach { (mask, label) ->
                        FilterChip(
                            selected = habit.days == mask,
                            onClick = { vm.update { it.copy(days = mask) } },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    DayOfWeek.entries.forEach { day ->
                        val bit = Habit.dayBit(day)
                        FilterChip(
                            selected = habit.days and bit != 0,
                            onClick = { vm.update { it.copy(days = it.days xor bit) } },
                            label = { Text(day.getDisplayName(TextStyle.SHORT, locale())) },
                        )
                    }
                }
                if (vm.showErrors && habit.days == 0) {
                    Text(stringResource(R.string.error_days), inset, color = MaterialTheme.colorScheme.error)
                }

                Section(stringResource(R.string.field_goal), inset)
                Row(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    val targetError = vm.showErrors && vm.target == null
                    OutlinedTextField(
                        value = vm.targetText,
                        onValueChange = { text -> if (text.length <= 6 && text.all(Char::isDigit)) vm.targetText = text },
                        label = { Text(stringResource(R.string.field_target)) },
                        isError = targetError,
                        supportingText = { Text(stringResource(if (targetError) R.string.error_target else R.string.hint_target)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = habit.unit,
                        onValueChange = { text -> if (text.length <= Habit.MAX_UNIT) vm.update { it.copy(unit = text) } },
                        label = { Text(stringResource(R.string.field_unit)) },
                        supportingText = { Text(stringResource(R.string.hint_unit)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if ((vm.target ?: 1) > 1) {
                    OutlinedTextField(
                        value = vm.minTargetText,
                        onValueChange = { text -> if (text.length <= 6 && text.all(Char::isDigit)) vm.minTargetText = text },
                        label = { Text(stringResource(R.string.field_min_target)) },
                        supportingText = { Text(stringResource(R.string.hint_min_target)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = inset.fillMaxWidth(),
                    )
                }
            }

            Section(stringResource(R.string.section_psychology), inset)
            NoteField(habit.cue, if (bad) R.string.field_cue_bad else R.string.field_cue_good, if (bad) R.string.hint_cue_bad else R.string.hint_cue_good, inset) { text ->
                vm.update { it.copy(cue = text) }
            }
            NoteField(habit.plan, if (bad) R.string.field_plan_bad else R.string.field_plan_good, if (bad) R.string.hint_plan_bad else R.string.hint_plan_good, inset) { text ->
                vm.update { it.copy(plan = text) }
            }
            NoteField(habit.identity, R.string.field_identity, R.string.hint_identity, inset) { text ->
                vm.update { it.copy(identity = text) }
            }

            val goals by vm.goals.collectAsStateWithLifecycle()
            if (goals.isNotEmpty() || habit.goalId != null) {
                Section(stringResource(R.string.field_goal_link), inset)
                FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    FilterChip(selected = habit.goalId == null, onClick = { vm.update { it.copy(goalId = null) } }, label = { Text(stringResource(R.string.no_goal)) })
                    goals.forEach { goal ->
                        FilterChip(
                            selected = habit.goalId == goal.id,
                            onClick = { vm.update { it.copy(goalId = goal.id) } },
                            label = { Text("${goal.emoji} ${goal.title}") },
                        )
                    }
                }
            }

            Section(stringResource(R.string.field_reminders), inset)
            val times = habit.reminderTimes
            FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                times.forEach { time ->
                    InputChip(
                        selected = false,
                        onClick = { vm.update { it.copy(reminders = Habit.formatTimes(times - time)) } },
                        label = { Text(time.toString()) },
                        leadingIcon = { Icon(Icons.Filled.Notifications, contentDescription = null, Modifier.size(18.dp)) },
                        trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.cd_remove_reminder, time.toString()), Modifier.size(18.dp)) },
                    )
                }
            }
            if (times.size < Habit.MAX_REMINDERS) {
                OutlinedButton(
                    onClick = {
                        // povolenie pýtame až vo chvíli, keď si používateľ pridáva pripomienku
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Notifications.canPost(context)) {
                            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        pickTime = true
                    },
                    modifier = inset,
                ) { Text(stringResource(R.string.add_reminder)) }
            }
            Text(
                stringResource(if (bad) R.string.reminders_hint_bad else R.string.reminders_hint),
                inset,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (pickTime) {
            val now = LocalTime.now()
            val state = rememberTimePickerState(now.hour, 0, DateFormat.is24HourFormat(context))
            AlertDialog(
                onDismissRequest = { pickTime = false },
                confirmButton = {
                    TextButton(onClick = {
                        pickTime = false
                        vm.update { it.copy(reminders = Habit.formatTimes(it.reminderTimes + LocalTime.of(state.hour, state.minute))) }
                    }) { Text(stringResource(R.string.ok)) }
                },
                dismissButton = { TextButton(onClick = { pickTime = false }) { Text(stringResource(R.string.cancel)) } },
                text = { TimePicker(state) },
            )
        }
    }
}

@Composable
private fun NoteField(value: String, @StringRes label: Int, @StringRes hint: Int, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= Habit.MAX_TEXT) onChange(it) },
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(hint)) },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun Section(title: String, modifier: Modifier) {
    Text(title, modifier, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

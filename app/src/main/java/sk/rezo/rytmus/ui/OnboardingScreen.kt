package sk.rezo.rytmus.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Attribute
import sk.rezo.rytmus.data.Goal
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.ui.theme.Spacing
import java.time.LocalDate

/** Či už používateľ prešiel sprievodcom (alebo ho preskočil). */
object Onboarding {
    private const val PREFS = "rytmus"
    private const val KEY = "onboarded"

    fun isDone(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun markDone(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY, true) }
}

/** Najčastejší cieľ z prieskumov (docs/VEDA.md) a k nemu jeden malý návyk s kotvou, minimom a identitou. */
private class StarterGoal(
    @param:StringRes val title: Int,
    val emoji: String,
    @param:StringRes val habit: Int,
    @param:StringRes val cue: Int,
    @param:StringRes val plan: Int,
    @param:StringRes val identity: Int,
    val attribute: Attribute,
    val color: Int,
    val target: Int = 1,
    val minTarget: Int = 1,
    @param:StringRes val unit: Int? = null,
)

/** Najčastejší zlý návyk so spúšťačom a náhradou/trením (Wood, Duhigg). */
private class StarterBad(@param:StringRes val name: Int, val emoji: String, @param:StringRes val cue: Int, @param:StringRes val plan: Int, val color: Int)

private val STARTER_GOALS = listOf(
    StarterGoal(R.string.sg_move, "🏃", R.string.sh_move, R.string.sc_move, R.string.sp_move, R.string.si_move, Attribute.BODY, 2, 10, 2, R.string.u_minutes),
    StarterGoal(R.string.sg_eat, "🥗", R.string.sh_eat, R.string.sc_eat, R.string.sp_eat, R.string.si_eat, Attribute.BODY, 2),
    StarterGoal(R.string.sg_sleep, "😴", R.string.sh_sleep, R.string.sc_sleep, R.string.sp_sleep, R.string.si_sleep, Attribute.BODY, 5),
    StarterGoal(R.string.sg_save, "💰", R.string.sh_save, R.string.sc_save, R.string.sp_save, R.string.si_save, Attribute.DISCIPLINE, 1),
    StarterGoal(R.string.sg_calm, "🧘", R.string.sh_calm, R.string.sc_calm, R.string.sp_calm, R.string.si_calm, Attribute.SPIRIT, 3, 10, 2, R.string.u_minutes),
    StarterGoal(R.string.sg_read, "📚", R.string.sh_read, R.string.sc_read, R.string.sp_read, R.string.si_read, Attribute.MIND, 5, 20, 2, R.string.u_minutes),
    StarterGoal(R.string.sg_learn, "🗣️", R.string.sh_learn, R.string.sc_learn, R.string.sp_learn, R.string.si_learn, Attribute.MIND, 6, 15, 2, R.string.u_minutes),
    StarterGoal(R.string.sg_people, "❤️", R.string.sh_people, R.string.sc_people, R.string.sp_people, R.string.si_people, Attribute.SPIRIT, 7),
)

private val STARTER_BAD = listOf(
    StarterBad(R.string.sb_phone, "📵", R.string.sbc_phone, R.string.sbp_phone, 0),
    StarterBad(R.string.sb_social, "📱", R.string.sbc_social, R.string.sbp_social, 5),
    StarterBad(R.string.sb_sweets, "🍬", R.string.sbc_sweets, R.string.sbp_sweets, 7),
    StarterBad(R.string.sb_smoking, "🚭", R.string.sbc_smoking, R.string.sbp_smoking, 1),
    StarterBad(R.string.sb_procrastination, "⏳", R.string.sbc_procrastination, R.string.sbp_procrastination, 4),
    StarterBad(R.string.sb_shopping, "💸", R.string.sbc_shopping, R.string.sbp_shopping, 3),
    StarterBad(R.string.sb_alcohol, "🍷", R.string.sbc_alcohol, R.string.sbp_alcohol, 6),
    StarterBad(R.string.sb_nails, "💅", R.string.sbc_nails, R.string.sbp_nails, 0),
)

/** Návyky, pri ktorých sprievodca odporučí odbornú pomoc. */
private val ADDICTIONS = setOf(3, 6)

class OnboardingViewModel(private val repo: HabitRepository) : ViewModel() {
    var finished by mutableStateOf(false)
        private set
    private var saving = false

    fun create(goals: List<Goal>, habits: List<Pair<Habit, Int?>>) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            if (habits.isNotEmpty() || goals.isNotEmpty()) repo.createStarter(goals, habits)
            finished = true
        }
    }
}

private const val STEPS = 4

@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: OnboardingViewModel = viewModel { OnboardingViewModel(app.repository) }) {
    val context = LocalContext.current
    val res = LocalResources.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var goals by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var bad by rememberSaveable { mutableStateOf(listOf<Int>()) }
    LaunchedEffect(vm.finished) {
        if (vm.finished) {
            Onboarding.markDone(context)
            onDone()
        }
    }

    fun finish() {
        val deadline = LocalDate.now().plusMonths(3).toEpochDay() // ~66 dní na automatickosť + rezerva
        val goalList = goals.map { i ->
            val g = STARTER_GOALS[i]
            Goal(title = res.getString(g.title), emoji = g.emoji, longTerm = false, deadline = deadline)
        }
        val habits = goals.mapIndexed { index, i ->
            val g = STARTER_GOALS[i]
            Habit(
                name = res.getString(g.habit), emoji = g.emoji, color = g.color, target = g.target, minTarget = g.minTarget,
                unit = g.unit?.let { res.getString(it) }.orEmpty(), attribute = g.attribute.ordinal,
                cue = res.getString(g.cue), plan = res.getString(g.plan), identity = res.getString(g.identity),
            ) to index
        } + bad.map { i ->
            val b = STARTER_BAD[i]
            Habit(
                name = res.getString(b.name), emoji = b.emoji, color = b.color, kind = Habit.BAD,
                attribute = Attribute.DISCIPLINE.ordinal, cue = res.getString(b.cue), plan = res.getString(b.plan),
            ) to null
        }
        vm.create(goalList, habits)
    }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(Spacing.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.onb_step, step + 1, STEPS),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (step < STEPS - 1) TextButton(onClick = { vm.create(emptyList(), emptyList()) }) { Text(stringResource(R.string.onb_skip)) }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                when (step) {
                    0 -> Welcome()
                    1 -> Picker(
                        stringResource(R.string.onb_goals_title), stringResource(R.string.onb_goals_body),
                        STARTER_GOALS.map { "${it.emoji} ${stringResource(it.title)}" }, goals,
                    ) { goals = it }
                    2 -> {
                        Picker(
                            stringResource(R.string.onb_bad_title), stringResource(R.string.onb_bad_body),
                            STARTER_BAD.map { "${it.emoji} ${stringResource(it.name)}" }, bad,
                        ) { bad = it }
                        if (bad.any { it in ADDICTIONS }) {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                                Text(stringResource(R.string.onb_help), Modifier.padding(Spacing.l), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    else -> Review(goals, bad)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                if (step > 0) OutlinedButton(onClick = { step-- }, Modifier.weight(1f)) { Text(stringResource(R.string.onb_back)) }
                Button(
                    onClick = { if (step < STEPS - 1) step++ else finish() },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(if (step < STEPS - 1) R.string.onb_next else R.string.onb_finish)) }
            }
        }
    }
}

@Composable
private fun Welcome() {
    Text("🌱", style = MaterialTheme.typography.displayLarge)
    Text(stringResource(R.string.onb_welcome_title), style = MaterialTheme.typography.headlineMedium)
    Text(stringResource(R.string.onb_welcome_body), style = MaterialTheme.typography.bodyLarge)
    listOf(R.string.onb_p1, R.string.onb_p2, R.string.onb_p3).forEach {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Text(stringResource(it), Modifier.padding(Spacing.l), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Picker(title: String, body: String, options: List<String>, selected: List<Int>, onChange: (List<Int>) -> Unit) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    options.forEachIndexed { i, label ->
        val checked = i in selected
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(checked, role = Role.Checkbox) { onChange(if (it) selected + i else selected - i) }
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Text(label, Modifier.padding(start = Spacing.s), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Review(goals: List<Int>, bad: List<Int>) {
    Text(stringResource(R.string.onb_review_title), style = MaterialTheme.typography.headlineSmall)
    if (goals.isEmpty() && bad.isEmpty()) {
        Text(stringResource(R.string.onb_review_empty), style = MaterialTheme.typography.bodyLarge)
        return
    }
    Text(stringResource(R.string.onb_review_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    goals.forEach { i ->
        val g = STARTER_GOALS[i]
        ReviewCard(
            "${g.emoji} ${stringResource(g.title)}",
            listOf(
                stringResource(R.string.section_good) + ": " + stringResource(g.habit),
                stringResource(R.string.cue_line, stringResource(g.cue)),
                stringResource(R.string.minimum_line, stringResource(g.plan)),
            ),
        )
    }
    bad.forEach { i ->
        val b = STARTER_BAD[i]
        ReviewCard(
            "${b.emoji} ${stringResource(b.name)}",
            listOf(
                stringResource(R.string.trigger_line, stringResource(b.cue)),
                stringResource(R.string.detail_replacement, stringResource(b.plan)),
            ),
        )
    }
}

@Composable
private fun ReviewCard(title: String, lines: List<String>) {
    Card(Modifier.widthIn(max = 600.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

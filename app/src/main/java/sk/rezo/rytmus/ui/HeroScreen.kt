package sk.rezo.rytmus.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Achievement
import sk.rezo.rytmus.data.Attribute
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.data.Hero
import sk.rezo.rytmus.data.Purchase
import sk.rezo.rytmus.data.Reward
import sk.rezo.rytmus.data.Rpg
import sk.rezo.rytmus.ui.theme.Spacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class HeroState(val hero: Hero, val rewards: List<Reward>, val purchases: List<Purchase>) {
    /** 1 XP = 1 minca; minúť mince neznižuje XP ani úroveň. */
    val coins get() = hero.totalXp - purchases.sumOf { it.cost.toLong() }
}

class HeroViewModel(private val repo: HabitRepository) : ViewModel() {
    private val hero = combine(repo.habits, repo.entries, repo.days, repo.goals) { habits, entries, days, goals ->
        Rpg.compute(habits, entries, days, goals, LocalDate.now())
    }

    val state = combine(hero, repo.rewards, repo.purchases) { h, r, p -> HeroState(h, r, p) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addReward(title: String, emoji: String, cost: Int) {
        val t = title.trim()
        if (t.isEmpty() || t.length > Habit.MAX_NAME || cost !in 1..Reward.MAX_COST) return
        viewModelScope.launch { repo.addReward(Reward(title = t, emoji = emoji, cost = cost)) }
    }

    fun deleteReward(reward: Reward) {
        viewModelScope.launch { repo.deleteReward(reward) }
    }

    fun buy(reward: Reward) {
        if ((state.value?.coins ?: 0L) < reward.cost) return
        viewModelScope.launch { repo.buy(reward) }
    }

    fun undo(purchase: Purchase) {
        viewModelScope.launch { repo.undoPurchase(purchase) }
    }
}

private val REWARD_EMOJIS = listOf("🎁", "🍿", "📺", "☕", "📚", "🎮", "🛁", "🍕", "🎧", "🌳")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeroScreen(vm: HeroViewModel = viewModel { HeroViewModel(app.repository) }) {
    val state by vm.state.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    var buyingId by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_hero)) }) }) { padding ->
        val s = state ?: return@Scaffold
        val hero = s.hero
        val bossesText = stringResource(R.string.bosses_defeated, hero.bossesDefeated)
        val buyText = stringResource(R.string.reward_buy)
        val undoText = stringResource(R.string.purchase_undo)
        val dateFormat = DateTimeFormatter.ofPattern("d. M.", locale())
        val tipTitles = stringArrayResource(R.array.tip_titles)
        val tipBodies = stringArrayResource(R.array.tip_bodies)
        val tipSources = stringArrayResource(R.array.tip_sources)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.l, end = Spacing.l,
                top = padding.calculateTopPadding() + Spacing.s,
                bottom = padding.calculateBottomPadding() + Spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            item { HeroHeader(hero) }
            item { Title(stringResource(R.string.boss_section)) }
            hero.boss?.let { boss -> item { BossCard(boss) } }
            item { Text(bossesText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

            item { Title(stringResource(R.string.rewards_title)) }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(stringResource(R.string.coins, s.coins), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.coins_hint), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (s.rewards.isEmpty()) {
                item { Text(stringResource(R.string.rewards_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(s.rewards, key = { "r${it.id}" }) { reward ->
                RewardRow(reward, canBuy = s.coins >= reward.cost, buyText, onBuy = { buyingId = reward.id }, onDelete = { vm.deleteReward(reward) })
            }
            item {
                OutlinedButton(onClick = { adding = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(stringResource(R.string.add_reward), Modifier.padding(start = Spacing.s))
                }
            }
            if (s.purchases.isNotEmpty()) {
                item { Title(stringResource(R.string.purchases_title)) }
                items(s.purchases.take(10), key = { "p${it.id}" }) { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${p.emoji} ${p.title} · ${LocalDate.ofEpochDay(p.date).format(dateFormat)} · −${p.cost} 🪙",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { vm.undo(p) }) { Text(undoText) }
                    }
                }
            }

            item { Title(stringResource(R.string.hero_attributes)) }
            item { Attributes(hero) }
            item { Title(stringResource(R.string.hero_achievements)) }
            item { Achievements(hero.achievements) }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        Text(stringResource(R.string.hero_how), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.hero_how_body), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item { Title(stringResource(R.string.hero_tips)) }
            items(tipTitles.size) { i ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(tipTitles[i], style = MaterialTheme.typography.titleMedium)
                        Text(tipBodies.getOrElse(i) { "" }, style = MaterialTheme.typography.bodyMedium)
                        Text(tipSources.getOrElse(i) { "" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (adding) AddRewardDialog(onAdd = { t, e, c -> adding = false; vm.addReward(t, e, c) }, onDismiss = { adding = false })
        s.rewards.firstOrNull { it.id == buyingId }?.let { reward ->
            AlertDialog(
                onDismissRequest = { buyingId = null },
                icon = { Text(reward.emoji, style = MaterialTheme.typography.displaySmall) },
                title = { Text(stringResource(R.string.buy_title)) },
                text = { Text(stringResource(R.string.buy_body, reward.title, reward.cost)) },
                confirmButton = { TextButton(onClick = { buyingId = null; vm.buy(reward) }) { Text(stringResource(R.string.reward_buy)) } },
                dismissButton = { TextButton(onClick = { buyingId = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}

@Composable
private fun RewardRow(reward: Reward, canBuy: Boolean, buyText: String, onBuy: () -> Unit, onDelete: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(start = Spacing.l, end = Spacing.s, top = Spacing.s, bottom = Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Text(reward.emoji, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f).padding(horizontal = Spacing.m)) {
                Text(reward.title, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.reward_cost, reward.cost), style = MaterialTheme.typography.bodySmall)
            }
            FilledTonalButton(onClick = onBuy, enabled = canBuy) { Text(buyText) }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete_reward, reward.title))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRewardDialog(onAdd: (String, String, Int) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var emoji by rememberSaveable { mutableStateOf(REWARD_EMOJIS.first()) }
    var cost by rememberSaveable { mutableStateOf("100") }
    val costValue = cost.toIntOrNull()
    val valid = title.isNotBlank() && costValue != null && costValue in 1..Reward.MAX_COST
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_reward)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= Habit.MAX_NAME) title = it },
                    label = { Text(stringResource(R.string.field_reward_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = cost,
                    onValueChange = { text -> if (text.length <= 6 && text.all(Char::isDigit)) cost = text },
                    label = { Text(stringResource(R.string.field_reward_cost)) },
                    isError = costValue == null || costValue !in 1..Reward.MAX_COST,
                    supportingText = { Text(stringResource(R.string.error_reward_cost, Reward.MAX_COST)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    REWARD_EMOJIS.forEach { e ->
                        FilterChip(selected = emoji == e, onClick = { emoji = e }, label = { Text(e) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(title, emoji, costValue ?: 0) }, enabled = valid) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Title(text: String) {
    Text(text, Modifier.padding(top = Spacing.s), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun HeroHeader(hero: Hero) {
    val rank = stringArrayResource(R.array.ranks)[hero.rank]
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Box(
            Modifier.size(112.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) { Text(Hero.RANK_EMOJI[hero.rank], style = MaterialTheme.typography.displayMedium) }
        Text(rank, style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.hero_level, hero.level.level, rank), style = MaterialTheme.typography.titleMedium)
        LinearProgressIndicator(
            progress = { hero.level.progress },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        Text(stringResource(R.string.xp_progress, hero.level.xpInLevel, hero.level.xpForNext), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.hero_total, hero.totalXp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Attributes(hero: Hero) {
    val names = stringArrayResource(R.array.attribute_names)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Attribute.entries.forEach { attr ->
                val level = hero.attributes.getValue(attr)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(attr.emoji, Modifier.width(36.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(names[attr.ordinal], Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.attr_level, level.level), style = MaterialTheme.typography.labelLarge)
                        }
                        LinearProgressIndicator(
                            progress = { level.progress },
                            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Achievements(got: Set<Achievement>) {
    val names = stringArrayResource(R.array.achievement_names)
    val descs = stringArrayResource(R.array.achievement_desc)
    val unlocked = stringResource(R.string.achievement_unlocked)
    val locked = stringResource(R.string.achievement_locked)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        maxItemsInEachRow = 3,
    ) {
        Achievement.entries.forEach { a ->
            val has = a in got
            val label = stringResource(R.string.cd_achievement, names[a.ordinal], descs[a.ordinal], if (has) unlocked else locked)
            Card(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = label },
                colors = CardDefaults.cardColors(
                    containerColor = if (has) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(Spacing.s).alpha(if (has) 1f else 0.45f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(a.emoji, style = MaterialTheme.typography.headlineSmall)
                    Text(names[a.ordinal], style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    Text(descs[a.ordinal], style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

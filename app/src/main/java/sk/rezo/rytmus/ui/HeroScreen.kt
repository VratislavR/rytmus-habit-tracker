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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Achievement
import sk.rezo.rytmus.data.Attribute
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.data.Hero
import sk.rezo.rytmus.data.Rpg
import sk.rezo.rytmus.ui.theme.Spacing
import java.time.LocalDate

class HeroViewModel(repo: HabitRepository) : ViewModel() {
    val hero = combine(repo.habits, repo.entries, repo.days, repo.goals) { habits, entries, days, goals ->
        Rpg.compute(habits, entries, days, goals, LocalDate.now())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeroScreen(vm: HeroViewModel = viewModel { HeroViewModel(app.repository) }) {
    val state by vm.hero.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_hero)) }) }) { padding ->
        val hero = state ?: return@Scaffold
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
    }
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

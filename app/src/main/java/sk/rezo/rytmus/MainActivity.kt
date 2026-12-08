package sk.rezo.rytmus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import sk.rezo.rytmus.ui.DetailScreen
import sk.rezo.rytmus.ui.EditScreen
import sk.rezo.rytmus.ui.GoalEditScreen
import sk.rezo.rytmus.ui.GoalsScreen
import sk.rezo.rytmus.ui.HeroScreen
import sk.rezo.rytmus.ui.Onboarding
import sk.rezo.rytmus.ui.OnboardingScreen
import sk.rezo.rytmus.ui.OverviewScreen
import sk.rezo.rytmus.ui.SettingsScreen
import sk.rezo.rytmus.ui.TodayScreen
import sk.rezo.rytmus.ui.theme.RytmusTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // „Vynútiť zastavenie“ alebo prenos na nový telefón zmaže alarmy bez systémového broadcastu
        if (savedInstanceState == null) lifecycleScope.launch { (application as RytmusApp).repository.rescheduleAll() }
        setContent { RytmusTheme { RytmusNavHost() } }
    }
}

private enum class Tab(@param:StringRes val label: Int, val icon: ImageVector) {
    TODAY(R.string.tab_today, Icons.Filled.CheckCircle),
    GOALS(R.string.tab_goals, Icons.Filled.Star),
    HERO(R.string.tab_hero, Icons.Filled.Face),
    OVERVIEW(R.string.tab_overview, Icons.Filled.DateRange),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings),
}

@Composable
private fun RytmusNavHost() {
    val nav = rememberNavController()
    val context = LocalContext.current
    val start = remember { if (Onboarding.isDone(context)) "main" else "onboarding" }
    val idArg = listOf(navArgument("id") { type = NavType.LongType })
    NavHost(nav, startDestination = start) {
        composable("onboarding") {
            OnboardingScreen(onDone = { nav.openMain() })
        }
        composable("main") {
            var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
            // Spodná lišta na telefóne, navigačný rail na tablete / rozloženom skladacom
            NavigationSuiteScaffold(
                navigationSuiteItems = {
                    Tab.entries.forEach { t ->
                        item(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label)) },
                        )
                    }
                },
            ) {
                when (tab) {
                    Tab.TODAY -> TodayScreen(
                        onOpen = { nav.navigate("habit/$it") },
                        onAdd = { nav.navigate("edit/0") },
                        onGoals = { tab = Tab.GOALS },
                        onHero = { tab = Tab.HERO },
                    )
                    Tab.GOALS -> GoalsScreen(onEdit = { nav.navigate("goal/$it") })
                    Tab.HERO -> HeroScreen()
                    Tab.OVERVIEW -> OverviewScreen(onOpen = { nav.navigate("habit/$it") })
                    Tab.SETTINGS -> SettingsScreen(onGuide = { nav.navigate("onboarding") })
                }
            }
        }
        composable("habit/{id}", arguments = idArg) {
            DetailScreen(onBack = { nav.popBackStack() }, onEdit = { nav.navigate("edit/$it") })
        }
        composable("edit/{id}", arguments = idArg) {
            EditScreen(onDone = { nav.popBackStack() })
        }
        composable("goal/{id}", arguments = idArg) {
            GoalEditScreen(onDone = { nav.popBackStack() })
        }
    }
}

/** Zo sprievodcu na hlavnú obrazovku bez návratu späť do sprievodcu. */
private fun NavHostController.openMain() = navigate("main") {
    popUpTo(graph.id) { inclusive = true }
}

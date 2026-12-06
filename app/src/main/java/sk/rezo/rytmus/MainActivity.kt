package sk.rezo.rytmus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import sk.rezo.rytmus.ui.DetailScreen
import sk.rezo.rytmus.ui.EditScreen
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
    OVERVIEW(R.string.tab_overview, Icons.Filled.DateRange),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings),
}

@Composable
private fun RytmusNavHost() {
    val nav = rememberNavController()
    val idArg = listOf(navArgument("id") { type = NavType.LongType })
    NavHost(nav, startDestination = "main") {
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
                    Tab.TODAY -> TodayScreen(onOpen = { nav.navigate("habit/$it") }, onAdd = { nav.navigate("edit/0") })
                    Tab.OVERVIEW -> OverviewScreen(onOpen = { nav.navigate("habit/$it") })
                    Tab.SETTINGS -> SettingsScreen()
                }
            }
        }
        composable("habit/{id}", arguments = idArg) {
            DetailScreen(onBack = { nav.popBackStack() }, onEdit = { nav.navigate("edit/$it") })
        }
        composable("edit/{id}", arguments = idArg) {
            EditScreen(onDone = { nav.popBackStack() })
        }
    }
}

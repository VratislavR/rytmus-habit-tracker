package sk.rezo.rytmus.ui

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sk.rezo.rytmus.R
import sk.rezo.rytmus.app
import sk.rezo.rytmus.data.Backup
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.reminders.Notifications
import sk.rezo.rytmus.reminders.ReminderScheduler
import sk.rezo.rytmus.ui.theme.Spacing
import java.time.LocalDate

class SettingsViewModel(private val repo: HabitRepository) : ViewModel() {
    val archived = repo.habits.map { list -> list.filter(Habit::archived) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val message = MutableStateFlow<Int?>(null)

    fun export(resolver: ContentResolver, uri: Uri, csv: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            message.value = try {
                val text = if (csv) repo.exportCsv() else repo.exportJson()
                (resolver.openOutputStream(uri, "wt") ?: error("no stream")).use { it.write(text.toByteArray()) }
                R.string.msg_exported
            } catch (e: Exception) {
                R.string.msg_export_failed
            }
        }
    }

    fun import(resolver: ContentResolver, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            message.value = try {
                val text = (resolver.openInputStream(uri) ?: error("no stream")).use(Backup::readLimited)
                repo.importJson(text)
                R.string.msg_imported
            } catch (e: Exception) {
                // IllegalArgumentException z validácie, IOException, SQLite… – replaceAll je transakcia, dáta zostanú nezmenené
                R.string.msg_import_failed
            } catch (e: StackOverflowError) {
                R.string.msg_import_failed // extrémne vnorený JSON v podvrhnutom súbore
            }
        }
    }

    fun unarchive(habit: Habit) {
        viewModelScope.launch { repo.setArchived(habit, false) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onGuide: () -> Unit, vm: SettingsViewModel = viewModel { SettingsViewModel(app.repository) }) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val archived by vm.archived.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmImport by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumed++ } // stav povolení sa mohol zmeniť v systéme

    val messageText = message?.let { stringResource(it) }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            vm.message.value = null
        }
    }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.export(resolver, it, csv = false) }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.export(resolver, it, csv = true) }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.import(resolver, it) }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_settings)) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Header(stringResource(R.string.section_notifications))
            val notificationsOn = remember(resumed) { Notifications.canPost(context) }
            ListItem(
                headlineContent = { Text(stringResource(R.string.notifications)) },
                supportingContent = { Text(stringResource(if (notificationsOn) R.string.enabled else R.string.notifications_off)) },
                trailingContent = {
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }) { Text(stringResource(R.string.open_settings)) }
                },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val exact = remember(resumed) { ReminderScheduler(context).canScheduleExact() }
                ListItem(
                    headlineContent = { Text(stringResource(R.string.exact_alarms)) },
                    supportingContent = { Text(stringResource(if (exact) R.string.enabled else R.string.exact_alarms_off)) },
                    trailingContent = {
                        if (!exact) {
                            TextButton(onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                                )
                            }) { Text(stringResource(R.string.enable)) }
                        }
                    },
                )
            }
            HorizontalDivider()

            Header(stringResource(R.string.section_backup))
            ListItem(
                headlineContent = { Text(stringResource(R.string.export_json)) },
                supportingContent = { Text(stringResource(R.string.export_json_desc)) },
                modifier = Modifier.clickable { exportJson.launch("rytmus-zaloha-${LocalDate.now()}.json") },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.import_json)) },
                supportingContent = { Text(stringResource(R.string.import_json_desc)) },
                modifier = Modifier.clickable { confirmImport = true },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.export_csv)) },
                supportingContent = { Text(stringResource(R.string.export_csv_desc)) },
                modifier = Modifier.clickable { exportCsv.launch("rytmus-${LocalDate.now()}.csv") },
            )
            HorizontalDivider()

            Header(stringResource(R.string.section_archive))
            if (archived.isEmpty()) {
                ListItem(headlineContent = { Text(stringResource(R.string.archive_empty)) })
            }
            archived.forEach { habit ->
                ListItem(
                    leadingContent = { HabitBadge(habit.emoji, habit.color) },
                    headlineContent = { Text(habit.name) },
                    trailingContent = { TextButton(onClick = { vm.unarchive(habit) }) { Text(stringResource(R.string.unarchive)) } },
                )
            }
            HorizontalDivider()

            Header(stringResource(R.string.section_about))
            ListItem(
                headlineContent = { Text(stringResource(R.string.guide_again)) },
                supportingContent = { Text(stringResource(R.string.guide_again_desc)) },
                modifier = Modifier.clickable(onClick = onGuide),
            )
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
            ListItem(
                headlineContent = { Text(stringResource(R.string.app_name) + " " + version) },
                supportingContent = { Text(stringResource(R.string.about_author)) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.privacy)) },
                supportingContent = { Text(stringResource(R.string.privacy_desc)) },
            )
        }
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text(stringResource(R.string.import_json)) },
            text = { Text(stringResource(R.string.import_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    importJson.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }) { Text(stringResource(R.string.choose_file)) }
            },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Header(title: String) {
    Text(
        title,
        Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.l, bottom = Spacing.xs),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

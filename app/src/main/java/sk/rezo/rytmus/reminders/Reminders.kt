package sk.rezo.rytmus.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import sk.rezo.rytmus.MainActivity
import sk.rezo.rytmus.R
import sk.rezo.rytmus.RytmusApp
import sk.rezo.rytmus.data.DayLog
import sk.rezo.rytmus.data.Habit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Plánuje pre každý návyk a každý jeho čas najbližší výskyt v plánovaný deň. */
class ReminderScheduler(private val context: Context) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun schedule(habit: Habit) {
        cancel(habit.id)
        if (habit.archived) return
        val now = LocalDateTime.now()
        habit.reminderTimes.take(Habit.MAX_REMINDERS).forEachIndexed { index, time ->
            val next = nextTrigger(habit, time, now) ?: return@forEachIndexed
            val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val intent = alarmIntent(habit.id, index, PendingIntent.FLAG_UPDATE_CURRENT) ?: return@forEachIndexed
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
                } else {
                    // shortcut: bez povolenia presných alarmov môže Android pripomienku posunúť až o 10 min
                    alarms.setWindow(AlarmManager.RTC_WAKEUP, millis, WINDOW_MS, intent)
                }
            } catch (e: RuntimeException) {
                // limit súbežných alarmov systému alebo práve odobraté povolenie: preskoč, ostatné návyky naplánuj
            }
        }
    }

    fun cancel(habitId: Long) {
        repeat(Habit.MAX_REMINDERS) { index ->
            alarmIntent(habitId, index, PendingIntent.FLAG_NO_CREATE)?.let {
                alarms.cancel(it)
                it.cancel()
            }
        }
    }

    private fun alarmIntent(habitId: Long, index: Int, flag: Int): PendingIntent? = PendingIntent.getBroadcast(
        context,
        (habitId * Habit.MAX_REMINDERS + index).toInt(),
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_HABIT, habitId),
        flag or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_REMIND = "sk.rezo.rytmus.REMIND"
        const val ACTION_DONE = "sk.rezo.rytmus.DONE"
        const val EXTRA_HABIT = "habitId"
        const val EXTRA_DAY = "epochDay"
        private const val WINDOW_MS = 10 * 60 * 1000L

        /** Najbližší čas v plánovaný deň po `now`; null ak návyk nemá žiadny plánovaný deň. */
        fun nextTrigger(habit: Habit, time: LocalTime, now: LocalDateTime): LocalDateTime? =
            (0L..7L).asSequence()
                .map { now.toLocalDate().plusDays(it) }
                .filter(habit::isDue)
                .map { it.atTime(time) }
                .firstOrNull { it.isAfter(now) }
    }
}

object Notifications {
    private const val CHANNEL = "reminders"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.channel_reminders_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun canPost(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, habit: Habit, count: Int) {
        if (!canPost(context)) return
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            context, habit.id.toInt(),
            Intent(context, ReminderReceiver::class.java).setAction(ReminderScheduler.ACTION_DONE)
                .putExtra(ReminderScheduler.EXTRA_HABIT, habit.id)
                .putExtra(ReminderScheduler.EXTRA_DAY, LocalDate.now().toEpochDay()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = when {
            // zlý návyk: pripomenúť plán na rizikovú chvíľu, nie „splniť“
            habit.isBad -> habit.plan.ifBlank { context.getString(R.string.notification_bad) }
            habit.target > 1 -> context.getString(R.string.notification_progress, count, habit.target, habit.unit).trim()
            else -> habit.cue.ifBlank { context.getString(R.string.notification_text) }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${habit.emoji} ${habit.name}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .apply { if (!habit.isBad) addAction(0, context.getString(R.string.notification_done), done) }
            .build()
        try {
            NotificationManagerCompat.from(context).notify(habit.id.toInt(), notification)
        } catch (e: SecurityException) {
            // povolenie mohlo byť odobraté medzi kontrolou a odoslaním
        }
    }
}

/** Neexportovaný: dostáva len vlastné PendingIntenty z ReminderScheduler a Notifications. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getLongExtra(ReminderScheduler.EXTRA_HABIT, -1)
        if (habitId <= 0) return
        val app = context.applicationContext as RytmusApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val habit = app.repository.getHabit(habitId) ?: run {
                    NotificationManagerCompat.from(context).cancel(habitId.toInt()) // návyk medzitým zmazaný
                    return@launch
                }
                // „Hotovo“ zo staršej notifikácie patrí dňu, keď prišla, nie dňu kliknutia
                val day = intent.getLongExtra(ReminderScheduler.EXTRA_DAY, Long.MIN_VALUE)
                    .takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay) ?: LocalDate.now()
                val count = app.repository.countOn(habitId, day)
                when (intent.action) {
                    ReminderScheduler.ACTION_REMIND -> {
                        app.reminders.schedule(habit) // ďalší výskyt
                        val level = app.repository.dayLevel(day)
                        // pauza (choroba, dovolenka) stlmí všetko; v náročný deň stačí minimum
                        if (level != DayLog.PAUSE && (habit.isBad || count < habit.targetOn(level == DayLog.HARD))) {
                            Notifications.show(context, habit, count)
                        }
                    }
                    ReminderScheduler.ACTION_DONE -> if (!habit.isBad) {
                        app.repository.setCount(habitId, day, maxOf(count, habit.target))
                        NotificationManagerCompat.from(context).cancel(habitId.toInt())
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Po reštarte, aktualizácii, zmene času či povolenia presných alarmov naplánuj pripomienky znova. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return // exportovaný kvôli systému: iné akcie ignoruj
        val app = context.applicationContext as RytmusApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { app.repository.rescheduleAll() } finally { pending.finish() }
        }
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}

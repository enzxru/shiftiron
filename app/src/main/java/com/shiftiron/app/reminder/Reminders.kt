package com.shiftiron.app.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shiftiron.app.MainActivity
import com.shiftiron.app.R
import com.shiftiron.app.data.Repository
import com.shiftiron.app.data.ShiftIronDatabase
import com.shiftiron.app.data.toModel
import com.shiftiron.app.domain.normalizeClock
import com.shiftiron.app.domain.reminderCopy
import com.shiftiron.app.domain.reminderDue
import com.shiftiron.app.domain.todayIso
import java.util.Calendar
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "shiftiron-reminders"
private const val NOTIFICATION_ID = 41015
private const val WORK_NAME = "shiftiron-reminder"
private const val ALARM_REQUEST = 41015

object ReminderScheduler {
    private val executor = Executors.newSingleThreadExecutor()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Workout reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Names the day queued in the active ShiftIron program."
        }
        manager.createNotificationChannel(channel)
    }

    fun refresh(context: Context) {
        val app = context.applicationContext
        executor.execute {
            val settings = kotlinx.coroutines.runBlocking {
                ShiftIronDatabase.get(app).settings().get()?.toModel()
            } ?: return@execute
            if (!settings.reminderEnabled) {
                cancelAlarm(app)
                WorkManager.getInstance(app).cancelUniqueWork(WORK_NAME)
                return@execute
            }
            scheduleAlarm(app, settings.reminderTime)
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }

    fun scheduleAlarm(context: Context, time: String) {
        val clock = normalizeClock(time) ?: return
        val parts = clock.split(":")
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, parts[0].toInt())
            set(Calendar.MINUTE, parts[1].toInt())
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= System.currentTimeMillis() + 5_000) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = alarmPending(context)
        val trigger = calendar.timeInMillis
        val canExact = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
        if (canExact) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        }
    }

    fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(alarmPending(context))
    }

    fun canExact(context: Context): Boolean {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return false
        return Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
    }

    private fun alarmPending(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val db = ShiftIronDatabase.get(applicationContext)
        Repository(applicationContext, db).ensureTodayShift()
        val settings = db.settings().get()?.toModel() ?: return Result.success()
        if (!settings.reminderEnabled) return Result.success()
        ReminderScheduler.scheduleAlarm(applicationContext, settings.reminderTime)
        if (reminderDue(settings.reminderTime) && settings.lastReminderOn != todayIso()) {
            Notifier.show(applicationContext)
            db.settings().upsert(settingsRow(settings.copy(lastReminderOn = todayIso())))
        }
        return Result.success()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        Thread {
            try {
                kotlinx.coroutines.runBlocking {
                    val db = ShiftIronDatabase.get(context)
                    Repository(context, db).ensureTodayShift()
                    val settings = db.settings().get()?.toModel() ?: return@runBlocking
                    if (!settings.reminderEnabled) return@runBlocking
                    if (settings.lastReminderOn != todayIso()) {
                        Notifier.show(context)
                        db.settings().upsert(settingsRow(settings.copy(lastReminderOn = todayIso())))
                    }
                    ReminderScheduler.scheduleAlarm(context, settings.reminderTime)
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.refresh(context)
        }
    }
}

object Notifier {
    suspend fun show(context: Context) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ReminderScheduler.ensureChannel(context)
        val db = ShiftIronDatabase.get(context)
        Repository(context, db).ensureTodayShift()
        val settings = db.settings().get()?.toModel() ?: return
        val program = settings.activeProgramId?.let { id ->
            db.programs().all().map { it.toModel() }.find { it.id == id }
        }
        val (title, body) = reminderCopy(program, settings.shiftLoad)
        val launch = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_iron)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(launch)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

private fun settingsRow(settings: com.shiftiron.app.model.Settings) = com.shiftiron.app.data.SettingsEntity(
    activeProgramId = settings.activeProgramId,
    shiftLoad = settings.shiftLoad,
    shiftSource = settings.shiftSource,
    shiftSetOn = settings.shiftSetOn,
    reminderEnabled = settings.reminderEnabled,
    reminderTime = settings.reminderTime,
    restSeconds = settings.restSeconds,
    patrolDismissedOn = settings.patrolDismissedOn,
    activeSessionId = settings.activeSessionId,
    lastReminderOn = settings.lastReminderOn,
)

package com.shiftiron.app.reminder

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.shiftiron.app.MainActivity
import com.shiftiron.app.R
import com.shiftiron.app.ui.RestAlert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private const val REST_CHANNEL_ID = "shiftiron-rest-timer"
private const val REST_NOTIFICATION_ID = 41090
private const val REST_ALARM_REQUEST = 41091
private const val REST_PREFS = "shiftiron_rest_timer"
private const val KEY_ACTIVE_DEADLINE = "active_deadline"
private const val KEY_LAST_FIRED = "last_fired_deadline"

private const val ACTION_START = "com.shiftiron.app.action.REST_START"
private const val ACTION_SKIP = "com.shiftiron.app.action.REST_SKIP"
private const val ACTION_PLUS_30 = "com.shiftiron.app.action.REST_PLUS_30"
private const val EXTRA_DEADLINE = "deadline_epoch"

internal class RestFireTracker {
    private var activeDeadline: Long = 0L
    private var lastFiredDeadline: Long = 0L

    @Synchronized
    fun schedule(deadlineEpoch: Long) {
        activeDeadline = deadlineEpoch.coerceAtLeast(0L)
    }

    @Synchronized
    fun cancel() {
        activeDeadline = 0L
    }

    @Synchronized
    fun active(): Long = activeDeadline

    @Synchronized
    fun claimFire(deadlineEpoch: Long): Boolean {
        if (deadlineEpoch <= 0L) return false
        if (activeDeadline != deadlineEpoch) return false
        if (lastFiredDeadline == deadlineEpoch) return false
        lastFiredDeadline = deadlineEpoch
        activeDeadline = 0L
        return true
    }
}

object RestTimerController {
    private val _deadline = MutableStateFlow<Long?>(null)
    val deadline: StateFlow<Long?> = _deadline.asStateFlow()

    private val lock = Any()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            REST_CHANNEL_ID,
            "Rest timer",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps the live workout rest countdown running when you switch apps."
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun restore(context: Context) {
        val app = context.applicationContext
        val saved = prefs(app).getLong(KEY_ACTIVE_DEADLINE, 0L)
        if (saved > System.currentTimeMillis()) {
            _deadline.value = saved
            startServiceSafe(app, saved)
            scheduleAlarm(app, saved)
        } else if (saved > 0L) {
            clearStored(app)
        }
    }

    fun schedule(context: Context, untilEpoch: Long?) {
        val app = context.applicationContext
        if (untilEpoch == null || untilEpoch <= System.currentTimeMillis()) {
            cancel(app)
            return
        }
        synchronized(lock) {
            prefs(app).edit().putLong(KEY_ACTIVE_DEADLINE, untilEpoch).apply()
            _deadline.value = untilEpoch
        }
        ensureChannel(app)
        scheduleAlarm(app, untilEpoch)
        startServiceSafe(app, untilEpoch)
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            clearStored(app)
            _deadline.value = null
        }
        cancelAlarm(app)
        runCatching { app.stopService(Intent(app, RestTimerService::class.java)) }
    }

    fun extend(context: Context, deltaSeconds: Int) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val current = (_deadline.value ?: prefs(app).getLong(KEY_ACTIVE_DEADLINE, 0L)).takeIf { it > now } ?: now
        val next = current + deltaSeconds * 1000L
        if (next <= now) {
            cancel(app)
        } else {
            schedule(app, next)
        }
    }

    internal suspend fun fireIfDue(context: Context, deadlineEpoch: Long) {
        val app = context.applicationContext
        val claimed = synchronized(lock) {
            val prefs = prefs(app)
            val active = prefs.getLong(KEY_ACTIVE_DEADLINE, 0L)
            val lastFired = prefs.getLong(KEY_LAST_FIRED, 0L)
            if (deadlineEpoch <= 0L || active != deadlineEpoch || lastFired == deadlineEpoch) {
                false
            } else {
                prefs.edit()
                    .putLong(KEY_LAST_FIRED, deadlineEpoch)
                    .putLong(KEY_ACTIVE_DEADLINE, 0L)
                    .apply()
                if (_deadline.value == deadlineEpoch) {
                    _deadline.value = null
                }
                true
            }
        }
        if (!claimed) return
        cancelAlarm(app)
        withBriefWakeLock(app) {
            RestAlert.play(app)
        }
    }

    private fun startServiceSafe(context: Context, untilEpoch: Long) {
        val intent = Intent(context, RestTimerService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_DEADLINE, untilEpoch)
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun scheduleAlarm(context: Context, triggerEpoch: Long) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = alarmPending(context, triggerEpoch)
        val canExact = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
        runCatching {
            if (canExact) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerEpoch, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerEpoch, pending)
            }
        }
    }

    private fun cancelAlarm(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching { alarm.cancel(alarmPending(context, 0L)) }
    }

    private fun alarmPending(context: Context, deadlineEpoch: Long): PendingIntent {
        val intent = Intent(context, RestAlarmReceiver::class.java).apply {
            putExtra(EXTRA_DEADLINE, deadlineEpoch)
        }
        return PendingIntent.getBroadcast(
            context,
            REST_ALARM_REQUEST,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun clearStored(context: Context) {
        prefs(context).edit().putLong(KEY_ACTIVE_DEADLINE, 0L).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(REST_PREFS, Context.MODE_PRIVATE)

    private suspend inline fun withBriefWakeLock(context: Context, block: () -> Unit) {
        val pm = context.getSystemService(PowerManager::class.java)
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ShiftIron:RestAlert")?.apply {
                setReferenceCounted(false)
                acquire(5_000L)
            }
        }.getOrNull()
        try {
            block()
        } finally {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }
}

/**
 * Foreground service that stays alive only while a workout rest countdown is active.
 * Keeping ShiftIron out of Android's background/cached freezer ensures both the
 * headphone chime and vibration fire reliably even when another app is on screen.
 */
class RestTimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SKIP -> {
                RestTimerController.cancel(applicationContext)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PLUS_30 -> {
                RestTimerController.extend(applicationContext, 30)
                return START_NOT_STICKY
            }
        }

        val deadline = intent?.getLongExtra(EXTRA_DEADLINE, 0L)
            ?.takeIf { it > 0L }
            ?: RestTimerController.deadline.value
            ?: 0L

        if (deadline <= System.currentTimeMillis()) {
            stopSelf()
            return START_NOT_STICKY
        }

        RestTimerController.ensureChannel(this)
        val notification = buildNotification(deadline)
        val fgsType = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, REST_NOTIFICATION_ID, notification, fgsType)

        timerJob?.cancel()
        timerJob = scope.launch {
            val waitMs = deadline - System.currentTimeMillis()
            if (waitMs > 0L) delay(waitMs)
            RestTimerController.fireIfDue(applicationContext, deadline)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        timerJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(deadlineEpoch: Long): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val plus30 = PendingIntent.getBroadcast(
            this,
            11,
            Intent(this, RestAlarmReceiver::class.java).apply { action = ACTION_PLUS_30 },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val skip = PendingIntent.getBroadcast(
            this,
            12,
            Intent(this, RestAlarmReceiver::class.java).apply { action = ACTION_SKIP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, REST_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_iron)
            .setContentTitle("ShiftIron rest timer")
            .setContentText("Chime and buzz will play when rest hits zero.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(deadlineEpoch)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setContentIntent(openApp)
            .addAction(0, "+30s", plus30)
            .addAction(0, "Skip", skip)
            .build()
    }
}

class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext
        when (intent?.action) {
            ACTION_SKIP -> {
                RestTimerController.cancel(app)
                return
            }
            ACTION_PLUS_30 -> {
                RestTimerController.extend(app, 30)
                return
            }
        }
        val deadline = intent?.getLongExtra(EXTRA_DEADLINE, 0L) ?: 0L
        if (deadline <= 0L) return
        val pending = goAsync()
        Thread({
            try {
                runBlocking {
                    RestTimerController.fireIfDue(app, deadline)
                }
            } finally {
                pending.finish()
            }
        }, "shiftiron-rest-alarm").start()
    }
}

package com.milo.disciplina

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

const val EXTRA_BLOCK = "block_id"
const val EXTRA_SNOOZE = "snooze"
const val EXTRA_ACTION = "action"
const val TEST_ID = 99_999

fun testBlock(): Block {
    val t = java.time.LocalTime.now()
    return Block(TEST_ID, "Aviso de prueba", t.hour, t.minute, 15, 127)
}

object AlarmScheduler {

    private fun alarmIntent(ctx: Context, id: Int, snooze: Boolean): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java)
            .putExtra(EXTRA_BLOCK, id)
            .putExtra(EXTRA_SNOOZE, snooze)
        val code = if (snooze) 100_000 + id else id
        return PendingIntent.getBroadcast(
            ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun nextTrigger(b: Block, now: LocalDateTime, start: LocalDate = LocalDate.MIN): LocalDateTime? {
        if (b.days == 0) return null
        val from = if (now.toLocalDate().isBefore(start)) start.atStartOfDay().minusSeconds(1) else now
        for (d in 0..7) {
            val date = from.toLocalDate().plusDays(d.toLong())
            if (!b.on(date.dayOfWeek)) continue
            val t = date.atTime(b.hour, b.minute)
            if (t.isAfter(from)) return t
        }
        return null
    }

    private fun setAt(ctx: Context, millis: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (canExact) {
            val show = PendingIntent.getActivity(
                ctx, 900_000, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    fun schedule(ctx: Context, b: Block, from: LocalDateTime = LocalDateTime.now()) {
        cancel(ctx, b.id)
        if (!b.enabled) return
        val t = nextTrigger(b, from, Repo.get(ctx).startDate) ?: return
        setAt(ctx, t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), alarmIntent(ctx, b.id, false))
    }

    fun cancel(ctx: Context, id: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(alarmIntent(ctx, id, false))
    }

    fun snooze(ctx: Context, id: Int, minutes: Int = 5) {
        setAt(ctx, System.currentTimeMillis() + minutes * 60_000L, alarmIntent(ctx, id, true))
    }

    /** Lanza un aviso de prueba en unos segundos, sin importar la fecha de inicio. */
    fun test(ctx: Context, seconds: Int = 15) {
        setAt(ctx, System.currentTimeMillis() + seconds * 1000L, alarmIntent(ctx, TEST_ID, false))
    }

    fun scheduleAll(ctx: Context) {
        Repo.get(ctx).blocks.value.forEach { schedule(ctx, it) }
    }
}

object Notifs {
    private const val CHANNEL = "aviso_bloques"
    private const val OLD_CHANNEL = "alarma_bloques"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(OLD_CHANNEL) != null) nm.deleteNotificationChannel(OLD_CHANNEL)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ch = NotificationChannel(CHANNEL, "Avisos de bloques", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Aviso a pantalla completa cuando empieza un bloque"
            setSound(
                sound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 250, 150, 250)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    private fun actionIntent(ctx: Context, id: Int, action: String, n: Int): PendingIntent {
        val i = Intent(ctx, ActionReceiver::class.java)
            .putExtra(EXTRA_BLOCK, id)
            .putExtra(EXTRA_ACTION, action)
        return PendingIntent.getBroadcast(
            ctx, 300_000 + id * 4 + n, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showAlarm(ctx: Context, b: Block) {
        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 200_000 + b.id,
            Intent(ctx, AlarmActivity::class.java)
                .putExtra(EXTRA_BLOCK, b.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFFFF5A1F.toInt())
            .setContentTitle(b.name)
            .setContentText("Es hora · ${Fmt.dur(b.duration)}, hasta las ${Fmt.fromMin(b.endMin)}")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(10 * 60_000L)
            .addAction(0, "Empecé", actionIntent(ctx, b.id, Actions.DONE, 0))
            .addAction(0, "+5 min", actionIntent(ctx, b.id, Actions.SNOOZE, 1))
            .addAction(0, "Saltar", actionIntent(ctx, b.id, Actions.SKIP, 2))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(500_000 + b.id, n)
        } catch (e: SecurityException) {
            // Sin permiso de notificaciones: no se puede avisar.
        }
    }

    fun cancel(ctx: Context, id: Int) {
        NotificationManagerCompat.from(ctx).cancel(500_000 + id)
    }
}

object Actions {
    const val DONE = "done"
    const val SKIP = "skip"
    const val SNOOZE = "snooze"

    fun respond(ctx: Context, id: Int, action: String) {
        val repo = Repo.get(ctx)
        if (id == TEST_ID) {
            if (action == SNOOZE) AlarmScheduler.snooze(ctx, id, 5)
            Notifs.cancel(ctx, id)
            return
        }
        when (action) {
            DONE -> repo.setStatus(LocalDate.now(), id, Status.DONE)
            SKIP -> repo.setStatus(LocalDate.now(), id, Status.SKIP)
            SNOOZE -> AlarmScheduler.snooze(ctx, id, 5)
        }
        Notifs.cancel(ctx, id)
    }

    fun save(ctx: Context, b: Block): Block {
        val saved = Repo.get(ctx).upsert(b)
        AlarmScheduler.schedule(ctx, saved)
        return saved
    }

    fun delete(ctx: Context, b: Block) {
        AlarmScheduler.cancel(ctx, b.id)
        Repo.get(ctx).delete(b.id)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_BLOCK, -1)
        val snooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        if (id == TEST_ID) {
            Notifs.showAlarm(context, testBlock())
            FullScreen.launch(context, id, goAsync())
            return
        }
        val b = Repo.get(context).block(id) ?: return
        if (!snooze) AlarmScheduler.schedule(context, b, LocalDateTime.now().plusMinutes(1))
        if (!b.enabled && !snooze) return
        if (LocalDate.now().isBefore(Repo.get(context).startDate)) return
        Notifs.showAlarm(context, b)
        FullScreen.launch(context, b.id, goAsync())
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_BLOCK, -1)
        if (id <= 0) return
        val action = intent.getStringExtra(EXTRA_ACTION) ?: return
        if (action !in setOf(Actions.DONE, Actions.SKIP, Actions.SNOOZE)) return
        Actions.respond(context, id, action)
    }
}

class BootReceiver : BroadcastReceiver() {
    private val allowed = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        // Solo reacciona a avisos del sistema; ignora cualquier otro intent.
        if (intent.action !in allowed) return
        AlarmScheduler.scheduleAll(context)
    }
}

/**
 * Abre el aviso a pantalla completa aunque estés usando el teléfono.
 * Necesita el permiso "Mostrar sobre otras apps". Android 15+ exige una ventana
 * superpuesta visible para abrir pantallas desde segundo plano, así que se pone
 * una ventana mínima un instante y luego se quita. Si algo falla, queda la notificación.
 */
object FullScreen {
    fun launch(ctx: Context, id: Int, pending: BroadcastReceiver.PendingResult) {
        val app = ctx.applicationContext
        if (!Settings.canDrawOverlays(app)) {
            pending.finish()
            return
        }
        val wm = app.getSystemService(WindowManager::class.java)
        val view = View(app)
        val lp = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        )
        var added = false
        try {
            wm.addView(view, lp)
            added = true
        } catch (e: Exception) {
        }
        val h = Handler(Looper.getMainLooper())
        h.postDelayed({
            try {
                app.startActivity(
                    Intent(app, AlarmActivity::class.java)
                        .putExtra(EXTRA_BLOCK, id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
                )
            } catch (e: Exception) {
            }
            h.postDelayed({
                if (added) try { wm.removeView(view) } catch (e: Exception) { }
                pending.finish()
            }, 1500)
        }, 250)
    }
}

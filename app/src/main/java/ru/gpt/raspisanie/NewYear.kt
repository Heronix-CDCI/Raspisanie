package ru.gpt.raspisanie

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Поздравление с Новым годом: сигнал будильника на 1 января, 00:00 по времени телефона. */
object NewYear {
    private const val CHANNEL = "newyear"

    private fun target(): LocalDateTime {
        val now = LocalDateTime.now()
        var year = now.year
        if (!now.isBefore(LocalDateTime.of(year, 1, 1, 0, 0))) year += 1
        return LocalDateTime.of(year, 1, 1, 0, 0)
    }

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context, 3101, Intent(context, NewYearReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Можно вызывать сколько угодно раз: будильник просто перезаписывается. */
    fun schedule(context: Context) {
        try {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val at = target().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
            if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
        } catch (_: Exception) {
        }
    }

    fun show(context: Context, year: Int = LocalDate.now().year) {
        if (!Notes.allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Поздравления", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            context, 3102, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val big = "Пусть $year год будет добрым и светлым: лёгкой учёбы, хороших оценок, верных друзей и много поводов для радости.\n\n" +
            "Отдыхайте на каникулах. Как только появится новое расписание, я сразу сообщу. 🎆\n🔴🟡🟢🔵🔴🟡🟢🔵🔴🟡🟢🔵"
        val note = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle("🎄 С Новым годом! ✨")
            .setContentText("Пусть $year год будет добрым и светлым")
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setColor(0xFFC62828.toInt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()
        manager.notify(3103, note)
    }
}

class NewYearReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val now = LocalDateTime.now()
        // поздравляем только в сам праздник (будильник мог сработать с задержкой, но не позже первого дня)
        if (now.monthValue == 1 && now.dayOfMonth == 1 && Store.get(context).holidayMode != 0) NewYear.show(context, now.year)
        NewYear.schedule(context)
    }
}

package ru.gpt.raspisanie

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val ru: Locale = Locale("ru")
fun LocalDate.text(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern, ru))

object Notes {
    private const val CHANNEL = "schedule"

    fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java).also {
        it.createNotificationChannel(NotificationChannel(CHANNEL, "Расписание", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun open(context: Context, date: LocalDate): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra("date", date.toString())
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, date.toEpochDay().toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun show(context: Context, date: LocalDate, mark: Mark, silent: Boolean, example: Boolean = false) {
        if (!allowed(context) || (!example && !Store.get(context).notify)) return
        val title = if (mark == Mark.NEW) "Новое расписание" else "Расписание изменилось"
        val text = if (example) "Это пример уведомления" else Store.get(context).group?.name
        val fest = Store.get(context).holidayActive()
        val note = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle((if (fest) "🎄 " else "") + "$title: ${date.text("d MMMM")}")
            .setContentText(text)
            .setContentIntent(open(context, date))
            .addAction(0, "Посмотреть", open(context, date))
            .setOngoing(!example)
            .setAutoCancel(example)
            .setOnlyAlertOnce(silent)
            .setSilent(silent)
            .apply {
                if (fest) {
                    setColor(0xFFC62828.toInt())
                    setStyle(NotificationCompat.BigTextStyle().bigText("${text ?: ""}\n🔴🟡🟢🔵🔴🟡🟢🔵🔴🟡🟢🔵"))
                }
            }
            .build()
        manager(context).notify(if (example) 1 else date.toEpochDay().toInt(), note)
    }

    /** Android 14+ позволяет смахнуть уведомление, поэтому непросмотренные тихо возвращаем. */
    fun repost(context: Context) {
        val store = Store.get(context)
        val active = manager(context).activeNotifications.map { it.id }.toSet()
        for (i in 0L..30L) {
            val date = LocalDate.now().plusDays(i)
            val day = store.day(date) ?: continue
            if (day.mark != Mark.NONE && date.toEpochDay().toInt() !in active) show(context, date, day.mark, silent = true)
        }
    }

    fun cancel(context: Context, date: LocalDate) = manager(context).cancel(date.toEpochDay().toInt())
    fun cancelAll(context: Context) = manager(context).cancelAll()
}

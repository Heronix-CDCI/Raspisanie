package ru.gpt.raspisanie

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate

class ScheduleWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) = update(context)

    companion object {
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            if (ids.isEmpty()) return
            val store = Store.get(context)
            val today = LocalDate.now()
            val day = store.day(today)
            val text = when {
                store.group == null -> "Откройте приложение и выберите группу"
                day == null -> "Расписание ещё не загружено"
                !day.published -> if (today.dayOfWeek.value >= 6) "Выходной" else "Расписание скоро поставят"
                else -> day.pairs.filter { it.lessons.isNotEmpty() }.joinToString("\n") { pair ->
                    "${pair.number}. " + pair.lessons.joinToString(" / ") {
                        if (it.room.isEmpty()) it.subject else "${it.subject} (${it.room})"
                    }
                }
            }
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.title, "Сегодня, ${today.text("d MMMM")}")
            views.setTextViewText(R.id.body, text)
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.root, open)
            manager.updateAppWidget(ids, views)
        }
    }
}

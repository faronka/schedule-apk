package ru.mirsmpc.schedulewidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        schedulePeriodic(context)
        triggerImmediate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            triggerImmediate(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "ru.mirsmpc.schedulewidget.REFRESH"

        fun schedulePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<ScheduleWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "college_schedule_hourly",
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }

        fun triggerImmediate(context: Context) {
            WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ScheduleWorker>().build())
        }

        fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            data: DaySchedule
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule)
            views.setTextViewText(R.id.header_group, data.group.ifBlank { "НИС 2-25" })
            views.setTextViewText(R.id.header_date, data.dateLabel)
            views.setTextViewText(R.id.footer_updated, "Обновлено: ${data.updated}")

            val refreshIntent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val pending = PendingIntent.getBroadcast(
                context,
                0,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh, pending)

            val rowIds = intArrayOf(R.id.row_1, R.id.row_2, R.id.row_3, R.id.row_4, R.id.row_5, R.id.row_6)
            val timeIds = intArrayOf(R.id.time_1, R.id.time_2, R.id.time_3, R.id.time_4, R.id.time_5, R.id.time_6)
            val subjIds = intArrayOf(R.id.subj_1, R.id.subj_2, R.id.subj_3, R.id.subj_4, R.id.subj_5, R.id.subj_6)
            val metaIds = intArrayOf(R.id.meta_1, R.id.meta_2, R.id.meta_3, R.id.meta_4, R.id.meta_5, R.id.meta_6)

            if (data.lessons.isEmpty()) {
                views.setViewVisibility(R.id.empty_view, View.VISIBLE)
                views.setViewVisibility(R.id.pairs_container, View.GONE)
                views.setTextViewText(R.id.empty_view, data.error ?: "🛋️ Пар нет — выходной!")
            } else {
                views.setViewVisibility(R.id.empty_view, View.GONE)
                views.setViewVisibility(R.id.pairs_container, View.VISIBLE)
                for (i in 0 until 6) {
                    val item = data.lessons.getOrNull(i)
                    if (item != null) {
                        views.setViewVisibility(rowIds[i], View.VISIBLE)
                        views.setTextViewText(timeIds[i], item.timeRange)
                        views.setTextViewText(subjIds[i], "📚 ${item.subject}")
                        val meta = listOfNotNull(
                            item.room.takeIf { it.isNotBlank() }?.let { "🏫 $it" },
                            item.teacher.takeIf { it.isNotBlank() }?.let { "👩‍🏫 $it" }
                        ).joinToString(" • ")
                        views.setTextViewText(metaIds[i], meta)
                        views.setViewVisibility(metaIds[i], if (meta.isBlank()) View.GONE else View.VISIBLE)
                    } else {
                        views.setViewVisibility(rowIds[i], View.GONE)
                    }
                }
            }

            manager.updateAppWidget(widgetId, views)
        }
    }
}

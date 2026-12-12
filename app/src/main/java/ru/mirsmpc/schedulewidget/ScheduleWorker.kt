package ru.mirsmpc.schedulewidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ScheduleWorker(
    private val appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val schedule = ScheduleParser.fetchAndSave(appContext)
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = manager.getAppWidgetIds(ComponentName(appContext, ScheduleWidgetProvider::class.java))
        for (id in ids) {
            ScheduleWidgetProvider.updateWidget(appContext, manager, id, schedule)
        }
        Result.success()
    }
}

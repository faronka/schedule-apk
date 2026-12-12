package ru.mirsmpc.schedulewidget

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.view.Gravity

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScheduleWidgetProvider.schedulePeriodic(this)
        ScheduleWidgetProvider.triggerImmediate(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#1C1E22"))
            setPadding(48, 48, 48, 48)
        }
        val tv = TextView(this).apply {
            text = "✨ Виджет расписания СМПК установлен!\n\nЗажмите пустое место на рабочем столе → Виджеты → Расписание СМПК (4×2 или 4×4).\n\nОбновление запущено."
            textSize = 16f
            setTextColor(Color.parseColor("#FFF8BBD0"))
            gravity = Gravity.CENTER
        }
        root.addView(tv)
        setContentView(root)
    }
}

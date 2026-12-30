package com.dew.widgets.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.dew.widgets.DewAppContainer

class SevenDayWeatherWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = SevenDayWeatherWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                DewAppContainer.onWidgetDateOrTimezoneChanged(context)
            }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        DewAppContainer.onWidgetEnabledOrUpdated(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        DewAppContainer.onWidgetEnabledOrUpdated(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        DewAppContainer.onWidgetDisabled(context)
    }
}

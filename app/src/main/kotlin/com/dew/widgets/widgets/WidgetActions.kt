package com.dew.widgets.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.dew.widgets.DewAppContainer

/**
 * Triggers an immediate one-time sync from the widget's header refresh button or retry actions.
 */
class RefreshWeatherAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        DewAppContainer.requestImmediateSync(context)
    }
}

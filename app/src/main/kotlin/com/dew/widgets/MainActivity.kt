package com.dew.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.dew.widgets.ui.ConfigScreen
import com.dew.widgets.ui.ConfigViewModel
import com.dew.widgets.ui.theme.DewWidgetsTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ConfigViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val isWidgetConfigureFlow =
            intent?.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE &&
                appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID

        if (isWidgetConfigureFlow) {
            setResult(
                RESULT_CANCELED,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            )
        }

        enableEdgeToEdge()
        setContent {
            DewWidgetsTheme {
                ConfigScreen(
                    viewModel = viewModel,
                    isWidgetConfigureFlow = isWidgetConfigureFlow,
                    onConfigureComplete = {
                        setResult(
                            RESULT_OK,
                            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        )
                        finish()
                    }
                )
            }
        }
    }
}

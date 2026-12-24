package com.swbasmx.mogmo.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

abstract class SavingsWidgetProvider : AppWidgetProvider() {

    protected abstract val kind: SavingsWidgetKind

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAsync(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateAsync(context)
    }

    private fun updateAsync(context: Context) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                SavingsWidgets.update(appContext, kind)
            } finally {
                pending.finish()
            }
        }
    }
}

class SavingsCompactWidget : SavingsWidgetProvider() {
    override val kind = SavingsWidgetKind.COMPACT
}

class SavingsMediumWidget : SavingsWidgetProvider() {
    override val kind = SavingsWidgetKind.MEDIUM
}

class SavingsMultiWidget : SavingsWidgetProvider() {
    override val kind = SavingsWidgetKind.MULTI
}

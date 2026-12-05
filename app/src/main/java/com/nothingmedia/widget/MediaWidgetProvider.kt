package com.nothingmedia.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.service.notification.NotificationListenerService

class MediaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        rebindListener(context)
        WidgetUpdater.updateAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle
    ) {
        WidgetUpdater.updateOne(context, appWidgetId)
    }

    override fun onEnabled(context: Context) {
        rebindListener(context)
    }

    private fun rebindListener(context: Context) {
        if (MediaSessions.isListenerEnabled(context)) {
            try {
                NotificationListenerService.requestRebind(MediaSessions.listenerComponent(context))
            } catch (e: Exception) {
                // ignore
            }
        }
    }
}

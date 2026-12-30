package com.omnisense.app.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.omnisense.app.MainActivity
import com.omnisense.app.R

class OmniSearchWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_omnisearch)

            val searchIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_SEARCH
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val searchPi = PendingIntent.getActivity(
                context,
                100,
                searchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_search_root, searchPi)

            val visualIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_VISUAL_SEARCH
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val visualPi = PendingIntent.getActivity(
                context,
                101,
                visualIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_visual_btn, visualPi)

            appWidgetManager.updateAppWidget(id, views)
        }
    }
}

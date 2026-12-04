package com.example.myapplication.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.myapplication.data.CommitStreakRepository
import com.example.myapplication.sync.CommitSyncWorker

class CommitStreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CommitStreakWidget()

    /** First widget placed: start the hourly GitHub sync (it also runs once right away). */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        CommitSyncWorker.schedule(context)
    }

    /** Last widget removed: stop syncing in the background. Opening the app re-schedules it. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        CommitSyncWorker.cancel(context)
    }
}

/**
 * Tapping the refresh icon on the widget. Must keep a public no-arg constructor
 * (Glance instantiates it reflectively; see keepRules/rules.keep).
 */
class RefreshCommitsAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        CommitStreakRepository(context).refresh()
        CommitStreakWidget.pushUpdate(context)
    }
}

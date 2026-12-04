package com.example.myapplication.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.myapplication.MainActivity
import com.example.myapplication.R
import com.example.myapplication.data.CommitHistory
import com.example.myapplication.data.CommitStreakRepository
import com.example.myapplication.data.DayStat
import com.example.myapplication.data.StreakCalculator
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

/**
 * Home-screen widget: current streak + a Monday → Sunday strip with the commit count for each day.
 * Data comes from the [CommitStreakRepository] cache, which the sync worker / refresh action fill.
 */
class CommitStreakWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(COMPACT, FULL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = CommitStreakRepository(context)
        provideContent {
            // Bumped by pushUpdate(); re-reads the cache even while a Glance session is still alive.
            val revision = currentState(REVISION_KEY) ?: 0
            val history = remember(revision) { repository.loadCached() }
            GlanceTheme {
                WidgetContent(
                    history = history,
                    hasToken = repository.hasToken,
                    today = LocalDate.now(),
                    compact = LocalSize.current.height < FULL.height,
                )
            }
        }
    }

    companion object {
        private val COMPACT = DpSize(180.dp, 100.dp)
        private val FULL = DpSize(250.dp, 140.dp)
        private val REVISION_KEY = intPreferencesKey("commit_streak_revision")

        /** Redraw every placed widget after the cache has changed. */
        suspend fun pushUpdate(context: Context) {
            val widget = CommitStreakWidget()
            GlanceAppWidgetManager(context).getGlanceIds(CommitStreakWidget::class.java).forEach { id ->
                updateAppWidgetState(context, id) { prefs ->
                    prefs[REVISION_KEY] = (prefs[REVISION_KEY] ?: 0) + 1
                }
                widget.update(context, id)
            }
        }
    }
}

private object WidgetColors {
    val flame = ColorProvider(day = Color(0xFFFF9600), night = Color(0xFFFFA726))
    val onFlame = ColorProvider(day = Color.White, night = Color(0xFF1A1A1A))
    val pending = ColorProvider(day = Color(0xFFFFE6C2), night = Color(0xFF4A3418))
    val missed = ColorProvider(day = Color(0xFFE6E6E6), night = Color(0xFF333333))
    val future = ColorProvider(day = Color(0xFFF4F4F4), night = Color(0xFF262626))
    val muted = ColorProvider(day = Color(0xFF8A8A8A), night = Color(0xFF9E9E9E))
}

@Composable
private fun WidgetContent(history: CommitHistory, hasToken: Boolean, today: LocalDate, compact: Boolean) {
    val week = StreakCalculator.week(history.dailyCommits, today)
    val streak = StreakCalculator.currentStreak(history.dailyCommits, today)
    val committedToday = history.commitsOn(today) > 0
    val weekTotal = week.sumOf { it.commits }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(20.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        // Header: 🔥 streak + refresh button
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "🔥 $streak",
                style = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (committedToday) WidgetColors.flame else WidgetColors.muted,
                ),
            )
            Text(
                text = "  day streak",
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurface),
                modifier = GlanceModifier.defaultWeight(),
            )
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = "Refresh",
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
                modifier = GlanceModifier
                    .size(28.dp)
                    .padding(4.dp)
                    .clickable(actionRunCallback<RefreshCommitsAction>()),
            )
        }

        Spacer(GlanceModifier.height(6.dp))

        // Monday → Sunday
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            week.forEach { day -> DayCell(day, GlanceModifier.defaultWeight()) }
        }

        if (!compact) {
            Spacer(GlanceModifier.height(8.dp))
            Text(
                text = footerText(history, hasToken, streak, committedToday, weekTotal),
                maxLines = 2,
                style = TextStyle(fontSize = 12.sp, color = WidgetColors.muted),
            )
        }
    }
}

@Composable
private fun DayCell(day: DayStat, modifier: GlanceModifier) {
    val (background, textColor) = when {
        day.commits > 0 -> WidgetColors.flame to WidgetColors.onFlame
        day.isToday -> WidgetColors.pending to WidgetColors.flame
        day.isFuture -> WidgetColors.future to WidgetColors.muted
        else -> WidgetColors.missed to WidgetColors.muted
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = day.date.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, Locale.getDefault()),
            style = TextStyle(
                fontSize = 11.sp,
                fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (day.isToday) WidgetColors.flame else WidgetColors.muted,
            ),
        )
        Spacer(GlanceModifier.height(3.dp))
        Box(
            modifier = GlanceModifier.size(30.dp).cornerRadius(15.dp).background(background),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (day.isFuture) "" else day.commits.toString(),
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = textColor),
            )
        }
    }
}

private fun footerText(
    history: CommitHistory,
    hasToken: Boolean,
    streak: Int,
    committedToday: Boolean,
    weekTotal: Int,
): String = when {
    !hasToken -> "Add your GitHub token to secrets.properties"
    history.fetchedAtMillis == 0L && history.error != null -> history.error
    history.fetchedAtMillis == 0L -> "Syncing with GitHub…"
    streak > 0 && !committedToday -> "Commit today to keep your streak! · $weekTotal this week"
    else -> "$weekTotal commits this week · @${history.login}"
}

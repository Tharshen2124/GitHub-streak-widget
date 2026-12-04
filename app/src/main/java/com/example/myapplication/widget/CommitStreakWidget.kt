package com.example.myapplication.widget

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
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
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.myapplication.MainActivity
import com.example.myapplication.R
import com.example.myapplication.data.CommitHistory
import com.example.myapplication.data.CommitStreakRepository
import com.example.myapplication.data.DayStat
import com.example.myapplication.data.Mood
import com.example.myapplication.data.MoodPicker
import com.example.myapplication.data.StreakCalculator
import com.example.myapplication.data.StreakTier
import java.time.LocalDateTime
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

/**
 * Home-screen widget: flame + current streak, a Monday → Sunday strip of check marks (consecutive
 * commit days merge into one pill) and a mascot whose mood follows your activity (see [MoodPicker]).
 * The accent color changes from GitHub green to fire orange once the streak reaches 7 days.
 * Data comes from the [CommitStreakRepository] cache, which the sync worker / refresh action fill.
 */
class CommitStreakWidget : GlanceAppWidget() {

    // Exact: the day cells and mascot are sized from the real widget size.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = CommitStreakRepository(context)
        provideContent {
            // Bumped by pushUpdate(); re-reads the cache even while a Glance session is still alive.
            // The hourly sync also bumps it, which keeps the time-of-day moods current.
            val revision = currentState(REVISION_KEY) ?: 0
            val history = remember(revision) { repository.loadCached() }
            WidgetContent(
                history = history,
                hasToken = repository.hasToken,
                now = LocalDateTime.now(),
                layout = WidgetLayout(LocalSize.current),
            )
        }
    }

    companion object {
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

/** The card is always GitHub dark (see widget_background.xml), so colors are fixed, not themed. */
private object WidgetColors {
    val text = ColorProvider(R.color.widget_text)
    val textSoft = ColorProvider(R.color.widget_text_soft)
    val textMuted = ColorProvider(R.color.widget_text_muted)
    val textDim = ColorProvider(R.color.widget_text_dim)
}

/** Per-tier accent colors. Pills, the today ring and the glow are white drawables tinted with these. */
private class TierColors(@ColorRes text: Int, @ColorRes pill: Int, @ColorRes glow: Int) {
    val text = ColorProvider(text)
    val pill = ColorFilter.tint(ColorProvider(pill))
    val ring = ColorFilter.tint(ColorProvider(text))
    val glow = ColorFilter.tint(ColorProvider(glow))
}

private val StreakTier.colors: TierColors
    get() = when (this) {
        StreakTier.BUILDING -> GREEN
        StreakTier.ON_FIRE -> FIRE
    }

private val GREEN = TierColors(R.color.widget_green_text, R.color.widget_green_pill, R.color.widget_green_glow)
private val FIRE = TierColors(R.color.widget_fire_text, R.color.widget_fire_pill, R.color.widget_fire_glow)

@get:DrawableRes
private val Mood.drawable: Int
    get() = when (this) {
        Mood.CELEBRATING -> R.drawable.mascot_celebrating
        Mood.STARSTRUCK -> R.drawable.mascot_starstruck
        Mood.COOL -> R.drawable.mascot_cool
        Mood.HAPPY -> R.drawable.mascot_happy
        Mood.DETERMINED -> R.drawable.mascot_determined
        Mood.WORRIED -> R.drawable.mascot_worried
        Mood.PANICKED -> R.drawable.mascot_panicked
        Mood.SAD -> R.drawable.mascot_sad
        Mood.SLEEPING -> R.drawable.mascot_sleeping
        Mood.CONFUSED -> R.drawable.mascot_confused
        Mood.THINKING -> R.drawable.mascot_thinking
    }

private val Mood.description: String
    get() = "Mascot " + name.lowercase()

/** Sizes derived from the widget's current size. */
private class WidgetLayout(size: DpSize) {
    val compact = size.height < 150.dp
    val padH = if (compact) 16.dp else 20.dp
    val padV = if (compact) 12.dp else 16.dp
    val showSubtitle = !compact
    val showRefresh = !compact
    val gap = if (compact) 5.dp else 6.dp
    val streakTextSize = if (compact) 26.sp else 34.sp
    val flameSize = if (compact) 26.dp else 34.dp

    val mascotSize: Dp = if (size.width < 300.dp) {
        0.dp
    } else {
        minOf(size.height - if (showRefresh) 40.dp else 8.dp, size.width * 0.38f, 150.dp)
    }

    // Only the outer ~3% of the mascot art is always empty (sparkles, confetti and sweat drops reach
    // further out than the body), so the week strip may run into just that much.
    val contentEndPadding: Dp = if (mascotSize > 0.dp) MASCOT_END_PADDING + mascotSize * 0.97f else padH

    val cell: Dp = ((size.width - padH - contentEndPadding - gap * 6) / 7).coerceIn(18.dp, 28.dp)

    companion object {
        val MASCOT_END_PADDING = 8.dp
        val MASCOT_BOTTOM_PADDING = 4.dp
    }
}

@Composable
private fun WidgetContent(history: CommitHistory, hasToken: Boolean, now: LocalDateTime, layout: WidgetLayout) {
    val today = now.toLocalDate()
    val week = StreakCalculator.week(history.dailyCommits, today)
    val streak = StreakCalculator.currentStreak(history.dailyCommits, today)
    val committedToday = history.commitsOn(today) > 0
    val mood = MoodPicker.pick(history, hasToken, now)
    val colors = StreakTier.of(streak).colors

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_background))
            .cornerRadius(R.dimen.widget_corner_radius)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_glow), colorFilter = colors.glow),
        ) {}

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(
                    start = layout.padH,
                    top = layout.padV,
                    end = layout.contentEndPadding,
                    bottom = layout.padV,
                ),
        ) {
            StreakHeader(streak, committedToday, colors, layout)
            if (layout.showSubtitle) {
                Text(
                    text = subtitle(mood, history, hasToken, streak, now, week.sumOf { it.commits }),
                    maxLines = 2,
                    style = TextStyle(fontSize = 14.sp, color = WidgetColors.textSoft),
                    modifier = GlanceModifier.padding(top = 2.dp),
                )
            }
            Spacer(GlanceModifier.defaultWeight())
            DayLetters(week, colors, layout)
            Spacer(GlanceModifier.height(if (layout.compact) 3.dp else 5.dp))
            DayPills(week, colors, layout)
        }

        if (layout.mascotSize > 0.dp) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(end = WidgetLayout.MASCOT_END_PADDING, bottom = WidgetLayout.MASCOT_BOTTOM_PADDING),
                contentAlignment = Alignment.BottomEnd,
            ) {
                Image(
                    provider = ImageProvider(mood.drawable),
                    contentDescription = mood.description,
                    modifier = GlanceModifier.size(layout.mascotSize),
                )
            }
        }

        if (layout.showRefresh) {
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh),
                    contentDescription = "Refresh",
                    colorFilter = ColorFilter.tint(WidgetColors.textMuted),
                    modifier = GlanceModifier
                        .size(44.dp)
                        .padding(12.dp)
                        .clickable(actionRunCallback<RefreshCommitsAction>()),
                )
            }
        }
    }
}

@Composable
private fun StreakHeader(streak: Int, committedToday: Boolean, colors: TierColors, layout: WidgetLayout) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(if (committedToday) R.drawable.ic_flame else R.drawable.ic_flame_off),
            contentDescription = null,
            modifier = GlanceModifier.size(layout.flameSize),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = if (streak == 1) "1 day" else "$streak days",
            maxLines = 1,
            style = TextStyle(
                fontSize = layout.streakTextSize,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily("sans-serif-black"),
                color = if (streak > 0) colors.text else WidgetColors.textDim,
            ),
        )
    }
}

/**
 * Every day gets the same pitch (cell + gap) so letters and pills line up. Glance rows hold at most
 * 10 children, so the gap is end padding inside each cell rather than a separate Spacer.
 */
private fun cellModifier(index: Int, layout: WidgetLayout): GlanceModifier =
    if (index < 6) {
        GlanceModifier.width(layout.cell + layout.gap).padding(end = layout.gap)
    } else {
        GlanceModifier.width(layout.cell)
    }

@Composable
private fun DayLetters(week: List<DayStat>, colors: TierColors, layout: WidgetLayout) {
    Row {
        week.forEachIndexed { index, day ->
            Box(modifier = cellModifier(index, layout), contentAlignment = Alignment.Center) {
                Text(
                    text = day.date.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, Locale.getDefault()),
                    maxLines = 1,
                    style = TextStyle(
                        fontSize = if (layout.compact) 11.sp else 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            day.isToday -> colors.text
                            day.isFuture -> WidgetColors.textDim
                            else -> WidgetColors.text
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun DayPills(week: List<DayStat>, colors: TierColors, layout: WidgetLayout) {
    fun done(i: Int) = i in week.indices && week[i].commits > 0

    Row {
        week.forEachIndexed { index, day ->
            val joinsPrevious = done(index) && done(index - 1)
            val joinsNext = done(index) && done(index + 1)
            // A run of commit days is drawn as one pill: cells that join the next day also paint
            // the gap after them, so the shape is continuous.
            val bridge = when {
                joinsNext && joinsPrevious -> R.drawable.day_done_middle
                joinsNext -> R.drawable.day_done_start
                else -> null
            }
            // Drawable + tint (null = drawn in its own color).
            val dot: Pair<Int, ColorFilter?>? = when {
                bridge != null -> null
                done(index) && joinsPrevious -> R.drawable.day_done_end to colors.pill
                done(index) -> R.drawable.day_done to colors.pill
                day.isToday -> R.drawable.day_today to colors.ring
                day.isFuture -> R.drawable.day_future to null
                else -> R.drawable.day_missed to null
            }

            var outer = cellModifier(index, layout).height(layout.cell)
            if (bridge != null) outer = outer.background(ImageProvider(bridge), colorFilter = colors.pill)
            Box(modifier = outer) {
                var inner = GlanceModifier.size(layout.cell)
                if (dot != null) inner = inner.background(ImageProvider(dot.first), colorFilter = dot.second)
                Box(modifier = inner, contentAlignment = Alignment.Center) {
                    if (done(index)) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_check),
                            contentDescription = if (day.commits == 1) "1 commit" else "${day.commits} commits",
                            modifier = GlanceModifier.size(layout.cell * 0.62f),
                        )
                    }
                }
            }
        }
    }
}

private fun subtitle(
    mood: Mood,
    history: CommitHistory,
    hasToken: Boolean,
    streak: Int,
    now: LocalDateTime,
    weekTotal: Int,
): String {
    val commitsThisWeek = "$weekTotal ${if (weekTotal == 1) "commit" else "commits"} this week"
    return when (mood) {
        Mood.CONFUSED ->
            if (!hasToken) "Add your GitHub token to secrets.properties" else history.error ?: "Sync failed"
        Mood.THINKING -> "Syncing with GitHub…"
        Mood.CELEBRATING -> "🎉 $streak days in a row!"
        Mood.STARSTRUCK -> "Wow! ${history.commitsOn(now.toLocalDate())} commits today"
        Mood.COOL -> "On fire! $commitsThisWeek"
        Mood.HAPPY -> "Nice! $commitsThisWeek"
        Mood.DETERMINED -> "New day. Keep it going!"
        Mood.WORRIED -> "Commit today to keep it alive!"
        Mood.PANICKED -> "Hurry! ${24 - now.hour}h left to commit"
        Mood.SAD -> {
            val lost = StreakCalculator.lostStreak(history.dailyCommits, now.toLocalDate())
            "Your $lost-day streak ended"
        }
        Mood.SLEEPING -> "Commit today to start a streak"
    }
}

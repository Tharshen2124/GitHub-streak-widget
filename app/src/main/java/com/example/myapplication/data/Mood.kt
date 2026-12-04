package com.example.myapplication.data

import java.time.LocalDateTime

/** How the widget mascot feels. See [MoodPicker] for when each one shows up. */
enum class Mood {
    CELEBRATING,
    STARSTRUCK,
    COOL,
    HAPPY,
    DETERMINED,
    WORRIED,
    PANICKED,
    SAD,
    SLEEPING,
    CONFUSED,
    THINKING,
}

/** The widget's color scheme. It levels up once the streak reaches [minDays]. */
enum class StreakTier(val minDays: Int) {
    BUILDING(0),
    ON_FIRE(7);

    companion object {
        fun of(streak: Int): StreakTier = entries.last { streak >= it.minDays }
    }
}

/** Picks the mascot's mood from commit activity and the time of day. Pure, so it is unit tested. */
object MoodPicker {
    /** This many commits in one day makes the mascot starstruck. */
    const val BIG_DAY_COMMITS = 10

    /** Before this hour an at-risk streak is a fresh start, not a worry. */
    const val MORNING_ENDS_HOUR = 12

    /** From this hour on, an at-risk streak is an emergency. */
    const val PANIC_FROM_HOUR = 20

    fun pick(history: CommitHistory, hasToken: Boolean, now: LocalDateTime): Mood {
        val today = now.toLocalDate()
        val streak = StreakCalculator.currentStreak(history.dailyCommits, today)
        val commitsToday = history.commitsOn(today)
        val neverSynced = history.fetchedAtMillis == 0L
        return when {
            !hasToken || (neverSynced && history.error != null) -> Mood.CONFUSED
            neverSynced -> Mood.THINKING
            commitsToday > 0 && StreakCalculator.isMilestone(streak) -> Mood.CELEBRATING
            commitsToday >= BIG_DAY_COMMITS -> Mood.STARSTRUCK
            commitsToday > 0 && StreakTier.of(streak) == StreakTier.ON_FIRE -> Mood.COOL
            commitsToday > 0 -> Mood.HAPPY
            streak > 0 && now.hour >= PANIC_FROM_HOUR -> Mood.PANICKED
            streak > 0 && now.hour < MORNING_ENDS_HOUR -> Mood.DETERMINED
            streak > 0 -> Mood.WORRIED
            StreakCalculator.lostStreak(history.dailyCommits, today) > 0 -> Mood.SAD
            else -> Mood.SLEEPING
        }
    }
}

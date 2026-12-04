package com.example.myapplication.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Pure streak / week logic. No Android dependencies so it is easy to unit test. */
object StreakCalculator {

    /**
     * Consecutive days with at least one commit, ending today.
     *
     * Like Duolingo, a streak is not broken until the day is over: if there are no commits *yet*
     * today, the streak counted through yesterday is still shown.
     */
    fun currentStreak(dailyCommits: Map<LocalDate, Int>, today: LocalDate): Int {
        var day = if ((dailyCommits[today] ?: 0) > 0) today else today.minusDays(1)
        var streak = 0
        while ((dailyCommits[day] ?: 0) > 0) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    /** True if the current streak reaches back to [earliestFetched], so older data is needed. */
    fun streakMayExtendBefore(
        dailyCommits: Map<LocalDate, Int>,
        today: LocalDate,
        earliestFetched: LocalDate,
    ): Boolean {
        val streak = currentStreak(dailyCommits, today)
        if (streak == 0) return false
        val lastDay = if ((dailyCommits[today] ?: 0) > 0) today else today.minusDays(1)
        val firstDay = lastDay.minusDays(streak - 1L)
        return !firstDay.isAfter(earliestFetched)
    }

    /**
     * Length of a streak that was lost by not committing yesterday, so today is the first day it
     * shows as broken. 0 if nothing was lost (or there are already commits today).
     */
    fun lostStreak(dailyCommits: Map<LocalDate, Int>, today: LocalDate): Int {
        if ((dailyCommits[today] ?: 0) > 0 || (dailyCommits[today.minusDays(1)] ?: 0) > 0) return 0
        var day = today.minusDays(2)
        var streak = 0
        while ((dailyCommits[day] ?: 0) > 0) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    /** Streak lengths worth a celebration: the first week, two weeks, a month, and round numbers. */
    fun isMilestone(streak: Int): Boolean = streak in MILESTONES || (streak > 0 && streak % 100 == 0)

    private val MILESTONES = setOf(7, 14, 30, 50, 365)

    fun mondayOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Monday → Sunday for the week starting at [weekStart]. */
    fun week(dailyCommits: Map<LocalDate, Int>, today: LocalDate, weekStart: LocalDate = mondayOf(today)): List<DayStat> =
        (0L until 7L).map { offset ->
            val date = weekStart.plusDays(offset)
            DayStat(
                date = date,
                commits = dailyCommits[date] ?: 0,
                isToday = date == today,
                isFuture = date.isAfter(today),
            )
        }

    /** The last [count] weeks, newest (current) week first. */
    fun recentWeeks(dailyCommits: Map<LocalDate, Int>, today: LocalDate, count: Int): List<List<DayStat>> {
        val thisMonday = mondayOf(today)
        return (0 until count).map { i -> week(dailyCommits, today, thisMonday.minusWeeks(i.toLong())) }
    }
}

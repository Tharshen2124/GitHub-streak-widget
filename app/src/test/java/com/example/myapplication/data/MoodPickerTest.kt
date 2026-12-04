package com.example.myapplication.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class MoodPickerTest {

    private val today = LocalDate.of(2026, 12, 4) // Friday
    private val afternoon = today.atTime(15, 0)

    /** Synced history with [commits] on each of the given days ago. */
    private fun history(vararg daysAgo: Long, commits: Int = 1) = CommitHistory(
        login = "octo",
        dailyCommits = daysAgo.associate { today.minusDays(it) to commits },
        coveredFrom = today.minusDays(90),
        fetchedAtMillis = 1L,
        error = null,
    )

    private fun pick(history: CommitHistory, now: LocalDateTime = afternoon, hasToken: Boolean = true) =
        MoodPicker.pick(history, hasToken, now)

    @Test
    fun committedToday() {
        assertEquals(Mood.HAPPY, pick(history(0, 1)))
    }

    @Test
    fun committedTodayOnALongStreakIsCool() {
        assertEquals(Mood.COOL, pick(history(*(0L..7L).toList().toLongArray()))) // 8 days
    }

    @Test
    fun reachingAMilestoneTodayCelebrates() {
        assertEquals(Mood.CELEBRATING, pick(history(*(0L..6L).toList().toLongArray()))) // 7 days
    }

    @Test
    fun aBigDayIsStarstruck() {
        assertEquals(Mood.STARSTRUCK, pick(history(0, 1, commits = MoodPicker.BIG_DAY_COMMITS)))
    }

    @Test
    fun atRiskStreakDependsOnTheTimeOfDay() {
        val alive = history(1, 2)
        assertEquals(Mood.DETERMINED, pick(alive, today.atTime(9, 0)))
        assertEquals(Mood.WORRIED, pick(alive, today.atTime(12, 0)))
        assertEquals(Mood.WORRIED, pick(alive, today.atTime(19, 59)))
        assertEquals(Mood.PANICKED, pick(alive, today.atTime(20, 0)))
    }

    @Test
    fun streakLostYesterdayIsSad() {
        assertEquals(Mood.SAD, pick(history(2, 3)))
    }

    @Test
    fun noStreakSleeps() {
        assertEquals(Mood.SLEEPING, pick(history(3, 4)))
        assertEquals(Mood.SLEEPING, pick(history()))
    }

    @Test
    fun setupAndSyncStates() {
        assertEquals(Mood.CONFUSED, pick(history(0), hasToken = false))
        assertEquals(Mood.CONFUSED, pick(CommitHistory.EMPTY.copy(error = "401")))
        assertEquals(Mood.THINKING, pick(CommitHistory.EMPTY))
    }

    @Test
    fun tierLevelsUpAtSevenDays() {
        assertEquals(StreakTier.BUILDING, StreakTier.of(0))
        assertEquals(StreakTier.BUILDING, StreakTier.of(6))
        assertEquals(StreakTier.ON_FIRE, StreakTier.of(7))
        assertEquals(StreakTier.ON_FIRE, StreakTier.of(400))
    }
}

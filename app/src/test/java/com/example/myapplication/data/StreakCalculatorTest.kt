package com.example.myapplication.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class StreakCalculatorTest {

    private val today = LocalDate.of(2026, 12, 4) // Friday

    private fun commitsOn(vararg daysAgo: Long) = daysAgo.associate { today.minusDays(it) to 1 }

    @Test
    fun streakIncludesToday() {
        assertEquals(3, StreakCalculator.currentStreak(commitsOn(0, 1, 2, 4), today))
    }

    @Test
    fun noCommitsYetTodayKeepsYesterdaysStreak() {
        assertEquals(2, StreakCalculator.currentStreak(commitsOn(1, 2), today))
    }

    @Test
    fun missedYesterdayBreaksStreak() {
        assertEquals(0, StreakCalculator.currentStreak(commitsOn(2, 3), today))
    }

    @Test
    fun streakLostYesterdayIsReportedToday() {
        assertEquals(2, StreakCalculator.lostStreak(commitsOn(2, 3, 5), today))
    }

    @Test
    fun noLostStreakWhenStillAliveOrLongGone() {
        assertEquals(0, StreakCalculator.lostStreak(commitsOn(1, 2), today)) // still alive
        assertEquals(0, StreakCalculator.lostStreak(commitsOn(0, 2), today)) // already restarted today
        assertEquals(0, StreakCalculator.lostStreak(commitsOn(3, 4), today)) // lost the day before
    }

    @Test
    fun milestones() {
        listOf(7, 14, 30, 50, 100, 200, 365).forEach { assertTrue("$it", StreakCalculator.isMilestone(it)) }
        listOf(0, 1, 6, 8, 99, 101).forEach { assertFalse("$it", StreakCalculator.isMilestone(it)) }
    }

    @Test
    fun weekRunsMondayToSundayWithCounts() {
        val week = StreakCalculator.week(mapOf(today to 5, today.minusDays(4) to 2), today)
        assertEquals(7, week.size)
        assertEquals(DayOfWeek.MONDAY, week.first().date.dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, week.last().date.dayOfWeek)
        assertEquals(2, week[0].commits) // Monday
        assertEquals(5, week[4].commits) // Friday (today)
        assertTrue(week[4].isToday)
        assertTrue(week[5].isFuture && week[6].isFuture)
    }

    @Test
    fun detectsWhenOlderDataIsNeeded() {
        val earliest = today.minusDays(2)
        assertTrue(StreakCalculator.streakMayExtendBefore(commitsOn(0, 1, 2), today, earliest))
        assertFalse(StreakCalculator.streakMayExtendBefore(commitsOn(0, 1), today, earliest))
    }

    @Test
    fun contributionDateHandlesUtcAndLocalMidnight() {
        // midnight UTC
        assertEquals(today, GitHubClient.contributionDate("2026-12-04T00:00:00Z"))
        // midnight in UTC+8 (previous day in UTC)
        assertEquals(today, GitHubClient.contributionDate("2026-12-03T16:00:00Z"))
        // midnight in UTC-8
        assertEquals(today, GitHubClient.contributionDate("2026-12-04T08:00:00Z"))
    }
}

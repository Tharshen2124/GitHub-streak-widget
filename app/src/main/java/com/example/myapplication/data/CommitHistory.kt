package com.example.myapplication.data

import java.time.LocalDate

/**
 * Cached snapshot of the user's GitHub commit activity.
 *
 * @param dailyCommits commits per local calendar day. Days with no commits are absent.
 * @param coveredFrom earliest day that was actually fetched from GitHub (older days are unknown).
 * @param fetchedAtMillis time of the last *successful* sync, or 0 if never synced.
 * @param error message from the last failed sync, or null if the last sync succeeded.
 */
data class CommitHistory(
    val login: String,
    val dailyCommits: Map<LocalDate, Int>,
    val coveredFrom: LocalDate?,
    val fetchedAtMillis: Long,
    val error: String?,
) {
    fun commitsOn(date: LocalDate): Int = dailyCommits[date] ?: 0

    companion object {
        val EMPTY = CommitHistory(
            login = "",
            dailyCommits = emptyMap(),
            coveredFrom = null,
            fetchedAtMillis = 0L,
            error = null,
        )
    }
}

/** One cell in the Monday → Sunday strip. */
data class DayStat(
    val date: LocalDate,
    val commits: Int,
    val isToday: Boolean,
    val isFuture: Boolean,
)

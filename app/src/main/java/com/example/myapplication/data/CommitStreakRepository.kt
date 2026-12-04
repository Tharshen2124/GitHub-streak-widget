package com.example.myapplication.data

import android.content.Context
import androidx.core.content.edit
import com.example.myapplication.BuildConfig
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/**
 * Fetches commit history from GitHub and caches it in SharedPreferences so the widget can render
 * instantly (and offline) from the last successful sync.
 */
class CommitStreakRepository(
    context: Context,
    private val token: String = BuildConfig.GITHUB_TOKEN,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    data class RefreshOutcome(val history: CommitHistory, val shouldRetry: Boolean)

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val client = GitHubClient(token)

    val hasToken: Boolean get() = token.isNotBlank()

    fun loadCached(): CommitHistory {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return CommitHistory.EMPTY
        return runCatching { decode(raw) }.getOrDefault(CommitHistory.EMPTY)
    }

    /** Syncs with GitHub. Never throws: failures are stored in [CommitHistory.error]. */
    suspend fun refresh(): RefreshOutcome {
        val cached = loadCached()
        if (!hasToken) {
            val history = cached.copy(error = "No GitHub token. Add GITHUB_TOKEN to secrets.properties and rebuild.")
            save(history)
            return RefreshOutcome(history, shouldRetry = false)
        }

        return try {
            val today = LocalDate.now(zone)
            val counts = mutableMapOf<LocalDate, Int>()
            var login: String
            var windowEnd = today
            var earliest: LocalDate

            // Fetch the last ~3 months first, then keep walking back only while the streak
            // still reaches the start of what we've fetched (capped at ~2 years).
            var windowsFetched = 0
            do {
                val windowStart = windowEnd.minusDays(WINDOW_DAYS - 1)
                val result = client.fetchCommitDays(windowStart, windowEnd, zone)
                login = result.login
                result.dailyCommits.forEach { (date, n) -> counts.merge(date, n, Int::plus) }
                earliest = windowStart
                windowEnd = windowStart.minusDays(1)
                windowsFetched++
            } while (
                windowsFetched < MAX_WINDOWS &&
                StreakCalculator.streakMayExtendBefore(counts, today, earliest)
            )

            val history = CommitHistory(
                login = login,
                dailyCommits = counts,
                coveredFrom = earliest,
                fetchedAtMillis = System.currentTimeMillis(),
                error = null,
            )
            save(history)
            RefreshOutcome(history, shouldRetry = false)
        } catch (e: GitHubException) {
            fail(cached, e.message ?: "Sync failed", e.retryable)
        } catch (e: Exception) {
            fail(cached, "Sync failed: ${e.message}", retryable = false)
        }
    }

    private fun fail(cached: CommitHistory, message: String, retryable: Boolean): RefreshOutcome {
        val history = cached.copy(error = message)
        save(history)
        return RefreshOutcome(history, shouldRetry = retryable)
    }

    private fun save(history: CommitHistory) {
        prefs.edit { putString(KEY_HISTORY, encode(history)) }
    }

    private fun encode(history: CommitHistory): String {
        val days = JSONObject()
        history.dailyCommits.forEach { (date, n) -> if (n > 0) days.put(date.toString(), n) }
        return JSONObject()
            .put("login", history.login)
            .put("coveredFrom", history.coveredFrom?.toString() ?: JSONObject.NULL)
            .put("fetchedAt", history.fetchedAtMillis)
            .put("error", history.error ?: JSONObject.NULL)
            .put("days", days)
            .toString()
    }

    private fun decode(raw: String): CommitHistory {
        val json = JSONObject(raw)
        val days = json.getJSONObject("days")
        val counts = days.keys().asSequence().associate { key -> LocalDate.parse(key) to days.getInt(key) }
        return CommitHistory(
            login = json.optString("login"),
            dailyCommits = counts,
            coveredFrom = if (json.isNull("coveredFrom")) null else LocalDate.parse(json.getString("coveredFrom")),
            fetchedAtMillis = json.optLong("fetchedAt"),
            error = if (json.isNull("error")) null else json.getString("error"),
        )
    }

    private companion object {
        const val PREFS_NAME = "commit_streak"
        const val KEY_HISTORY = "history"
        const val WINDOW_DAYS = 91L // 13 weeks; must stay < 100 (see GitHubClient.QUERY)
        const val MAX_WINDOWS = 8
    }
}

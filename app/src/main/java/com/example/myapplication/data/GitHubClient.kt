package com.example.myapplication.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class GitHubException(message: String, val retryable: Boolean) : Exception(message)

/**
 * Minimal GitHub GraphQL client that reads the authenticated user's commit contributions.
 *
 * Uses `commitContributionsByRepository`, so only commits are counted (not PRs, issues or reviews).
 * GitHub's normal contribution rules apply: commits must be authored with an email linked to your
 * account and land on a repo's default branch (or gh-pages) to be counted.
 */
class GitHubClient(private val token: String) {

    data class CommitDays(val login: String, val dailyCommits: Map<LocalDate, Int>)

    /** Fetches commits per day for [from]..[to] (inclusive, in [zone]). Max span ~95 days. */
    suspend fun fetchCommitDays(from: LocalDate, to: LocalDate, zone: ZoneId): CommitDays =
        withContext(Dispatchers.IO) {
            // Pad a day on each side so timezone differences never drop boundary days;
            // results are filtered back to [from, to] below.
            val fromInstant = from.minusDays(1).atStartOfDay(zone).toInstant()
            val toInstant = to.plusDays(2).atStartOfDay(zone).toInstant()

            val body = JSONObject()
                .put("query", QUERY)
                .put(
                    "variables",
                    JSONObject()
                        .put("from", fromInstant.toString())
                        .put("to", toInstant.toString()),
                )
                .toString()

            val json = JSONObject(post(body))
            json.optJSONArray("errors")?.let { errors ->
                if (errors.length() > 0) {
                    val message = errors.getJSONObject(0).optString("message", "Unknown GraphQL error")
                    throw GitHubException("GitHub: $message", retryable = false)
                }
            }

            val viewer = json.getJSONObject("data").getJSONObject("viewer")
            val repos = viewer.getJSONObject("contributionsCollection")
                .getJSONArray("commitContributionsByRepository")

            val counts = mutableMapOf<LocalDate, Int>()
            for (i in 0 until repos.length()) {
                val nodes = repos.getJSONObject(i).getJSONObject("contributions").getJSONArray("nodes")
                for (j in 0 until nodes.length()) {
                    val node = nodes.getJSONObject(j)
                    val date = contributionDate(node.getString("occurredAt"))
                    if (date.isBefore(from) || date.isAfter(to)) continue
                    counts.merge(date, node.getInt("commitCount"), Int::plus)
                }
            }
            CommitDays(login = viewer.getString("login"), dailyCommits = counts)
        }

    private fun post(body: String): String {
        val connection = try {
            URL(ENDPOINT).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw GitHubException("Network error: ${e.message}", retryable = true)
        }
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "CommitStreakWidget")

            connection.outputStream.use { it.write(body.toByteArray()) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return when {
                code in 200..299 -> text
                code == 401 -> throw GitHubException(
                    "GitHub rejected the token (401). Check GITHUB_TOKEN in secrets.properties.",
                    retryable = false,
                )
                code == 403 || code == 429 -> throw GitHubException(
                    "GitHub rate limit or permission error ($code).",
                    retryable = true,
                )
                code >= 500 -> throw GitHubException("GitHub server error ($code).", retryable = true)
                else -> throw GitHubException("GitHub request failed ($code): ${text.take(200)}", retryable = false)
            }
        } catch (e: IOException) {
            throw GitHubException("Network error: ${e.message}", retryable = true)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val ENDPOINT = "https://api.github.com/graphql"
        private const val TIMEOUT_MS = 15_000

        // maxRepositories / first are both capped at 100 by GitHub. Each node is one
        // (repo, day) pair, so a window of < 100 days never needs pagination per repo.
        private val QUERY = """
            query(${'$'}from: DateTime!, ${'$'}to: DateTime!) {
              viewer {
                login
                contributionsCollection(from: ${'$'}from, to: ${'$'}to) {
                  commitContributionsByRepository(maxRepositories: 100) {
                    contributions(first: 100) {
                      nodes { occurredAt commitCount }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        /**
         * GitHub reports each commit-contribution day as a midnight timestamp, which may be
         * midnight UTC or midnight in the account's timezone (e.g. `2026-12-03T16:00:00Z` for
         * Dec 4 in UTC+8). Rounding to the nearest UTC midnight recovers the intended calendar
         * day for offsets between UTC-11 and UTC+12.
         */
        internal fun contributionDate(occurredAt: String): LocalDate =
            OffsetDateTime.parse(occurredAt)
                .toInstant()
                .plus(Duration.ofHours(12))
                .atOffset(ZoneOffset.UTC)
                .toLocalDate()
    }
}

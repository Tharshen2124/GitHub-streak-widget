package com.example.myapplication.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.myapplication.data.CommitHistory
import com.example.myapplication.data.DayStat
import com.example.myapplication.data.StreakCalculator
import com.example.myapplication.ui.theme.MyApplicationTheme
import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val Flame = Color(0xFFFF9600)
private const val WEEKS_SHOWN = 12

@Composable
fun CommitStreakScreen(
    state: CommitStreakUiState,
    onRefresh: () -> Unit,
    onAddWidget: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    val history = state.history
    val streak = StreakCalculator.currentStreak(history.dailyCommits, today)
    val weeks = StreakCalculator.recentWeeks(history.dailyCommits, today, WEEKS_SHOWN)

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = "🔥 $streak day streak",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (history.commitsOn(today) > 0) Flame else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = buildString {
                        if (history.login.isNotEmpty()) append("@${history.login} · ")
                        append("${history.commitsOn(today)} commits today")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (history.fetchedAtMillis > 0) {
                    Text(
                        text = "Last synced " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                            .format(Date(history.fetchedAtMillis)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (!state.hasToken) {
            item {
                MessageCard(
                    title = "GitHub token missing",
                    body = "Put your token in secrets.properties (project root) as GITHUB_TOKEN=…, then rebuild and reinstall.",
                    isError = false,
                )
            }
        } else if (history.error != null) {
            item { MessageCard(title = "Sync problem", body = history.error, isError = true) }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onRefresh, enabled = !state.isRefreshing) { Text("Refresh") }
                OutlinedButton(onClick = onAddWidget) { Text("Add widget") }
                if (state.isRefreshing) CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
        }

        items(weeks, key = { it.first().date.toEpochDay() }) { week ->
            WeekRow(week)
        }
    }
}

@Composable
private fun MessageCard(title: String, body: String, isError: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private val RangeFormat = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

@Composable
private fun WeekRow(week: List<DayStat>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    text = "${week.first().date.format(RangeFormat)} – ${week.last().date.format(RangeFormat)}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${week.sumOf { it.commits }} commits",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day -> DayBubble(day, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayBubble(day: DayStat, modifier: Modifier = Modifier) {
    val (background, content) = when {
        day.commits > 0 -> Flame to Color.White
        day.isToday -> Flame.copy(alpha = 0.2f) to Flame
        day.isFuture -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f) to MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (day.isToday) Flame else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier.size(34.dp).clip(CircleShape).background(background),
            contentAlignment = Alignment.Center,
        ) {
            if (!day.isFuture) {
                Text(
                    text = day.commits.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = content,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CommitStreakScreenPreview() {
    val today = LocalDate.of(2026, 12, 4)
    val days = (0L..20L).filter { it % 6 != 5L }.associate { today.minusDays(it) to ((it * 7) % 9 + 1).toInt() }
    MyApplicationTheme {
        CommitStreakScreen(
            state = CommitStreakUiState(
                history = CommitHistory(
                    login = "octocat",
                    dailyCommits = days,
                    coveredFrom = today.minusDays(90),
                    fetchedAtMillis = 1L,
                    error = null,
                ),
                hasToken = true,
            ),
            onRefresh = {},
            onAddWidget = {},
            today = today,
        )
    }
}

package app.kerno.digitaldiscipline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kerno.digitaldiscipline.data.remote.DashboardApp
import app.kerno.digitaldiscipline.ui.viewmodel.HomeData
import app.kerno.digitaldiscipline.ui.viewmodel.HomeViewModel
import app.kerno.digitaldiscipline.ui.viewmodel.Loadable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onLimits: () -> Unit,
    onUnlock: () -> Unit,
    onPermissions: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Today") },
                actions = { TextButton(onClick = onSignOut) { Text("Sign out") } }
            )
        }
    ) { padding ->
        when (val s = state) {
            Loadable.Loading -> LoadingBox(Modifier.padding(padding))
            is Loadable.Failed -> ErrorBox(s.message, viewModel::refresh, Modifier.padding(padding))
            is Loadable.Ready -> HomeContent(
                data = s.value,
                onLimits = onLimits,
                onUnlock = onUnlock,
                onPermissions = onPermissions,
                onRefresh = viewModel::refresh,
                modifier = Modifier.padding(padding)
            )
        }
    }
}

/**
 * What a limit state actually means for one app, derived from the numbers on
 * this device rather than trusting the server's label: at or over the limit is
 * over, 80% and up is close, and a zero limit means no limit was set.
 */
internal enum class LimitState(val label: String) { Over("Over limit"), Close("Almost there"), Within("On track"), None("No limit") }

internal fun limitStateOf(usedMinutes: Int, limitMinutes: Int): LimitState = when {
    limitMinutes <= 0 -> LimitState.None
    usedMinutes >= limitMinutes -> LimitState.Over
    usedMinutes * 5 >= limitMinutes * 4 -> LimitState.Close
    else -> LimitState.Within
}

@Composable
internal fun HomeContent(
    data: HomeData,
    onLimits: () -> Unit,
    onUnlock: () -> Unit,
    onPermissions: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier
) {
    val d = data.dashboard
    val today = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
    val overCount = d.apps.count { limitStateOf(it.used_minutes, it.limit_minutes) == LimitState.Over }

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Kerno", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            today,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }

            item { ScoreCard(d.focus_score, overCount, d.apps.size) }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    StatTile("Screen time", formatMinutes(d.screen_time_minutes), Modifier.weight(1f))
                    StatTile("Social", formatMinutes(d.social_media_minutes), Modifier.weight(1f))
                    StatTile("Time left", formatMinutes(d.time_saved_minutes), Modifier.weight(1f))
                }
            }

            item { PolicyCard(data) }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onLimits, modifier = Modifier.weight(1f).height(52.dp)) { Text("Edit limits") }
                    OutlinedButton(onClick = onUnlock, modifier = Modifier.weight(1f).height(52.dp)) {
                        Text("Ask for time")
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Text("Your apps", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Text(
                        if (d.apps.isEmpty()) "" else "${d.apps.size} tracked",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (d.apps.isEmpty()) {
                item {
                    Text(
                        "No limits yet. Add one under Edit limits.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(d.apps, key = { it.package_name }) { AppRow(it) }
            }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onPermissions) { Text("Permissions") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onRefresh) { Text("Refresh") }
                }
            }
        }
    }
}

@Composable
private fun ScoreCard(score: Int?, overCount: Int, tracked: Int) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "FOCUS SCORE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        score?.toString() ?: "--",
                        style = MaterialTheme.typography.displayLarge,
                        color = if (score == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (score == null) "" else " /100",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
            }
            Text(
                when {
                    tracked == 0 -> "Nothing tracked yet"
                    overCount == 0 -> "Every app inside its limit"
                    overCount == 1 -> "1 app over its limit"
                    else -> "$overCount apps over their limits"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (overCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Card(
        modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
            Text(
                label.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
    }
}

@Composable
private fun PolicyCard(data: HomeData) {
    val payload = data.policy?.payload
    val session = payload?.activeFocusSession
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (session != null) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (session != null) 0.dp else 1.dp)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (session != null) "FOCUS SESSION ACTIVE" else "FOCUS SESSION",
                style = MaterialTheme.typography.labelSmall,
                color = if (session != null) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            when {
                payload == null -> Text(
                    data.policyError ?: "Policy unavailable.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                session != null -> {
                    Text(
                        "${session.plannedMinutes} minutes, started ${clockOf(session.startedAt)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "${session.blockedPackages.size} apps blocked, ${session.allowedPackages.size} still open",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                else -> Text(
                    "No session running. Your daily limits are still enforced.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (payload != null) {
                Text(
                    "${payload.appLimits.size} app limits on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (session != null) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun clockOf(isoInstant: String): String = runCatching {
    java.time.Instant.parse(isoInstant)
        .atZone(java.time.ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
}.getOrDefault("earlier")

@Composable
private fun AppRow(app: DashboardApp) {
    val state = limitStateOf(app.used_minutes, app.limit_minutes)
    val accent = when (state) {
        LimitState.Over -> MaterialTheme.colorScheme.error
        LimitState.Close -> Color(0xFFB26A00)
        LimitState.Within -> MaterialTheme.colorScheme.primary
        LimitState.None -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val container = if (state == LimitState.Over) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.surface
    val fraction = if (app.limit_minutes <= 0) 0f
    else (app.used_minutes.toFloat() / app.limit_minutes).coerceIn(0f, 1f)

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = if (state == LimitState.Over) 0.dp else 1.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(app.display_name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(
                    state.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    modifier = Modifier
                        .background(accent.copy(alpha = 0.10f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            if (app.limit_minutes > 0) {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = accent,
                    trackColor = accent.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth().height(6.dp)
                )
            }
            Text(
                if (app.limit_minutes > 0) "${formatMinutes(app.used_minutes)} of ${formatMinutes(app.limit_minutes)}"
                else "${formatMinutes(app.used_minutes)} used",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun formatMinutes(total: Int): String = when {
    total < 60 -> "$total min"
    total % 60 == 0 -> "${total / 60} h"
    else -> "${total / 60} h ${total % 60} min"
}

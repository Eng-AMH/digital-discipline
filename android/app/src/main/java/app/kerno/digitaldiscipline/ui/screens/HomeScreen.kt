package app.kerno.digitaldiscipline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kerno.digitaldiscipline.data.remote.DashboardApp
import app.kerno.digitaldiscipline.ui.viewmodel.HomeData
import app.kerno.digitaldiscipline.ui.viewmodel.HomeViewModel
import app.kerno.digitaldiscipline.ui.viewmodel.Loadable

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
            is Loadable.Ready -> HomeContent(s.value, onLimits, onUnlock, onPermissions, viewModel::refresh, Modifier.padding(padding))
        }
    }
}

@Composable
private fun HomeContent(
    data: HomeData,
    onLimits: () -> Unit,
    onUnlock: () -> Unit,
    onPermissions: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier
) {
    val d = data.dashboard
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Focus score", d.focus_score?.toString() ?: "No score yet", Modifier.weight(1f))
                StatCard("Screen time", formatMinutes(d.screen_time_minutes), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Social media", formatMinutes(d.social_media_minutes), Modifier.weight(1f))
                StatCard("Time left in limits", formatMinutes(d.time_saved_minutes), Modifier.weight(1f))
            }
        }
        item { PolicyCard(data) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onLimits, modifier = Modifier.weight(1f)) { Text("Edit limits") }
                OutlinedButton(onClick = onUnlock, modifier = Modifier.weight(1f)) { Text("Ask for more time") }
            }
        }
        item { Text("Your apps", style = MaterialTheme.typography.titleMedium) }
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
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onPermissions) { Text("Permissions") }
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun PolicyCard(data: HomeData) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Focus session", style = MaterialTheme.typography.titleMedium)
            val payload = data.policy?.payload
            when {
                payload == null -> Text(
                    data.policyError ?: "Policy unavailable.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                payload.activeFocusSession != null -> Text(
                    "Active: ${payload.activeFocusSession.plannedMinutes} min. Only your allowed apps are open.",
                    style = MaterialTheme.typography.bodyMedium
                )
                else -> Text("No focus session running.", style = MaterialTheme.typography.bodyMedium)
            }
            if (payload != null) {
                Text(
                    "${payload.appLimits.size} app limit(s) are on this device's policy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AppRow(app: DashboardApp) {
    val fraction = if (app.limit_minutes <= 0) 1f else (app.used_minutes.toFloat() / app.limit_minutes).coerceIn(0f, 1f)
    val color = when (app.status) {
        "LOCKED" -> MaterialTheme.colorScheme.error
        "WARNING" -> Color(0xFFB26A00)
        else -> MaterialTheme.colorScheme.primary
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(app.display_name, style = MaterialTheme.typography.titleSmall)
                Text(
                    when (app.status) { "LOCKED" -> "Limit reached"; "WARNING" -> "Almost there"; else -> "On track" },
                    style = MaterialTheme.typography.labelMedium, color = color
                )
            }
            LinearProgressIndicator(progress = { fraction }, color = color, modifier = Modifier.fillMaxWidth())
            Text(
                "${formatMinutes(app.used_minutes)} of ${formatMinutes(app.limit_minutes)}",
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

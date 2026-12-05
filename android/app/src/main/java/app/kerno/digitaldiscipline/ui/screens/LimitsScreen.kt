package app.kerno.digitaldiscipline.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kerno.digitaldiscipline.data.remote.AppLimitDto
import app.kerno.digitaldiscipline.ui.viewmodel.InstalledApp
import app.kerno.digitaldiscipline.ui.viewmodel.Loadable
import app.kerno.digitaldiscipline.ui.viewmodel.LimitsUiState
import app.kerno.digitaldiscipline.ui.viewmodel.LimitsViewModel

@Composable
fun LimitsScreen(onBack: () -> Unit, viewModel: LimitsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var picking by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<InstalledApp?>(null) }
    var editing by remember { mutableStateOf<AppLimitDto?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    LimitsContent(
        state = state,
        snackbar = snackbar,
        onBack = onBack,
        onRetry = viewModel::load,
        onAddApp = { picking = true },
        onEdit = { editing = it },
        onToggle = { limit, enabled -> viewModel.update(limit, limit.daily_minutes, enabled) }
    )

    if (picking) {
        val apps = remember { viewModel.installedApps() }
        val existing = (state.limits as? Loadable.Ready)?.value.orEmpty().map { it.package_name }.toSet()
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Choose an app") },
            text = {
                LazyColumn(Modifier.height(360.dp)) {
                    items(apps.filter { it.packageName !in existing }, key = { it.packageName }) { app ->
                        Text(
                            app.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable {
                                picking = false
                                chosen = app
                            }.padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } }
        )
    }

    chosen?.let { app ->
        MinutesDialog(
            title = "Daily limit for ${app.label}",
            initial = 30,
            confirmLabel = "Add",
            onDismiss = { chosen = null },
            onConfirm = { minutes -> viewModel.add(app, minutes); chosen = null }
        )
    }

    editing?.let { limit ->
        MinutesDialog(
            title = "Daily limit for ${limit.display_name}",
            initial = limit.daily_minutes,
            confirmLabel = "Save",
            onDismiss = { editing = null },
            onConfirm = { minutes -> viewModel.update(limit, minutes, limit.is_enabled); editing = null },
            onDelete = { viewModel.delete(limit); editing = null }
        )
    }
}

@Composable
internal fun LimitsContent(
    state: LimitsUiState,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onAddApp: () -> Unit,
    onEdit: (AppLimitDto) -> Unit,
    onToggle: (AppLimitDto, Boolean) -> Unit
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { KernoTopBar("App limits", onBack) },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = onAddApp,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) { Text("Add app") }
            }
        ) { padding ->
            when (val limits = state.limits) {
                Loadable.Loading -> LoadingBox(Modifier.padding(padding))
                is Loadable.Failed -> ErrorBox(limits.message, onRetry, Modifier.padding(padding))
                is Loadable.Ready -> Column(Modifier.fillMaxSize().padding(padding)) {
                    if (state.saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        if (limits.value.isEmpty()) "No limits yet. Tap Add app to pick an app and set a daily limit."
                        else "A daily limit per app. Tap a row to change or remove it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    LazyColumn(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(limits.value, key = { it.id }) { limit ->
                            LimitRow(limit = limit, onClick = { onEdit(limit) }, onToggle = { onToggle(limit, it) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LimitRow(limit: AppLimitDto, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(limit.display_name, style = MaterialTheme.typography.titleSmall)
                Text(
                    if (limit.is_enabled) "${formatMinutes(limit.daily_minutes)} per day" else "Paused",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                formatMinutes(limit.daily_minutes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Switch(checked = limit.is_enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun MinutesDialog(
    title: String,
    initial: Int,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var text by remember { mutableStateOf(initial.toString()) }
    val minutes = text.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(4) },
                label = { Text("Minutes per day") },
                singleLine = true,
                isError = minutes == null || minutes <= 0,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = {
            TextButton(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null && minutes > 0) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

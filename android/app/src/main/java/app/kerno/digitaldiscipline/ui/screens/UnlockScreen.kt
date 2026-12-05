package app.kerno.digitaldiscipline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kerno.digitaldiscipline.data.remote.AppLimitDto
import app.kerno.digitaldiscipline.ui.viewmodel.Loadable
import app.kerno.digitaldiscipline.ui.viewmodel.UnlockOutcome
import app.kerno.digitaldiscipline.ui.viewmodel.UnlockViewModel

@Composable
fun UnlockScreen(onBack: () -> Unit, viewModel: UnlockViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { KernoTopBar("Ask for more time", onBack) }) { padding ->
        when (val limits = state.limits) {
            Loadable.Loading -> LoadingBox(Modifier.padding(padding))
            is Loadable.Failed -> ErrorBox(limits.message, viewModel::load, Modifier.padding(padding))
            is Loadable.Ready -> if (limits.value.isEmpty()) {
                Text(
                    "You have no app limits, so there is nothing to unlock.",
                    modifier = Modifier.padding(padding).padding(24.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                UnlockForm(
                    limits = limits.value,
                    busy = state.busy,
                    error = state.error,
                    outcome = state.outcome,
                    onSubmit = viewModel::submit,
                    onDone = onBack,
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun UnlockForm(
    limits: List<AppLimitDto>,
    busy: Boolean,
    error: String?,
    outcome: UnlockOutcome?,
    onSubmit: (AppLimitDto, Int, String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier
) {
    var selectedId by rememberSaveable { mutableStateOf(limits.first().id) }
    var minutes by remember { mutableIntStateOf(15) }
    var note by rememberSaveable { mutableStateOf("") }
    val selected = limits.firstOrNull { it.id == selectedId } ?: limits.first()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        when (outcome) {
            is UnlockOutcome.Granted -> ResultCard(
                "Extra time granted",
                "${outcome.appLabel} is open for ${outcome.minutes} more minutes."
            )
            is UnlockOutcome.Pending -> ResultCard(
                "Waiting for approval",
                "Your request for ${outcome.appLabel} was sent. You'll get the time once it's approved."
            )
            null -> Unit
        }
        Text("Which app?", style = MaterialTheme.typography.titleMedium)
        limits.forEach { limit ->
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().selectable(selected = limit.id == selected.id, role = Role.RadioButton) { selectedId = limit.id },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = limit.id == selected.id, onClick = null)
                Text(limit.display_name, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
            }
        }
        Text("How long?", style = MaterialTheme.typography.titleMedium)
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 30).forEach { m ->
                FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m min") })
            }
        }
        OutlinedTextField(
            value = note, onValueChange = { note = it }, label = { Text("Why? (optional)") },
            modifier = Modifier.fillMaxWidth()
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Button(
            onClick = { onSubmit(selected, minutes, note) },
            enabled = !busy && outcome == null,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (busy) CircularProgressIndicator(Modifier.padding(2.dp), strokeWidth = 2.dp) else Text("Request $minutes minutes")
        }
        if (outcome != null) Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
    }
}

@Composable
private fun ResultCard(title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}
